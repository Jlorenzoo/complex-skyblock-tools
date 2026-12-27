from pathlib import Path
import argparse, hashlib, json, os, shutil, subprocess, sys, tempfile, urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts"))
from local_paths import settings, toolkit_jar
from test_display import require_test_display, run_graphical
require_test_display()
from build_version import build_version

VERSION = "1.21.11"
LOADER = "0.18.4"
API = "0.141.6+1.21.11"

def fetch(url, path, sha1=None):
    if not path.exists():
        path.parent.mkdir(parents=True, exist_ok=True)
        with urllib.request.urlopen(url, timeout=60) as response:
            data = response.read()
        if sha1 and hashlib.sha1(data).hexdigest() != sha1:
            raise RuntimeError("Checksum mismatch: " + path.name)
        path.write_bytes(data)
    if sha1 and hashlib.sha1(path.read_bytes()).hexdigest() != sha1:
        raise RuntimeError("Checksum mismatch: " + path.name)
    return path

def pack_fixture(downloads, pack_id, description, log_entry):
    archive = downloads / 'fixture.zip'
    downloads.mkdir(exist_ok=True)
    with zipfile.ZipFile(archive, 'w') as pack:
        pack.writestr('pack.mcmeta', json.dumps({'pack': {
            'min_format': 75, 'max_format': 75, 'description': description
        }}))
    digest = hashlib.sha1(archive.read_bytes()).hexdigest()
    cached = downloads / pack_id / digest
    cached.parent.mkdir()
    archive.rename(cached)
    if log_entry:
        url = f'https://cdn.mc-complex.com/vanilla_complex_pack_prod_flex_{digest}.zip'
        with (downloads / 'log.json').open('a', encoding='utf-8') as log:
            log.write(json.dumps({'id': pack_id, 'url': url, 'hash': digest,
                                  'file': {'name': f'{pack_id}/{digest}', 'size': cached.stat().st_size}}) + '\n')
    return f'{pack_id},{digest}'

