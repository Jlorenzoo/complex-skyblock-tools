package com.skyblocktoolkit;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.ServerPackManager;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.packs.PackResources;

/** Exercise Minecraft's real pack manager with a verified cache and an offline connection. */
final class ComplexPackRuntimeSmoke {
    private static final UUID REJOIN_ID = UUID.fromString("d75e789a-9968-447d-907b-a9af9d45812b");
    private int stage;
    private ComplexPackCache cache;
    private PackResources preloaded;
    private CompletableFuture<Void> feedback;

    static void start() {
        var smoke = new ComplexPackRuntimeSmoke();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!mc.isGameLoadFinished() || mc.gui.overlay() != null
                    || System.getProperty("toolkit.startupProbeAddress") == null) return;
            try {
                smoke.tick(mc);
            } catch (Exception | AssertionError failure) {
                failure.printStackTrace();
                System.exit(1);
            }
        });
    }

    private void tick(Minecraft mc) throws Exception {
        var source = mc.getDownloadedPackSource();
        switch (stage) {
            case 0 -> {
                cache = ComplexPackCache.find(mc.gameDirectory.toPath().resolve("downloads"));
                MenuRuntimeSmoke.check(cache != null, "The fixture has a verified Complex cache");
                preloaded = serverPack(mc);
                MenuRuntimeSmoke.check(preloaded != null && preloaded.packId().contains(cache.id().toString()),
                        "Complex pack is active in the initial resource load");
                request(source, cache.id());
            }
            case 1 -> {
                if (!feedback.isDone()) return;
                feedback.join();
                MenuRuntimeSmoke.check(serverPack(mc) == preloaded, "The matching request did not reload resources");
                source.cleanupAfterDisconnect();
            }
            case 2 -> {
                MenuRuntimeSmoke.check(serverPack(mc) == preloaded, "The pack is still loaded between Complex connections");
                // Seed the same hash for the second UUID so a vanilla fallback also stays offline.
                Path vanillaCache = cache.path().getParent().resolveSibling(REJOIN_ID.toString()).resolve(cache.hash().toString());
                Files.createDirectories(vanillaCache.getParent());
                Files.copy(cache.path(), vanillaCache);
                request(source, REJOIN_ID);
            }
            case 3 -> {
                if (!feedback.isDone()) return;
                feedback.join();
                MenuRuntimeSmoke.check(serverPack(mc) == preloaded, "Rejoining with a different UUID and the same digest did not reload resources");
                // A changed official hash goes through Minecraft's own downloader and reload.
                String[] replacement = System.getProperty("toolkit.complexPackReplacement").split(",");
                UUID id = UUID.fromString(replacement[0]);
                source.popPack(REJOIN_ID);
                feedback = source.waitForPackFeedback(id);
                source.pushPack(id, cdn(replacement[1]).toURL(), replacement[1]);
            }
            case 4 -> {
                if (!feedback.isDone()) return;
                feedback.join();
                var active = serverPack(mc);
                MenuRuntimeSmoke.check(active != null && active != preloaded, "A new pack replaces the preloaded pack");
                source.cleanupAfterDisconnect();
            }
            case 5 -> {
                if (serverPack(mc) != null) return;
                Path output = Path.of(System.getProperty("toolkit.preview"));
                Files.writeString(output.resolve("PASS.txt"), "PASS: initial load, matching Complex requests, reconnect reuse, vanilla replacement and cleanup\n");
                System.exit(0);
            }
            default -> throw new AssertionError("Unexpected pack smoke stage");
        }
        stage++;
    }

    private void request(DownloadedPackSource source, UUID id) throws Exception {
        source.configureForServerControl(new Connection(PacketFlow.CLIENTBOUND), ServerPackManager.PackPromptStatus.ALLOWED);
        feedback = source.waitForPackFeedback(id);
        source.pushPack(id, cdn(cache.hash().toString()).toURL(), cache.hash().toString());
    }

    private static URI cdn(String hash) {
        return URI.create("https://cdn.mc-complex.com/vanilla_complex_pack_prod_flex_" + hash + ".zip");
    }

    private static PackResources serverPack(Minecraft mc) {
        return mc.getResourceManager().listPacks().filter(pack -> pack.packId().startsWith("server/")).findFirst().orElse(null);
    }
}
