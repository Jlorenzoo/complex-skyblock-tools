package com.moneybooster;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Durable per-activation accounting; the aggregate from older versions stays separate. */
public final class BoosterHistory {
    public static final class Entry {
        public long id, started, ended, lastSeen;
        public String source = "Unknown source", itemName = "Money booster", iconJson, effect = "Money booster", status = "Active";
        public int percentage;
        public long durationSeconds = -1;
        public double bonus;
        public boolean inferredSource, excluded;
        public double excludedBonus;
        public String exclusionReason;
        public long elapsedSeconds(long now) { return Math.max(0, ((ended > 0 ? ended : now) - started) / 1000); }
        Entry copy() {
            Entry c = new Entry();
            c.id = id; c.started = started; c.ended = ended; c.lastSeen = lastSeen;
            c.source = source; c.itemName = itemName; c.iconJson = iconJson; c.effect = effect; c.status = status;
            c.percentage = percentage; c.durationSeconds = durationSeconds; c.bonus = bonus;
            c.inferredSource = inferredSource; c.excluded = excluded;
            c.excludedBonus = excludedBonus; c.exclusionReason = exclusionReason;
            return c;
        }
    }
    private static final Gson GSON = new Gson();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Complexify-BoosterHistory-IO");
        t.setDaemon(true);
        return t;
    });
    private final Path path;
    private final ArrayList<Entry> entries = new ArrayList<>();
    private final Map<Long, Entry> byId = new HashMap<>();
    private CompletableFuture<Boolean> pendingSave;
    private long nextId = 1, activeId = -1, savedAt, revision;
    private boolean dirty, dataDirty;
    public BoosterHistory(Path path) {
        this.path = path;
        if (!Files.exists(path)) return;
        try {
            Entry[] loaded = GSON.fromJson(Files.readString(path), Entry[].class);
            if (loaded != null) for (Entry e : loaded) {
                if (e == null || e.id < 1 || e.started < 0 || !Double.isFinite(e.bonus) || e.bonus < 0) continue;
                if (e.ended == 0) { e.ended = Math.max(e.started, e.lastSeen); e.status = "Interrupted"; }
                entries.add(e); byId.put(e.id, e); nextId = Math.max(nextId, e.id + 1);
            }
        } catch (Exception e) { System.err.println("[MoneyBoosterHUD] Cannot load history: " + e.getMessage()); }
    }
    public long revision() { return revision; }
    public List<Entry> newestFirst() {
        ArrayList<Entry> result = new ArrayList<>(entries); result.removeIf(e->e.excluded); Collections.reverse(result); return result;
    }
    public List<Entry> newestFirst(boolean moneyOnly) {
        List<Entry> result = newestFirst();
        if(moneyOnly) result.removeIf(entry -> entry.percentage <= 0);
        return result;
    }
    public Entry latestMoneyBooster(){
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            if (!e.excluded && e.percentage > 0) return e;
        }
        return null;
    }
    public boolean tryResume(int pct, long now, long maxGapMs) {
        Entry latest = latestMoneyBooster();
        if (latest != null && latest.percentage == pct && (now - latest.lastSeen <= maxGapMs)) {
            activeId = latest.id;
            latest.status = "Active";
            latest.ended = 0;
            latest.lastSeen = now;
            dirty = dataDirty = true;
            revision++;
            return true;
        }
        return false;
    }
    public long activeId() { return activeId; }
    public Entry find(long id) { return byId.get(id); }
    public Entry start(String source, String name, String icon, boolean inferred, int pct, long duration, String effect, long now) {
        if (pct > 0) finish(now, "Replaced");
        Entry e = new Entry(); e.id = nextId++; e.source = source; e.itemName = name; e.iconJson = icon;
        e.inferredSource = inferred; e.percentage = pct; e.durationSeconds = duration; e.effect = effect; e.started = e.lastSeen = now;
        if (pct <= 0) { e.ended = now; e.status = "No money boost"; } else activeId = e.id;
        entries.add(e); byId.put(e.id, e); dirty = dataDirty = true; revision++; save(now); return e;
    }
    public void finish(long now, String status) {
        Entry e = find(activeId);
        if (e != null) { e.ended = Math.max(e.started, now); e.lastSeen = e.ended; e.status = status; dirty = dataDirty = true; revision++; }
        activeId = -1;
    }
    public void addBonus(long id, double bonus) {
        Entry e = find(id);
        if (e == null || e.excluded || !Double.isFinite(bonus) || bonus < 0) return;
        e.bonus += bonus; dirty = dataDirty = true; revision++;
    }
    public void tick(long now) {
        finishPendingSave(false);
        Entry e = find(activeId);
        if (e != null) { e.lastSeen = now; dirty = true; }
        if ((dataDirty && now - savedAt >= 3000) || (dirty && now - savedAt >= 30_000)) saveAsync(now);
    }
    public void clear(long now) { entries.clear(); byId.clear(); activeId = -1; dirty = dataDirty = true; revision++; save(now); }
    private List<Entry> snapshot() {
        var copy = new ArrayList<Entry>(entries.size());
        for (Entry e : entries) copy.add(e.copy());
        return copy;
    }
    private boolean writeSnapshot(List<Entry> snapshot) {
        try {
            SafeFiles.write(path, GSON.toJson(snapshot));
            return true;
        } catch (Exception e) {
            System.err.println("[MoneyBoosterHUD] Cannot save history: " + e.getMessage());
            return false;
        }
    }
    private void saveAsync(long now) {
        if (pendingSave != null) return;
        var copy = snapshot();
        dirty = dataDirty = false; savedAt = now;
        pendingSave = CompletableFuture.supplyAsync(() -> writeSnapshot(copy), WRITER);
    }
    private void finishPendingSave(boolean wait) {
        if (pendingSave == null || (!wait && !pendingSave.isDone())) return;
        if (!pendingSave.join()) dirty = dataDirty = true;
        pendingSave = null;
    }
    public void save(long now) {
        finishPendingSave(true);
        dirty = dataDirty = !writeSnapshot(entries);
        savedAt = now;
    }
}