def main():
    parser = argparse.ArgumentParser(description="Render and exercise the 1.21.11 menus in an isolated Linux client")
    parser.add_argument('--profile', type=Path, help='Copy the configured pack into the disposable offline client')
    preview = parser.add_mutually_exclusive_group()
    preview.add_argument('--pack-menus', action='store_true', help='Check title, options, pause layout and theme opt-out')
    preview.add_argument('--overview', action='store_true', help='Exercise pinned cards and search across themes and layouts')
    preview.add_argument('--haul', action='store_true', help='Exercise Current Haul and capture its four layouts')
    preview.add_argument('--appearance', action='store_true', help='Exercise live menu and HUD appearance reloads')
    preview.add_argument('--mcmmo', action='store_true', help='Exercise mcMMO timer controls and editor in four layouts')
    preview.add_argument('--rune-hud', action='store_true', help='Exercise rune cooldown cards in both themes and GUI sizes')
    preview.add_argument('--earnings-hud', action='store_true', help='Exercise earnings HUD styles in both themes and GUI sizes')
    preview.add_argument('--prices', action='store_true', help='Exercise server shop and price sync in all four layouts')
    preview.add_argument('--complex-pack', action='store_true', help='Exercise the offline Complex server pack lifecycle')
    preview.add_argument('--readme-showcase', action='store_true', help='Capture real 2.0 gameplay/HUD showcase frames for README')
    preview.add_argument('--bank', action='store_true', help='Exercise Bank tracker UI and capture Dark/Light/Detail/Compact screenshots')
    preview.add_argument('--hud-anchors', action='store_true', help='Exercise corner/edge HUD anchoring across window resizes and GUI scale changes')
    parser.add_argument('--quick-play', action='store_true', help='Exercise Complex pack preload and auto-accept with vanilla Quick Play')
    parser.add_argument('--complex-pack-downloads', type=Path, help='Use a copy of the given download cache in the Complex pack check')
    parser.add_argument('--output', type=Path, default=ROOT / 'artifacts/menu-preview-linux', help='Separate output directory for screenshots and runtime evidence')
    cli = parser.parse_args()
    if cli.complex_pack_downloads and not cli.complex_pack:
        parser.error('--complex-pack-downloads requires --complex-pack')
    if cli.quick_play and not cli.complex_pack:
        parser.error('--quick-play requires --complex-pack')
    PRISM = Path.home() / ".var/app/org.prismlauncher.PrismLauncher/data/PrismLauncher"
    install = PRISM
    version = json.loads((install / f"meta/net.minecraft/{VERSION}.json").read_text()) if (install / f"meta/net.minecraft/{VERSION}.json").exists() else json.loads(urllib.request.urlopen(f"https://meta.fabricmc.net/v2/versions/loader/{VERSION}/{LOADER}/profile/json").read())
    output = cli.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    (output / "PASS.txt").unlink(missing_ok=True)
    for screenshot in (output / "screenshots").glob("*.png"):
        screenshot.unlink()
    cache = output / "dependencies"
    try:
        with urllib.request.urlopen(f"https://meta.fabricmc.net/v2/versions/loader/{VERSION}/{LOADER}/profile/json", timeout=15) as response:
            profile = json.load(response)
    except Exception:
        prism_loader = install / f"meta/net.fabricmc.fabric-loader/{LOADER}.json"
        profile = json.loads(prism_loader.read_text(encoding="utf-8"))
        intermediary_meta = install / f"meta/net.fabricmc.intermediary/{VERSION}.json"
        if intermediary_meta.exists():
            profile["libraries"] = list(profile.get("libraries", [])) + json.loads(intermediary_meta.read_text(encoding="utf-8")).get("libraries", [])

    try:
        vanilla_meta = json.loads(urllib.request.urlopen("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", timeout=15).read())
        v_url = next(v["url"] for v in vanilla_meta["versions"] if v["id"] == VERSION)
        v_info = json.loads(urllib.request.urlopen(v_url, timeout=15).read())
    except Exception:
        cached_info = Path.home() / f".gradle/caches/fabric-loom/{VERSION}/mojang_minecraft_info.json"
        v_info = json.loads(cached_info.read_text(encoding="utf-8"))

    libraries = []
    for library in v_info["libraries"] + profile["libraries"]:
        allowed = not library.get("rules")
        for rule in library.get("rules", []):
            os_name = rule.get("os", {}).get("name", "linux")
            if os_name == "linux":
                allowed = rule["action"] == "allow"
            elif "os" in rule:
                allowed = False
        if not allowed:
            continue
        artifact = library.get("downloads", {}).get("artifact")
        if artifact:
            relative, url, checksum = artifact["path"], artifact["url"], artifact.get("sha1")
        else:
            group, name, revision = library["name"].split(":")[:3]
            relative = f"{group.replace('.', '/')}/{name}/{revision}/{name}-{revision}.jar"
            url = library["url"] + relative
            checksum = None
        installed = next((p for p in [
            install / "libraries" / relative,
            Path.home() / "Documents/curseforge/minecraft/Install/libraries" / relative,
            cache / relative,
        ] if p.exists()), None)
        if installed is None:
            parts = relative.split("/")
            if len(parts) >= 4:
                group, artifact_id, ver, fname = ".".join(parts[:-3]), parts[-3], parts[-2], parts[-1]
                gradle_dir = Path.home() / ".gradle/caches/modules-2/files-2.1" / group / artifact_id / ver
                if gradle_dir.exists():
                    installed = next(gradle_dir.glob(f"*/{fname}"), None)
        libraries.append(installed if installed is not None else fetch(url, cache / relative, checksum))

    client = install / "libraries/com/mojang/minecraft/1.21.11/minecraft-1.21.11-client.jar"
    if not client.exists():
        client = fetch(v_info["downloads"]["client"]["url"], cache / "minecraft-1.21.11.jar", v_info["downloads"]["client"]["sha1"])

    api_local = next((p for p in [
        Path.home() / f"Documents/curseforge/minecraft/Instances/Complex Skyblock 1.21.11/mods/fabric-api-{API}.jar",
        install / f"instances/Complex-Skyblock-1.21.11/.minecraft/mods/fabric-api-{API}.jar",
        cache / f"fabric-api-{API}.jar",
    ] if p.exists()), None)
    if api_local is not None:
        api = api_local
    else:
        api_url = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{API}/fabric-api-{API}.jar"
        api = fetch(api_url, cache / f"fabric-api-{API}.jar")

    java = install / "java/java-runtime-delta/bin/java"
    toolkit = toolkit_jar("1.21.11")
    smoke = ROOT / f"versions/1.21.11/build/libs/complexify-{build_version()}-menu-smoke.jar"
    if not smoke.exists():
        smoke = ROOT / f"versions/1.21.11/build/libs/skyblock-toolkit-{build_version()}-menu-smoke.jar"

    with tempfile.TemporaryDirectory(prefix="toolkit-preview-") as temp:
        game = Path(temp)
        mods = game / "mods"
        mods.mkdir()
        if cli.profile:
            for folder in ('config', 'resourcepacks'):
                if (cli.profile / folder).exists():
                    shutil.copytree(cli.profile / folder, game / folder, ignore=shutil.ignore_patterns('*.tmp'))
            for mod in (cli.profile / 'mods').glob('*.jar'):
                with zipfile.ZipFile(mod) as jar:
                    mod_id = json.loads(jar.read('fabric.mod.json'))['id']
                if mod_id != 'skyblocktoolkit':
                    shutil.copy2(mod, mods / mod.name)
        for mod in (toolkit, smoke, api):
            shutil.copy2(mod, mods / ("menu-smoke.jar" if mod == smoke else mod.name))
        config = game / 'config/skyblocktoolkit.json'
        values = json.loads(config.read_text(encoding='utf-8')) if config.exists() else {}
        # The smoke-only connection mixin intercepts this before any network access.
        values['startupServer'] = '' if cli.quick_play else 'skyblock.mc-complex.com:25565'
        values['startupServerPacks'] = True
        values.pop('priceSync', None)
        config.parent.mkdir(parents=True, exist_ok=True)
        config.write_text(json.dumps(values), encoding='utf-8')
        (config.parent / 'complexify-appearance.json').unlink(missing_ok=True)
        (game / "options.txt").write_text("onboardAccessibility:false\nshowMusicToast:false\nmaxFps:30\nrenderDistance:2\npauseOnLostFocus:false\n")
        replacement = ''
        if cli.complex_pack:
            downloads = game / 'downloads'
            if cli.complex_pack_downloads:
                shutil.copytree(cli.complex_pack_downloads, downloads)
            else:
                pack_fixture(downloads, '94d5e0e0-fd5c-4547-ad4c-d706e79bb261', 'Cached Complex pack', True)
            replacement = pack_fixture(downloads, '190783e0-cfac-4272-9070-b002d047a860', 'Updated Complex pack', False)
        args = ["-Xmx1G", "-Dtoolkit.preview=" + str(output), "-Dfabric.log.disableAnsi=true",
                "-Dtoolkit.packMenusOnly=" + str(cli.pack_menus).lower(),
                "-Dtoolkit.overviewPreviewOnly=" + str(cli.overview).lower(),
                "-Dtoolkit.haulPreviewOnly=" + str(cli.haul).lower(),
                "-Dtoolkit.appearancePreviewOnly=" + str(cli.appearance).lower(),
                "-Dtoolkit.mcMmoPreviewOnly=" + str(cli.mcmmo).lower(),
                "-Dtoolkit.runeHudPreviewOnly=" + str(cli.rune_hud).lower(),
                "-Dtoolkit.earningsHudPreviewOnly=" + str(cli.earnings_hud).lower(),
                "-Dtoolkit.pricesPreviewOnly=" + str(cli.prices).lower(),
                "-Dtoolkit.complexPackSmoke=" + str(cli.complex_pack).lower(),
                "-Dtoolkit.readmeShowcase=" + str(cli.readme_showcase).lower(),
                "-Dtoolkit.bankPreviewOnly=" + str(cli.bank).lower(),
                "-Dtoolkit.hudAnchorsOnly=" + str(cli.hud_anchors).lower(),
                "-Dtoolkit.complexPackReplacement=" + replacement,
                "-Dtoolkit.menuTickInterval=7",
                "-Dtoolkit.testStartupConnect=true",
                "-cp", os.pathsep.join(map(str, [*libraries, client])), profile["mainClass"],
                "--gameDir", str(game), "--assetsDir", str(install / "assets"),
                "--assetIndex", v_info["assetIndex"]["id"], "--version", VERSION,
                "--accessToken", "0", "--username", "ToolkitPreview",
                "--uuid", "00000000-0000-0000-0000-000000000001", "--userType", "legacy",
                "--width", "1280", "--height", "800"]
        if cli.quick_play:
            args.extend(["--quickPlayMultiplayer", "skyblock.mc-complex.com"])
        argfile = game / "launch.args"
        argfile.write_text("\n".join('"' + arg.replace('\\', '/') + '"' for arg in args), encoding="utf-8")
        with (output / "runtime.log").open("w", encoding="utf-8") as log:
            print("Launching isolated client to render screenshots...")
            result = run_graphical([str(java), "@" + str(argfile)], cwd=game,
                stdout=log, stderr=subprocess.STDOUT, timeout=180)
        if result.returncode:
            print((output / "runtime.log").read_text(encoding="utf-8", errors="replace")[-4000:])
            raise SystemExit(result.returncode)
        if not (output / "PASS.txt").exists():
            raise RuntimeError("Client exited without completing the menu assertions; inspect runtime.log")
        print("Success! Screenshots generated at:", output / "screenshots")

if __name__ == "__main__":
    main()
