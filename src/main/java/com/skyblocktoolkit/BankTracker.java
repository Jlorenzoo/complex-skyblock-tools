package com.skyblocktoolkit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** MC-facing bank tracker: chat hook, HUD rendering and banktracker.json persistence. */
public final class BankTracker {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int BG_CARD = 0xC20C0F15;
    private static final int BORDER_GLASS = 0x26FFFFFF;
    private static final int COLOR_VALUE = 0xFFF5F7FB;
    private static final int COLOR_LABEL = 0xFFD9DEE8;
    private static final int COLOR_LOW = 0xFFE5254A;
    private static final int COLOR_GOLD = 0xFFF5B731;
    private static final int COLOR_TRACK = 0xFF231D15;
    private static final int MAX_BASE_WIDTH = 220;

    public static final BankTrackerState STATE = new BankTrackerState();

    public static final class Group {
        public String id;
        public String name;
        public boolean visible = true;
        public int x = -1, y = -1;
        public List<String> islands = new ArrayList<>();

        public Group() {}
        public Group(String name) {
            this.id = UUID.randomUUID().toString().substring(0, 8);
            this.name = name;
        }
    }

    private static final List<Group> GROUPS = new ArrayList<>();
    private static boolean loaded;
    private static boolean dirty;
    private static long lastSave;

    private BankTracker() {}

