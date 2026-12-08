package com.fishingpings;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Pure-Java state machine for fishing catch popups across all rods (regular,
 * Void Rod, Oni Rod, and custom/enchanted rods). Reconciles chat reward
 * messages with inventory receipts so catches never duplicate.
 */
public final class CatchPopupState {
    public static final long DURATION_MS = 3_000;
    public static final long FADE_IN_MS = 140;
    public static final long FADE_OUT_MS = 450;
    public static final long REEL_WINDOW_MS = 2_500;
    public static final long PRE_REEL_BUFFER_MS = 350;
    public static final long ONI_WINDOW_MS = 5_000;
    public static final long VOID_WINDOW_MS = 2_500;
    public static final long VOID_FALLBACK_DELAY_MS = 600;
    public static final long RECONCILE_WINDOW_MS = 3_000;
    public static final long WORLD_RECONCILE_WINDOW_MS = 10_000;
    public static final long MERGE_WINDOW_MS = 1_000;
    public static final int MAX_VISIBLE = 5;

    public static final int FISH_ACCENT = 0x5FB8E6;
    public static final int SPECIAL_ACCENT = 0xE6B450;
    public static final int TREASURE_ACCENT = 0x89BBA0;
    public static final int DEFAULT_TEXT = 0xFFF4F5F7;
    public static final int SPECIAL_TEXT = 0xFFFFE49E;

    public enum Position {
        ABOVE_HOTBAR("Above hotbar"),
        TOP_LEFT("Top left"),
        TOP_RIGHT("Top right"),
        CUSTOM("Custom");

        public final String label;

        Position(String label) {
            this.label = label;
        }

        public Position nextPreset() {
            return switch (this) {
                case ABOVE_HOTBAR -> TOP_LEFT;
                case TOP_LEFT -> TOP_RIGHT;
                case TOP_RIGHT, CUSTOM -> ABOVE_HOTBAR;
            };
        }
    }

    public record ChatReward(String name, long count, boolean fishingSpecific) {}

    public record InventoryItem(String key, String name, String itemId, long count, int accentColor, int textColor) {
        public InventoryItem(String key, String name, String itemId, long count) {
            this(key, name, itemId, count, accentFor(itemId, name), textFor(itemId, name));
        }
    }

    public record IconBinding(long popupId, String itemKey) {}

    public static final class PopupEntry {
        private final long id;
        private final String key;
        private final String reconcileKey;
        private final String name;
        private final String itemId;
        private long count;
        private final int accentColor;
        private final int textColor;
        private final long createdAt;
        private long updatedAt;
        private final long generation;

        PopupEntry(long id, String key, String reconcileKey, String name, String itemId, long count,
                   int accentColor, int textColor, long createdAt, long updatedAt, long generation) {
            this.id = id;
            this.key = key;
            this.reconcileKey = reconcileKey;
            this.name = name;
            this.itemId = itemId;
            this.count = count;
            this.accentColor = accentColor;
            this.textColor = textColor;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.generation = generation;
        }

        public long id() { return id; }
        public String key() { return key; }
        public String reconcileKey() { return reconcileKey; }
        public String name() { return name; }
        public String itemId() { return itemId; }
        public long count() { return count; }
        public int accentColor() { return accentColor; }
        public int textColor() { return textColor; }
        public long createdAt() { return createdAt; }
        public long updatedAt() { return updatedAt; }
        public long generation() { return generation; }

        public String countSuffix() {
            return count > 1 ? "x" + formatCount(count) : "";
        }

        public String displayText() {
            return count > 1 ? name + " x" + formatCount(count) : name;
        }

        public boolean expired(long now) {
            long age = now - updatedAt;
            return age < 0 || age >= DURATION_MS;
        }

