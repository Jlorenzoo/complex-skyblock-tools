package com.skyblocktoolkit;

import com.fishingpings.CatchPopupState;
import com.moneybooster.BoosterHudOverlay;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Compact HUD toast stack displaying every fish or bonus item caught with any
 * fishing rod (regular, Void Rod, Oni Rod, and enchanted rods).
 */
public final class CatchPopupHud {
    public enum Style {
        FLOATING_PILL("Floating pill", "Borderless rounded capsule alert"),
        CLEAN_FLOAT("Borderless text", "Pure floating icon & shadowed text"),
        GLASS_CARD("Glass badge", "Bordered dark box with accent stripe");

        public final String label, description;

        Style(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public static Style fromConfig(String v) {
            if (v == null) return FLOATING_PILL;
            return switch (v) {
                case "CLEAN_FLOAT" -> CLEAN_FLOAT;
                case "GLASS_CARD" -> GLASS_CARD;
                default -> FLOATING_PILL;
            };
        }
    }

    public static final CatchPopupState STATE = new CatchPopupState();

    private static final int ROW_HEIGHT = 15;
    private static final int ROW_GAP = 4;
    private static final int LEFT_PAD = 7;
    private static final int ICON_ADVANCE = 13;
    private static final int RIGHT_PAD = 7;
    private static final int COUNT_COLOR = 0xFFFFD166;
    private static final int MAX_NAME_WIDTH = 160;

    private static final double HOOK_SCAN_RADIUS = 4.5;
    private static final double PLAYER_SCAN_RADIUS = 3.5;
    private static final long PENDING_DROP_TTL_MS = 600;
    private static final long DROP_KEY_GUARD_MS = 400;

    private static final class PendingDrop {
        final Vec3 pos;
        final long seenAt;
        int ageTicks;

        PendingDrop(Vec3 pos, long seenAt) {
            this.pos = pos;
            this.seenAt = seenAt;
        }
    }

    private static final Map<Long, ItemStack> ICONS = new HashMap<>();
    private static final Map<String, ItemStack> LAST_SEEN_STACKS = new HashMap<>();
    private static final Map<Integer, PendingDrop> PENDING_DROPS = new HashMap<>();
    private static Set<Integer> knownEntityIds;
    private static Vec3 currentHookPos;
    private static Vec3 lastReelHookPos;
    private static long lastReelHookAt;
    private static long lastDropKeyAt;
    private static boolean wasHookPresent;
    private static Object connection;
    private static Object level;
    private static boolean menuPreview;

    private CatchPopupHud() {}

    public static void connection(Object current) {
        if (current != connection) {
            connection = current;
            reset();
        }
    }

    public static void reset() {
        STATE.reset();
        ICONS.clear();
        LAST_SEEN_STACKS.clear();
        PENDING_DROPS.clear();
        knownEntityIds = null;
        currentHookPos = null;
        lastReelHookPos = null;
        lastReelHookAt = 0;
        wasHookPresent = false;
        menuPreview = false;
    }

    public static void preview() {
        long now = System.currentTimeMillis();
        ICONS.clear();
        STATE.triggerPreview(now);
        menuPreview = true;
    }

    public static boolean isMenuPreviewActive() {
        if (!menuPreview) return false;
        if (!STATE.hasActive(System.currentTimeMillis())) {
            menuPreview = false;
            return false;
        }
        return true;
    }

