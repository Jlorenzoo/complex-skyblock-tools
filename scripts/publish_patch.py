"""Publish a verified build where existing in-game updaters can discover it.

Called only after CI verification on main. Minecraft lines have separate tags so
one failed compatibility build cannot advertise a missing or incompatible jar.
"""
import argparse
import hashlib
import json
from pathlib import Path
import subprocess
import zipfile
from build_version import build_version
from package_pack import write_lunar_pack


def publish(minecraft):
    version = build_version()
    root = Path(__file__).resolve().parents[1]
    candidates = [
        root / f'versions/{minecraft}/build/libs/complexify-{version}+mc{minecraft}.jar',
        root / f'versions/{minecraft}/build/libs/skyblock-toolkit-{version}+mc{minecraft}.jar'
    ] if minecraft == '1.21.11' else [
        root / f'build/complexify-{version}.jar',
        root / f'build/skyblock-toolkit-{version}.jar'
    ]
    source = next((c for c in candidates if c.is_file()), candidates[0])
    with zipfile.ZipFile(source) as archive:
        metadata = json.loads(archive.read('fabric.mod.json'))
        if (metadata['id'] != 'skyblocktoolkit' or metadata['version'] != version
                or metadata['depends']['minecraft'] != '~' + minecraft or archive.testzip()):
            raise ValueError('Release jar metadata or integrity mismatch')
    output = root / 'dist' / f'patch-{minecraft}'
    output.mkdir(parents=True, exist_ok=True)
    asset_complexify = output / f'complexify-{version}+mc{minecraft}.jar'
    asset_complexify.write_bytes(source.read_bytes())
    asset_legacy = output / f'skyblock-toolkit-{version}+mc{minecraft}.jar'
    asset_legacy.write_bytes(source.read_bytes())
    assets = [asset_complexify, asset_legacy]
    lunar_notes = ''
    if minecraft == '1.21.11':
        lunar_pack = output / 'Complexify-Lunar-1.21.11.mrpack'
        write_lunar_pack(lunar_pack, asset_legacy, version)
        assets.append(lunar_pack)
        lunar_notes = '\n\nFor a new Lunar Client profile, import Complexify-Lunar-1.21.11.mrpack from the launcher.'
    checksum = output / f'SHA256SUMS-mc{minecraft}.txt'
    checksum.write_text(''.join(f'{hashlib.sha256(asset.read_bytes()).hexdigest()}  {asset.name}\n' for asset in assets),
                        encoding='utf-8')
    commit = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True).strip()
    subject = subprocess.check_output(['git', 'show', '-s', '--format=%s', commit], cwd=root, text=True).strip()
    tag = f'v{version}-mc{minecraft}'
    existing = subprocess.run(['gh', 'release', 'view', tag, '--json', 'isDraft'], cwd=root, capture_output=True, text=True)
    if existing.returncode == 0:
        if not json.loads(existing.stdout)['isDraft']:
            raise RuntimeError('This patch is already public; refusing to overwrite its assets')
    else:
        subprocess.run(['gh', 'release', 'create', tag, '--draft', '--target', commit,
                        '--title', f'Complexify {version} (Minecraft {minecraft})',
                        '--notes', f'Automatic patch for Minecraft {minecraft}.\n\nChange: {subject}\n\nSource commit: {commit}\n\n'
                        'Includes all Complexify changes in this commit. Use the in-game update button, then restart Minecraft. '
                        'Player settings and history are preserved.' + lunar_notes], cwd=root, check=True)
    subprocess.run(['gh', 'release', 'upload', tag, *map(str, assets), str(checksum), '--clobber'], cwd=root, check=True)
    # Clients ignore drafts, so the jar and checksum are present before advertising.
    subprocess.run(['gh', 'release', 'edit', tag, '--draft=false', '--latest=' + ('true' if minecraft == '26.2' else 'false')], cwd=root, check=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--minecraft', required=True, choices=('1.21.11', '26.2'))
    publish(parser.parse_args().minecraft)