        public float alpha(long now) {
            long age = now - updatedAt;
            if (age < 0 || age >= DURATION_MS) return 0f;
            long fadeInAge = now - createdAt;
            if (fadeInAge < FADE_IN_MS) {
                return Math.clamp(fadeInAge / (float) FADE_IN_MS, 0f, 1f);
            }
            if (age >= DURATION_MS - FADE_OUT_MS) {
                return Math.clamp((DURATION_MS - age) / (float) FADE_OUT_MS, 0f, 1f);
            }
            return 1f;
        }

        public float slideProgress(long now) {
            long fadeInAge = now - createdAt;
            if (fadeInAge <= 0) return 0f;
            if (fadeInAge >= FADE_IN_MS) return 1f;
            float t = fadeInAge / (float) FADE_IN_MS;
            return 1f - (1f - t) * (1f - t);
        }
    }

    private static final Pattern FORMATTING = Pattern.compile("§.|\\p{Cf}");
    private static final Pattern PUA_GLYPHS = Pattern.compile("[\\uE000-\\uF8FF]");
    private static final Pattern ENCHANT_REWARD = Pattern.compile(
        "(?i)^[^\\p{L}\\p{N}\\[]*([A-Za-z][A-Za-z '’&-]{1,32})\\s+[IVXLCDM]+\\s*[┃|]\\s*[✔✓]\\s*You(?:'ve)?\\s+(?:found|got)\\s+([0-9,]+)x\\s+(.+?)[!.\\s]*$");
    private static final Pattern ENCHANT_MONEY_REWARD = Pattern.compile(
        "(?i)^[^\\p{L}\\p{N}\\[]*([A-Za-z][A-Za-z '’&-]{1,32})\\s+[IVXLCDM]+\\s*[┃|]\\s*[✔✓]\\s*You(?:'ve)?\\s+(?:found|got)\\s+(\\$[0-9,]+(?:\\.[0-9]+)?[kmb]?)[!.\\s]*$");

    private static final Set<String> FISHING_ENCHANTS = Set.of(
        "cursed spirits", "gold fish", "what lurks below"
    );
    private static final Set<String> NON_FISHING_ENCHANTS = Set.of(
        "holy cultivation", "withering plague", "scavenged shards"
    );
    private static final Set<String> FISH_IDS = Set.of(
        "minecraft:cod", "minecraft:salmon", "minecraft:pufferfish", "minecraft:tropical_fish",
        "minecraft:cooked_cod", "minecraft:cooked_salmon"
    );

    private static final class Receipt {
        final String reconcileKey;
        long remaining;
        final long at;
        final long popupId;
        final long generation;

        Receipt(String reconcileKey, long remaining, long at, long popupId, long generation) {
            this.reconcileKey = reconcileKey;
            this.remaining = remaining;
            this.at = at;
            this.popupId = popupId;
            this.generation = generation;
        }
    }

    private record BufferedGain(InventoryItem entry, long gained, long at) {}

    private static final class VoidFallback {
        final long count;
        final long at;
        boolean receivedInventory;

        VoidFallback(long count, long at) {
            this.count = count;
            this.at = at;
        }
    }

    private final List<PopupEntry> entries = new ArrayList<>();
    private final ArrayDeque<Receipt> chatReceipts = new ArrayDeque<>();
    private final ArrayDeque<Receipt> inventoryReceipts = new ArrayDeque<>();
    private final ArrayDeque<Receipt> worldReceipts = new ArrayDeque<>();
    private final ArrayDeque<Receipt> worldChatReceipts = new ArrayDeque<>();
    private final ArrayDeque<BufferedGain> preReelBuffer = new ArrayDeque<>();
    private final ArrayDeque<BufferedGain> preReelWorldBuffer = new ArrayDeque<>();
    private Map<String, Long> previousInventory;
    private boolean wasCast;
    private long lastReelAt = -1;
    private long lastOniAt = -1;
    private long lastVoidAt = -1;
    private long catchGeneration = 0;
    private long nextId = 1;
    private VoidFallback pendingVoidFallback;

    public static String formatCount(long count) {
        return String.format(Locale.ROOT, "%,d", count);
    }