    public static void chat(Minecraft mc, String text) {
        if (mc == null || mc.player == null || mc.level == null) return;
        connection(mc.getConnection());
        if (mc.level != level) {
            level = mc.level;
            reset();
        }
        if (!ToolkitConfig.get().catchPopupHud) return;
        boolean holdingRod = isHoldingRod(mc);
        STATE.onChat(text, holdingRod, System.currentTimeMillis());
    }

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        connection(mc.getConnection());
        if (mc.level != level) {
            level = mc.level;
            reset();
        }
        if (mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        if (!ToolkitConfig.get().catchPopupHud) {
            STATE.onScreenOpen();
            return;
        }
        boolean screenOpen = mc.gui != null && mc.gui.screen() != null;
        boolean holdingRod = isHoldingRod(mc);
        boolean cast = mc.player.fishing != null;
        if (mc.options != null && mc.options.keyDrop.isDown()) {
            lastDropKeyAt = now;
        }
        if (cast) {
            currentHookPos = mc.player.fishing.position();
            wasHookPresent = true;
        } else {
            if (wasHookPresent && currentHookPos != null) {
                lastReelHookPos = currentHookPos;
                lastReelHookAt = now;
            }
            wasHookPresent = false;
        }
        List<CatchPopupState.InventoryItem> items = List.of();
        List<CatchPopupState.InventoryItem> worldDrops = List.of();
        Map<String, ItemStack> stacksByKey = Collections.emptyMap();
        if (screenOpen) {
            PENDING_DROPS.clear();
            knownEntityIds = null;
        } else {
            stacksByKey = new LinkedHashMap<>();
            items = snapshotInventory(mc, stacksByKey);
            worldDrops = scanWorldDrops(mc, holdingRod, cast, now, stacksByKey);
            if (!stacksByKey.isEmpty()) {
                LAST_SEEN_STACKS.clear();
                LAST_SEEN_STACKS.putAll(stacksByKey);
            }
        }
        var bindings = STATE.onTick(holdingRod, cast, screenOpen, items, worldDrops, now);
        if (!bindings.isEmpty()) {
            for (var binding : bindings) {
                ItemStack stack = stacksByKey.get(binding.itemKey());
                if (stack != null && !stack.isEmpty()) {
                    ICONS.put(binding.popupId(), stack);
                }
            }
            pruneIcons(now);
        }
    }

    private static List<CatchPopupState.InventoryItem> scanWorldDrops(
            Minecraft mc, boolean holdingRod, boolean cast, long now, Map<String, ItemStack> stacksByKey) {
        boolean recentReel = lastReelHookPos != null && now - lastReelHookAt <= CatchPopupState.REEL_WINDOW_MS;
        boolean capturing = recentReel || STATE.isCapturing(now);
        if (!holdingRod && !capturing) {
            knownEntityIds = null;
            PENDING_DROPS.clear();
            return List.of();
        }
        Vec3 activeHookPos = cast ? currentHookPos : null;
        Vec3 reelHookPos = recentReel ? lastReelHookPos : null;
        Vec3 playerPos = mc.player.position();

        var candidates = new LinkedHashMap<Integer, ItemEntity>();
        collectItemEntities(mc, playerPos, PLAYER_SCAN_RADIUS + 1.0, candidates);
        if (activeHookPos != null) collectItemEntities(mc, activeHookPos, HOOK_SCAN_RADIUS, candidates);
        if (reelHookPos != null && (activeHookPos == null || reelHookPos.distanceToSqr(activeHookPos) > 1.0)) {
            collectItemEntities(mc, reelHookPos, HOOK_SCAN_RADIUS, candidates);
        }

        if (knownEntityIds == null) {
            knownEntityIds = new HashSet<>(candidates.keySet());
            PENDING_DROPS.clear();
            return List.of();
        }
        if (knownEntityIds.size() > 512) {
            knownEntityIds.retainAll(candidates.keySet());
            knownEntityIds.addAll(PENDING_DROPS.keySet());
        }

        var drops = new ArrayList<CatchPopupState.InventoryItem>();
        // Wait at least 1 tick before emitting newly spawned ItemEntities so CraftBukkit/Paper
        // placeholder metadata (e.g. temporary unnamed minecraft:stone) updates to the real fish first.
        var pendingIt = PENDING_DROPS.entrySet().iterator();
        while (pendingIt.hasNext()) {
            var entry = pendingIt.next();
            var pending = entry.getValue();
            pending.ageTicks++;
            if (now - pending.seenAt > PENDING_DROP_TTL_MS) {
                pendingIt.remove();
                continue;
            }
            var entity = mc.level.getEntity(entry.getKey());
            if (!(entity instanceof ItemEntity itemEntity)) {
                pendingIt.remove();
                continue;
            }
            ItemStack stack = itemEntity.getItem();
            if (isPlaceholderItem(stack)) continue;
            pendingIt.remove();
            var drop = toWorldDrop(stack, stacksByKey);
            if (drop != null) drops.add(drop);
        }

        boolean allowPlayerArea = capturing && (now - lastDropKeyAt > DROP_KEY_GUARD_MS);
        for (var entity : candidates.values()) {
            int id = entity.getId();
            if (!knownEntityIds.add(id)) continue;
            if (entity.tickCount > 12) continue;
            if (entity.getOwner() == mc.player) continue;
            Vec3 pos = entity.position();
            boolean nearHook = (reelHookPos != null && pos.distanceToSqr(reelHookPos) <= HOOK_SCAN_RADIUS * HOOK_SCAN_RADIUS
                    && isClosestHook(mc, pos, reelHookPos))
                || (activeHookPos != null && pos.distanceToSqr(activeHookPos) <= HOOK_SCAN_RADIUS * HOOK_SCAN_RADIUS
                    && isClosestHook(mc, pos, activeHookPos));
            boolean nearPlayer = !nearHook && allowPlayerArea
                && pos.distanceToSqr(playerPos) <= PLAYER_SCAN_RADIUS * PLAYER_SCAN_RADIUS;
            if (!nearHook && !nearPlayer) continue;
            // Always defer 1 tick so CraftBukkit's default Stone placeholder / custom fish rename settles.
            PENDING_DROPS.put(id, new PendingDrop(pos, now));
        }
        return drops;
    }

