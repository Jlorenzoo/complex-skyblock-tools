package com.skyblocktoolkit;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.*;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.*;

public final class UpdateManager {
    public enum State { IDLE, CHECKING, UPDATE_AVAILABLE, UP_TO_DATE, DOWNLOADING, READY_RESTART, ERROR }

    private static final String GITHUB_API_URL = "https://api.github.com/repos/"
            + UpdateChannel.RELEASE_FEED_REPO + "/releases?per_page=30";
    private static final int MAX_FEED_BYTES = 2 * 1024 * 1024, MAX_JAR_BYTES = 64 * 1024 * 1024;
    private static final long EXIT_BUDGET = Duration.ofSeconds(8).toNanos();
    private static final long WATCH_INTERVAL = Duration.ofMinutes(3).toNanos();
    private static final long NORMAL_INTERVAL = Duration.ofMinutes(15).toNanos();
    private static final long RETRY_INTERVAL = Duration.ofMinutes(1).toNanos();
    private static final Object LOCK = new Object();
    private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(4)).build();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "Complexify update");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile State state = State.IDLE;
    private static volatile UpdateFeed.Release latest;
    private static volatile UpdateQueue.Staged queued;
    private static volatile UpdateFeed.QueueNotice queueNotice;
    private static volatile String lastError = "";
    private static volatile boolean refreshRequested, autoStage, stopping;
    private static volatile String notifiedVersion = "";
    private static volatile long nextCheckNanos;
    private static volatile long quitAt;
    private static Future<?> work;

    private UpdateManager() {}

    private static String minecraftVersion() {
        return FabricLoader.getInstance().getModContainer("minecraft")
                .orElseThrow().getMetadata().getVersion().getFriendlyString();
    }

    private static Path modsDirectory() { return FabricLoader.getInstance().getGameDir().resolve("mods"); }
    private static boolean following() { return refreshRequested || autoStage; }

    public static State getState() { return state; }
    static UpdateFeed.QueueNotice queueNotice() { return queueNotice; }
    public static String getLatestVersion() {
        var pending = queued;
        var found = latest;
        if (state == State.READY_RESTART && pending != null) return pending.version();
        return found == null ? getCurrentVersion() : found.version();
    }

    public static String getDownloadUrl() { var found = latest; return found == null ? "" : found.url(); }
    public static String getLastError() { return lastError; }
    public static String getCurrentVersion() {
        return FabricLoader.getInstance().getModContainer("skyblocktoolkit")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("2.0.0");
    }

    public static boolean isUpdateAvailable() {
        return state == State.UPDATE_AVAILABLE || state == State.DOWNLOADING || state == State.READY_RESTART;
    }

    public static void checkForUpdatesAsync() { start(false); }

    private static Future<?> start(boolean finalCheck) {
        synchronized (LOCK) {
            if (work != null && !work.isDone()) return work;
            if (stopping && !finalCheck) return null;
            if (queued == null) state = State.CHECKING;
            nextCheckNanos = System.nanoTime() + (following() ? WATCH_INTERVAL : NORMAL_INTERVAL);
            work = WORKER.submit(() -> poll(finalCheck));
            return work;
        }
    }

    private static void poll(boolean finalCheck) {
        Path temp = null;
        try {
            String current = getCurrentVersion(), minecraft = minecraftVersion();
            var staged = queued;
            // Keep the installed version and last verified queue as hard lower bounds.
            var compatible = UpdateFeed.compatible(feed(finalCheck), current, minecraft);
            var found = UpdateFeed.newest(compatible, staged == null ? null : staged.version());
            latest = found;
            if (found != null && following()) {
                state = State.DOWNLOADING;
                Path mods = modsDirectory();
                Files.createDirectories(mods);
                temp = Files.createTempFile(mods, UpdateQueue.TEMP_PREFIX, ".download");
                download(found, temp, finalCheck);
                synchronized (LOCK) {
                    if (Thread.currentThread().isInterrupted() || (stopping && System.nanoTime() - quitAt >= 0)) {
                        throw new InterruptedException("Closing before the replacement was ready");
                    }
                    if (following()) {
                        queued = UpdateQueue.stage(mods, temp, currentJar(), staged, found.version(), minecraft);
                        queueNotice = UpdateFeed.notice(current, queued.version(), compatible, queueNotice);
                    }
                }
                if (staged == null && queued != null && !stopping) {
                    sendFeedback("§8[§cComplexify§8] §aUpdate v" + queued.version()
                            + " is queued. §7Newer patches will replace it before you restart.");
                }
            }
            if (staged != null && queued == staged) {
                queueNotice = UpdateFeed.notice(current, staged.version(), compatible, queueNotice);
            }
            lastError = "";
            state = queued != null ? State.READY_RESTART
                    : found != null ? State.UPDATE_AVAILABLE : State.UP_TO_DATE;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            state = queued == null ? State.ERROR : State.READY_RESTART;
            nextCheckNanos = System.nanoTime() + RETRY_INTERVAL;
        } finally {
            if (temp != null) try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
        }
    }

    private static String feed(boolean finalCheck) throws IOException, InterruptedException {
        var request = request(GITHUB_API_URL, finalCheck ? 4 : 10)
                .header("Accept", "application/vnd.github+json").header("Cache-Control", "no-cache").GET().build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() != 200) throw new IOException("GitHub update check returned HTTP " + response.statusCode());
            byte[] data = in.readNBytes(MAX_FEED_BYTES + 1);
            if (data.length > MAX_FEED_BYTES) throw new IOException("The update list was unexpectedly large.");
            return new String(data, StandardCharsets.UTF_8);
        }
    }

    private static void download(UpdateFeed.Release release, Path temp, boolean finalCheck) throws IOException, InterruptedException {
        var response = HTTP.send(request(release.url(), finalCheck ? 4 : 20).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body(); var out = Files.newOutputStream(temp)) {
            if (response.statusCode() != 200) throw new IOException("Update download returned HTTP " + response.statusCode());
            int total = 0;
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) >= 0;) {
                total += n;
                if (total > MAX_JAR_BYTES) throw new IOException("The update download was unexpectedly large.");
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                out.write(buf, 0, n);
            }
        }
    }

    private static HttpRequest.Builder request(String url, int seconds) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "Complexify-Updater")
                .timeout(Duration.ofSeconds(seconds));
    }

    public static void tick() {
        if (!stopping && System.nanoTime() - nextCheckNanos >= 0) start(false);
    }

    public static void setAutoStage(boolean enabled) {
        autoStage = enabled;
        if (enabled) {
            nextCheckNanos = System.nanoTime();
            start(false);
        }
    }

    public static void checkAndNotifyChat(LocalPlayer player) {
        var found = latest;
        if (player == null || following() || state != State.UPDATE_AVAILABLE || found == null
                || notifiedVersion.equals(found.version())) return;
        notifiedVersion = found.version();
        MutableComponent msg = Component.literal("§8[§cComplexify§8] §aUpdate v" + found.version() + " is available. ");
        msg.append(Component.literal("§c§l[Queue update]").withStyle(s -> s
                .withColor(ChatFormatting.RED).withBold(true).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/complexify update"))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Queue the newest update without restarting Minecraft.")))));
        player.sendSystemMessage(msg);
    }

    public static void triggerUpdateFromCommand() {
        refreshRequested = true;
        if (state != State.DOWNLOADING) {
            sendFeedback("§8[§cComplexify§8] §7Checking for the latest compatible update...");
        }
        // If a poll is already in flight it can stage the new candidate; otherwise start now.
        nextCheckNanos = System.nanoTime();
        start(false);
    }

    /** Normal game exit: give a fresh compatible release check a strictly bounded chance to finish. */
    public static void finishOnExit() {
        Future<?> pending;
        synchronized (LOCK) {
            quitAt = System.nanoTime() + EXIT_BUDGET;
            stopping = true;
            pending = work;
        }
        try {
            if (!following()) return;
            if (pending != null && !pending.isDone()) awaitUntilExit(pending);
            if (quitAt - System.nanoTime() > 0) {
                pending = start(true);
                if (pending != null) awaitUntilExit(pending);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | CancellationException ignored) {
            // An offline/rate-limited exit must still use the last verified staged jar.
        } finally {
            WORKER.shutdownNow();
        }
    }

    private static void awaitUntilExit(Future<?> job) throws InterruptedException, ExecutionException, TimeoutException {
        job.get(Math.max(0, quitAt - System.nanoTime()), TimeUnit.NANOSECONDS);
    }

    public static void cleanOldBackups() {
        try {
            UpdateQueue.cleanOlder(modsDirectory(), currentJar(), getCurrentVersion(), minecraftVersion());
        } catch (IOException | RuntimeException ignored) {}
    }

    private static Path currentJar() {
        return FabricLoader.getInstance().getModContainer("skyblocktoolkit").map(c -> {
            var paths = c.getOrigin().getPaths();
            if (paths.isEmpty() || !Files.isRegularFile(paths.getFirst())) return null;
            try { return paths.getFirst().toRealPath(); }
            catch (IOException ignored) { return paths.getFirst().toAbsolutePath().normalize(); }
        }).orElse(null);
    }

    private static void sendFeedback(String message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) mc.execute(() -> {
            if (mc.player != null) mc.player.sendSystemMessage(Component.literal(message));
        });
    }

    public static int compareVersions(String v1, String v2) { return UpdateChannel.compareVersions(v1, v2); }
}