    public static String cleanName(String raw) {
        if (raw == null) return "";
        String clean = FORMATTING.matcher(raw).replaceAll("");
        clean = PUA_GLYPHS.matcher(clean).replaceAll("");
        clean = Normalizer.normalize(clean, Normalizer.Form.NFKC);
        clean = clean.replaceAll("\\s+", " ").strip();
        // Trim leading decorative symbols except '$' (e.g. "$1M Note").
        int start = 0;
        while (start < clean.length()) {
            char c = clean.charAt(start);
            if (Character.isLetterOrDigit(c) || c == '$') break;
            start++;
        }
        // Trim trailing decorative symbols except ']' / ')' (e.g. "Artisan Cod [Rare]").
        int end = clean.length();
        while (end > start) {
            char c = clean.charAt(end - 1);
            if (Character.isLetterOrDigit(c) || c == ']' || c == ')') break;
            end--;
        }
        clean = clean.substring(start, end).replaceAll("\\s+", " ").strip();
        if (clean.isEmpty()) return "";
        // Convert ALL-CAPS server labels like "VOTE KEY" to clean Title Case.
        if (isAllCapsWordPhrase(clean)) {
            clean = toTitleCase(clean);
        }
        if (clean.equalsIgnoreCase("Gold Shards")) return "Gold Shard";
        if (clean.equalsIgnoreCase("Vote Keys")) return "Vote Key";
        return clean;
    }