    static boolean isPlaceholderItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return true;
        return stack.is(Items.STONE) && !stack.has(DataComponents.CUSTOM_NAME);
    }

    private static void collectItemEntities(Minecraft mc, Vec3 center, double radius, Map<Integer, ItemEntity> out) {
        var box = new AABB(center.x - radius, center.y - radius, center.z - radius,
            center.x + radius, center.y + radius, center.z + radius);
        for (var entity : mc.level.getEntitiesOfClass(ItemEntity.class, box)) {
            out.putIfAbsent(entity.getId(), entity);
        }
    }

    private static boolean isClosestHook(Minecraft mc, Vec3 spawnPos, Vec3 ownHookPos) {
        double ownDistSq = spawnPos.distanceToSqr(ownHookPos);
        var box = new AABB(spawnPos.x - HOOK_SCAN_RADIUS, spawnPos.y - HOOK_SCAN_RADIUS, spawnPos.z - HOOK_SCAN_RADIUS,
            spawnPos.x + HOOK_SCAN_RADIUS, spawnPos.y + HOOK_SCAN_RADIUS, spawnPos.z + HOOK_SCAN_RADIUS);
        for (var other : mc.level.getEntitiesOfClass(FishingHook.class, box)) {
            if (other == mc.player.fishing || other.getPlayerOwner() == mc.player) continue;
            if (other.distanceToSqr(spawnPos.x, spawnPos.y, spawnPos.z) < ownDistSq) return false;
        }
        return true;
    }

    private static CatchPopupState.InventoryItem toWorldDrop(ItemStack stack, Map<String, ItemStack> stacksByKey) {
        if (stack == null || stack.isEmpty()) return null;
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String rawName = stack.getHoverName().getString();
        String clean = CatchPopupState.cleanName(rawName);
        if (clean.isEmpty()) clean = rawName.replaceAll("§.", "").strip();
        if (clean.isEmpty()) clean = "Item";
        String key = stack.is(Items.FISHING_ROD)
            ? "minecraft:fishing_rod"
            : itemId + "|" + clean.toLowerCase(Locale.ROOT);
        int accent = CatchPopupState.accentFor(itemId, clean);
        int textColor = CatchPopupState.textFor(itemId, clean);
        var fish = CurrentHaul.Fish.of(stack.getItem());
        if (fish != null) {
            var artisan = ArtisanFish.read(stack, fish);
            if (artisan != null) {
                int color = artisan.color(ToolkitPalette.DARK);
                accent = color & 0xFFFFFF;
                textColor = color;
            }
        }
        stacksByKey.putIfAbsent(key, stack.copyWithCount(1));
        return new CatchPopupState.InventoryItem(key, clean, itemId, stack.getCount(), accent, textColor);
    }

