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
    public enum Style {
        CARD("Unified card", "Obsidian glass card with header & shard bars"),
        PILL("Floating pills", "Borderless rounded pills, one per island"),
        COMPACT("Slim strips", "Borderless tinted rows with inline fill bar"),
        MINIMAL("Compact list", "Low-footprint dark box without progress bars"),
        CLEAN("Clean text", "Borderless shadowed text with thin underline"),
        TEXT_ONLY("Text only", "Ultra-minimal borderless text, numbers only");

        public final String label, description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String v) {
            if (v == null) return CARD;
            return switch (v) {
                case "PILL" -> PILL;
                case "COMPACT" -> COMPACT;
                case "MINIMAL" -> MINIMAL;
                case "CLEAN" -> CLEAN;
                case "TEXT_ONLY" -> TEXT_ONLY;
                default -> CARD;
            };
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int BG_CARD = 0xC20C0F15, BG_STRIP = 0xA80C0F15, BG_PILL = 0xA60B0E14, BG_MINIMAL = 0xAC0C0F15;
    private static final int BORDER_GLASS = 0x26FFFFFF;
    private static final int COLOR_VALUE = 0xFFF5F7FB;
    private static final int COLOR_LABEL = 0xFFD9DEE8;
    private static final int COLOR_LOW = 0xFFE5254A;
    private static final int COLOR_GOLD = 0xFFF5B731;
    private static final int COLOR_TRACK = 0xFF231D15;
    private static final int MAX_BASE_WIDTH = 220;
    private static final List<Row> PREVIEW_ROWS = List.of(
            new Row("Alt 1's Island", "2,061/2,500", 2061f / 2500f, false),
            new Row("Alt 2's Island", "320/2,500", 320f / 2500f, true),
            new Row("Alt 3's Island", "1,840/2,500", 1840f / 2500f, false));

    public static final BankTrackerState STATE = new BankTrackerState();

    public static final class Group {
        public String id;
        public String name;
        public boolean visible = true;
        public int x = -1, y = -1;
        public HudAnchor.Pin anchor;
        public List<String> islands = new ArrayList<>();
        private transient RowCache liveRows, previewRows;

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
                    if (o.get("anchor") instanceof JsonObject ao) g.anchor = HudAnchor.Pin.fromJson(ao);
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
                if (g.anchor != null) o.add("anchor", g.anchor.toJson());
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

    private record RowCache(long revision, int threshold, boolean onlyLow, List<String> islands, List<Row> rows) {}

    private static List<Row> rowsFor(Group g, boolean preview) {
        ensureLoaded();
        var cfg = ToolkitConfig.get();
        boolean onlyLow = !preview && cfg.bankOnlyBelowThreshold;
        var cached = preview ? g.previewRows : g.liveRows;
        if (cached != null && cached.revision == STATE.revision() && cached.threshold == cfg.bankThreshold
                && cached.onlyLow == onlyLow && cached.islands.equals(g.islands)) return cached.rows;
        var rows = formatRows(STATE.visible(g.islands, onlyLow, cfg.bankThreshold), cfg.bankThreshold, preview);
        var next = new RowCache(STATE.revision(), cfg.bankThreshold, onlyLow, List.copyOf(g.islands), rows);
        if (preview) g.previewRows = next;
        else g.liveRows = next;
        return rows;
    }

    private static List<Row> formatRows(List<BankTrackerState.Bank> banks, int threshold, boolean preview) {
        if (preview && banks.isEmpty()) {
            banks = new ArrayList<>();
            banks.add(new BankTrackerState.Bank("Alt 1's Island", 2061, 2500, 0, 0, 0));
            banks.add(new BankTrackerState.Bank("Alt 2's Island", 320, 2500, 0, 0, 0));
        }
        var out = new ArrayList<Row>(banks.size());
        for (var b : banks) {
            String value = String.format(Locale.ROOT, "%,d/%,d", b.balance(), b.capacity());
            float progress = b.capacity() > 0 ? Math.clamp((float) b.balance() / b.capacity(), 0f, 1f) : 0f;
            out.add(new Row(b.island(), value, progress, STATE.isLow(b, threshold)));
        }
        return List.copyOf(out);
    }

    private static int baseWidth(Font font, List<Row> rows, String groupName, Style style, boolean icons) {
        int minW = switch (style) {
            case MINIMAL, CLEAN, TEXT_ONLY -> 92;
            default -> 115;
        };
        int max = minW;
        if (font == null) return max;
        if (style == Style.CARD) {
            max = Math.max(max, ToolkitTheme.uiWidth(font, groupName, 0.78f) + 16);
        }
        float labelScale = switch (style) {
            case MINIMAL -> 0.74f;
            case PILL, COMPACT, CARD, TEXT_ONLY -> 0.78f;
            case CLEAN -> 0.80f;
        };
        float valScale = switch (style) {
            case MINIMAL -> 0.78f;
            case PILL, COMPACT, CARD, TEXT_ONLY -> 0.82f;
            case CLEAN -> 0.84f;
        };
        int overhead = switch (style) {
            case CARD -> (icons ? 13 : 0) + 18;
            case PILL -> (icons ? 12 : 6) + 20;
            case COMPACT -> (icons ? 12 : 0) + 17;
            case MINIMAL -> (icons ? 11 : 0) + 17;
            case CLEAN -> (icons ? 12 : 0) + 6;
            case TEXT_ONLY -> (icons ? 11 : 6) + 6;
        };
        for (var r : rows) {
            max = Math.max(max, ToolkitTheme.uiWidth(font, r.label(), labelScale) + 6 + ToolkitTheme.boldWidth(font, r.value(), valScale) + overhead);
        }
        return Math.clamp(max, minW, MAX_BASE_WIDTH);
    }

    private static int baseHeight(List<Row> rows, Style style) {
        int n = rows.size();
        return switch (style) {
            case CARD -> 18 + n * 17;
            case PILL -> Math.max(16, n * 19 - 3);
            case COMPACT -> Math.max(15, n * 17 - 2);
            case MINIMAL -> 4 + n * 12;
            case CLEAN -> Math.max(13, n * 15 - 2);
            case TEXT_ONLY -> Math.max(11, n * 11);
        };
    }

    public static int width(Minecraft mc, Group g, boolean preview) {
        var rows = rowsFor(g, preview);
        if (rows.isEmpty() && !preview) return 0;
        var cfg = ToolkitConfig.get();
        int bw = baseWidth(mc.font, rows, g.name, cfg.bankHudStyle, cfg.bankShowIcons);
        if (preview) bw = Math.max(bw, cfg.bankHudStyle == Style.CARD ? 130 : 112);
        float s = scale();
        int maxAllowed = mc != null ? (int) Math.min(MAX_BASE_WIDTH, (mc.getWindow().getGuiScaledWidth() - 4) / s) : MAX_BASE_WIDTH;
        return (int) Math.ceil(Math.min(maxAllowed, bw) * s);
    }

    public static int height(Group g, boolean preview) {
        var rows = rowsFor(g, preview);
        if (rows.isEmpty() && !preview) return 0;
        return (int) Math.ceil(baseHeight(rows, ToolkitConfig.get().bankHudStyle) * scale());
    }

    public static int x(Minecraft mc, Group g, boolean preview) {
        int savedX = g.x;
        int w = width(mc, g, preview);
        int screenW = mc.getWindow().getGuiScaledWidth();
        int previewW = preview || !HudAnchor.needsPreview(g.anchor, g.x, g.y) ? w : width(mc, g, true);
        if (savedX < 0) return 12;
        return HudAnchor.resolveX(g.anchor, g.x, g.y, savedX, w, previewW, screenW, 2, 12);
    }

    public static int y(Minecraft mc, Group g, boolean preview) {
        int savedY = g.y;
        int h = height(g, preview);
        int screenH = mc.getWindow().getGuiScaledHeight();
        int previewH = preview || !HudAnchor.needsPreview(g.anchor, g.x, g.y) ? h : height(g, true);
        if (savedY < 0) return 12;
        return HudAnchor.resolveY(g.anchor, g.x, g.y, savedY, h, previewH, screenH, 2, 2);
    }

    private static float scale() {
        return (float) ToolkitConfig.get().bankHudScale;
    }

    public static void renderGroup(GuiGraphicsExtractor g, Minecraft mc, Group group, boolean preview) {
        var rows = rowsFor(group, preview);
        if (rows.isEmpty() && !preview) return;
        var cfg = ToolkitConfig.get();
        Style style = cfg.bankHudStyle;
        boolean icons = cfg.bankShowIcons;
        float s = scale();
        int limit = (int) Math.min(MAX_BASE_WIDTH, (g.guiWidth() - 4) / s);
        int bw = Math.min(limit, baseWidth(mc.font, rows, group.name, style, icons));
        if (preview) bw = Math.min(limit, Math.max(bw, style == Style.CARD ? 130 : 112));
        int bh = baseHeight(rows, style);
        int w = (int) Math.ceil(bw * s), h = (int) Math.ceil(bh * s);
        boolean legacy = !preview && HudAnchor.needsPreview(group.anchor, group.x, group.y);
        int px = group.x < 0 ? 12 : HudAnchor.resolveX(group.anchor, group.x, group.y, group.x,
                w, legacy ? width(mc, group, true) : w, g.guiWidth(), 2, 12);
        int py = group.y < 0 ? 12 : HudAnchor.resolveY(group.anchor, group.x, group.y, group.y,
                h, legacy ? height(group, true) : h, g.guiHeight(), 2, 2);
        g.pose().pushMatrix();
        g.pose().translate(px, py);
        g.pose().scale(s, s);
        renderStyled(g, mc.font, rows, group.name, bw, bh, style, icons);
        g.pose().popMatrix();
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h, boolean icons) {
        int bw = baseWidth(mc.font, PREVIEW_ROWS, "My Islands", style, icons);
        int bh = baseHeight(PREVIEW_ROWS, style);
        ToolkitTheme.previewStage(g, x, y, w, h, Math.max(1, bw), Math.max(1, bh), 0.45f, 0.95f,
                () -> renderStyled(g, mc.font, PREVIEW_ROWS, "My Islands", bw, bh, style, icons));
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc) {
        ensureLoaded();
        if (!ToolkitConfig.get().bankHudEnabled) return;
        for (var group : GROUPS) {
            if (!group.visible) continue;
            renderGroup(g, mc, group, false);
        }
    }

    private static void renderStyled(GuiGraphicsExtractor g, Font font, List<Row> rows, String groupName, int w, int h, Style style, boolean icons) {
        ItemStack shard = icons ? ToolkitTheme.iconStack(Items.GOLD_NUGGET) : ItemStack.EMPTY;
        boolean anyLow = rows.stream().anyMatch(Row::low);

        switch (style) {
            case CARD -> {
                ToolkitTheme.fillRound(g, 0, 0, w, h, 4, BG_CARD);
                ToolkitTheme.outlineRound(g, 0, 0, w, h, 4, anyLow ? 0x88E5254A : BORDER_GLASS);
                g.fill(4, 1, w - 4, 2, anyLow ? COLOR_LOW : COLOR_GOLD);
                ToolkitTheme.drawText(g, font, clip(font, groupName, (int) ((w - 16) / 0.78f)), 7, 5, COLOR_LABEL, 0.78f, false);
                g.fill(7, 14, w - 7, 15, 0x1EFFFFFF);
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = 16 + i * 17;
                    int tx = 6;
                    if (!shard.isEmpty()) { ToolkitTheme.drawItem(g, shard, tx, ry, 10); tx += 13; }
                    drawRowText(g, font, r, tx, ry + 2f, w - tx - 6, 0.78f, 0.82f, true);
                    ToolkitTheme.progressBar(g, 6, ry + 12, w - 12, 2, 1, r.progress(), COLOR_TRACK, r.low() ? COLOR_LOW : COLOR_GOLD);
                }
            }
            case PILL -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 19;
                    int accent = r.low() ? COLOR_LOW : COLOR_GOLD;
                    ToolkitTheme.fillRound(g, 0, ry, w, 16, 7, BG_PILL);
                    int tx = 7;
                    if (!shard.isEmpty()) { ToolkitTheme.drawItem(g, shard, tx, ry + 2, 10); tx += 12; }
                    else { ToolkitTheme.fillRound(g, tx, ry + 6, 3, 3, 1, accent); tx += 6; }
                    drawRowText(g, font, r, tx, ry + 3.5f, w - tx - 7, 0.78f, 0.82f, false);
                    ToolkitTheme.progressBar(g, 8, ry + 13, w - 16, 2, 1, r.progress(), 0x55231D15, accent);
                }
            }
            case COMPACT -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 17;
                    int accent = r.low() ? COLOR_LOW : COLOR_GOLD;
                    ToolkitTheme.fillRound(g, 0, ry, w, 15, 3, BG_STRIP);
                    int fillW = Math.clamp(Math.round((w - 4) * r.progress()), 0, w - 4);
                    if (fillW > 0) ToolkitTheme.fillRound(g, 3, ry + 1, fillW, 13, 2, 0x2A000000 | (accent & 0xFFFFFF));
                    g.fill(1, ry + 2, 3, ry + 13, accent);
                    int tx = 6;
                    if (!shard.isEmpty()) { ToolkitTheme.drawItem(g, shard, tx, ry + 2, 10); tx += 12; }
                    drawRowText(g, font, r, tx, ry + 4f, w - tx - 5, 0.78f, 0.82f, false);
                }
            }
            case MINIMAL -> {
                ToolkitTheme.fillRound(g, 0, 0, w, h, 3, BG_MINIMAL);
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = 2 + i * 12;
                    int accent = r.low() ? COLOR_LOW : COLOR_GOLD;
                    g.fill(1, ry + 1, 3, ry + 10, accent);
                    int tx = 6;
                    if (!shard.isEmpty()) { ToolkitTheme.drawItem(g, shard, tx, ry + 1, 8); tx += 11; }
                    drawRowText(g, font, r, tx, ry + 2f, w - tx - 5, 0.74f, 0.78f, false);
                }
            }
            case CLEAN -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 15;
                    int accent = r.low() ? COLOR_LOW : COLOR_GOLD;
                    int tx = 0;
                    if (!shard.isEmpty()) { ToolkitTheme.drawItem(g, shard, tx, ry, 10); tx += 12; }
                    drawRowText(g, font, r, tx, ry + 1.5f, w - tx, 0.80f, 0.84f, true);
                    ToolkitTheme.progressBar(g, 0, ry + 11, w, 2, 0, r.progress(), 0x58231D15, accent);
                }
            }
            case TEXT_ONLY -> {
                for (int i = 0; i < rows.size(); i++) {
                    var r = rows.get(i);
                    int ry = i * 11;
                    int accent = r.low() ? COLOR_LOW : COLOR_GOLD;
                    int tx = 0;
                    if (!shard.isEmpty()) { ToolkitTheme.drawItem(g, shard, tx, ry, 8); tx += 11; }
                    else { ToolkitTheme.fillRound(g, tx, ry + 3, 3, 3, 1, accent); tx += 6; }
                    drawRowText(g, font, r, tx, ry + 1f, w - tx, 0.78f, 0.82f, true);
                }
            }
        }
    }

    private static void drawRowText(GuiGraphicsExtractor g, Font font, Row r, int x, float y,
                                    int maxW, float labelScale, float valueScale, boolean shadow) {
        int valueW = ToolkitTheme.boldWidth(font, r.value(), valueScale);
        int labelMaxW = Math.max(16, maxW - valueW - 5);
        ToolkitTheme.drawText(g, font, clip(font, r.label(), (int) (labelMaxW / labelScale)), x, y, COLOR_LABEL, labelScale, shadow);
        ToolkitTheme.drawBoldText(g, font, r.value(), x + maxW - valueW, y, r.low() ? COLOR_LOW : COLOR_VALUE, valueScale, shadow);
    }

    private static String clip(Font font, String text, int maxW) {
        if (maxW <= 0) return "";
        Component styled = ToolkitTheme.uiText(text);
        if (font.width(styled) <= maxW) return text;
        String ellipsis = "…";
        return font.substrByWidth(styled, Math.max(4, maxW - font.width(ToolkitTheme.uiText(ellipsis)))).getString() + ellipsis;
    }
}