    private static boolean isAllCapsWordPhrase(String text) {
        int letters = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                if (!Character.isUpperCase(c)) return false;
                letters++;
            }
        }
        return letters > 3;
    }

    private static String toTitleCase(String text) {
        var out = new StringBuilder(text.length());
        boolean wordStart = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                out.append(wordStart ? Character.toUpperCase(c) : Character.toLowerCase(c));
                wordStart = false;
            } else {
                out.append(c);
                wordStart = !Character.isDigit(c) && c != '\'';
            }
        }
        return out.toString();
    }

    public static String reconcileKey(String name) {
        String clean = cleanName(name).toLowerCase(Locale.ROOT);
        clean = clean.replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").strip();
        if (clean.length() > 3 && clean.endsWith("s") && !clean.endsWith("ss")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        return clean;
    }

    public static ChatReward parseChatReward(String text, boolean holdingRod) {
        if (text == null || text.isBlank()) return null;
        String clean = FORMATTING.matcher(text).replaceAll("").strip();
        if (clean.isEmpty() || clean.startsWith("[")) return null;
        var matcher = ENCHANT_REWARD.matcher(clean);
        if (matcher.matches()) {
            String enchant = matcher.group(1).strip().toLowerCase(Locale.ROOT);
            if (NON_FISHING_ENCHANTS.contains(enchant)) return null;
            boolean fishingSpecific = FISHING_ENCHANTS.contains(enchant);
            if (!fishingSpecific && !holdingRod) return null;
            long count;
            try {
                count = Long.parseLong(matcher.group(2).replace(",", ""));
            } catch (NumberFormatException ignored) {
                return null;
            }
            if (count <= 0) return null;
            String itemName = cleanName(matcher.group(3));
            if (itemName.isEmpty()) return null;
            return new ChatReward(itemName, count, fishingSpecific);
        }
        var moneyMatcher = ENCHANT_MONEY_REWARD.matcher(clean);
        if (moneyMatcher.matches()) {
            String enchant = moneyMatcher.group(1).strip().toLowerCase(Locale.ROOT);
            if (NON_FISHING_ENCHANTS.contains(enchant)) return null;
            boolean fishingSpecific = FISHING_ENCHANTS.contains(enchant);
            if (!fishingSpecific && !holdingRod) return null;
            String amount = moneyMatcher.group(2).strip();
            return new ChatReward(amount, 1, fishingSpecific);
        }
        return null;
    }

    public static int accentFor(String itemId, String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.contains("gold shard") || lower.contains("vote key") || lower.contains("present") || lower.startsWith("$")) {
            return SPECIAL_ACCENT;
        }
        if (itemId != null && FISH_IDS.contains(itemId)) {
            return FISH_ACCENT;
        }
        return TREASURE_ACCENT;
    }

    public static int textFor(String itemId, String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.contains("gold shard") || lower.contains("vote key") || lower.startsWith("$")) {
            return SPECIAL_TEXT;
        }
        return DEFAULT_TEXT;
    }

    public void reset() {
        entries.clear();
        chatReceipts.clear();
        inventoryReceipts.clear();
        worldReceipts.clear();
        worldChatReceipts.clear();
        preReelBuffer.clear();
        preReelWorldBuffer.clear();
        previousInventory = null;
        wasCast = false;
        lastReelAt = -1;
        lastOniAt = -1;
        lastVoidAt = -1;
        pendingVoidFallback = null;
    }

    public void onScreenOpen() {
        previousInventory = null;
        wasCast = false;
        lastReelAt = -1;
        preReelBuffer.clear();
        preReelWorldBuffer.clear();
    }

    public boolean isCapturing(long now) {
        return (lastReelAt >= 0 && now - lastReelAt <= REEL_WINDOW_MS)
            || (lastOniAt >= 0 && now - lastOniAt <= ONI_WINDOW_MS)
            || (lastVoidAt >= 0 && now - lastVoidAt <= VOID_WINDOW_MS);
    }

    /**
     * Handles a non-overlay system chat message. Returns the created/updated
     * popup ID if a chat reward popup was shown, or 0 otherwise.
     */
    public long onChat(String text, boolean holdingRod, long now) {
        prune(now);
        if (text == null || text.isBlank()) return 0;
        if (FishingSignals.oniActivity(text)) {
            lastOniAt = now;
        }
        int voidCaught = FishingEarnings.caught(text);
        if (voidCaught > 0) {
            boolean justReeledNow = lastReelAt >= 0 && now - lastReelAt <= 400;
            if (!justReeledNow) {
                catchGeneration++;
            }
            lastVoidAt = now;
            boolean alreadyReceived = false;
            for (var inv : inventoryReceipts) {
                if (now - inv.at <= VOID_FALLBACK_DELAY_MS) {
                    alreadyReceived = true;
                    break;
                }
            }
            pendingVoidFallback = alreadyReceived ? null : new VoidFallback(voidCaught, now);
            // Any buffered items just before the message arrived belong to this catch.
            promotePreReelWorldBuffer(now, null);
            promotePreReelBuffer(now, null);
            return 0;
        }
        ChatReward reward = parseChatReward(text, holdingRod);
        if (reward == null) return 0;
        String rKey = reconcileKey(reward.name());
        long remaining = reward.count();
        for (var inv : inventoryReceipts) {
            if (remaining <= 0) break;
            if (now - inv.at <= RECONCILE_WINDOW_MS && inv.remaining > 0 && inv.reconcileKey.equals(rKey)) {
                long matched = Math.min(remaining, inv.remaining);
                inv.remaining -= matched;
                remaining -= matched;
            }
        }
        for (var worldChat : worldChatReceipts) {
            if (remaining <= 0) break;
            if (now - worldChat.at <= RECONCILE_WINDOW_MS && worldChat.remaining > 0 && worldChat.reconcileKey.equals(rKey)) {
                long matched = Math.min(remaining, worldChat.remaining);
                worldChat.remaining -= matched;
                remaining -= matched;
            }
        }
        if (remaining <= 0) return 0;
        String key = "chat:" + rKey;
        PopupEntry entry = recordCatch(key, rKey, reward.name(), "", remaining,
            accentFor("", reward.name()), textFor("", reward.name()), now);
        chatReceipts.addLast(new Receipt(rKey, remaining, now, entry.id, catchGeneration));
        return entry.id;
    }

    /**
     * Processes one client tick. Returns icon bindings for any popup created,
     * merged, or reconciled from a real inventory item stack.
     */
    public List<IconBinding> onTick(boolean holdingRod, boolean cast, boolean screenOpen,
                                    List<InventoryItem> inventory, long now) {
        return onTick(holdingRod, cast, screenOpen, inventory, List.of(), now);
    }

    /**
     * Processes one client tick with both inventory snapshots and newly spawned
     * world item entities (caught fish flying from the bobber). Emits popups
     * immediately at the moment of catch and reconciles later pickups.
     */
    public List<IconBinding> onTick(boolean holdingRod, boolean cast, boolean screenOpen,
                                    List<InventoryItem> inventory, List<InventoryItem> worldDrops, long now) {
        prune(now);
        if (pendingVoidFallback != null && now - pendingVoidFallback.at >= VOID_FALLBACK_DELAY_MS) {
            if (!pendingVoidFallback.receivedInventory && pendingVoidFallback.count > 0) {
                recordCatch("void:catch", "void catch", "Caught items", "minecraft:cod",
                    pendingVoidFallback.count, FISH_ACCENT, DEFAULT_TEXT, now);
            }
            pendingVoidFallback = null;
        }
        if (screenOpen) {
            onScreenOpen();
            return List.of();
        }
        boolean justReeledTransition = wasCast && !cast;
        if (justReeledTransition) {
            lastReelAt = now;
            catchGeneration++;
        }
        wasCast = cast;

        boolean justReeled = lastReelAt >= 0 && now - lastReelAt <= REEL_WINDOW_MS;
        boolean recentOni = lastOniAt >= 0 && now - lastOniAt <= ONI_WINDOW_MS;
        boolean recentVoid = lastVoidAt >= 0 && now - lastVoidAt <= VOID_WINDOW_MS;
        boolean capturing = justReeled || recentOni || recentVoid;

        if (!holdingRod && !capturing) {
            previousInventory = null;
            preReelBuffer.clear();
            preReelWorldBuffer.clear();
            return List.of();
        }

        Map<String, Long> current = new LinkedHashMap<>();
        Map<String, InventoryItem> metadata = new LinkedHashMap<>();
        if (inventory != null) {
            for (var item : inventory) {
                if (item == null || item.count() <= 0 || item.key() == null || item.key().isEmpty()) continue;
                current.merge(item.key(), item.count(), Long::sum);
                metadata.putIfAbsent(item.key(), item);
            }
        }

        // Track keys whose inventory count decreased this tick so player Q-drops never trigger world catches.
        Set<String> decreasedKeys = Collections.emptySet();
        if (previousInventory != null) {
            for (var prev : previousInventory.entrySet()) {
                long nowCount = current.getOrDefault(prev.getKey(), 0L);
                if (nowCount < prev.getValue()) {
                    if (decreasedKeys.isEmpty()) decreasedKeys = new HashSet<>();
                    decreasedKeys.add(prev.getKey());
                }
            }
        }

        List<IconBinding> bindings = new ArrayList<>();
        if (justReeledTransition) {
            promotePreReelWorldBuffer(now, bindings);
        }

        if (worldDrops != null && !worldDrops.isEmpty()) {
            for (var drop : worldDrops) {
                if (drop == null || drop.count() <= 0 || drop.key() == null || drop.key().isEmpty()) continue;
                if (decreasedKeys.contains(drop.key())) continue;
                if (capturing) {
                    acceptWorldDrop(drop, drop.count(), now, bindings);
                } else if (cast) {
                    preReelWorldBuffer.addLast(new BufferedGain(drop, drop.count(), now));
                }
            }
        }

        if (previousInventory == null) {
            previousInventory = current;
            return bindings;
        }

        if (justReeledTransition) {
            promotePreReelBuffer(now, bindings);
        }

        for (var entry : current.entrySet()) {
            String key = entry.getKey();
            long prev = previousInventory.getOrDefault(key, 0L);
            long gained = entry.getValue() - prev;
            if (gained <= 0) continue;
            InventoryItem item = metadata.get(key);
            if (item == null) continue;
            if (capturing) {
                acceptInventoryGain(item, gained, now, bindings);
            } else if (cast) {
                preReelBuffer.addLast(new BufferedGain(item, gained, now));
            }
        }
        previousInventory = current;
        return bindings;
    }

    private void promotePreReelWorldBuffer(long now, List<IconBinding> bindings) {
        while (!preReelWorldBuffer.isEmpty()) {
            var buffered = preReelWorldBuffer.removeFirst();
            if (now - buffered.at() <= PRE_REEL_BUFFER_MS) {
                acceptWorldDrop(buffered.entry(), buffered.gained(), now, bindings);
            }
        }
    }

    private void promotePreReelBuffer(long now, List<IconBinding> bindings) {
        while (!preReelBuffer.isEmpty()) {
            var buffered = preReelBuffer.removeFirst();
            if (now - buffered.at() <= PRE_REEL_BUFFER_MS) {
                acceptInventoryGain(buffered.entry(), buffered.gained(), now, bindings);
            }
        }
    }

    private void acceptWorldDrop(InventoryItem item, long gained, long now, List<IconBinding> bindings) {
        if (gained <= 0) return;
        if (pendingVoidFallback != null) {
            pendingVoidFallback.receivedInventory = true;
        }
        String rKey = reconcileKey(item.name());
        long remaining = gained;
        // Reconcile if the same catch's inventory pickup arrived before this deferred world entity resolved.
        for (var inv : inventoryReceipts) {
            if (remaining <= 0) break;
            if (inv.generation == catchGeneration && now - inv.at <= RECONCILE_WINDOW_MS
                    && inv.remaining > 0 && inv.reconcileKey.equals(rKey)) {
                long matched = Math.min(remaining, inv.remaining);
                inv.remaining -= matched;
                remaining -= matched;
                if (bindings != null && inv.popupId > 0) {
                    bindings.add(new IconBinding(inv.popupId, item.key()));
                }
            }
        }
        if (remaining <= 0) return;
        for (var chat : chatReceipts) {
            if (remaining <= 0) break;
            if (now - chat.at <= RECONCILE_WINDOW_MS && chat.remaining > 0 && chat.reconcileKey.equals(rKey)) {
                long matched = Math.min(remaining, chat.remaining);
                chat.remaining -= matched;
                remaining -= matched;
                // Reserve the matched amount so the later pickup into inventory is also reconciled.
                worldReceipts.addLast(new Receipt(rKey, matched, now, chat.popupId, catchGeneration));
                if (bindings != null && chat.popupId > 0) {
                    bindings.add(new IconBinding(chat.popupId, item.key()));
                }
            }
        }
        if (remaining <= 0) return;
        PopupEntry popup = recordCatch(item.key(), rKey, item.name(), item.itemId(), remaining,
            item.accentColor(), item.textColor(), now);
        // Reserve separately for later inventory pickup (worldReceipts) and delayed chat (worldChatReceipts).
        worldReceipts.addLast(new Receipt(rKey, remaining, now, popup.id, catchGeneration));
        worldChatReceipts.addLast(new Receipt(rKey, remaining, now, popup.id, catchGeneration));
        if (bindings != null) {
            bindings.add(new IconBinding(popup.id, item.key()));
        }
    }

    private void acceptInventoryGain(InventoryItem item, long gained, long now, List<IconBinding> bindings) {
        if (gained <= 0) return;
        if (pendingVoidFallback != null) {
            pendingVoidFallback.receivedInventory = true;
        }
        String rKey = reconcileKey(item.name());
        long remaining = gained;
        // First reconcile against fish/items already popped up at the moment of catch in the world.
        for (var world : worldReceipts) {
            if (remaining <= 0) break;
            if (now - world.at <= WORLD_RECONCILE_WINDOW_MS && world.remaining > 0 && world.reconcileKey.equals(rKey)) {
                long matched = Math.min(remaining, world.remaining);
                world.remaining -= matched;
                remaining -= matched;
                if (bindings != null && world.popupId > 0) {
                    bindings.add(new IconBinding(world.popupId, item.key()));
                }
            }
        }
        if (remaining <= 0) return;
        for (var chat : chatReceipts) {
            if (remaining <= 0) break;
            if (now - chat.at <= RECONCILE_WINDOW_MS && chat.remaining > 0 && chat.reconcileKey.equals(rKey)) {
                long matched = Math.min(remaining, chat.remaining);
                chat.remaining -= matched;
                remaining -= matched;
                if (bindings != null && chat.popupId > 0) {
                    bindings.add(new IconBinding(chat.popupId, item.key()));
                }
            }
        }
        if (remaining <= 0) return;
        PopupEntry popup = recordCatch(item.key(), rKey, item.name(), item.itemId(), remaining,
            item.accentColor(), item.textColor(), now);
        inventoryReceipts.addLast(new Receipt(rKey, remaining, now, popup.id, catchGeneration));
        if (bindings != null) {
            bindings.add(new IconBinding(popup.id, item.key()));
        }
    }

    private PopupEntry recordCatch(String key, String rKey, String name, String itemId, long count,
                                   int accentColor, int textColor, long now) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            PopupEntry existing = entries.get(i);
            if (existing.expired(now)) continue;
            if (existing.generation == catchGeneration
                && existing.reconcileKey.equals(rKey)
                && existing.name.equalsIgnoreCase(name)
                && now - existing.updatedAt <= MERGE_WINDOW_MS) {
                existing.count += count;
                existing.updatedAt = now;
                return existing;
            }
        }
        PopupEntry created = new PopupEntry(nextId++, key, rKey, name, itemId, count,
            accentColor, textColor, now, now, catchGeneration);
        entries.add(created);
        while (entries.size() > MAX_VISIBLE) {
            entries.removeFirst();
        }
        return created;
    }

    public List<PopupEntry> active(long now) {
        prune(now);
        return List.copyOf(entries);
    }

    public boolean hasActive(long now) {
        prune(now);
        return !entries.isEmpty();
    }

    /** Adds sample popups for live previewing from the settings menu. */
    public void triggerPreview(long now) {
        entries.clear();
        catchGeneration++;
        entries.add(new PopupEntry(nextId++, "preview:cod", "raw cod", "Raw Cod", "minecraft:cod", 3,
            FISH_ACCENT, DEFAULT_TEXT, now, now, catchGeneration));
        entries.add(new PopupEntry(nextId++, "preview:shard", "gold shard", "Gold Shard", "minecraft:gold_nugget", 13,
            SPECIAL_ACCENT, SPECIAL_TEXT, now, now, catchGeneration));
        entries.add(new PopupEntry(nextId++, "preview:artisan", "artisan salmon rare", "Artisan Salmon [Rare]", "minecraft:salmon", 1,
            0x5FB8E6, 0xFF5FB8E6, now, now, catchGeneration));
    }

    private void prune(long now) {
        entries.removeIf(e -> e.expired(now));
        chatReceipts.removeIf(r -> r.remaining <= 0 || now - r.at > RECONCILE_WINDOW_MS);
        inventoryReceipts.removeIf(r -> r.remaining <= 0 || now - r.at > RECONCILE_WINDOW_MS);
        worldReceipts.removeIf(r -> r.remaining <= 0 || now - r.at > WORLD_RECONCILE_WINDOW_MS);
        worldChatReceipts.removeIf(r -> r.remaining <= 0 || now - r.at > RECONCILE_WINDOW_MS);
        preReelBuffer.removeIf(b -> now - b.at() > PRE_REEL_BUFFER_MS);
        preReelWorldBuffer.removeIf(b -> now - b.at() > PRE_REEL_BUFFER_MS);
    }
}