    private static boolean isHoldingRod(Minecraft mc) {
        if (mc.player == null) return false;
        return mc.player.getMainHandItem().is(Items.FISHING_ROD)
            || mc.player.getOffhandItem().is(Items.FISHING_ROD);
    }

    private static List<CatchPopupState.InventoryItem> snapshotInventory(Minecraft mc, Map<String, ItemStack> stacksByKey) {
        var inventory = mc.player.getInventory();
        int size = inventory.getContainerSize();
        int selected = inventory.getSelectedSlot();
        var counts = new LinkedHashMap<String, Long>();
        var meta = new LinkedHashMap<String, CatchPopupState.InventoryItem>();
        // Scan main inventory + hotbar (0..35) and offhand (40), skipping armor slots (36..39).
        int mainLimit = Math.min(36, size);
        for (int slot = 0; slot < mainLimit; slot++) {
            addSlot(inventory.getItem(slot), slot == selected, counts, meta, stacksByKey);
        }
        if (size > 40) {
            addSlot(inventory.getItem(40), true, counts, meta, stacksByKey);
        }
        var result = new ArrayList<CatchPopupState.InventoryItem>(counts.size());
        for (var entry : counts.entrySet()) {
            var m = meta.get(entry.getKey());
            result.add(new CatchPopupState.InventoryItem(
                m.key(), m.name(), m.itemId(), entry.getValue(), m.accentColor(), m.textColor()));
        }
        return result;
    }

    private static void addSlot(ItemStack stack, boolean heldSlot, Map<String, Long> counts,
                                Map<String, CatchPopupState.InventoryItem> meta,
                                Map<String, ItemStack> stacksByKey) {
        if (stack.isEmpty()) return;
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String rawName = stack.getHoverName().getString();
        String clean = CatchPopupState.cleanName(rawName);
        if (clean.isEmpty()) clean = rawName.replaceAll("§.", "").strip();
        if (clean.isEmpty()) clean = "Item";
        String key;
        if (stack.is(Items.FISHING_ROD)) {
            // Bucket all fishing rods together so held-rod durability/lore/name-counter changes never false-trigger.
            key = "minecraft:fishing_rod";
        } else {
            key = itemId + "|" + clean.toLowerCase(Locale.ROOT);
        }
        counts.merge(key, (long) stack.getCount(), Long::sum);
        int accent = CatchPopupState.accentFor(itemId, clean);
        int textColor = CatchPopupState.textFor(itemId, clean);
        var fish = CurrentHaul.Fish.of(stack.getItem());
        if (fish != null) {
            var artisan = ArtisanFish.read(stack, fish);
            if (artisan != null) {
                int color = artisan.color(ToolkitPalette.DARK);
                accent = color & 0xFFFFFF;
                textColor = color;
            }
        }
        if (stack.is(Items.FISHING_ROD)) {
            if (!heldSlot || !meta.containsKey(key)) {
                meta.put(key, new CatchPopupState.InventoryItem(key, clean, itemId, 0, accent, textColor));
                stacksByKey.put(key, stack.copyWithCount(1));
            }
        } else if (!meta.containsKey(key)) {
            meta.put(key, new CatchPopupState.InventoryItem(key, clean, itemId, 0, accent, textColor));
            stacksByKey.put(key, stack.copyWithCount(1));
        }
    }

    private static void pruneIcons(long now) {
        if (ICONS.isEmpty()) return;
        var active = STATE.active(now);
        var keep = new HashSet<Long>(active.size());
        for (var entry : active) keep.add(entry.id());
        ICONS.keySet().retainAll(keep);
    }

