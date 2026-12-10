package com.skyblocktoolkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.discovery.ModResolver;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.ModMetadataParser;
import net.fabricmc.loader.impl.metadata.VersionOverrides;

public final class UpdateQueueTest {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static final String MC = "1.21.11";
    private static final String GH = "https://github.com/Jlorenzoo/complex-skyblock-tools/releases/download/v";
    public static void main(String[] args) throws Exception {
        checkFeed();
        checkQueueNotice();
        Path mods = Files.createTempDirectory("complexify-queue-test-");
        try {
            var active = fixture(mods.resolve(UpdateChannel.jarName("2.0.282", MC)), "2.0.282", MC, "skyblocktoolkit");
            var first = fixture(mods.resolve("first.download"), "2.0.283", MC, "skyblocktoolkit");
            var queued = UpdateQueue.stage(mods, first, active, null, "2.0.283", MC);
            check(Files.isRegularFile(active) && Files.isRegularFile(queued.jar()), "Do not unlink the running mod while Minecraft is open");

            var wrong = fixture(mods.resolve("wrong.download"), "2.0.284", "26.2", "skyblocktoolkit");
            try {
                UpdateQueue.stage(mods, wrong, active, queued, "2.0.284", MC);
                throw new AssertionError("Mismatched jar must be rejected");
            } catch (IOException expected) {
                check(Files.isRegularFile(queued.jar()) && Files.isRegularFile(active), "Failed refresh preserves the last usable patch");
            }
            var newest = fixture(mods.resolve("newest.download"), "2.0.285", MC, "skyblocktoolkit");
            var replacement = UpdateQueue.stage(mods, newest, active, queued, "2.0.285", MC);
            check(replacement.version().equals("2.0.285") && Files.isRegularFile(replacement.jar())
                    && Files.notExists(queued.jar()) && Files.isRegularFile(active)
                    && Files.notExists(newest), "Newer queued release replaces the old queue only");
            var stale = fixture(mods.resolve("stale.download"), "2.0.284", MC, "skyblocktoolkit");
            check(UpdateQueue.stage(mods, stale, active, replacement, "2.0.284", MC) == replacement,
                    "Stale releases cannot roll the queue back");

            // Exercise the real pinned Fabric resolver, not merely a filename simulation.
            verifyFabricChooses(mods, active, replacement.jar(), replacement.version());
            var unrelated = fixture(mods.resolve("complexify-unrelated.jar"), "1.0.0", MC, "testother");
            UpdateQueue.cleanOlder(mods, replacement.jar(), replacement.version(), MC);
            check(Files.notExists(active) && Files.isRegularFile(replacement.jar()) && Files.isRegularFile(unrelated),
                    "Startup removes only the older owned jar, preserving the loaded one and unrelated mods");
        } finally {
            try (var files = Files.walk(mods)) {
                for (Path path : files.sorted(Collections.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        System.out.println("PASS: newest compatible release, safe staged replacement, fallback and restart selection by Fabric");
    }

    private static void checkFeed() {
        String body = "[" + release("2.0.285", "26.2", false, false, GH)
                + "," + release("2.0.283", MC, false, false, GH)
                + "," + release("2.0.288", MC, true, false, GH)
                + "," + release("2.0.289", MC, false, true, GH)
                + "," + release("2.0.285", MC, false, false, "https://example.invalid/")
                + "," + release("2.0.284", MC, false, false, GH) + "]";
        var early = UpdateFeed.newest(body, "2.0.282", null, MC);
        check(early.version().equals("2.0.284") && early.url().endsWith("+mc" + MC + ".jar"),
                "Skip drafts, prereleases, wrong targets and untrusted downloads");
        check(UpdateFeed.newest(body, "2.0.282", "2.0.284", MC) == null, "Never fetch a stale fallback for an updated queue");
        check(UpdateFeed.newest(body, "2.0.282", null, "26.2").version().equals("2.0.285"),
                "Other Minecraft targets remain independent");
    }

    private static void checkQueueNotice() {
        var listed = List.of(
                new UpdateFeed.Release("2.0.290", "unused", "Still downloading"),
                new UpdateFeed.Release("2.0.289", "unused", "Fix the event menu"),
                new UpdateFeed.Release("2.0.288", "unused", ""),
                new UpdateFeed.Release("2.0.288", "unused", "Fish menu cleanup"),
                new UpdateFeed.Release("2.0.287", "unused", "Already loaded"));
        var notice = UpdateFeed.notice("2.0.287", "2.0.289", listed, null);
        check(notice.count() == 2 && notice.target().equals("2.0.289")
                && notice.included().stream().map(UpdateFeed.Included::version).toList().equals(List.of("2.0.289","2.0.288")),
                "Badge counts only unique compatible releases in the verified queue");
        check(notice.tooltip(10).contains("v2.0.288 · Fish menu cleanup")
                && notice.tooltip(1).contains("+1 more compatible patch"),
                "Hover lists known changes and shows when an overflowing list is shortened");
        var advanced = UpdateFeed.notice("2.0.287", "2.0.290", List.of(listed.getFirst()), notice);
        check(advanced.count() == 3 && advanced.included().getFirst().version().equals("2.0.290"),
                "Replacing a queued jar retains earlier changes even if the feed rolls forward");
        String raw = release("2.0.288", MC, false, false, GH);
        raw = "{\"body\":\"Published patch\\nChange: Group fish settings\\n\"," + raw.substring(1);
        check(UpdateFeed.compatible("[" + raw + "]", "2.0.287", MC).getFirst().summary().equals("Group fish settings"),
                "A release's change title can be displayed instead of only its version");
    }

    private static String release(String version, String minecraft, boolean pre, boolean draft, String prefix) {
        String name = "complexify-" + version + "+mc" + minecraft + ".jar";
        return """
                {"tag_name":"v%s-mc%s","draft":%s,"prerelease":%s,
                "assets":[{"name":"%s","browser_download_url":"%s%s/%s"}]}
                """.formatted(version, minecraft, draft, pre, name, prefix, version, name);
    }

    private static Path fixture(Path path, String version, String minecraft, String id) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write("""
                    {"schemaVersion":1,"id":"%s","version":"%s","depends":{"minecraft":"~%s"}}
                    """.formatted(id, version, minecraft).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("test-random.bin"));
            var data = new byte[12000];
            new Random(123).nextBytes(data);
            zip.write(data);
        }
        return path;
    }

    private static void verifyFabricChooses(Path folder, Path active, Path staged, String version) throws Exception {
        var create = ModCandidateImpl.class.getDeclaredMethod("createPlain", List.class,
                net.fabricmc.loader.impl.metadata.LoaderModMetadata.class, boolean.class, java.util.Collection.class);
        create.setAccessible(true);
        var minecraft = fixture(folder.resolve("minecraft-fixture.jar"), MC, MC, "minecraft");
        var candidates = new ArrayList<ModCandidateImpl>();
        for (Path path : List.of(active, staged, minecraft)) {
            try (var jar = new ZipFile(path.toFile()); var in = jar.getInputStream(jar.getEntry("fabric.mod.json"))) {
                var metadata = ModMetadataParser.parseMetadata(in, path.toString(), List.of(),
                        new VersionOverrides(), new DependencyOverrides(folder), false);
                candidates.add((ModCandidateImpl) create.invoke(null, List.of(path), metadata, false, List.of()));
            }
        }
        var result = ModResolver.resolve(candidates, EnvType.CLIENT, Map.of());
        check(result.stream().anyMatch(m -> m.getId().equals("skyblocktoolkit")
                && m.getVersion().getFriendlyString().equals(version)), "Fabric selects the newer queued root jar on restart");
        check(result.stream().filter(m -> m.getId().equals("skyblocktoolkit")).count() == 1, "Only one Complexify jar is actually loaded");
    }
}