    private static Path file() {
        try {
            var loader = FabricLoader.getInstance();
            if (loader != null && loader.getConfigDir() != null) return loader.getConfigDir().resolve("banktracker.json");
        } catch (Throwable ignored) {}
        return null;
    }

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path p = file();
        if (p == null || !Files.exists(p)) return;
        try {
            JsonObject j = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            if (j.get("islands") instanceof JsonArray arr) {
                for (var el : arr) {
                    if (!(el instanceof JsonObject o)) continue;
                    String island = o.has("island") ? o.get("island").getAsString() : "";
                    int balance = o.has("balance") ? o.get("balance").getAsInt() : 0;
                    int capacity = o.has("capacity") ? o.get("capacity").getAsInt() : BankTrackerState.DEFAULT_CAPACITY;
                    long updated = o.has("updatedAt") ? o.get("updatedAt").getAsLong() : 0;
                    STATE.setBank(island, balance, capacity, updated);
                }
            }
            if (j.get("groups") instanceof JsonArray arr) {
                for (var el : arr) {
                    if (!(el instanceof JsonObject o)) continue;
                    Group g = new Group();
                    g.id = o.has("id") ? o.get("id").getAsString() : UUID.randomUUID().toString().substring(0, 8);
                    g.name = o.has("name") ? o.get("name").getAsString() : "Group";
                    g.visible = o.has("visible") ? o.get("visible").getAsBoolean() : true;
                    g.x = o.has("x") ? o.get("x").getAsInt() : -1;
                    g.y = o.has("y") ? o.get("y").getAsInt() : -1;
                    if (o.get("islands") instanceof JsonArray list)
                        for (var n : list) g.islands.add(n.getAsString());
                    GROUPS.add(g);
                }
            }
        } catch (Exception e) {
            System.err.println("[SkyblockToolkit] Bank tracker could not be read: " + e.getMessage());
        }
    }

    public static synchronized void save() {
        ensureLoaded();
        Path p = file();
        if (p == null) return;
        try {
            JsonObject j = new JsonObject();
            JsonArray islands = new JsonArray();
            for (var b : STATE.banks()) {
                JsonObject o = new JsonObject();
                o.addProperty("island", b.island());
                o.addProperty("balance", b.balance());
                o.addProperty("capacity", b.capacity());
                o.addProperty("updatedAt", b.updatedAt());
                islands.add(o);
            }
            j.add("islands", islands);
            JsonArray groups = new JsonArray();
            for (var g : GROUPS) {
                JsonObject o = new JsonObject();
                o.addProperty("id", g.id);
                o.addProperty("name", g.name);
                o.addProperty("visible", g.visible);
                o.addProperty("x", g.x);
                o.addProperty("y", g.y);
                JsonArray list = new JsonArray();
                for (var n : g.islands) list.add(n);
                o.add("islands", list);
                groups.add(o);
            }
            j.add("groups", groups);
            String json = GSON.toJson(j) + "\n";
            Files.createDirectories(p.getParent());
            Path tmp = Files.createTempFile(p.getParent(), "bank-", ".tmp");
            Files.writeString(tmp, json);
            try {
                Files.move(tmp, p, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
            lastSave = System.currentTimeMillis();
        } catch (Exception e) {
            System.err.println("[SkyblockToolkit] Bank tracker could not be saved: " + e.getMessage());
        }
    }

    public static synchronized void chat(String text) {
        ensureLoaded();
        if (STATE.accept(text, System.currentTimeMillis())) {
            dirty = true;
            long now = System.currentTimeMillis();
            if (now - lastSave > 1000) save();
        }
    }

    public static synchronized List<Group> groups() {
        ensureLoaded();
        return GROUPS;
    }

    public static synchronized Group createGroup(String name) {
        ensureLoaded();
        String safe = name == null || name.isBlank() ? "Group " + (GROUPS.size() + 1)
                : name.strip().substring(0, Math.min(32, name.strip().length()));
        Group g = new Group(safe);
        // Default position: cascade below-left so new groups do not overlap.
        int idx = GROUPS.size();
        g.x = 12;
        g.y = 12 + idx * 90;
        GROUPS.add(g);
        save();
        return g;
    }

    public static synchronized boolean deleteGroup(Group g) {
        if (g == null || !GROUPS.remove(g)) return false;
        save();
        return true;
    }

    /** Moves an island into the target group (null = Ungrouped). */
    public static synchronized void moveIsland(String island, Group targetOrNull) {
        ensureLoaded();
        for (var g : GROUPS) g.islands.remove(island);
        if (targetOrNull != null && !targetOrNull.islands.contains(island)) targetOrNull.islands.add(island);
        save();
    }

    public static synchronized String groupOf(String island) {
        ensureLoaded();
        for (var g : GROUPS) if (g.islands.contains(island)) return g.name;
        return "Ungrouped";
    }

    public static synchronized Group groupById(String id) {
        ensureLoaded();
        if (id == null) return null;
        for (var g : GROUPS) if (id.equals(g.id)) return g;
        return null;
    }

    public static synchronized Group groupFor(String island) {
        ensureLoaded();
        if (island == null) return null;
        for (var g : GROUPS) if (g.islands.contains(island)) return g;
        return null;
    }

    public static synchronized void renameGroup(Group g, String name) {
        ensureLoaded();
        if (g == null || name == null || name.isBlank()) return;
        String safe = name.strip();
        g.name = safe.substring(0, Math.min(32, safe.length()));
        save();
    }

    public static synchronized boolean removeIsland(String island) {
        ensureLoaded();
        if (island == null) return false;
        boolean changed = false;
        for (var g : GROUPS) changed |= g.islands.remove(island);
        changed |= STATE.removeBank(island);
        if (changed) save();
        return changed;
    }

    public static synchronized int lowCount(Group g, int threshold) {
        ensureLoaded();
        if (g == null) return 0;
        int count = 0;
        for (String island : g.islands) {
            if (STATE.isLow(STATE.bank(island), threshold)) count++;
        }
        return count;
    }

    // --- HUD geometry (mirrors ChefTimerTracker style) ---

    private record Row(String label, String value, float progress, boolean low) {}

    private static List<Row> rowsFor(Group g, boolean preview) {
        ensureLoaded();
        var cfg = ToolkitConfig.get();
        List<BankTrackerState.Bank> banks = preview
                ? STATE.visible(g.islands, false, cfg.bankThreshold)
                : STATE.visible(g.islands, cfg.bankOnlyBelowThreshold, cfg.bankThreshold);
        if (preview && banks.isEmpty()) {
            banks = new ArrayList<>();
            banks.add(new BankTrackerState.Bank("Alt 1's Island", 2061, 2500, 0, 0, 0));
            banks.add(new BankTrackerState.Bank("Alt 2's Island", 320, 2500, 0, 0, 0));
        }
        var out = new ArrayList<Row>(banks.size());
        for (var b : banks) {
            String value = String.format(Locale.ROOT, "%,d/%,d", b.balance(), b.capacity());
            float progress = b.capacity() > 0 ? Math.clamp((float) b.balance() / b.capacity(), 0f, 1f) : 0f;
            out.add(new Row(b.island(), value, progress, STATE.isLow(b, cfg.bankThreshold)));
        }
        return out;
    }

    private static int baseWidth(Font font, List<Row> rows, String groupName) {
        int max = 115;
        if (font == null) return max;
        max = Math.max(max, ToolkitTheme.uiWidth(font, groupName, 0.78f) + 16);
        for (var r : rows) {
            max = Math.max(max, ToolkitTheme.uiWidth(font, r.label(), 0.78f) + 8 + ToolkitTheme.boldWidth(font, r.value(), 0.82f) + 27);
        }
        return Math.clamp(max, 115, MAX_BASE_WIDTH);
    }

    private static int baseHeight(List<Row> rows) {
        return 18 + rows.size() * 17;
    }

    public static int width(Minecraft mc, Group g, boolean preview) {
        var rows = rowsFor(g, preview);
        if (rows.isEmpty() && !preview) return 0;
        int bw = preview ? Math.max(baseWidth(mc.font, rows, g.name), 130) : baseWidth(mc.font, rows, g.name);
        float s = scale();
        int maxAllowed = mc != null ? (int) Math.min(MAX_BASE_WIDTH, (mc.getWindow().getGuiScaledWidth() - 4) / s) : MAX_BASE_WIDTH;
        return (int) Math.ceil(Math.min(maxAllowed, bw) * s);
    }

    public static int height(Group g, boolean preview) {
        var rows = rowsFor(g, preview);
        if (rows.isEmpty() && !preview) return 0;
        return (int) Math.ceil(baseHeight(rows) * scale());
    }

    public static int x(Minecraft mc, Group g, boolean preview) {
        int savedX = g.x;
        int w = width(mc, g, preview);
        int screenW = mc.getWindow().getGuiScaledWidth();
        int previewW = width(mc, g, true);
        if (savedX < 0) return 12;
        return HudAnchor.x(savedX, w, previewW, screenW, 2, 12);
    }

    public static int y(Minecraft mc, Group g, boolean preview) {
        int savedY = g.y;
        int h = height(g, preview);
        int screenH = mc.getWindow().getGuiScaledHeight();
        int previewH = height(g, true);
        if (savedY < 0) return 12;
        return HudAnchor.y(savedY, h, previewH, screenH, 2);
    }

    private static float scale() {
        return (float) ToolkitConfig.get().bankHudScale;
    }

    public static void renderGroup(GuiGraphicsExtractor g, Minecraft mc, Group group, boolean preview) {
        var rows = rowsFor(group, preview);
        if (rows.isEmpty() && !preview) return;
        float s = scale();
        int bw = Math.min((int) Math.min(MAX_BASE_WIDTH, (mc.getWindow().getGuiScaledWidth() - 4) / s), baseWidth(mc.font, rows, group.name));
        int bh = baseHeight(rows);
        int px = x(mc, group, preview);
        int py = y(mc, group, preview);
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().scale(s, s);
        renderStyled(g, mc.font, rows, group.name, bw, bh);
        g.pose().popMatrix();
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc) {
        ensureLoaded();
        if (!ToolkitConfig.get().bankHudEnabled) return;
        for (var group : GROUPS) {
            if (!group.visible) continue;
            renderGroup(g, mc, group, false);
        }
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font font, List<Row> rows, String groupName, int w, int h) {
        boolean anyLow = rows.stream().anyMatch(Row::low);
        ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_CARD);
        ToolkitTheme.outlineRound(g, 0, 0, w, h, 4, anyLow ? 0x88E5254A : BORDER_GLASS);
        g.fill(4, 1, w - 4, 2, anyLow ? COLOR_LOW : COLOR_GOLD);
        // Header
        ToolkitTheme.drawText(g, font, clip(font, groupName, (int) ((w - 16) / 0.78f)), 7, 5, COLOR_LABEL, 0.78f, false);
        g.fill(7, 14, w - 7, 15, 0x1EFFFFFF);
        ItemStack shard = ToolkitTheme.iconStack(Items.GOLD_NUGGET);
        for (int i = 0; i < rows.size(); i++) {
            var r = rows.get(i);
            int ry = 16 + i * 17;
            ToolkitTheme.drawItem(g, shard, 6, ry, 10);
            int tx = 19;
            int valueW = ToolkitTheme.boldWidth(font, r.value(), 0.82f);
            int labelMaxW = Math.max(20, w - tx - valueW - 10);
            ToolkitTheme.drawText(g, font, clip(font, r.label(), (int) (labelMaxW / 0.78f)), tx, ry + 2f, COLOR_LABEL, 0.78f, false);
            ToolkitTheme.drawBoldText(g, font, r.value(), w - 6 - valueW, ry + 2f, r.low() ? COLOR_LOW : COLOR_VALUE, 0.82f, true);
            ToolkitTheme.progressBar(g, 6, ry + 12, w - 12, 2, 1, r.progress(), COLOR_TRACK, r.low() ? COLOR_LOW : COLOR_GOLD);
        }
    }

    private static String clip(Font font, String text, int maxW) {
        if (maxW <= 0) return "";
        Component styled = ToolkitTheme.uiText(text);
        if (font.width(styled) <= maxW) return text;
        String ellipsis = "…";
        return font.substrByWidth(styled, Math.max(4, maxW - font.width(ToolkitTheme.uiText(ellipsis)))).getString() + ellipsis;
    }
}