    private static ItemStack resolveIcon(CatchPopupState.PopupEntry entry) {
        ItemStack icon = ICONS.get(entry.id());
        if (icon != null && !icon.isEmpty()) return icon;
        ItemStack seen = LAST_SEEN_STACKS.get(entry.key());
        if (seen != null && !seen.isEmpty()) return seen;
        return fallbackIcon(entry.itemId(), entry.name());
    }

    private static ItemStack fallbackIcon(String itemId, String name) {
        if (itemId != null) {
            switch (itemId) {
                case "minecraft:cod" -> { return ToolkitTheme.iconStack(Items.COD); }
                case "minecraft:cooked_cod" -> { return ToolkitTheme.iconStack(Items.COOKED_COD); }
                case "minecraft:salmon" -> { return ToolkitTheme.iconStack(Items.SALMON); }
                case "minecraft:cooked_salmon" -> { return ToolkitTheme.iconStack(Items.COOKED_SALMON); }
                case "minecraft:pufferfish" -> { return ToolkitTheme.iconStack(Items.PUFFERFISH); }
                case "minecraft:tropical_fish" -> { return ToolkitTheme.iconStack(Items.TROPICAL_FISH); }
                case "minecraft:gold_nugget" -> { return ToolkitTheme.iconStack(Items.GOLD_NUGGET); }
                case "minecraft:tripwire_hook" -> { return ToolkitTheme.iconStack(Items.TRIPWIRE_HOOK); }
                case "minecraft:fishing_rod" -> { return ToolkitTheme.iconStack(Items.FISHING_ROD); }
                case "minecraft:enchanted_book" -> { return ToolkitTheme.iconStack(Items.ENCHANTED_BOOK); }
                case "minecraft:name_tag" -> { return ToolkitTheme.iconStack(Items.NAME_TAG); }
                case "minecraft:nautilus_shell" -> { return ToolkitTheme.iconStack(Items.NAUTILUS_SHELL); }
                case "minecraft:saddle" -> { return ToolkitTheme.iconStack(Items.SADDLE); }
                case "minecraft:bow" -> { return ToolkitTheme.iconStack(Items.BOW); }
                default -> {}
            }
        }
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.contains("gold shard")) return ToolkitTheme.iconStack(Items.GOLD_NUGGET);
        if (lower.contains("vote key")) return ToolkitTheme.iconStack(Items.TRIPWIRE_HOOK);
        if (lower.contains("present")) return ToolkitTheme.iconStack(Items.CHEST);
        if (lower.contains("puffer")) return ToolkitTheme.iconStack(Items.PUFFERFISH);
        if (lower.contains("tropical")) return ToolkitTheme.iconStack(Items.TROPICAL_FISH);
        if (lower.contains("cooked salmon")) return ToolkitTheme.iconStack(Items.COOKED_SALMON);
        if (lower.contains("cooked cod")) return ToolkitTheme.iconStack(Items.COOKED_COD);
        if (lower.contains("salmon")) return ToolkitTheme.iconStack(Items.SALMON);
        if (lower.contains("cod")) return ToolkitTheme.iconStack(Items.COD);
        if (lower.startsWith("$")) return ToolkitTheme.iconStack(Items.EMERALD);
        return ToolkitTheme.iconStack(Items.FISHING_ROD);
    }

    public static int width(Minecraft mc) {
        Font font = mc.font;
        int w1 = pillWidth(font, "Raw Cod", "x3");
        int w2 = pillWidth(font, "Gold Shard", "x13");
        return Math.max(w1, w2);
    }

    public static int height() {
        return ROW_HEIGHT * 2 + ROW_GAP;
    }

    public static int x(Minecraft mc) {
        int sw = mc.getWindow().getGuiScaledWidth();
        int pw = width(mc);
        var cfg = ToolkitConfig.get();
        return switch (cfg.catchPopupPosition) {
            case ABOVE_HOTBAR -> Math.max(2, (sw - pw) / 2);
            case TOP_LEFT -> 12;
            case TOP_RIGHT -> Math.max(2, sw - pw - 12);
            case CUSTOM -> cfg.catchPopupHudX < 0
                ? Math.clamp((sw - pw) / 2, 2, Math.max(2, sw - pw - 2))
                : HudAnchor.resolveX(cfg.hudAnchor("catchPopup"), cfg.catchPopupHudX, cfg.catchPopupHudY, cfg.catchPopupHudX, pw, pw, sw, 2, 12);
        };
    }

    public static int y(Minecraft mc) {
        int sh = mc.getWindow().getGuiScaledHeight();
        int ph = height();
        var cfg = ToolkitConfig.get();
        return switch (cfg.catchPopupPosition) {
            case ABOVE_HOTBAR -> Math.max(4, sh - 76 - ph);
            case TOP_LEFT, TOP_RIGHT -> 16;
            case CUSTOM -> cfg.catchPopupHudY < 0
                ? Math.clamp(Math.max(4, sh - 76 - ph), 2, Math.max(2, sh - ph - 2))
                : HudAnchor.resolveY(cfg.hudAnchor("catchPopup"), cfg.catchPopupHudX, cfg.catchPopupHudY, cfg.catchPopupHudY, ph, ph, sh, 2, 2);
        };
    }

    private static int pillWidth(Font font, String name, String suffix, Style style) {
        float textScale = style == Style.FLOATING_PILL ? 0.90f : 1.0f;
        int textW = (int) Math.ceil(font.width(name) * textScale);
        if (suffix != null && !suffix.isEmpty()) {
            textW += (int) Math.ceil(font.width(" " + suffix) * textScale);
        }
        int left = switch (style) {
            case FLOATING_PILL -> 11;
            case CLEAN_FLOAT -> 2;
            case GLASS_CARD -> LEFT_PAD + 1;
        };
        int right = style == Style.CLEAN_FLOAT ? 2 : RIGHT_PAD;
        return left + ICON_ADVANCE + textW + right;
    }

    private static int pillWidth(Font font, String name, String suffix) {
        return pillWidth(font, name, suffix, ToolkitConfig.get().catchPopupStyle);
    }

    private enum Align { LEFT, CENTER, RIGHT }

    private static Align resolveAlign(Minecraft mc, int boxX, int boxW) {
        var cfg = ToolkitConfig.get();
        var pos = cfg.catchPopupPosition;
        if (pos == CatchPopupState.Position.TOP_LEFT) return Align.LEFT;
        if (pos == CatchPopupState.Position.TOP_RIGHT) return Align.RIGHT;
        if (pos == CatchPopupState.Position.ABOVE_HOTBAR) return Align.CENTER;
        var pin = cfg.hudAnchor("catchPopup");
        if (pin != null && pin.matches(cfg.catchPopupHudX, cfg.catchPopupHudY)) {
            return switch (pin.h()) {
                case LEFT -> Align.LEFT;
                case RIGHT -> Align.RIGHT;
                case CENTER -> Align.CENTER;
            };
        }
        int sw = mc.getWindow().getGuiScaledWidth();
        if (boxX < sw / 3) return Align.LEFT;
        if (boxX + boxW > (sw * 2) / 3) return Align.RIGHT;
        return Align.CENTER;
    }

    private static boolean stackUpward(Minecraft mc, int boxY, int boxH) {
        var cfg = ToolkitConfig.get();
        var pos = cfg.catchPopupPosition;
        if (pos == CatchPopupState.Position.ABOVE_HOTBAR) return true;
        if (pos == CatchPopupState.Position.TOP_LEFT || pos == CatchPopupState.Position.TOP_RIGHT) return false;
        var pin = cfg.hudAnchor("catchPopup");
        if (pin != null && pin.matches(cfg.catchPopupHudX, cfg.catchPopupHudY)) {
            return pin.v() == HudAnchor.VAnchor.BOTTOM
                || (pin.v() == HudAnchor.VAnchor.MIDDLE && boxY + boxH / 2 > mc.getWindow().getGuiScaledHeight() / 2);
        }
        return boxY + boxH / 2 > mc.getWindow().getGuiScaledHeight() / 2;
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc, boolean editorPreview) {
        if (mc == null || mc.font == null) return;
        long now = System.currentTimeMillis();
        var active = editorPreview ? java.util.List.<CatchPopupState.PopupEntry>of() : STATE.active(now);
        if (!editorPreview && active.isEmpty()) {
            menuPreview = false;
            return;
        }
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int boxX = x(mc);
        int boxY = y(mc);
        int boxW = width(mc);
        int boxH = height();
        Align align = resolveAlign(mc, boxX, boxW);
        boolean upward = stackUpward(mc, boxY, boxH);

        Style style = ToolkitConfig.get().catchPopupStyle;
        if (editorPreview) {
            renderStyledPill(g, mc.font, ToolkitTheme.iconStack(Items.COD), "Raw Cod", "x3",
                CatchPopupState.FISH_ACCENT, CatchPopupState.DEFAULT_TEXT,
                boxX, boxY, boxW, align, sw, sh, 1.0f, false, style);
            renderStyledPill(g, mc.font, ToolkitTheme.iconStack(Items.GOLD_NUGGET), "Gold Shard", "x13",
                CatchPopupState.SPECIAL_ACCENT, CatchPopupState.SPECIAL_TEXT,
                boxX, boxY + ROW_HEIGHT + ROW_GAP, boxW, align, sw, sh, 1.0f, false, style);
            return;
        }

        boolean overScreen = mc.gui != null && mc.gui.screen() != null;
        int anchorBottom = boxY + boxH;
        // Render newest closest to the anchor so incoming catches always land in a predictable spot.
        int count = active.size();
        for (int i = 0; i < count; i++) {
            var entry = active.get(count - 1 - i);
            float alpha = entry.alpha(now);
            if (alpha <= 0.02f) continue;
            float slide = entry.slideProgress(now);
            float travel = style == Style.GLASS_CARD ? 4.0f : 6.0f;
            int slideOffset = Math.round((1.0f - slide) * travel) * (upward ? 1 : -1);
            int rowY = upward
                ? anchorBottom - ROW_HEIGHT - i * (ROW_HEIGHT + ROW_GAP) + slideOffset
                : boxY + i * (ROW_HEIGHT + ROW_GAP) + slideOffset;
            String name = clipName(mc.font, entry.name());
            String suffix = entry.countSuffix();
            ItemStack icon = resolveIcon(entry);
            renderStyledPill(g, mc.font, icon, name, suffix, entry.accentColor(), entry.textColor(),
                boxX, rowY, boxW, align, sw, sh, alpha, overScreen, style);
        }
    }

    public static void renderStylePreview(GuiGraphicsExtractor g, Minecraft mc, Style style, int x, int y, int w, int h) {
        int pw1 = pillWidth(mc.font, "Raw Cod", "x3", style);
        int pw2 = pillWidth(mc.font, "Gold Shard", "x13", style);
        int bw = Math.max(pw1, pw2);
        int bh = ROW_HEIGHT * 2 + ROW_GAP;
        ToolkitTheme.previewStage(g, x, y, w, h, Math.max(1, bw), Math.max(1, bh), 0.55f, 1.0f, () -> {
            renderStyledPill(g, mc.font, ToolkitTheme.iconStack(Items.COD), "Raw Cod", "x3",
                CatchPopupState.FISH_ACCENT, CatchPopupState.DEFAULT_TEXT,
                0, 0, bw, Align.CENTER, bw + 8, bh + 8, 1.0f, false, style);
            renderStyledPill(g, mc.font, ToolkitTheme.iconStack(Items.GOLD_NUGGET), "Gold Shard", "x13",
                CatchPopupState.SPECIAL_ACCENT, CatchPopupState.SPECIAL_TEXT,
                0, ROW_HEIGHT + ROW_GAP, bw, Align.CENTER, bw + 8, bh + 8, 1.0f, false, style);
        });
    }

    private static String clipName(Font font, String name) {
        if (font.width(name) <= MAX_NAME_WIDTH) return name;
        String ellipsis = "…";
        return font.substrByWidth(Component.literal(name),
            Math.max(12, MAX_NAME_WIDTH - font.width(ellipsis))).getString() + ellipsis;
    }

    private static void renderStyledPill(GuiGraphicsExtractor g, Font font, ItemStack icon,
                                         String name, String suffix, int accentRgb, int textArgb,
                                         int boxX, int rowY, int boxW, Align align,
                                         int sw, int sh, float alpha, boolean overScreen, Style style) {
        int pillW = pillWidth(font, name, suffix, style);
        int rawX = switch (align) {
            case LEFT -> boxX;
            case RIGHT -> boxX + boxW - pillW;
            case CENTER -> boxX + (boxW - pillW) / 2;
        };
        int px = Math.clamp(rawX, 2, Math.max(2, sw - pillW - 2));
        int py = Math.clamp(rowY, 2, Math.max(2, sh - ROW_HEIGHT - 2));

        int accent = faded(0xFF000000 | (accentRgb & 0xFFFFFF), alpha);
        int contentX;
        float textScale = 1.0f;
        float textY = py + 3.5f;

        if (style == Style.FLOATING_PILL) {
            // Soft floating capsule pill: true rounded ends, subtle tinted wash, zero hard borders.
            int bg = faded(overScreen ? 0xE60B0E14 : 0xA40B0E14, alpha);
            int tint = faded(0x18000000 | (accentRgb & 0xFFFFFF), alpha);
            ToolkitTheme.fillRound(g, px, py, pillW, ROW_HEIGHT, ROW_HEIGHT / 2, bg);
            ToolkitTheme.fillRound(g, px, py, pillW, ROW_HEIGHT, ROW_HEIGHT / 2, tint);
            ToolkitTheme.fillRound(g, px + 5, py + 6, 3, 3, 1, accent);
            contentX = px + 11;
            textScale = 0.90f;
            textY = py + 4.0f;
        } else if (style == Style.CLEAN_FLOAT) {
            contentX = px + 2;
            textY = py + 3.5f;
        } else {
            int bg = faded(overScreen ? 0xF00B0D12 : 0xCC0B0D12, alpha);
            int border = faded(overScreen ? 0x44FFFFFF : 0x30FFFFFF, alpha);
            BoosterHudOverlay.drawGlassPill(g, px, py, pillW, ROW_HEIGHT, bg, border);
            g.fill(px + 3, py + 3, px + 5, py + ROW_HEIGHT - 3, accent);
            contentX = px + LEFT_PAD + 1;
        }

        if (icon != null && !icon.isEmpty() && alpha >= 0.25f) {
            g.pose().pushMatrix();
            g.pose().translate(contentX, py + 2);
            g.pose().scale(0.6875f, 0.6875f);
            g.item(icon, 0, 0);
            g.pose().popMatrix();
        }
        int textX = contentX + ICON_ADVANCE;
        int nameColor = faded(textArgb, alpha);
        if ((nameColor >>> 24) >= 8) {
            ToolkitTheme.drawText(g, font, name, textX, textY, nameColor, textScale, true);
            if (suffix != null && !suffix.isEmpty()) {
                int suffixX = textX + (int) Math.ceil(font.width(name + " ") * textScale);
                ToolkitTheme.drawText(g, font, suffix, suffixX, textY, faded(COUNT_COLOR, alpha), textScale, true);
            }
        }
    }

    private static int faded(int argb, float alpha) {
        return (Math.clamp(Math.round(((argb >>> 24) & 0xFF) * alpha), 0, 255) << 24) | (argb & 0xFFFFFF);
    }
}
