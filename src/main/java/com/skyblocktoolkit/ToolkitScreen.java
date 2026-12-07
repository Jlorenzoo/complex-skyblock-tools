package com.skyblocktoolkit;

import com.google.gson.*;
import com.moneybooster.*;
import com.fishingpings.*;
import com.fishingpings.FishingConfig.BiteSound;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import org.lwjgl.glfw.GLFW;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;

/** Unified Main -> Sub -> Advanced/Appearance navigation hub and live HUD layout editor. */
public final class ToolkitScreen extends Screen {
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/logo.png");
    private static final DateTimeFormatter HISTORY_DATE = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss");
    private static final DateTimeFormatter STATS_DATE = DateTimeFormatter.ofPattern("dd MMM HH:mm");
    static final int PRICES_PAGE = 14, HAUL_PAGE = 15;
    private static final int OPTION_H = 16, RUNE_HUD_ID = 9, HAUL_ROW_H = 16, HAUL_ROW_STEP = 13;
    private static final int DOCK_PILL_W = 56, DOCK_PILL_H = 18, DOCK_GAP = 6, DOCK_PAD = 4;
    private static final int DOCK_W = DOCK_PILL_W * 2 + DOCK_GAP + DOCK_PAD * 2, DOCK_H = DOCK_PILL_H + 6;

    private record Dropdown(Button anchor, List<String> labels, int selected, IntConsumer choose) {}
    private record SubTab(String id, String label, String compact, String summary) {}
    private record SidebarLabel(String text, int y) {}
    private record SearchTopic(int page, String category, String section, String subPage) {}
    private record HaulAmount(int top, String title, String amount, ItemStack icon, int titleColor, int amountColor, int offset, int width, int height) {}
    private record Panel(int top, int height) {}
    private record Control(AbstractWidget widget, int top, int rowHeight) { Control { top = ToolkitLayout.settingY(top); } }
    private record Label(Supplier<String> text, int top, int color, float scale, int offset) {
        Label { top = ToolkitLayout.settingY(top); scale *= ToolkitTheme.MENU_TEXT_SCALE; }
        Label(Supplier<String> text, int top, int color, float scale) { this(text, top, color, scale, 0); }
    }
    private interface StageRenderer { void render(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h); }
    private record HudPart(int id, String text, int x, int y, boolean visible) {}

    private final Screen parent;
    private Dropdown dropdown;
    private int highlighted, firstOption, page, scroll, contentHeight, dragging, selectedHudId, bindingTarget, topicOffset, searchTop, savedScroll, layoutReturnPage = 2;
    private int scrollbarGrabOffset, statsSessionScroll, boosterHistorySavedScroll, subPageSavedScroll, pricingRevision = PricingSync.revision();
    private boolean draggingScrollbar, confirmingHaulReset, openingPrices, rateTestWasActive, hasSubTabBar;
    private double grabX, grabY;
    private long hudResetConfirmUntil, layoutResetConfirmUntil, boosterResetConfirmUntil, lastItemStatsRev = -1, lastBoosterRev = -1, boosterHistorySelectedId = -1, statsUpdated;
    private ToolkitAppearance.Menu appearance;
    private String statsProfileId, statsSessionId, subPage, query = "", cachedHeaderTitle = "", cachedHeaderDesc = "";
    private ItemStatsLocation statsArea;
    private ToolkitAudio.Cue audioCue = ToolkitAudio.Cue.BITE;
    private FishMarketPrices.State haulMarket;
    private ToolkitLayout layout;
    private Button topicBack, haulResetButton, clearSearch;
    private EditBox searchBox;
    private SearchTopic searchTopic;
    private Set<String> searchSettings;

    private final Map<Integer, String> selectedTopics = new HashMap<>();
    private final Map<Long, ItemStack> boosterHistoryIcons = new HashMap<>();
    private final Map<ToolkitButton, ItemStack> statsItemTooltips = new LinkedHashMap<>();
    private final List<Button> subTabButtons = new ArrayList<>();
    private final List<SidebarLabel> sidebarLabels = new ArrayList<>();
    private final List<EditBox> settingFields = new ArrayList<>();
    private final List<ToolkitButton> navButtons = new ArrayList<>();
    private final List<Integer> dividers = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final List<HaulAmount> haulAmounts = new ArrayList<>();
    private final List<Panel> panels = new ArrayList<>();

    private static final Map<Integer, List<SubTab>> SECTIONS = Map.of(
        2, List.of(
            new SubTab("Crops & HUDs", "Crops & HUDs", "Crops", "Clear Harvest, crop earnings & harvest rate"),
            new SubTab("Shards & Realm", "Shards & Realm", "Shards", "Gold shards, Vote Keys & Realm crop payments")),
        3, List.of(
            new SubTab("Regular", "Regular", "Regular", "Fishing earnings, bite & depleted alerts"),
            new SubTab("Void Rod", "Void Rod", "Void", seasonalSubtitle("void_rod", "Seasonal Fishing Rod · Reel depth & line-snap cues")),
            new SubTab("Oni Rod", "Oni Rod", "Oni", seasonalSubtitle("oni_rod", "Seasonal Fishing Rod · Cursed Energy chime & earnings"))),
        1, List.of(
            new SubTab("Timers & alerts", "Timers & alerts", "Timers", "Money & XP timers, appearance & alert banners"),
            new SubTab("Coconuts", "Coconuts", "Coconuts", "Sound, banners & minimum boost threshold"),
            new SubTab("History", "History", "History", "Bonus earnings, coconut procs & item log")),
        13, List.of(
            new SubTab("Item stats", "Item stats", "Items", "Individual items, sessions & area breakdown"),
            new SubTab("Rate tests", "Rate tests", "Rates", "Measure hourly money or Minecraft XP rate"),
            new SubTab("XP & Mining", "XP & Mining", "XP", "XP per hour HUD & booster accounting")),
        PRICES_PAGE, List.of(
            new SubTab("Farming & GC", "Farming & GC", "General", "GC exchange rate, Realm crops, shards & Vote Keys"),
            new SubTab("Fish (/pw)", "Fish (/pw)", "/pw", "Fish estimate source, Fish Market sync & /pw rates"),
            new SubTab("Fish (/sell)", "Fish (/sell)", "/sell", "Base prices, current prices & fish shop"),
            new SubTab("Shared", "Shared", "Sync", "Automatic updates for everyone using the mod")),
        4, List.of(
            new SubTab("All HUDs", "All HUDs", "All", "Toggle displays, edit positions & customize styles"),
            new SubTab("Earnings & Voice", "Earnings & Voice", "Stats", "Earnings HUD appearance & Voice/Music status"),
            new SubTab("Runes & Gear", "Runes & Gear", "Runes", "Rune cooldowns, sounds & Bone Leggings HUD"),
            new SubTab("Treasure", "Treasure", "Chest", "Treasure chest timer, discoveries & appearance")),
        6, List.of(
            new SubTab("Keybinds", "Keybinds", "Keys", "Global keybinds & tooltip copy"),
            new SubTab("Display & AFK", "Display & AFK", "AFK", "Fullbright, potion icons & AFK blackout screen"),
            new SubTab("Chat & Sounds", "Chat & Sounds", "Chat", "Chat copy, appearance, sale alerts & Sound Library"),
            new SubTab("Updates", "Updates", "Update", "Auto-join, resource packs & mod updates")));

    private static final String[] PAGES = {"Farming","Boosters","Farming","Fishing","HUD & Overlays","HUD layout","Utilities","","","","","","","Stats","Prices","Current Haul"};
    private static final String[] DESCRIPTIONS = {"","Timers, coconut alerts & booster history","Crops, Clear Harvest, shards & Realm income","Bite sounds, Void Rod & Oni Rod cues",
        "On-screen HUDs, Bone Leggings, runes & chests","Interactive HUD placement canvas","Keybinds, blackout, chat, sounds & updates","","","","","","",
        "Automatic item stats, rate tests & XP","Exchange rate, farming & fish market values","Chest scanner, /sell bonuses & booster profit"};

    private static final Gson MENU_VIEWS = new Gson();
    private record MenuView(int page, int scroll, int layoutReturnPage, Map<Integer, String> topics, String subPage, int subPageSavedScroll,
                            String query, int savedScroll, String statsProfileId, String statsSessionId, int statsSessionScroll,
                            ItemStatsLocation statsArea, long boosterHistorySelectedId, int boosterHistorySavedScroll) {}

    public ToolkitScreen(Screen parent, int page) { this(parent, page, null); }
    public ToolkitScreen(Screen parent, int page, String topic) {
        super(Component.literal("Complexify"));
        this.parent = parent;
        if (page == 3 && "Current Haul".equals(topic)) { this.page = HAUL_PAGE; topic = null; }
        else this.page = routePage(page);
        this.openingPrices = this.page == PRICES_PAGE || this.page == HAUL_PAGE;
        String resolved = resolveTopic(this.page, topic);
        if (resolved != null) {
            this.selectedTopics.put(this.page, resolved);
            if (this.page == PRICES_PAGE && "Fish (/pw)".equals(resolved) && ToolkitConfig.get().liveFishPrices) FishMarketPrices.INSTANCE.refresh(true);
        }
    }

    static ToolkitScreen reopen(Screen parent) {
        MenuView view;
        try { view = MENU_VIEWS.fromJson(ToolkitConfig.get().lastMenuView, MenuView.class); }
        catch (JsonParseException e) { view = null; }
        if (view == null || view.page() == 0) return new ToolkitScreen(parent, 0);
        int targetPage = view.page();
        if (targetPage == 3 && view.topics() != null && "Current Haul".equals(view.topics().get(3))) targetPage = HAUL_PAGE;
        var s = new ToolkitScreen(parent, targetPage);
        if (view.topics() != null) view.topics().forEach((pg, t) -> { if (pg != null) { String r = resolveTopic(pg, t); if (r != null) s.selectedTopics.put(pg, r); } });
        s.subPage = view.subPage();
        s.subPageSavedScroll = Math.max(0, view.subPageSavedScroll());
        s.query = view.query() == null ? "" : view.query().substring(0, Math.min(80, view.query().length()));
        s.scroll = Math.max(0, view.scroll());
        s.savedScroll = Math.max(0, view.savedScroll());
        s.layoutReturnPage = view.layoutReturnPage() == 5 ? 2 : routePage(view.layoutReturnPage());
        s.statsProfileId = view.statsProfileId();
        s.statsSessionId = view.statsSessionId();
        s.statsSessionScroll = Math.max(0, view.statsSessionScroll());
        s.statsArea = view.statsArea();
        s.boosterHistorySelectedId = view.boosterHistorySelectedId();
        s.boosterHistorySavedScroll = Math.max(0, view.boosterHistorySavedScroll());
        return s;
    }

    private void rememberMenu() {
        var view = new MenuView(page, scroll, layoutReturnPage, selectedTopics, subPage, subPageSavedScroll, query, savedScroll,
            statsProfileId, statsSessionId, statsSessionScroll, statsArea, boosterHistorySelectedId, boosterHistorySavedScroll);
        ToolkitConfig.get().lastMenuView = MENU_VIEWS.toJsonTree(view).getAsJsonObject();
    }

    private static int routePage(int p) {
        return switch (p) { case 1 -> 1; case 0, 2, 9, 11 -> 2; case 3, 12 -> 3; case 4, 8 -> 4; case 5 -> 5; case 6, 7, 10 -> 6; case 13, PRICES_PAGE, HAUL_PAGE -> p; default -> Math.clamp(p, 1, 6); };
    }

    private static List<SubTab> subTabs(int pg) { return SECTIONS.getOrDefault(pg, List.of()); }
    private List<SubTab> subTabs() { return subTabs(page); }
    private static String seasonalSubtitle(String id, String fallback) { var i = SeasonalRegistry.find(id); return i != null ? i.subtitle() : fallback; }

    private static String resolveTopic(int page, String raw) {
        if (raw == null || raw.isBlank()) return null;
        String mapped = switch (raw) {
            case "Booster timers & alerts", "Booster timers" -> "Timers & alerts";
            case "Coconut alerts" -> "Coconuts";
            case "Booster history" -> "History";
            case "Crop visibility & HUDs" -> "Crops & HUDs";
            case "Income sources & shards" -> "Shards & Realm";
            case "Regular fishing" -> "Regular";
            case "Item statistics" -> "Item stats";
            case "Currency & farming" -> "Farming & GC";
            case "Player Warp fish (/pw)" -> "Fish (/pw)";
            case "Server Shop fish (/sell)" -> "Fish (/sell)";
            case "Shared prices" -> "Shared";
            case "All HUD elements" -> "All HUDs";
            case "Earnings", "Voice", "Voice & music" -> "Earnings & Voice";
            case "Cooldowns", "Seasonal cooldowns", "Bone Leggings", "Bone Pants" -> "Runes & Gear";
            case "Treasure chests" -> "Treasure";
            case "Display & Blackout (AFK)" -> "Display & AFK";
            case "Chat & tooltips", "Sounds", "Auction & sounds" -> "Chat & Sounds";
            case "Startup & updates" -> "Updates";
            default -> raw;
        };
        return subTabs(page).stream().anyMatch(t -> t.id().equals(mapped)) ? mapped : null;
    }

    private String activeTopic() {
        if (page == HAUL_PAGE) return "Current Haul";
        var tabs = subTabs();
        if (tabs.isEmpty()) return null;
        String chosen = selectedTopics.get(page);
        if (chosen != null && tabs.stream().anyMatch(t -> t.id().equals(chosen))) return chosen;
        String first = tabs.getFirst().id();
        selectedTopics.put(page, first);
        return first;
    }

    private boolean topic(String title, int top) {
        if (searchTopic != null) return title.equals(searchTopic.section());
        if (page == HAUL_PAGE) { topicOffset = top; return true; }
        if (!title.equals(activeTopic())) return false;
        topicOffset = top + 16;
        return true;
    }

    private boolean inSub(String name) {
        if (searchTopic != null) return name.equals(searchTopic.subPage());
        return name.equals(subPage);
    }

    private boolean inMain() {
        if (searchTopic != null) return searchTopic.subPage() == null;
        return subPage == null;
    }

    private void openSub(String name) {
        subPageSavedScroll = scroll;
        subPage = name;
        scroll = 0;
        bindingTarget = 0;
        dropdown = null;
        clearBody(); buildBody();
    }

    private void exitSub() {
        subPage = null;
        scroll = subPageSavedScroll;
        dropdown = null;
        clearBody(); buildBody();
    }

    private void openTopic(String title) {
        String resolved = resolveTopic(page, title);
        if (resolved == null && subTabs().isEmpty()) return;
        String target = resolved != null ? resolved : title;
        confirmingHaulReset = false; hudResetConfirmUntil = 0; boosterResetConfirmUntil = 0; subPage = null;
        if (page == 1 && "History".equals(target)) boosterHistorySelectedId = -1;
        if (page == 13 && "Item stats".equals(target)) { statsProfileId = null; statsSessionId = null; }
        if ((page == HAUL_PAGE || (page == PRICES_PAGE && "Fish (/pw)".equals(target))) && ToolkitConfig.get().liveFishPrices) FishMarketPrices.INSTANCE.refresh(true);
        selectedTopics.put(page, target); scroll = 0; bindingTarget = 0; clearBody(); buildBody();
    }

    private void openTarget(int targetPage, String topic, String targetSub) {
        String resolved = resolveTopic(targetPage, topic);
        if (targetPage != page) {
            page = targetPage;
            openingPrices = page == PRICES_PAGE || page == HAUL_PAGE;
            query = "";
            if (resolved != null) selectedTopics.put(page, resolved);
            subPage = targetSub;
            subPageSavedScroll = 0;
            scroll = 0;
            rebuildWidgets();
            return;
        }
        if (resolved != null) selectedTopics.put(page, resolved);
        subPageSavedScroll = scroll;
        subPage = targetSub;
        scroll = 0;
        clearBody(); buildBody();
    }

    private void go(int next) {
        if (next == page) { statsProfileId = null; statsSessionId = null; boosterHistorySelectedId = -1; subPage = null; }
        if (next == 5) { layoutReturnPage = page == 5 ? 2 : page; layoutResetConfirmUntil = 0; selectedHudId = 0; }
        page = next == 0 ? 2 : next;
        subPage = null;
        openingPrices = page == PRICES_PAGE || page == HAUL_PAGE;
        scroll = 0; dragging = 0; draggingScrollbar = false; bindingTarget = 0; confirmingHaulReset = false;
        hudResetConfirmUntil = 0; boosterResetConfirmUntil = 0; query = "";
        rebuildWidgets();
    }

    @Override protected void init() {
        appearance = ToolkitAppearance.menu();
        dropdown = null; draggingScrollbar = false;
        if (openingPrices) { openingPrices = false; if (ToolkitConfig.get().liveFishPrices) FishMarketPrices.INSTANCE.refresh(true); }
        layout = ToolkitLayout.hub(width, height, appearance);
        topicBack = null; haulResetButton = null; subTabButtons.clear(); navButtons.clear(); sidebarLabels.clear();
        controls.clear(); statsItemTooltips.clear(); labels.clear(); dividers.clear(); haulAmounts.clear(); panels.clear(); settingFields.clear(); contentHeight = 0;
        if (page == 5) return;
        int x = layout.x(), y = layout.y(), w = layout.width();
        var cfg = ToolkitConfig.get();
        var themeBtn = addRenderableWidget(ToolkitButton.themeSwitch(b -> { cfg.lightMode = !cfg.lightMode; cfg.save(); rebuildWidgets(); }, x + w - 66, y + (layout.compact() ? 6 : 10), cfg.lightMode));
        themeBtn.setTooltip(Tooltip.create(Component.literal("Switch to " + (cfg.lightMode ? "dark" : "light") + " theme")));
        rebuildNavButtons();
        int editW = layout.compact() ? Math.min(88, Math.max(58, w / 3 - 8)) : 118, closeW = Math.min(62, Math.max(46, w / 4));
        int editX = layout.compact() ? x + 12 : x + 10, closeX = x + w - (layout.compact() ? 12 : 18) - closeW;
        addRenderableWidget(ToolkitButton.action(appearance.editHudLabel(), layout.compact() ? null : "edit_hud", b -> go(5), editX, layout.footerY(), editW, 20));
        addRenderableWidget(ToolkitButton.action(appearance.closeLabel(), b -> onClose(), closeX, layout.footerY(), closeW, 20));
        if (UpdateManager.isUpdateAvailable()) {
            int ux = layout.compact() ? editX + editW + 6 : layout.bodyX(), availW = closeX - 6 - ux;
            if (availW >= 52) {
                var st = UpdateManager.getState();
                String ut = st == UpdateManager.State.DOWNLOADING ? (availW < 84 ? "Updating..." : "Downloading...")
                    : st == UpdateManager.State.READY_RESTART ? (availW < 84 ? "Restart" : "Restart Game")
                    : (availW < 84 ? "Update" : "Update v" + UpdateManager.getLatestVersion());
                addRenderableWidget(ToolkitButton.primaryAction(ut, b -> { UpdateManager.triggerUpdateFromCommand(); if (UpdateManager.getState() == UpdateManager.State.READY_RESTART) onClose(); }, ux, layout.footerY(), Math.min(availW, 114), 20));
            }
        }
        initSearch();
        buildBody();
    }

    private void rebuildNavButtons() {
        for (var nav : navButtons) removeWidget(nav);
        navButtons.clear(); sidebarLabels.clear();
        int x = layout.x(), y = layout.y(), w = layout.width(), h = layout.height();
        int[] targets = {2, 3, 1, HAUL_PAGE, 13, PRICES_PAGE, 4, 6};
        String[] names = {"Farming", "Fishing", "Boosters", "Current Haul", "Stats", "Prices", "HUD & Overlays", "Utilities"};
        String[] compactNames = {"Farm", "Fish", "Boost", "Haul", "Stats", "Price", "HUD", "Utils"};
        String[] icons = {"farm", "fish", "boost", "haul", "stats", "prices", "hud", "utils"};
        boolean hl = query.isBlank();
        if (layout.compact()) {
            int totalW = w - 16, step = totalW / targets.length;
            for (int i = 0; i < targets.length; i++) {
                int target = targets[i], bx = x + 8 + i * step, bw = i == targets.length - 1 ? totalW - i * step : step - 2;
                var nav = addRenderableWidget(ToolkitButton.nav(compactNames[i], b -> go(target), bx, y + 36, bw, 18, hl && page == target));
                nav.setTooltip(Tooltip.create(Component.literal(names[i])));
                navButtons.add(nav);
            }
            return;
        }
        boolean spacious = h >= 350;
        int labelGap = spacious ? 10 : 8, pitch = spacious ? 22 : 20, curY = y + (spacious ? 72 : 68);
        int[] groupStarts = {0, 3, 6}; String[] groupTitles = {"GAMEPLAY", "ECONOMY", "INTERFACE"}; int gIdx = 0;
        for (int i = 0; i < targets.length; i++) {
            if (gIdx < groupStarts.length && i == groupStarts[gIdx]) {
                if (i > 0) curY += spacious ? 6 : 3;
                sidebarLabels.add(new SidebarLabel(groupTitles[gIdx++], curY));
                curY += labelGap;
            }
            int target = targets[i];
            var nav = addRenderableWidget(ToolkitButton.nav(names[i], icons[i], b -> go(target), x + 10, curY, 118, 19, hl && page == target));
            nav.setTooltip(Tooltip.create(Component.literal(names[i])));
            navButtons.add(nav); curY += pitch;
        }
    }

    private void initSearch() {
        boolean cmp = layout.compact();
        int sx = cmp ? layout.bodyX() : layout.x() + 10, sy = layout.y() + (cmp ? 58 : 46), sw = cmp ? layout.bodyWidth() : 118;
        searchBox = addRenderableWidget(new EditBox(font, sx + 18, sy + 3, sw - (cmp ? 42 : 40), 13, Component.literal("Search all settings")));
        searchBox.setBordered(false); searchBox.setTextShadow(false); searchBox.setMaxLength(80);
        searchBox.setTextColor(ToolkitTheme.palette().text());
        searchBox.setTooltip(Tooltip.create(Component.literal("Search every category · Ctrl+F / Cmd+F")));
        searchBox.setValue(query);
        clearSearch = addRenderableWidget(ToolkitButton.action("X", b -> { searchBox.setValue(""); setFocused(searchBox); }, sx + sw - (cmp ? 20 : 18), sy + (cmp ? 0 : 2), cmp ? 20 : 16, cmp ? 18 : 15));
        clearSearch.setTooltip(Tooltip.create(Component.literal("Clear search (Escape)")));
        clearSearch.visible = !query.isBlank();
        searchBox.setResponder(text -> {
            boolean wasBlank = query.isBlank();
            if (wasBlank && !text.isBlank()) savedScroll = scroll;
            scroll = !wasBlank && text.isBlank() ? savedScroll : !text.isBlank() ? 0 : scroll;
            query = text; clearSearch.visible = !text.isBlank(); dropdown = null; bindingTarget = 0;
            if (wasBlank != text.isBlank()) rebuildNavButtons();
            clearBody(); buildBody();
        });
    }

    private void clearBody() {
        draggingScrollbar = false;
        if (topicBack != null) { removeWidget(topicBack); topicBack = null; }
        if (haulResetButton != null) { removeWidget(haulResetButton); haulResetButton = null; }
        for (var btn : subTabButtons) removeWidget(btn);
        subTabButtons.clear(); hasSubTabBar = false;
        for (var c : controls) { if (getFocused() == c.widget()) setFocused(null); removeWidget(c.widget()); }
        controls.clear(); statsItemTooltips.clear(); labels.clear(); dividers.clear(); haulAmounts.clear(); panels.clear(); settingFields.clear(); contentHeight = 0;
    }

    private void refreshBody() {
        String focused = getFocused() instanceof AbstractWidget w ? w.getMessage().getString() : null;
        clearBody(); buildBody();
        if (focused != null) for (var row : controls) if (row.widget().visible && row.widget().getMessage().getString().equals(focused)) { setFocused(row.widget()); break; }
    }

    private void buildSubHeader() {
        for (var btn : subTabButtons) removeWidget(btn);
        subTabButtons.clear(); hasSubTabBar = false;
        if (page == HAUL_PAGE && subPage == null && !CurrentHaul.get().entries().isEmpty()) {
            haulResetButton = addRenderableWidget(ToolkitButton.trashAction("Reset haul", b -> { confirmingHaulReset = true; scroll = 0; refreshBody(); }, layout.x() + layout.width() - 92, layout.y() + (layout.compact() ? 6 : 10), 22));
            haulResetButton.setTooltip(Tooltip.create(Component.literal("Reset haul")));
        }
        String topic = activeTopic();
        int barY = layout.y() + (layout.compact() ? 79 : 44);
        if (subPage != null) {
            topicBack = addRenderableWidget(new BreadcrumbButton("< " + (topic != null ? topic : PAGES[page]), subPage, this::exitSub, layout.bodyX(), barY + 1, layout.bodyWidth()));
            return;
        }
        if (page == 1 && "History".equals(topic) && boosterHistorySelectedId >= 0 && BoosterStatsManager.history().find(boosterHistorySelectedId) != null) {
            topicBack = addRenderableWidget(new BreadcrumbButton("< History", "Activation details", () -> { boosterHistorySelectedId = -1; scroll = boosterHistorySavedScroll; clearBody(); buildBody(); }, layout.bodyX(), barY + 1, layout.bodyWidth()));
            return;
        }
        if (page == 13 && "Item stats".equals(topic) && statsProfileId != null && ItemStatsTracker.history().profile(statsProfileId) != null) {
            var p = ItemStatsTracker.history().profile(statsProfileId);
            if (statsSessionId != null && ItemStatsTracker.history().sessions(p.id).stream().anyMatch(s -> s.id.equals(statsSessionId)))
                topicBack = addRenderableWidget(new BreadcrumbButton("< " + p.title(), "Session", () -> { statsSessionId = null; scroll = statsSessionScroll; refreshBody(); }, layout.bodyX(), barY + 1, layout.bodyWidth()));
            else
                topicBack = addRenderableWidget(new BreadcrumbButton("< All items", p.title(), () -> { statsProfileId = null; scroll = 0; refreshBody(); }, layout.bodyX(), barY + 1, layout.bodyWidth()));
            return;
        }
        var tabs = subTabs();
        if (tabs.isEmpty()) {
            layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(), layout.bodyX(), layout.y() + (layout.compact() ? 82 : 52), layout.bodyWidth(), layout.footerY(), layout.compact());
            return;
        }
        hasSubTabBar = true;
        int count = tabs.size(), innerW = layout.bodyWidth() - 4, gap = 2, curX = layout.bodyX() + 2, baseW = (innerW - (count - 1) * gap) / count, rem = (innerW - (count - 1) * gap) % count;
        for (int i = 0; i < count; i++) {
            var tab = tabs.get(i); int tw = baseW + (i < rem ? 1 : 0);
            String lbl = layout.compact() ? tab.compact() : tab.label();
            var btn = addRenderableWidget(ToolkitButton.subTab(lbl, b -> openTopic(tab.id()), curX, barY + 2, tw, 18, tab.id().equals(topic)));
            if (!lbl.equals(tab.label())) { var full = Component.literal(tab.label()); btn.setMessage(full); btn.setTooltip(Tooltip.create(full)); }
            subTabButtons.add(btn); curX += tw + gap;
        }
    }

    private void buildBody() {
        layout = ToolkitLayout.hub(width, height, appearance);
        topicOffset = 0;
        if (!query.isBlank()) {
            layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(), layout.bodyX(), layout.y() + (layout.compact() ? 82 : 52), layout.bodyWidth(), layout.footerY(), layout.compact());
            cachedHeaderTitle = "Search settings"; cachedHeaderDesc = "Across all categories";
            buildSearchResults();
        } else {
            buildSubHeader();
            String topic = activeTopic();
            cachedHeaderTitle = page < PAGES.length ? PAGES[page] : "";
            cachedHeaderDesc = subPage != null ? (topic + " · " + subPage)
                : (page == 1 && "History".equals(topic) && boosterHistorySelectedId >= 0 && BoosterStatsManager.history().find(boosterHistorySelectedId) != null) ? "Extra booster earnings · shop trades excluded"
                : subTabs().stream().filter(t -> t.id().equals(topic)).map(SubTab::summary).findFirst().orElse(page < DESCRIPTIONS.length ? DESCRIPTIONS[page] : "");
            buildTopic(page);
        }
        contentHeight = ToolkitLayout.settingY(contentHeight);
        updateControls();
    }

    private void buildTopic(int category) {
        switch (category) {
            case 1 -> boosters(); case 2 -> farming(); case 3 -> fishing(); case 4 -> hudOverlays();
            case 6 -> utilities(); case 13 -> stats(); case PRICES_PAGE -> prices(); case HAUL_PAGE -> haul();
        }
    }

    private void buildSearchResults() {
        var groups = new LinkedHashMap<SearchTopic, Set<String>>();
        for (var e : ToolkitSearch.find(query)) {
            groups.computeIfAbsent(new SearchTopic(e.page(), e.category(), e.section(), e.subPage()), k -> new HashSet<>()).add(e.setting());
        }
        if (groups.isEmpty()) {
            int top = emptyCard(0, "No settings matching \"" + query.strip() + "\"", "Try a quick suggestion or another keyword:");
            int sx = 0, rowTop = top;
            for (String term : new String[]{"sound", "HUD", "key", "prices", "blackout"}) {
                int pw = Math.min(layout.bodyWidth(), Math.max(44, ToolkitTheme.textWidth(font, term) + 18));
                if (sx > 0 && sx + pw > layout.bodyWidth()) { sx = 0; rowTop += 22; }
                var pill = addRenderableWidget(ToolkitButton.pill(term, b -> { searchBox.setValue(term); setFocused(searchBox); }, layout.bodyX() + sx, layout.bodyY(), pw, 18, false));
                controls.add(new Control(pill, rowTop, 18)); contentHeight = Math.max(contentHeight, rowTop + 18); sx += pw + 6;
            }
            return;
        }
        searchTop = 0;
        for (var entry : groups.entrySet()) {
            var t = entry.getKey();
            String heading = t.subPage() == null ? t.category() + " / " + t.section() : t.category() + " / " + t.section() + " / " + t.subPage();
            var header = addRenderableWidget(new SearchHeaderButton(heading, layout.bodyX(), layout.bodyY(), layout.bodyWidth(), b -> {
                page = t.page(); openingPrices = page == PRICES_PAGE || page == HAUL_PAGE;
                if (page == 1 && "History".equals(t.section())) boosterHistorySelectedId = -1;
                if (page == 13 && "Item stats".equals(t.section())) { statsProfileId = null; statsSessionId = null; }
                if ((page == HAUL_PAGE || (page == PRICES_PAGE && "Fish (/pw)".equals(t.section()))) && ToolkitConfig.get().liveFishPrices) FishMarketPrices.INSTANCE.refresh(true);
                if (page != HAUL_PAGE) selectedTopics.put(page, t.section());
                subPage = t.subPage(); subPageSavedScroll = 0; savedScroll = 0; searchBox.setValue("");
            }));
            controls.add(new Control(header, searchTop, 16)); contentHeight = Math.max(contentHeight, searchTop + 16); searchTop += 18;
            searchTopic = t; searchSettings = entry.getValue();
            try { buildTopic(t.page()); } finally { searchTopic = null; searchSettings = null; }
            searchTop += 6;
        }
    }

    // --- Category builders (Main -> Sub -> Advanced/Appearance) ---

    private void farming() {
        var tk = ToolkitConfig.get(); var money = ModConfig.getInstance();
        if (topic("Crops & HUDs", 0)) {
            toggle("Clear Harvest textures", "Dim immature crops to spot ready plants.", 16, ClearHarvest::isEnabled, () -> ClearHarvest.toggle(Minecraft.getInstance()));
            toggle("Crop earnings HUD", 48, () -> tk.cropEarningsHud, () -> tk.cropEarningsHud = !tk.cropEarningsHud);
            toggle("Harvest per hour HUD", 72, () -> tk.cropHarvestHud, () -> tk.cropHarvestHud = !tk.cropHarvestHud);
            toggle("Include boosters in crop average", 96, money::includesBoostersInAverage, money::toggleAverageBoosters);
            if (searchTopic == null) { addPanel(120, 22); cardText(CropHarvestTracker::averageLabel, 127, ToolkitTheme.palette().accent(), 1, 8); }
            link("Edit prices", 148, PRICES_PAGE, "Farming & GC");
            button("Compare income: Rate tests", 174, () -> { tk.rateTestXp = false; openTarget(13, "Rate tests", null); });
        }
        if (topic("Shards & Realm", 0)) {
            toggle("Include gold shards in income", "Silent farming drops need a held hoe.", 16, () -> tk.includeGoldShards, () -> tk.includeGoldShards = !tk.includeGoldShards);
            toggle("Include Vote Keys in earnings HUD", 48, () -> tk.includeVoteKeys, () -> tk.includeVoteKeys = !tk.includeVoteKeys);
            toggle("Include Realm crop payments", "Add harvest rate to earnings only in Realm.", 72, () -> tk.realmCropIncome, () -> tk.realmCropIncome = !tk.realmCropIncome);
            if (searchTopic == null) { addPanel(98, 34); cardText(GoldShardTracker::label, 104, ToolkitTheme.palette().accent(), 1, 8); cardText(CropHarvestTracker::realmIncomeLabel, 117, ToolkitTheme.palette().text(), 1, 8); }
            link("Edit farming prices", 138, PRICES_PAGE, "Farming & GC");
        }
    }

    private void fishing() {
        var f = ToolkitMod.FISHING; var fc = f.settings(); var tk = ToolkitConfig.get();
        if (topic("Regular", 0)) {
            if (inMain()) {
                toggle("Fishing earnings HUD", 16, () -> tk.fishEarningsHud, () -> tk.fishEarningsHud = !tk.fishEarningsHud);
                setting("Earnings window", 40, () -> fc.earningsWindow == 60 ? "60 seconds" : "5 minutes", () -> fc.earningsWindow = fc.earningsWindow == 60 ? 300 : 60);
                if (searchTopic == null) { addPanel(64, 22); cardText(() -> fc.hasPrices() ? ToolkitMod.fishingLabel() : "Set fish prices to estimate earnings.", 71, ToolkitTheme.palette().text(), 1, 8); }
                toggle("Depleted area", 92, () -> fc.warningEnabled, () -> { fc.warningEnabled = !fc.warningEnabled; f.warningChanged(); });
                drill("Sounds & volume", 118, () -> fc.biteSound.label + " · " + Math.round(fc.biteSoundVolume * 100) + "%", "Sounds & volume");
                link("Edit fish prices", 144, PRICES_PAGE, "Fish (/pw)");
            }
            if (inSub("Sounds & volume")) {
                dropdown("Bite sound", 16, () -> fc.biteSound.label, this::openBiteSounds);
                slider("Bite sound volume", 40, fc.biteSoundVolume, FishingConfig.MAX_BITE_SOUND_VOLUME, v -> fc.biteSoundVolume = (float) v);
                button("Preview bite sound", 66, f::previewBite);
                dropdown("Depleted alert sound", 96, () -> tk.audioChoice(ToolkitAudio.Cue.DEPLETED).label, a -> openAudioSamples(a, ToolkitAudio.Cue.DEPLETED));
                slider("Fishing alert volume", 120, fc.volume, 3, v -> fc.volume = (float) v);
                button("Preview depleted warning", 146, f::previewWarning);
            }
        }
        if (topic("Void Rod", 0)) {
            if (inMain()) {
                toggleCell("Ready to reel", 16, 0, () -> fc.depthEnabled, () -> fc.depthEnabled = !fc.depthEnabled);
                toggleCell("Snapped line (Void Rod)", 16, 1, () -> fc.snapEnabled, () -> fc.snapEnabled = !fc.snapEnabled);
                label("Target depth for the Void Rod reel alert.", 44);
                reelDepth(58);
                drill("Sounds & previews", 102, () -> tk.audioChoice(ToolkitAudio.Cue.READY).label, "Sounds & previews");
            }
            if (inSub("Sounds & previews")) {
                dropdown("Ready alert sound", 16, () -> tk.audioChoice(ToolkitAudio.Cue.READY).label, a -> openAudioSamples(a, ToolkitAudio.Cue.READY));
                dropdown("Snap alert sound", 40, () -> tk.audioChoice(ToolkitAudio.Cue.SNAP).label, a -> openAudioSamples(a, ToolkitAudio.Cue.SNAP));
                slider("Fishing alert volume", 64, fc.volume, 3, v -> fc.volume = (float) v);
                pair(() -> "Preview ready", f::previewDepth, () -> "Preview snap", f::previewSnap, 90);
            }
        }
        if (topic("Oni Rod", 0)) {
            if (inMain()) {
                toggle("Oni Rod full-energy chime", "Two rising cues lead into the full-energy chime.", 16, () -> fc.oniEnergyAlert, () -> fc.oniEnergyAlert = !fc.oniEnergyAlert);
                toggle("Fishing earnings HUD", 48, () -> tk.fishEarningsHud, () -> tk.fishEarningsHud = !tk.fishEarningsHud);
                label("Fishing HUD uses up to 1 hour of Oni rewards.", 72);
                drill("Chime sounds & previews", 90, () -> tk.audioChoice(ToolkitAudio.Cue.ONI_FULL).label, "Chime sounds & previews");
                link("Edit fish prices", 116, PRICES_PAGE, "Fish (/pw)");
            }
            if (inSub("Chime sounds & previews")) {
                dropdown("Two away sound", 16, () -> tk.audioChoice(ToolkitAudio.Cue.ONI_TWO).label, a -> openAudioSamples(a, ToolkitAudio.Cue.ONI_TWO));
                dropdown("One away sound", 40, () -> tk.audioChoice(ToolkitAudio.Cue.ONI_ONE).label, a -> openAudioSamples(a, ToolkitAudio.Cue.ONI_ONE));
                dropdown("Full energy sound", 64, () -> tk.audioChoice(ToolkitAudio.Cue.ONI_FULL).label, a -> openAudioSamples(a, ToolkitAudio.Cue.ONI_FULL));
                pair(() -> "Preview two away", () -> f.previewOniCue(FishingSignals.OniCue.TWO_AWAY), () -> "Preview one away", () -> f.previewOniCue(FishingSignals.OniCue.ONE_AWAY), 92);
                button("Preview full energy", 116, () -> f.previewOniCue(FishingSignals.OniCue.FULL));
            }
        }
    }

    private void boosters() {
        var tk = ToolkitConfig.get();
        if (topic("Timers & alerts", 0)) {
            if (inMain()) {
                toggleCell("Money timer", 16, 0, () -> tk.boosterHud, () -> tk.boosterHud = !tk.boosterHud);
                toggleCell("XP timer", 16, 1, () -> tk.xpBoosterHud, () -> tk.xpBoosterHud = !tk.xpBoosterHud);
                if (searchTopic == null) {
                    addPanel(40, 34);
                    cardText(() -> timerStatus(BoosterTimers.Type.MONEY), 46, ToolkitTheme.palette().moneyText(), 1, 8);
                    cardText(() -> timerStatus(BoosterTimers.Type.XP), 59, ToolkitTheme.palette().xpText(), 1, 8);
                }
                toggle("5-second reminder", "Soft highlight when a visible timer is ending.", 80, () -> tk.boosterReminder, () -> tk.boosterReminder = !tk.boosterReminder);
                drill("Appearance & style", 114, () -> tk.boosterHudStyle.label, "Appearance & style");
                int alertCount = (tk.moneyVisualAlert ? 1 : 0) + (tk.xpVisualAlert ? 1 : 0) + (tk.boosterExpiringAlert ? 1 : 0) + (tk.expiringFlash ? 1 : 0);
                drill("Banners & flashes", 138, () -> alertCount + " active", "Banners & flashes");
            }
            if (inSub("Appearance & style")) {
                toggle("Show timer icons", 16, () -> tk.boosterShowIcons, () -> tk.boosterShowIcons = !tk.boosterShowIcons);
                dropdown("Booster timer style", 40, () -> tk.boosterHudStyle.label, a -> openDropdown(a, List.of(BoosterTimerHud.Style.values()), tk.boosterHudStyle, s -> s.label, s -> tk.boosterHudStyle = s));
                styleGrid(68, 60, 50, List.of(BoosterTimerHud.Style.CARD, BoosterTimerHud.Style.CLEAN, BoosterTimerHud.Style.COMPACT, BoosterTimerHud.Style.PILL),
                    BoosterTimerHud.Style.CLASSIC, s -> s.label, s -> s.description, s -> tk.boosterHudStyle == s, s -> { tk.boosterHudStyle = s; tk.save(); },
                    (st, g, mc, x, y, w, h) -> BoosterTimerHud.renderStylePreview(g, mc, st, x, y, w, h, tk.boosterShowIcons));
            }
            if (inSub("Banners & flashes")) {
                toggle("Money alert", 16, () -> tk.moneyVisualAlert, () -> tk.moneyVisualAlert = !tk.moneyVisualAlert);
                toggle("XP alert", 40, () -> tk.xpVisualAlert, () -> tk.xpVisualAlert = !tk.xpVisualAlert);
                toggle("Ending banner", 64, () -> tk.boosterExpiringAlert, () -> tk.boosterExpiringAlert = !tk.boosterExpiringAlert);
                toggle("Ending screen flash", 88, () -> tk.expiringFlash, () -> tk.expiringFlash = !tk.expiringFlash);
                pair(() -> "Preview money", VisualAlertOverlay::previewMoneyAlert, () -> "Preview XP", VisualAlertOverlay::previewXpAlert, 116);
                button("Preview ending", 140, VisualAlertOverlay::previewExpiringAlert);
            }
        }
        if (topic("Coconuts", 0)) {
            if (inMain()) {
                toggleCell("Coconut sound", 16, 0, () -> tk.coconutSoundEnabled, () -> tk.coconutSoundEnabled = !tk.coconutSoundEnabled);
                toggleCell("Coconut banner", 16, 1, () -> tk.coconutVisualAlert, () -> tk.coconutVisualAlert = !tk.coconutVisualAlert);
                toggle("Coconut screen flash", 40, () -> tk.coconutFlash, () -> tk.coconutFlash = !tk.coconutFlash);
                thresholdField(66);
                hintFor("Minimum boost (%)", () -> "0 = every money boost", 86);
                drill("Sound & previews", 104, () -> tk.audioChoice(ToolkitAudio.Cue.COCONUT).label, "Sound & previews");
            }
            if (inSub("Sound & previews")) {
                dropdown("Coconut alert sound", 16, () -> tk.audioChoice(ToolkitAudio.Cue.COCONUT).label, a -> openAudioSamples(a, ToolkitAudio.Cue.COCONUT));
                pair(() -> "Preview sound", CoconutNotifier::preview, () -> "Preview coconut", VisualAlertOverlay::previewCoconutAlert, 44);
            }
        }
        if (topic("History", 0)) boosterHistory();
    }

    private void hudOverlays() {
        var cfg = ToolkitConfig.get();
        if (topic("All HUDs", 0)) {
            int half = (layout.bodyWidth() - 8) / 2;
            int editTop = settingTop("Edit HUD positions", 16, 20);
            if (editTop >= 0) addAction(() -> "Edit HUD positions", editTop, 0, searchTopic == null ? half : layout.bodyWidth(), () -> go(5));
            int resetTop = settingTop("Reset HUD positions", 16, 20);
            if (resetTop >= 0) addAction(() -> System.currentTimeMillis() < hudResetConfirmUntil ? "Confirm reset" : "Reset HUD positions", resetTop, searchTopic == null ? half + 8 : 0, searchTopic == null ? layout.bodyWidth() - 8 - half : layout.bodyWidth(), () -> {
                long now = System.currentTimeMillis();
                if (now < hudResetConfirmUntil) { resetHudPositions(); hudResetConfirmUntil = 0; } else hudResetConfirmUntil = now + 3000L;
            });
            toggleCell("Money timer", 44, 0, () -> cfg.boosterHud, () -> cfg.boosterHud = !cfg.boosterHud);
            toggleCell("XP timer", 44, 1, () -> cfg.xpBoosterHud, () -> cfg.xpBoosterHud = !cfg.xpBoosterHud);
            toggleCell("Crop earnings", 68, 0, () -> cfg.cropEarningsHud, () -> cfg.cropEarningsHud = !cfg.cropEarningsHud);
            toggleCell("Fishing earnings", 68, 1, () -> cfg.fishEarningsHud, () -> cfg.fishEarningsHud = !cfg.fishEarningsHud);
            toggleCell("XP per hour", 92, 0, () -> cfg.xpEarningsHud, () -> cfg.xpEarningsHud = !cfg.xpEarningsHud);
            toggleCell("Harvest / hour", 92, 1, () -> cfg.cropHarvestHud, () -> cfg.cropHarvestHud = !cfg.cropHarvestHud);
            toggleCell("Bone Leggings", 116, 0, () -> cfg.boneLeggingsHud, () -> cfg.boneLeggingsHud = !cfg.boneLeggingsHud);
            toggleCell("Treasure chest timer", 116, 1, () -> cfg.treasureChestHud, () -> cfg.treasureChestHud = !cfg.treasureChestHud);
            toggleCell("Voice & music status", 140, 0, () -> cfg.voiceMusicHud, () -> cfg.voiceMusicHud = !cfg.voiceMusicHud);
            toggleCell("Rate test info", 140, 1, () -> cfg.rateTestHud, () -> cfg.rateTestHud = !cfg.rateTestHud);
            toggleCell("Potion icons", 164, 0, () -> cfg.showStatusEffects, () -> cfg.showStatusEffects = !cfg.showStatusEffects);
            if (searchTopic == null) {
                sectionHeading("Customize HUD styles", 194);
                drill("Earnings HUD", 210, () -> cfg.earningsHudStyle.label + " · " + cfg.earningsHudSize + "%", () -> openTarget(4, "Earnings & Voice", "Earnings appearance"));
                drill("Booster timers", 234, () -> cfg.boosterHudStyle.label, () -> openTarget(1, "Timers & alerts", "Appearance & style"));
                drill("Rune cooldowns", 258, () -> cfg.runeCooldownHudStyle.label + " · " + cfg.runeCooldownHudSize + "%", () -> openTarget(4, "Runes & Gear", "Rune appearance"));
                drill("Treasure chests", 282, () -> cfg.treasureHudStyle.label, () -> openTarget(4, "Treasure", "Appearance & timing"));
                drill("Bone Leggings", 306, () -> BoneLeggingsTracker.styleName(cfg.boneLeggingsHudStyle), () -> openTarget(4, "Runes & Gear", "Bone Leggings style"));
            }
        }
        if (topic("Earnings & Voice", 0)) {
            if (inMain()) {
                toggleCell("Crop earnings", 16, 0, () -> cfg.cropEarningsHud, () -> cfg.cropEarningsHud = !cfg.cropEarningsHud);
                toggleCell("Fishing earnings", 16, 1, () -> cfg.fishEarningsHud, () -> cfg.fishEarningsHud = !cfg.fishEarningsHud);
                toggleCell("XP per hour", 40, 0, () -> cfg.xpEarningsHud, () -> cfg.xpEarningsHud = !cfg.xpEarningsHud);
                toggleCell("Harvest / hour", 40, 1, () -> cfg.cropHarvestHud, () -> cfg.cropHarvestHud = !cfg.cropHarvestHud);
                drill("Earnings appearance", 66, () -> cfg.earningsHudStyle.label + " · " + cfg.earningsHudSize + "%", "Earnings appearance");
                sectionHeading("Voice & music", 98);
                toggle("Voice & music status", "Shows source switches, mute state and input warnings.", 114, () -> cfg.voiceMusicHud, () -> cfg.voiceMusicHud = !cfg.voiceMusicHud);
                if (searchTopic == null) {
                    addPanel(148, 52);
                    cardText(() -> "Use Sonar Stream as the voice microphone for music.", 154, ToolkitTheme.palette().text(), 1, 8);
                    cardText(() -> "Voice-chat mute stops every source · Sonar selects music/mic.", 168, ToolkitTheme.palette().muted(), 1, 8);
                    cardText(() -> "Status shows routing; it does not confirm audio delivery.", 182, ToolkitTheme.palette().muted(), 1, 8);
                }
                button("Edit HUD positions", 206, () -> go(5));
            }
            if (inSub("Earnings appearance")) {
                toggle("Show stat icons", 16, () -> cfg.earningsShowIcons, () -> cfg.earningsShowIcons = !cfg.earningsShowIcons);
                dropdown("Earnings HUD style", 40, () -> cfg.earningsHudStyle.label, a -> openDropdown(a, List.of(EarningsHud.Style.values()), cfg.earningsHudStyle, s -> s.label, s -> cfg.earningsHudStyle = s));
                int next = styleGrid(68, 60, 50, List.of(EarningsHud.Style.CLEAN, EarningsHud.Style.PANEL, EarningsHud.Style.COMPACT, EarningsHud.Style.HORIZONTAL),
                    EarningsHud.Style.CLASSIC, s -> s.label, s -> s.description, s -> cfg.earningsHudStyle == s, s -> { cfg.earningsHudStyle = s; cfg.save(); },
                    (st, g, mc, x, y, w, h) -> EarningsHud.renderStylePreview(g, mc, st, x, y, w, h, cfg.earningsShowIcons));
                dropdown("Earnings HUD size", next, () -> cfg.earningsHudSize + "%", a -> openDropdown(a, EarningsHud.SIZES, cfg.earningsHudSize, sz -> sz + "%", sz -> cfg.earningsHudSize = sz));
                button("Move earnings HUD", next + 24, () -> { go(5); selectedHudId = 2; });
            }
        }
        if (topic("Runes & Gear", 0)) {
            if (inMain()) {
                toggle("Show rune cooldowns", 16, () -> cfg.runeCooldownHudVisible, () -> cfg.runeCooldownHudVisible = !cfg.runeCooldownHudVisible);
                drill("Rune appearance", 42, () -> cfg.runeCooldownHudStyle.label + " · " + cfg.runeCooldownHudSize + "%", "Rune appearance");
                int soundsOn = (cfg.soulmateCooldownSound ? 1 : 0) + (cfg.shuffleDeckCooldownSound ? 1 : 0) + (cfg.otherSeasonalCooldownSounds ? 1 : 0);
                drill("Cooldown sounds", 66, () -> soundsOn == 0 ? "Off" : soundsOn + " active", "Cooldown sounds");
                sectionHeading("Bone Leggings", 98);
                toggleCell("HUD overlay", 114, 0, () -> cfg.boneLeggingsHud, () -> cfg.boneLeggingsHud = !cfg.boneLeggingsHud);
                toggleCell("Audio chime alert", 114, 1, () -> cfg.boneLeggingsSpeedAlert, () -> cfg.boneLeggingsSpeedAlert = !cfg.boneLeggingsSpeedAlert);
                drill("Bone Leggings style", 140, () -> BoneLeggingsTracker.styleName(cfg.boneLeggingsHudStyle), "Bone Leggings style");
            }
            if (inSub("Rune appearance")) {
                toggle("Show tool icons", 16, () -> cfg.runeCooldownShowIcons, () -> cfg.runeCooldownShowIcons = !cfg.runeCooldownShowIcons);
                dropdown("Rune cooldown display", 40, () -> cfg.runeCooldownHudStyle.label, a -> openDropdown(a, List.of(RuneCooldownHud.Style.values()), cfg.runeCooldownHudStyle, s -> s.label, s -> cfg.runeCooldownHudStyle = s));
                int next = styleGrid(68, 60, 50, List.of(RuneCooldownHud.Style.PANEL, RuneCooldownHud.Style.INLINE, RuneCooldownHud.Style.COMPACT, RuneCooldownHud.Style.DETAILED, RuneCooldownHud.Style.BADGES, RuneCooldownHud.Style.MINIMAL),
                    RuneCooldownHud.Style.SERVER, s -> s.label, s -> s.description, s -> cfg.runeCooldownHudStyle == s, s -> { cfg.runeCooldownHudStyle = s; cfg.save(); },
                    (st, g, mc, x, y, w, h) -> RuneCooldownHud.renderStylePreview(g, mc, st, x, y, w, h, cfg.runeCooldownShowIcons));
                dropdown("Rune cooldown size", next, () -> cfg.runeCooldownHudSize + "%", a -> openDropdown(a, RuneCooldownHud.SIZES, cfg.runeCooldownHudSize, sz -> sz + "%", sz -> {
                    cfg.runeCooldownHudSize = sz; if (!cfg.runeCooldownHudStyle.isCustom()) cfg.runeCooldownHudStyle = RuneCooldownHud.Style.COMPACT;
                }));
                button("Move rune cooldowns", next + 24, () -> { go(5); selectedHudId = RUNE_HUD_ID; });
            }
            if (inSub("Cooldown sounds")) {
                toggle("Soulmate", "Play a sound when the ability is ready again.", 16, () -> cfg.soulmateCooldownSound, () -> cfg.soulmateCooldownSound = !cfg.soulmateCooldownSound);
                toggle("Shuffle Deck", 48, () -> cfg.shuffleDeckCooldownSound, () -> cfg.shuffleDeckCooldownSound = !cfg.shuffleDeckCooldownSound);
                toggle("Other seasonal abilities", 72, () -> cfg.otherSeasonalCooldownSounds, () -> cfg.otherSeasonalCooldownSounds = !cfg.otherSeasonalCooldownSounds);
                dropdown("Cooldown sound", 100, () -> cfg.audioChoice(ToolkitAudio.Cue.SEASONAL_COOLDOWN).label, a -> openAudioSamples(a, ToolkitAudio.Cue.SEASONAL_COOLDOWN));
                button("Preview cooldown sound", 124, () -> ToolkitAudio.preview(ToolkitAudio.Cue.SEASONAL_COOLDOWN));
            }
            if (inSub("Bone Leggings style")) {
                toggle("Always visible", 16, () -> cfg.boneLeggingsAlwaysVisible, () -> cfg.boneLeggingsAlwaysVisible = !cfg.boneLeggingsAlwaysVisible);
                setting("Display style", 40, () -> BoneLeggingsTracker.styleName(cfg.boneLeggingsHudStyle), () -> cfg.boneLeggingsHudStyle = (cfg.boneLeggingsHudStyle + 1) % 4);
                toggle("Subtle background", 64, () -> cfg.boneLeggingsBackground, () -> cfg.boneLeggingsBackground = !cfg.boneLeggingsBackground);
                hintFor("Subtle background", () -> "Uses Minecraft's Speed / Regen effect icons.", 86);
                dropdown("Speed chime sound", 102, () -> cfg.audioChoice(ToolkitAudio.Cue.SPEED).label, a -> openAudioSamples(a, ToolkitAudio.Cue.SPEED));
                button("Reposition HUD overlay", 128, () -> go(5));
            }
        }
        if (topic("Treasure", 0)) {
            if (inMain()) {
                toggle("Treasure chest timer", "Open the treasure menu to sync the countdown.", 16, () -> cfg.treasureChestHud, () -> cfg.treasureChestHud = !cfg.treasureChestHud);
                toggle("Only show last 30 seconds", 48, () -> cfg.treasureLastThirtySeconds, () -> cfg.treasureLastThirtySeconds = !cfg.treasureLastThirtySeconds);
                toggle("Show discovered chests", 72, () -> cfg.treasureShowChests, () -> cfg.treasureShowChests = !cfg.treasureShowChests);
                toggle("Reward pool estimates", 96, () -> cfg.treasureInferOpens, () -> cfg.treasureInferOpens = !cfg.treasureInferOpens);
                drill("Appearance & timing", 124, () -> cfg.treasureHudStyle.label + " · " + Math.round(cfg.treasureScale * 100) + "%", "Appearance & timing");
            }
            if (inSub("Appearance & timing")) {
                toggle("Show treasure icons", 16, () -> cfg.treasureShowIcons, () -> cfg.treasureShowIcons = !cfg.treasureShowIcons);
                dropdown("Treasure HUD style", 40, () -> cfg.treasureHudStyle.label, a -> openDropdown(a, List.of(TreasureChestTracker.Style.values()), cfg.treasureHudStyle, s -> s.label, s -> cfg.treasureHudStyle = s));
                int next = styleGrid(68, 60, 50, List.of(TreasureChestTracker.Style.CARD, TreasureChestTracker.Style.CLEAN, TreasureChestTracker.Style.COMPACT, TreasureChestTracker.Style.MINIMAL),
                    TreasureChestTracker.Style.CLASSIC, s -> s.label, s -> s.description, s -> cfg.treasureHudStyle == s, s -> { cfg.treasureHudStyle = s; cfg.save(); },
                    (st, g, mc, x, y, w, h) -> TreasureChestTracker.renderStylePreview(g, mc, st, x, y, w, h, cfg.treasureShowIcons));
                toggle("Treasure background", next, () -> cfg.treasureBackground, () -> cfg.treasureBackground = !cfg.treasureBackground);
                setting("Chest details duration", next + 24, () -> cfg.treasureDetailsSeconds + "s", () -> cfg.treasureDetailsSeconds = cfg.treasureDetailsSeconds >= 300 ? 30 : cfg.treasureDetailsSeconds + 30);
                setting("Treasure HUD scale", next + 48, () -> Math.round(cfg.treasureScale * 100) + "%", () -> cfg.treasureScale = cfg.treasureScale >= 1.5 ? .6 : Math.min(1.5, Math.round((cfg.treasureScale + .1) * 10) / 10.0));
                if (searchTopic == null) {
                    addPanel(next + 76, 48);
                    cardText(() -> "Later two-hour cycles are marked as estimates.", next + 82, ToolkitTheme.palette().muted(), 1, 8);
                    cardText(() -> "0–1 opens: zero confirmed, one possible · online only.", next + 96, ToolkitTheme.palette().muted(), 1, 8);
                    cardText(() -> "Unassigned rewards may belong to unseen chests.", next + 110, ToolkitTheme.palette().muted(), 1, 8);
                }
            }
        }
    }

    private void utilities() {
        var cfg = ToolkitConfig.get(); var opts = Minecraft.getInstance().options;
        if (topic("Keybinds", 0)) {
            setting("Menu key", 16, () -> ToolkitMod.menuKey.getTranslatedKeyMessage().getString(), () -> bindingTarget = 1);
            setting("Blackout toggle key", 40, () -> ToolkitMod.blackoutKey.getTranslatedKeyMessage().getString(), () -> bindingTarget = 2);
            setting("Sell all key", 64, () -> ToolkitMod.sellAllKey.getTranslatedKeyMessage().getString(), () -> bindingTarget = 3);
            setting("Fullbright key", 88, () -> ToolkitMod.fullBrightKey.getTranslatedKeyMessage().getString(), () -> bindingTarget = 4);
            setting("Chest scan & details key", 112, () -> ToolkitMod.earningsDetailsKey.getTranslatedKeyMessage().getString(), () -> bindingTarget = 5);
            if (searchTopic == null) {
                addPanel(140, 34);
                cardText(() -> "Hold Tab over an item to pin its tooltip · Ctrl+C copies.", 146, ToolkitTheme.palette().text(), 1, 8);
                cardText(() -> "Hold Shift with Ctrl+C to copy plain text.", 159, ToolkitTheme.palette().muted(), 1, 8);
            }
        }
        if (topic("Display & AFK", 0)) {
            toggle("Fullbright", "Full brightness across caves and dimensions.", 16, () -> cfg.fullBright, () -> cfg.fullBright = !cfg.fullBright);
            toggle("Potion icons", 48, () -> cfg.showStatusEffects, () -> cfg.showStatusEffects = !cfg.showStatusEffects);
            button("Turn blackout on", 74, () -> { persist(); BlackoutManager.setActive(true); onClose(); });
            slider("Opacity", 100, cfg.blackoutOpacity, 1, v -> cfg.blackoutOpacity = v);
            toggle("Wake hint", 126, () -> cfg.blackoutHint, () -> cfg.blackoutHint = !cfg.blackoutHint);
            toggle("Overlay chat", 150, () -> cfg.blackoutChatOverlay, () -> cfg.blackoutChatOverlay = !cfg.blackoutChatOverlay);
            link("Keyboard shortcuts", 178, 6, "Keybinds");
            label("Dim the game while keeping audio active.", 206);
            if (searchTopic != null) toggle("Light mode", 228, () -> cfg.lightMode, () -> { cfg.lightMode = !cfg.lightMode; cfg.save(); rebuildWidgets(); });
        }
        if (topic("Chat & Sounds", 0)) {
            if (inMain()) {
                toggle("Chat selection", "Drag to select · Ctrl+C / Cmd+C to copy", 16, () -> cfg.chatEnabled, () -> cfg.chatEnabled = !cfg.chatEnabled);
                toggle("Select word", "Double-click selects a word; triple-click selects a line.", 48, () -> cfg.wordSelect, () -> cfg.wordSelect = !cfg.wordSelect);
                drill("Chat appearance", 80, () -> cfg.highlightName() + " · " + Math.round(opts.chatScale().get() * 100) + "%", "Chat appearance");
                sectionHeading("Auction & sounds", 112);
                toggle("Sale alert", 128, () -> cfg.ahSoundEnabled, () -> cfg.ahSoundEnabled = !cfg.ahSoundEnabled);
                slider("Volume", 152, cfg.ahSoundVolume, 1, v -> cfg.ahSoundVolume = v);
                drill("Sound Library & alerts", 180, () -> cfg.audioChoice(ToolkitAudio.Cue.AUCTION).label, "Sound Library & alerts");
            }
            if (inSub("Chat appearance")) {
                setting("Highlight color", 16, cfg::highlightName, cfg::cycleHighlight);
                slider("Highlight strength", 40, (cfg.highlightOpacity - .1) / .7, 1, v -> cfg.highlightOpacity = .1 + v * .7);
                slider("Chat size", 66, opts.chatScale().get(), 1, v -> { opts.chatScale().set(Math.max(.1, v)); opts.save(); });
                slider("Chat width", 92, opts.chatWidth().get(), 1, v -> { opts.chatWidth().set(v); opts.save(); });
                slider("Chat opacity", 118, opts.chatOpacity().get(), 1, v -> { opts.chatOpacity().set(v); opts.save(); });
                label("Hold Tab over an item to pin its tooltip and copy with Ctrl+C.", 148);
            }
            if (inSub("Sound Library & alerts")) {
                var cue = ToolkitAudio.Cue.AUCTION;
                dropdown("Auction sound", 16, () -> cfg.audioChoice(cue).label, a -> openAudioSamples(a, cue));
                button("Preview sale sound", 40, AhSaleNotifier::playPreviewSound);
                slider("Sound amplification", 66, cfg.ahSoundGain, 3, v -> cfg.ahSoundGain = v);
                sectionHeading("Sound Library", 98);
                dropdown("Alert event", 114, () -> audioCue.label, a -> openDropdown(a, List.of(ToolkitAudio.Cue.values()), audioCue, c -> c.label, c -> audioCue = c));
                dropdown("Alert sound", 138, () -> audioCue == ToolkitAudio.Cue.BITE ? ToolkitMod.FISHING.settings().biteSound.label : cfg.audioChoice(audioCue).label,
                    a -> { if (audioCue == ToolkitAudio.Cue.BITE) openBiteSounds(a); else openAudioSamples(a, audioCue); });
                button("Preview alert sound", 164, () -> ToolkitAudio.preview(audioCue));
                hintFor("Preview alert sound", () -> "Previews use your current volume settings.", 188);
            }
        }
        if (topic("Updates", 0)) {
            dropdown("Auto-join", 16, () -> { var cur = StartupJoin.Destination.fromAddress(cfg.startupServer); return cur == null ? "Custom server" : cur.label; },
                a -> openDropdown(a, List.of(StartupJoin.Destination.values()), StartupJoin.Destination.fromAddress(cfg.startupServer), c -> c.label, c -> cfg.startupServer = c.address));
            toggle("Auto-download resource pack", "Accept packs when auto-joining Complex.", 44, () -> cfg.startupServerPacks, () -> cfg.startupServerPacks = !cfg.startupServerPacks);
            hintFor("Auto-download resource pack", () -> "Applies the next time Minecraft starts.", 78);
            if (searchTopic == null) {
                addPanel(94, 34);
                cardText(() -> "Mod version: v" + UpdateManager.getCurrentVersion(), 100, ToolkitTheme.palette().text(), 1, 8);
                cardText(ToolkitScreen::updateStatusText, 113, ToolkitTheme.palette().muted(), 1, 8);
            }
            int ct = settingTop("Check for updates", 134, 20);
            if (ct >= 0) {
                var btn = addAction(ToolkitScreen::updateButtonText, ct, 0, layout.bodyWidth(), () -> {
                    var st = UpdateManager.getState();
                    if (st == UpdateManager.State.UPDATE_AVAILABLE) UpdateManager.triggerUpdateFromCommand();
                    else if (st == UpdateManager.State.READY_RESTART) { UpdateManager.triggerUpdateFromCommand(); onClose(); }
                    else if (st != UpdateManager.State.CHECKING && st != UpdateManager.State.DOWNLOADING) UpdateManager.checkForUpdatesAsync();
                }, UpdateManager.isUpdateAvailable());
                labels.add(new Label(() -> { var st = UpdateManager.getState(); btn.active = st != UpdateManager.State.CHECKING && st != UpdateManager.State.DOWNLOADING; return ""; }, ct, 0, 1));
            }
        }
    }

    private void stats() {
        if (topic("Item stats", 0)) statsItems();
        if (topic("Rate tests", 0)) rateTests();
        if (topic("XP & Mining", 0)) {
            var tk = ToolkitConfig.get();
            toggle("XP per hour HUD", "Appears while you collect XP.", 16, () -> tk.xpEarningsHud, () -> tk.xpEarningsHud = !tk.xpEarningsHud);
            toggle("Include XP boosters", 48, () -> tk.xpIncludesBoosters, () -> tk.xpIncludesBoosters = !tk.xpIncludesBoosters);
            if (searchTopic == null) { addPanel(74, 22); cardText(XpTracker::averageLabel, 81, ToolkitTheme.palette().xpText(), 1, 8); }
            button("Measure XP: Rate tests", 104, () -> { tk.rateTestXp = true; openTopic("Rate tests"); });
        }
    }

    private void haul() {
        if (!topic("Current Haul", 0)) return;
        var cfg = ToolkitConfig.get();
        if (inSub("Sell bonuses")) {
            int top = 16;
            if (searchTopic != null) { button("Sell bonuses", 16, () -> openTarget(HAUL_PAGE, null, "Sell bonuses")); return; }
            for (var bonus : CurrentHaul.SellBonus.values()) {
                toggle(bonus.label, top, () -> cfg.haulSellBonusEnabled(bonus), () -> { cfg.setHaulSellBonus(bonus, !cfg.haulSellBonusEnabled(bonus)); refreshBody(); });
                top += 24;
            }
            return;
        }
        if (inSub("Overlay style")) {
            toggle("Show overlay icons", 16, () -> cfg.haulOverlayShowIcons, () -> cfg.haulOverlayShowIcons = !cfg.haulOverlayShowIcons);
            dropdown("Chest overlay style", 40, () -> cfg.haulOverlayStyle.label, a -> openDropdown(a, List.of(ChestHaul.Style.values()), cfg.haulOverlayStyle, s -> s.label, s -> cfg.haulOverlayStyle = s));
            styleGrid(68, 68, 56, List.of(ChestHaul.Style.CARD, ChestHaul.Style.CLEAN, ChestHaul.Style.STRIPS, ChestHaul.Style.THEMED),
                ChestHaul.Style.CLASSIC, s -> s.label, s -> s.description, s -> cfg.haulOverlayStyle == s, s -> { cfg.haulOverlayStyle = s; cfg.save(); },
                (st, g, mc, x, y, w, h) -> ChestHaul.renderStylePreview(g, mc, st, x, y, w, h, cfg.haulOverlayShowIcons));
            return;
        }
        if (searchTopic != null) { button("Open Current Haul", 16, () -> go(HAUL_PAGE)); return; }
        var haul = CurrentHaul.get(); var total = haul.totals(); haulMarket = FishMarketPrices.INSTANCE.state();
        var value = total.value(cfg); var colors = ToolkitTheme.palette();
        int top = 16;
        if (confirmingHaulReset) {
            label("Reset all saved scans?", top);
            pair(() -> "Confirm reset", () -> { haul.reset(); confirmingHaulReset = false; scroll = 0; refreshBody(); }, () -> "Cancel", () -> { confirmingHaulReset = false; refreshBody(); }, top + 12);
            top += 39;
        }
        if (total.fish() > 0) {
            var players = total.playerShops(cfg, haulMarket); var sale = CurrentHaul.estimateSell(value, players, cfg);
            int pTop = top;
            top = haulFishRows(total.breakdown(cfg), top + 2, colors) + (layout.compact() ? 1 : 4);
            String ps = value.partial() ? " · partial" : "";
            addHaulAmount(top, "Base /sell" + ps, CompactMoney.display(value.igm()) + " IGM", colors.muted(), colors.text()); top += HAUL_ROW_STEP;
            addHaulAmount(top, "/sell with bonuses (" + sale.percent() + "%)" + ps, CompactMoney.display(sale.gross()) + " IGM", colors.text(), colors.accent()); top += HAUL_ROW_STEP;
            String st = players.unpricedFish() == total.fish() ? "Price missing" : CompactMoney.display(players.igm()) + " IGM" + (players.partial() ? "" : " · " + players.gcOffer(cfg.prices));
            addHaulAmount(top, players.partial() ? "Player shops · partial" : "Player shops (best)", st, colors.text(), colors.accent()); top += 14;
            addPanel(pTop, top - pTop); top += 6;
            int profTop = top; top += 2;
            double prof = sale.boosterProfit(); boolean complete = !value.partial() && !players.partial();
            String verdict = !complete ? "Prices missing" : prof > 0 ? "Worth it" : prof < 0 ? "Skip booster" : "Break even";
            addHaulAmount(top, "Booster profit", complete ? (prof > 0 ? "+" : "") + CompactMoney.display(prof) + " IGM" : "—", colors.text(), complete ? (prof > 0 ? colors.moneyText() : prof < 0 ? colors.error() : colors.text()) : colors.text()); top += HAUL_ROW_STEP;
            addHaulAmount(top, verdict, "Cost " + CurrentHaul.SELL_BOOSTER_GC + " GC · " + CompactMoney.display(sale.boosterCost()) + " IGM", complete ? (prof > 0 ? colors.moneyText() : prof < 0 ? colors.error() : colors.muted()) : colors.muted(), colors.muted()); top += 15;
            addPanel(profTop, top - profTop); top += 7;
        } else top = emptyCard(top, "No fish scanned yet.", "Scans calculate /sell bonuses and player-shop profit.");

        int bonusPct = 100 + Arrays.stream(CurrentHaul.SellBonus.values()).filter(cfg::haulSellBonusEnabled).mapToInt(b -> b.percent).sum();
        drill("Sell bonuses", top, () -> bonusPct + "%", "Sell bonuses"); top += 24;
        drill("Overlay style", top, () -> cfg.haulOverlayStyle.label, "Overlay style"); top += 24;
        link("Edit fish prices", top, PRICES_PAGE, "Fish (/sell)"); top += 26;

        var entries = haul.entries();
        if (!entries.isEmpty()) { label("Saved scans · " + entries.size(), top); top += 14; }
        if (value.unpricedFish() > 0) { label(value.unpricedFish() + " fish missing /sell values", top); top += 12; }
        if (value.unknownBoxes() > 0) { label(value.unknownBoxes() + " shulker" + (value.unknownBoxes() == 1 ? "" : "s") + " without data", top); top += 12; }
        if (!haul.error().isEmpty()) { label(haul::error, top, colors.error(), 1); top += 14; }
        var key = ToolkitMod.earningsDetailsKey;
        label(key.isUnbound() ? "Set the Chest scan & details key in Keybinds." : "Hold " + key.getTranslatedKeyMessage().getString() + " in an open chest to add it.", top); top += 16;
        for (var entry : entries.reversed()) {
            int rel = top - topicOffset; addPanel(top, 29);
            String name = ToolkitTheme.clipText(font, Component.literal(entry.name()), Math.max(0, layout.bodyWidth() - 36));
            labels.add(new Label(() -> name, rel + 5, colors.text(), 1, 8));
            var ev = entry.contents().value(cfg);
            String meta = String.format(Locale.ROOT, "%,d fish · %s IGM%s · %s", entry.contents().fish(), CompactMoney.display(ev.igm()), ev.partial() ? " (partial)" : "", entry.time());
            labels.add(new Label(() -> meta, rel + 16, colors.muted(), 1, 8));
            var rm = addRenderableWidget(ToolkitButton.closeAction("Remove scan #" + entry.id(), b -> { haul.remove(entry.id()); refreshBody(); }, layout.bodyX() + layout.bodyWidth() - 21, layout.bodyY(), 18));
            rm.setTooltip(Tooltip.create(Component.literal("Remove " + entry.name())));
            controls.add(new Control(rm, rel + 1, 18)); top += 34;
        }
    }

    private void prices() {
        var cfg = ToolkitConfig.get(); var ps = cfg.prices;
        if (topic("Farming & GC", 0)) {
            int gcTop = settingTop("1 GC in IGM", 16, 24);
            if (gcTop >= 0) priceField("1 GC in IGM", gcTop, () -> CompactMoney.price(ps.cashPerGc()), ps::setCashPerGc, true, null);
            label("Amounts accept K, M and B. Enter 0 to clear an item price.", 40);
            priceRow("Realm crops", PriceSettings.Item.REALM_CROPS, 58, () -> cfg.realmMoneyPerMillionCrops, v -> cfg.realmMoneyPerMillionCrops = v);
            priceRow("Gold shard", PriceSettings.Item.GOLD_SHARD, 84, () -> cfg.goldShardPrice, v -> cfg.goldShardPrice = v);
            priceRow("Vote Key", PriceSettings.Item.VOTE_KEY, 110, () -> cfg.voteKeyPrice, v -> cfg.voteKeyPrice = v);
        }
        if (topic("Fish (/pw)", 0)) {
            dropdown("Fish estimate source", 16, () -> cfg.fishSaleSource.label, a -> openDropdown(a, List.of(ToolkitConfig.FishSaleSource.values()), cfg.fishSaleSource, s -> s.label, s -> cfg.fishSaleSource = s));
            label(() -> "Weighted value / fish: " + BoosterStatsManager.formatMoney(ToolkitMod.FISHING.settings().averageFishPrice()), 40, ToolkitTheme.palette().muted(), 1);
            label("Cod and salmon rates cover raw and cooked fish.", 54);
            toggle("Use Fish Market prices", 68, () -> cfg.liveFishPrices, () -> { cfg.liveFishPrices = !cfg.liveFishPrices; if (cfg.liveFishPrices) FishMarketPrices.INSTANCE.refresh(true); clearBody(); buildBody(); });
            int y = cfg.liveFishPrices ? 106 : 94, sp = cfg.liveFishPrices ? 28 : 24;
            if (cfg.liveFishPrices) hintFor("Use Fish Market prices", ToolkitScreen::fishMarketStatus, 92);
            fishPriceRow("Cod · 60%", PriceSettings.Item.COD, y, () -> cfg.codPrice, v -> cfg.codPrice = v);
            fishPriceRow("Salmon · 25%", PriceSettings.Item.SALMON, y + sp, () -> cfg.salmonPrice, v -> cfg.salmonPrice = v);
            fishPriceRow("Pufferfish · 13%", PriceSettings.Item.PUFFERFISH, y + 2 * sp, () -> cfg.pufferPrice, v -> cfg.pufferPrice = v);
            fishPriceRow("Tropical fish · 2%", PriceSettings.Item.TROPICAL_FISH, y + 3 * sp, () -> cfg.tropicalPrice, v -> cfg.tropicalPrice = v);
        }
        if (topic("Fish (/sell)", 0)) {
            toggle("Use current shop prices", 16, () -> cfg.useLiveShopPrices, () -> { cfg.useLiveShopPrices = !cfg.useLiveShopPrices; clearBody(); buildBody(); });
            toggle("Daily fish price refresh", "Updates while idle with the shop hidden.", 42, () -> cfg.dailyFishShopRefresh, () -> cfg.dailyFishShopRefresh = !cfg.dailyFishShopRefresh);
            int st = settingTop("Open Fish Shop", 74, 20);
            if (st >= 0) {
                var shop = addAction(() -> "Open Fish Shop", st, 0, layout.bodyWidth() / 2, () -> ShopFishTracker.openList(Minecraft.getInstance()));
                shop.active = ShopFishTracker.available(Minecraft.getInstance());
                shop.setTooltip(Tooltip.create(Component.literal(shop.active ? "Open /shop 5 and read all fish prices" : "Join Complex Skyblock to open /shop 5")));
            }
            ShopFishPrices[] order = {ShopFishPrices.COD, ShopFishPrices.SALMON, ShopFishPrices.PUFFERFISH, ShopFishPrices.TROPICAL_FISH, ShopFishPrices.COOKED_COD, ShopFishPrices.COOKED_SALMON};
            String[] names = {"Raw cod /sell", "Raw salmon /sell", "Pufferfish /sell", "Tropical fish /sell", "Cooked cod /sell", "Cooked salmon /sell"};
            for (int i = 0; i < order.length; i++) shopFishPriceRow(names[i], order[i], 102 + i * 30);
        }
        if (topic("Shared", 0)) {
            label("Price edits sync automatically to everyone.", 16);
            label(PricingSync::status, 29, ToolkitTheme.palette().muted(), 1);
            button("Refresh shared prices", 48, PricingSync::refresh);
        }
    }

    // --- Booster History, Rate Tests & Item Stats ---

    private void boosterHistory() {
        var history = BoosterStatsManager.history(); lastBoosterRev = history.revision();
        BoosterHistory.Entry detail = boosterHistorySelectedId >= 0 ? history.find(boosterHistorySelectedId) : null;
        if (searchTopic == null && detail != null) {
            var p = ToolkitTheme.palette(); ItemStack icon = historyIcon(detail); boolean hi = !icon.isEmpty();
            if (hi) {
                var badge = addRenderableWidget(ToolkitButton.statCard(detail.source, detail.percentage > 0 ? "+" + detail.percentage + "%" : "No boost", detail.itemName, icon, true, layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
                int rel = 16 - topicOffset; controls.add(new Control(badge, rel, badge.getHeight())); contentHeight = Math.max(contentHeight, rel + badge.getHeight());
            } else { label(() -> detail.source, 16, p.text(), 1); label(detail.itemName, 30); }
            int top = hi ? 60 : 48;
            top = statsCard("Boost", detail.percentage > 0 ? "+" + detail.percentage + "%" : "No money boost", "Announced: " + (detail.durationSeconds < 0 ? "Unknown" : fmtDur(detail.durationSeconds)), Items.EXPERIENCE_BOTTLE, top, false);
            top = statsCard("Booster bonus (est.)", detail.excluded ? "Unavailable" : "+" + BoosterStatsManager.formatMoney(detail.bonus), "Tracked: " + fmtDur(detail.elapsedSeconds(System.currentTimeMillis())), Items.EMERALD, top, false);
            label(() -> detail.status + " · " + HISTORY_DATE.format(Instant.ofEpochMilli(detail.started).atZone(ZoneId.systemDefault())), top + 4, p.muted(), 1);
            String note = detail.excluded ? detail.exclusionReason : detail.percentage == 0 ? "Effect: " + detail.effect : detail.inferredSource ? "Source matched to an item used within 5s." : "Source: " + detail.source;
            label(() -> note, top + 18, p.muted(), 1);
            return;
        }
        if (searchTopic == null) {
            var p = ToolkitTheme.palette(); var last = history.latestMoneyBooster();
            addPanel(14, 34);
            cardText(() -> "Latest bonus: " + (last == null ? "--" : "+" + BoosterStatsManager.formatMoney(last.bonus) + (last.percentage > 0 ? " (" + last.source + " · +" + last.percentage + "%)" : "")), 20, p.accent(), 1, 8);
            cardText(() -> "Session bonus: +" + BoosterStatsManager.formatMoney(BoosterStatsManager.getSessionBonusEarned()) + " · Coconut boosts: " + BoosterStatsManager.getCoconutBoosterProcs() + "/" + BoosterStatsManager.getCoconutTotalEffects(), 33, p.text(), 1, 8);
        }
        var money = ModConfig.getInstance();
        setting("Filter", 54, () -> money.isHistoryMoneyOnly() ? "Money boosts only" : "All consumables", () -> { money.toggleHistoryFilter(); boosterHistorySelectedId = -1; refreshBody(); });
        int half = (layout.bodyWidth() - 8) / 2, rt = settingTop("Reset totals", 78, 20);
        if (rt >= 0) addAction(() -> System.currentTimeMillis() < boosterResetConfirmUntil ? "Confirm reset" : "Reset totals", rt, 0, searchTopic == null ? half : layout.bodyWidth(), () -> {
            long now = System.currentTimeMillis();
            if (now < boosterResetConfirmUntil) { BoosterStatsManager.resetStats(); boosterResetConfirmUntil = 0; boosterHistorySelectedId = -1; refreshBody(); } else boosterResetConfirmUntil = now + 3000L;
        });
        int rtt = settingTop("Rate tests", 78, 20);
        if (rtt >= 0) addAction(() -> "Rate tests", rtt, searchTopic == null ? half + 8 : 0, searchTopic == null ? layout.bodyWidth() - 8 - half : layout.bodyWidth(), () -> openTarget(13, "Rate tests", null));
        if (searchTopic != null) return;
        var list = history.newestFirst(money.isHistoryMoneyOnly());
        if (list.isEmpty()) { emptyCard(104, money.isHistoryMoneyOnly() ? "No money boosts recorded yet." : "New item uses will appear here.", "Older totals have no per-item records."); return; }
        int top = 104;
        for (var e : list) {
            int rel = top - topicOffset;
            var row = addRenderableWidget(new HistoryRowButton(e, layout.bodyX(), layout.bodyY(), layout.bodyWidth(), b -> { boosterHistorySavedScroll = scroll; boosterHistorySelectedId = e.id; scroll = 0; clearBody(); buildBody(); }));
            controls.add(new Control(row, rel, 28)); contentHeight = Math.max(contentHeight, rel + 28); top += 32;
        }
    }

    private void rateTests() {
        var cfg = ToolkitConfig.get(); boolean xp = RateTracker.isXpSelected(), busy = RateTracker.isPreparing() || RateTracker.isRunning();
        rateTestWasActive = busy || RateTracker.isSettling();
        int half = (layout.bodyWidth() - 8) / 2;
        pillSetting("Money", 16, 0, half, !xp, () -> { cfg.rateTestXp = false; cfg.save(); refreshBody(); });
        pillSetting("Minecraft XP", 16, half + 8, layout.bodyWidth() - 8 - half, xp, () -> { cfg.rateTestXp = true; cfg.save(); refreshBody(); });
        var durs = RateTracker.Duration.values(); String[] names = {"1 min", "5 min", "Free run"}; int third = (layout.bodyWidth() - 12) / 3;
        for (int i = 0; i < durs.length; i++) {
            var d = durs[i];
            var p = pillSetting(names[i], 40, i * (third + 6), i == 2 ? layout.bodyWidth() - 2 * (third + 6) : third, RateTracker.getSelectedDuration() == d, () -> { RateTracker.setSelectedDuration(d); refreshBody(); });
            if (p != null) p.active = !busy && !RateTracker.isSettling();
        }
        toggle("Rate test HUD", 66, () -> cfg.rateTestHud, () -> cfg.rateTestHud = !cfg.rateTestHud);
        int next = 90;
        if (xp || searchTopic != null) { toggle("Include XP boosters", 90, () -> cfg.xpIncludesBoosters, () -> cfg.xpIncludesBoosters = !cfg.xpIncludesBoosters); next = 114; }
        if (searchTopic == null) {
            var pal = ToolkitTheme.palette();
            String st = RateTracker.isPreparing() ? "Starting in " + RateTracker.getPrepCountdownSeconds() + "s" : RateTracker.isRunning() ? "Running · " + RateTracker.getElapsedSeconds() + "s"
                : RateTracker.isSettling() && !xp ? "Settling shop transactions..." : RateTracker.isCompleted() ? "Completed · " + RateTracker.getElapsedSeconds() + "s" : "Ready to start";
            boolean boosted = cfg.xpIncludesBoosters;
            addPanel(next, 68);
            cardText(() -> st, next + 6, pal.muted(), 1, 8);
            cardText(() -> (xp ? (boosted ? "XP rate / hour" : "Base XP / hour") : (cfg.includeGoldShards ? "Base + shards / hour" : "Base rate / hour")) + ": " + RateTracker.formatDisplayedRate(), next + 19, pal.accent(), 1, 8);
            cardText(() -> (xp ? (boosted ? "XP gained" : "Base XP gained") : (cfg.includeGoldShards ? "Base + shard value" : "Base earned")) + ": " + (xp ? XpTracker.format(RateTracker.getXpEarned(boosted)) : BoosterStatsManager.formatMoney(RateTracker.getBaseEarned())), next + 32, pal.text(), 1, 8);
            cardText(() -> (xp ? "XP booster bonus" : "Shop trades excluded") + ": " + (xp ? XpTracker.format(RateTracker.getXpEarned(true) - RateTracker.getXpEarned(false)) : RateTracker.getExcludedTransactions()), next + 45, pal.muted(), 1, 8);
            hint(xp ? "XP bar points; losses are ignored." : (RateTracker.isMoneyEstimated() ? "~ Rounded balance; " : "Base rate; ") + RateTracker.getShardsEarned() + " shards (" + (cfg.includeGoldShards ? "included" : "excluded") + ").", next + 72);
            next += 86;
        }
        int stTop = settingTop("Start test", next, 20);
        if (stTop >= 0) {
            var b = addAction(() -> RateTracker.isPreparing() ? "Cancel countdown" : busy ? "Stop test" : "Start test", stTop, 0, layout.bodyWidth(), () -> {
                if (RateTracker.isRunning() || RateTracker.isPreparing()) { RateTracker.stop(); refreshBody(); }
                else { RateTracker.startCountdown(); cfg.save(); Minecraft.getInstance().setScreenAndShow(null); }
            }, true);
            b.active = !RateTracker.isSettling() && Minecraft.getInstance().level != null;
        }
    }

    private void statsItems() {
        lastItemStatsRev = ItemStatsTracker.history().revision();
        if (searchTopic != null) { currentItemButton(16); statsAreaButton(16, 0, layout.bodyWidth()); return; }
        var history = ItemStatsTracker.history(); var profile = history.profile(statsProfileId);
        if (profile == null) {
            statsProfileId = null; statsSessionId = null;
            currentItemButton(16); int w = (layout.bodyWidth() - 8) / 2; statsAreaButton(16, w + 8, w);
            label("Items appear after their first earnings, harvest or catch.", 44);
            label(ItemStatsTracker::message, 60, ToolkitTheme.palette().muted(), 0.85f);
            var profiles = history.visibleProfiles(ItemStatsTracker.scope(), statsArea);
            if (profiles.isEmpty()) emptyCard(76, "No earnings recorded here yet.", "Tracking starts automatically on first drop or catch.");
            int top = 76;
            for (var p : profiles) {
                var t = ItemStatsTracker.history().totals(p.id, statsArea);
                String sub = t.sessions() + " sessions · " + statsRate(t) + " · " + (t.shards() > 0 || t.fish() == 0 ? t.shards() + " shards" : t.fish() + " catches");
                var stack = ItemStatsTracker.icon(p);
                var row = addRenderableWidget(ToolkitButton.seasonalCard(p.title(), sub, stack, history.recording(p.id), b -> { statsProfileId = p.id; scroll = 0; refreshBody(); }, layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
                if (!stack.isEmpty()) statsItemTooltips.put(row, stack); else row.setTooltip(Tooltip.create(Component.literal(p.name + " · Saved item details unavailable")));
                int rel = top - topicOffset; controls.add(new Control(row, rel, 32)); contentHeight = Math.max(contentHeight, rel + 32); top += 36;
            }
            return;
        }
        if (statsSessionId != null) {
            var sess = history.sessions(profile.id).stream().filter(s -> s.id.equals(statsSessionId)).findFirst().orElse(null);
            if (sess != null) { statsSession(sess, profile); return; }
            statsSessionId = null;
        }
        statsAreaButton(16, 0, layout.bodyWidth());
        var pal = ToolkitTheme.palette(); var totals = ItemStatsTracker.history().totals(profile.id, statsArea);
        label(() -> profile.title(), 44, pal.text(), 1);
        int top = statsCard("Average income per hour", statsRate(totals), totals.sessions() + (totals.sessions() == 1 ? " session" : " sessions") + " · " + statsTime(totals.elapsed()) + (history.recording(profile.id) ? " · Recording" : ""), Items.GOLD_INGOT, 60, true);
        label(() -> "Sessions", top + 5, pal.text(), 1); top += 19;
        var sessions = history.sessions(profile.id, statsArea);
        if (sessions.isEmpty()) emptyCard(top, "No sessions in this area yet.", "Switch Area above or keep farming or fishing here.");
        for (var s : sessions) {
            var row = addRenderableWidget(ToolkitButton.sessionCard(STATS_DATE.format(Instant.ofEpochMilli(s.started).atZone(ZoneId.systemDefault())), statsTime(s.elapsed()), statsRate(s.totals()), b -> { statsSessionScroll = scroll; statsSessionId = s.id; scroll = 0; refreshBody(); }, layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
            int rel = top - topicOffset; controls.add(new Control(row, rel, row.getHeight())); contentHeight = Math.max(contentHeight, rel + row.getHeight()); top += row.getHeight() + 4;
        }
    }

    private void statsSession(ItemStatsHistory.Session s, ItemStatsHistory.Profile p) {
        var pal = ToolkitTheme.palette(); var t = s.totals(); var cfg = ToolkitConfig.get();
        double cash = statsWithBoosters() ? t.cash() : t.baseCash(), cropVal = t.realmCropValue(statsCropPrice()), shardVal = cfg.includeGoldShards ? t.shards() * cfg.goldShardIgm() : 0;
        label(() -> p.title(), 16, pal.text(), 1);
        label(STATS_DATE.format(Instant.ofEpochMilli(s.started).atZone(ZoneId.systemDefault())) + " · " + statsTime(t.elapsed()) + " · " + s.location.label() + " · " + s.status, 30);
        int top = statsCard("Income per hour", statsRate(t), BoosterStatsManager.formatMoney(statsIncome(t)) + " total · " + (statsWithBoosters() ? "With boosters" : "Without boosters"), Items.GOLD_INGOT, 46, true);
        label(() -> "Income breakdown", top + 4, pal.text(), 1); top += 18;
        if (t.cash() > 0) top = statsCard("Cash", statsRate(t, cash), statsRate(t, t.baseCash()) + " base · " + statsRate(t, Math.max(0, t.cash() - t.baseCash())) + " booster", Items.EMERALD, top, false);
        if (cropVal > 0) top = statsCard("Realm crops", statsRate(t, cropVal), String.format(Locale.ROOT, "%,d harvested · %s estimated", t.realmCrops(), BoosterStatsManager.formatMoney(cropVal)), Items.WHEAT, top, false);
        if (shardVal > 0) top = statsCard("Gold shards", statsRate(t, shardVal), String.format(Locale.ROOT, "%,d collected · %s shards/h", t.shards(), CropHarvestTracker.format(t.hourly(t.shards()))), Items.GOLD_NUGGET, top, false);
        if (t.cash() == 0 && cropVal == 0 && shardVal == 0) { label("No income from the enabled sources in this session.", top); top += 16; }
        boolean showShards = t.shards() > 0 && shardVal == 0;
        if (t.crops() == 0 && !showShards && t.fish() == 0) return;
        label(() -> "Harvest & drops", top + 4, pal.text(), 1); top += 18;
        if (t.crops() > 0) top = statsCard("Crops harvested", CropHarvestTracker.format(t.hourly(t.crops())) + " crops/h", String.format(Locale.ROOT, "%,d harvested", t.crops()), Items.WHEAT, top, false);
        if (showShards) top = statsCard("Gold shards", CropHarvestTracker.format(t.hourly(t.shards())) + " shards/h", String.format(Locale.ROOT, "%,d collected · %s", t.shards(), cfg.includeGoldShards ? "Set a shard price" : "Excluded from income"), Items.GOLD_NUGGET, top, false);
        if (t.fish() > 0) statsCard("Fish caught", CropHarvestTracker.format(t.hourly(t.fish())) + " fish/h", String.format(Locale.ROOT, "%,d caught", t.fish()) + (t.fishValue() > 0 ? " · " + statsRate(t, t.fishValue()) + " saved estimate" : ""), Items.COD, top, false);
    }

    // --- Reusable UI builders ---

    private int settingTop(String name, int top, int h) {
        if (searchTopic == null) return top - topicOffset;
        if (!searchSettings.contains(name)) return -1;
        int res = searchTop; searchTop += h; return res;
    }

    private void drill(String title, int top, Supplier<String> summary, String targetSub) { drill(title, top, summary, () -> openSub(targetSub)); }
    private void drill(String title, int top, Supplier<String> summary, Runnable open) {
        if (searchTopic != null) return;
        int rel = top - topicOffset;
        var b = addRenderableWidget(ToolkitButton.setting(title, () -> summary.get() + "  >", u -> open.run(), layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
        controls.add(new Control(b, rel, 20)); contentHeight = Math.max(contentHeight, rel + 20);
    }

    private <T> int styleGrid(int top, int tileH, int wideH, List<T> gridItems, T wideItem, Function<T, String> labelFn, Function<T, String> descFn,
                              Predicate<T> selected, Consumer<T> choose, StageRendererFor<T> stage) {
        if (searchTopic != null) return top;
        int gap = 6, half = (layout.bodyWidth() - gap) / 2, rightW = layout.bodyWidth() - gap - half, step = tileH + 4;
        for (int i = 0; i < gridItems.size(); i++) {
            T item = gridItems.get(i); int col = i % 2, row = i / 2;
            addPreviewCard(labelFn.apply(item), descFn.apply(item), () -> selected.test(item), () -> choose.accept(item),
                (g, mc, x, y, w, h) -> stage.render(item, g, mc, x, y, w, h), layout.bodyX() + (col == 0 ? 0 : half + gap), top + row * step, col == 0 ? half : rightW, tileH, false);
        }
        int wideTop = top + ((gridItems.size() + 1) / 2) * step;
        if (wideItem != null) {
            addPreviewCard(labelFn.apply(wideItem), descFn.apply(wideItem), () -> selected.test(wideItem), () -> choose.accept(wideItem),
                (g, mc, x, y, w, h) -> stage.render(wideItem, g, mc, x, y, w, h), layout.bodyX(), wideTop, layout.bodyWidth(), wideH, true);
            return wideTop + wideH + 8;
        }
        return wideTop + 4;
    }
    private interface StageRendererFor<T> { void render(T item, GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h); }

    private void addPreviewCard(String label, String desc, BooleanSupplier sel, Runnable onSel, StageRenderer r, int x, int top, int w, int h, boolean wide) {
        var btn = addRenderableWidget(new StylePreviewButton(label, desc, sel, onSel, r, x, layout.bodyY(), w, h, wide));
        int rel = top - topicOffset; controls.add(new Control(btn, rel, h)); contentHeight = Math.max(contentHeight, rel + h);
    }

    private void link(String title, int top, int target, String topic) { button(title, top, () -> openTarget(target, topic, null)); }
    private void sectionHeading(String name, int top) { if (searchTopic != null) return; int r = top - topicOffset; labels.add(new Label(() -> name, r, ToolkitTheme.palette().text(), 1, 6)); dividers.add(ToolkitLayout.settingY(r + 9)); }
    private void label(Supplier<String> text, int top, int color, float scale) { if (searchTopic != null) return; top -= topicOffset; labels.add(new Label(text, top, color, scale)); contentHeight = Math.max(contentHeight, top + (int) (10 * scale)); }
    private void label(String text, int top) { label(() -> text, top, ToolkitTheme.palette().muted(), 1); }
    private void cardText(Supplier<String> text, int top, int color, float scale, int offset) { top -= topicOffset; labels.add(new Label(text, top, color, scale, offset)); contentHeight = Math.max(contentHeight, top + (int) (10 * scale)); }
    private void hint(String text, int top) { if (searchTopic != null) return; top -= topicOffset; labels.add(new Label(() -> text, top, ToolkitTheme.palette().muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE, 6)); contentHeight = Math.max(contentHeight, top + 8); }
    private void hintFor(String owner, Supplier<String> text, int top) {
        int rt = searchTopic != null ? (searchSettings.contains(owner) ? searchTop : -1) : top - topicOffset;
        if (rt < 0) return;
        if (searchTopic != null) searchTop += 11;
        labels.add(new Label(text, rt, ToolkitTheme.palette().muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE, 6));
        contentHeight = Math.max(contentHeight, rt + 8);
    }

    private void button(String text, int top, Runnable action) {
        int w = Math.min(layout.bodyWidth(), Math.max((layout.bodyWidth() - 8) / 2, ToolkitTheme.textWidth(font, text) + 24));
        int rt = settingTop(text, top, 20); if (rt >= 0) addAction(() -> text, rt, 0, w, action, false);
    }
    private Button addAction(Supplier<String> text, int top, int offset, int w, Runnable action) { return addAction(text, top, offset, w, action, false); }
    private Button addAction(Supplier<String> text, int top, int offset, int w, Runnable action, boolean primary) {
        String init = text.get();
        Button b = addRenderableWidget(primary ? ToolkitButton.primaryAction(init, u -> { action.run(); persist(); updateControls(); }, layout.bodyX() + offset, layout.bodyY() + top - scroll, w, 20)
            : ToolkitButton.action(init, u -> { action.run(); persist(); updateControls(); }, layout.bodyX() + offset, layout.bodyY() + top - scroll, w, 20));
        controls.add(new Control(b, top, 20)); contentHeight = Math.max(contentHeight, top + 20);
        String[] last = {init};
        labels.add(new Label(() -> { String n = text.get(); if (!n.equals(last[0])) { last[0] = n; b.setMessage(Component.literal(n)); } return ""; }, top, 0, 1));
        return b;
    }
    private void pair(Supplier<String> a, Runnable aa, Supplier<String> b, Runnable bb, int top) {
        int aw = (layout.bodyWidth() - 8) / 2, bw = layout.bodyWidth() - 8 - aw;
        int ta = settingTop(a.get(), top, 20); if (ta >= 0) addAction(a, ta, 0, searchTopic == null ? aw : layout.bodyWidth(), aa, false);
        int tb = settingTop(b.get(), top, 20); if (tb >= 0) addAction(b, tb, searchTopic == null ? aw + 8 : 0, searchTopic == null ? bw : layout.bodyWidth(), bb, false);
    }
    private Button pillSetting(String name, int top, int offset, int w, boolean selected, Runnable action) {
        int rt = settingTop(name, top, 20); if (rt < 0) return null;
        var b = addRenderableWidget(ToolkitButton.pill(name, u -> action.run(), layout.bodyX() + (searchTopic == null ? offset : 0), layout.bodyY(), searchTopic == null ? w : layout.bodyWidth(), 20, selected));
        controls.add(new Control(b, rt, 20)); contentHeight = Math.max(contentHeight, rt + 20); return b;
    }
    private void toggle(String text, int top, BooleanSupplier st, Runnable act) { toggleAt(text, top, 0, layout.bodyWidth(), st, act); }
    private void toggle(String text, String desc, int top, BooleanSupplier st, Runnable act) {
        int rt = settingTop(text, top, 28); if (rt < 0) return;
        var b = addRenderableWidget(ToolkitButton.toggle(text, desc, u -> { act.run(); persist(); updateControls(); }, layout.bodyX(), layout.bodyY(), layout.bodyWidth(), st));
        controls.add(new Control(b, rt, 28)); contentHeight = Math.max(contentHeight, rt + 23);
    }
    private void toggleCell(String text, int top, int col, BooleanSupplier st, Runnable act) { int half = (layout.bodyWidth() - 10) / 2; toggleAt(text, top, col * (half + 10), half, st, act); }
    private void toggleAt(String text, int top, int off, int w, BooleanSupplier st, Runnable act) {
        int rt = settingTop(text, top, 20); if (rt < 0) return;
        if (searchTopic != null) { off = 0; w = layout.bodyWidth(); }
        var b = addRenderableWidget(ToolkitButton.toggle(text, u -> { act.run(); persist(); updateControls(); }, layout.bodyX() + off, layout.bodyY() + rt - scroll, w, 20, st));
        controls.add(new Control(b, rt, 20)); contentHeight = Math.max(contentHeight, rt + 20);
    }
    private void setting(String name, int top, Supplier<String> val, Runnable act) {
        int rt = settingTop(name, top, 20); if (rt < 0) return;
        var b = addRenderableWidget(ToolkitButton.setting(name, val, u -> { act.run(); persist(); }, layout.bodyX(), layout.bodyY() + rt - scroll, layout.bodyWidth()));
        controls.add(new Control(b, rt, 20)); contentHeight = Math.max(contentHeight, rt + 20);
    }
    private void dropdown(String name, int top, Supplier<String> val, Consumer<Button> open) {
        int rt = settingTop(name, top, 20); if (rt < 0) return;
        var b = ToolkitButton.dropdown(name, val, open::accept, layout.bodyX(), layout.bodyY() + rt - scroll, layout.bodyWidth());
        b.expanded(() -> dropdown != null && dropdown.anchor() == b);
        addRenderableWidget(b); controls.add(new Control(b, rt, 20)); contentHeight = Math.max(contentHeight, rt + 20);
    }
    private void slider(String name, int top, double setting, double max, DoubleConsumer apply) {
        int rt = settingTop(name, top, 22); if (rt < 0) return;
        panels.add(new Panel(ToolkitLayout.settingY(rt), ToolkitLayout.settingY(rt + 20) - ToolkitLayout.settingY(rt)));
        labels.add(new Label(() -> name, rt + 6, ToolkitTheme.palette().text(), 1, 8));
        var sl = addRenderableWidget(new AbstractSliderButton(layout.bodyX() + layout.bodyWidth() - 148, layout.bodyY() + rt - scroll, 148, 20, Component.literal(name), setting / max) {
            private int lastPct = -1; private String pctStr = "";
            protected void updateMessage() { setMessage(Component.literal(name + ": " + Math.round(value * max * 100) + "%")); }
            protected void applyValue() { apply.accept(value * max); updateMessage(); }
            private void move(double mx) { value = Math.clamp((mx - getX() - 4) / (getWidth() - 48), 0, 1); applyValue(); }
            public void onClick(MouseButtonEvent e, boolean dbl) { move(e.x()); }
            protected void onDrag(MouseButtonEvent e, double dx, double dy) { move(e.x()); }
            public void onRelease(MouseButtonEvent e) { super.onRelease(e); persist(); }
            public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float t) {
                var p = ToolkitTheme.palette();
                ToolkitTheme.fillRound(g, getX(), getY() + 1, getWidth() - 2, getHeight() - 2, 4, isHoveredOrFocused() ? p.hover() : p.recessed());
                ToolkitTheme.outlineRound(g, getX(), getY() + 1, getWidth() - 2, getHeight() - 2, 4, isFocused() ? p.accent() : isHovered() ? p.accentTrack() : p.border());
                int pct = (int) Math.round(value * max * 100); if (pct != lastPct) { lastPct = pct; pctStr = pct + "%"; }
                ToolkitTheme.text(g, font, pctStr, getRight() - 8 - ToolkitTheme.textWidth(font, pctStr), getY() + 6, p.accent());
                int s = getX() + 4, e = getRight() - 44, k = s + (int) ((e - s) * value), cy = getY() + 10;
                ToolkitTheme.fillRound(g, s, cy - 2, e - s, 4, 2, p.track());
                if (k > s) ToolkitTheme.fillRound(g, s, cy - 2, k - s, 4, 2, p.accentTrack());
                ToolkitTheme.fillRound(g, k - 3, cy - 4, 6, 8, 3, p.onAccent());
                ToolkitTheme.outlineRound(g, k - 3, cy - 4, 6, 8, 3, p.accentTrack());
            }
        });
        sl.setMessage(Component.literal(name + ": " + Math.round(setting * 100) + "%"));
        controls.add(new Control(sl, rt, 20)); contentHeight = Math.max(contentHeight, rt + 22);
    }

    private void reelDepth(int top) {
        int rt = settingTop("Reel depth", top, 38); if (rt < 0) return;
        var c = ToolkitMod.FISHING.settings();
        labels.add(new Label(() -> "Reel depth: " + (int) c.target + " blocks", rt, ToolkitTheme.palette().text(), 1, 6));
        int w = (layout.bodyWidth() - 8) / 2;
        addAction(() -> "- 1 block", rt + 14, 0, w, () -> c.target = Math.max(1, c.target - 1));
        addAction(() -> "+ 1 block", rt + 14, w + 8, w, () -> c.target = Math.min(1000, c.target + 1));
    }

    private void thresholdField(int top) {
        int rt = settingTop("Minimum boost (%)", top, 20); if (rt < 0) return;
        var cfg = ToolkitConfig.get();
        labels.add(new Label(() -> "Minimum boost (%)", rt + 5, ToolkitTheme.palette().text(), 1, 6));
        var field = addRenderableWidget(new EditBox(font, layout.bodyX() + layout.bodyWidth() - 64, layout.bodyY() + rt + 5 - scroll, 58, 14, Component.literal("Minimum coconut money booster percentage")));
        field.setBordered(false); field.setTextShadow(false); field.setMaxLength(6); field.setValue(Integer.toString(cfg.coconutSoundThreshold)); field.setTextColor(ToolkitTheme.palette().text());
        field.setResponder(t -> { try { int v = Integer.parseInt(t); if (v < 0 || v > 100000) throw new NumberFormatException(); cfg.coconutSoundThreshold = v; field.setTextColor(ToolkitTheme.palette().text()); } catch (NumberFormatException e) { field.setTextColor(ToolkitTheme.palette().error()); } });
        field.setTooltip(Tooltip.create(Component.literal("0 alerts for every coconut money boost. Enter 0 to 100000.")));
        settingFields.add(field); controls.add(new Control(field, rt + 5, 14)); contentHeight = Math.max(contentHeight, rt + 22);
    }

    private void currentItemButton(int rawTop) {
        int rt = settingTop("Current item", rawTop, 20); if (rt < 0) return;
        var b = addAction(() -> "Current item", rt, 0, searchTopic == null ? (layout.bodyWidth() - 8) / 2 : layout.bodyWidth(), () -> {
            statsProfileId = ItemStatsTracker.currentItem(); statsSessionId = null; if (statsProfileId != null) statsArea = null; scroll = 0;
            if (query.isBlank()) refreshBody(); else { selectedTopics.put(13, "Item stats"); page = 13; searchBox.setValue(""); }
        });
        b.active = ItemStatsTracker.currentItem() != null;
        b.setTooltip(Tooltip.create(Component.literal("Available after the held tool records earnings.")));
    }
    private void statsAreaButton(int rawTop, int off, int w) {
        int rt = settingTop("Area", rawTop, 20); if (rt < 0) return;
        addAction(() -> "Area: " + (statsArea == null ? "All" : statsArea == ItemStatsLocation.REALM ? "Realm" : statsArea == ItemStatsLocation.UNKNOWN ? "Unknown" : statsArea.label()), rt, searchTopic == null ? off : 0, searchTopic == null ? w : layout.bodyWidth(), () -> {
            statsArea = statsArea == null ? ItemStatsLocation.OVERWORLD : statsArea == ItemStatsLocation.OVERWORLD ? ItemStatsLocation.REALM : statsArea == ItemStatsLocation.REALM ? ItemStatsLocation.UNKNOWN : null; scroll = 0; refreshBody();
        });
    }
    private int statsCard(String title, String val, String detail, Item item, int top, boolean summary) {
        int rel = top - topicOffset;
        var card = addRenderableWidget(ToolkitButton.statCard(title, val, detail, new ItemStack(item), summary, layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
        controls.add(new Control(card, rel, card.getHeight())); contentHeight = Math.max(contentHeight, rel + card.getHeight());
        return top + card.getHeight() + 4;
    }

    private void shopFishPriceRow(String name, ShopFishPrices fish, int top) {
        int rt = settingTop(name, top, 30); if (rt < 0) return;
        var cfg = ToolkitConfig.get();
        var field = priceField(name, rt, () -> CompactMoney.plain(cfg.shopFishPrice(fish.item)), a -> cfg.setShopFishPrice(fish.item, a), false, () -> cfg.clearShopFishPrice(fish));
        field.setTooltip(Tooltip.create(Component.literal("IGM per fish. Edits are shared. Clear the field to use the automatic price.")));
        labels.add(new Label(() -> {
            var q = cfg.shopQuote(fish); boolean man = cfg.manualShopPrice(fish) != null;
            if (!man && q == null) return "";
            String base = CompactMoney.plain(q == null || q.base() == 0 ? fish.publishedBase : q.base());
            return (man ? "Manual · " : "") + "Base " + base + (q == null || q.current() == 0 ? "" : " · Last seen " + CompactMoney.plain(q.current()));
        }, rt + 21, ToolkitTheme.palette().muted(), .85f, 6));
        contentHeight = Math.max(contentHeight, rt + 30);
    }

    private void fishPriceRow(String name, PriceSettings.Item item, int top, DoubleSupplier read, DoubleConsumer write) {
        var cfg = ToolkitConfig.get();
        if (!cfg.liveFishPrices) { priceRow(name, item, top, read, write); return; }
        int rt = settingTop(name, top, 28); if (rt < 0) return;
        var row = addRenderableWidget(ToolkitButton.setting(name, () -> {
            var m = FishMarketPrices.INSTANCE.state();
            if (m.hasSnapshot()) { var q = m.quotes().get(item); return q == null ? "No offer" : CompactMoney.price(q.shulkerIgm()) + " IGM / shulker"; }
            double sv = cfg.prices.inIgm(item, read.getAsDouble());
            return sv > 0 ? CompactMoney.batchPrice(sv, PriceSettings.ItemUnit.SHULKER.count) + " IGM / shulker" : "No price";
        }, b -> {}, layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
        row.active = false; controls.add(new Control(row, rt, 20));
        labels.add(new Label(() -> { var m = FishMarketPrices.INSTANCE.state(); var q = m.hasSnapshot() ? m.quotes().get(item) : null; return q == null ? "" : "/pw " + q.warp(); }, rt + 17, ToolkitTheme.palette().muted(), .85f, 6));
        contentHeight = Math.max(contentHeight, rt + 26);
    }

    private void priceRow(String name, PriceSettings.Item item, int top, DoubleSupplier read, DoubleConsumer write) {
        int rt = settingTop(name, top, 24); if (rt < 0) return;
        var ps = ToolkitConfig.get().prices; boolean realm = item == PriceSettings.Item.REALM_CROPS;
        DoubleSupplier factor = () -> ps.batchSize(item) / (realm ? 1_000_000.0 : 1.0);
        Supplier<String> shown = () -> CompactMoney.batchPrice(read.getAsDouble(), factor.getAsDouble());
        EditBox field = priceField(name, rt, shown, v -> write.accept(v / factor.getAsDouble()), false, null);
        int right = layout.bodyWidth();
        priceUnitBtn(() -> ps.usesGc(item) ? "GC" : "IGM", name + " currency · switch IGM/GC", rt, right - 119, 36, () -> { write.accept(ps.switchCurrency(item, read.getAsDouble())); field.setValue(shown.get()); });
        priceUnitBtn(realm ? () -> ps.realmBatch() == 100_000 ? "per 100K" : "per 1M" : () -> ps.itemUnit(item).label, name + " · switch unit", rt, right - 179, 54, () -> { ps.cycleBatch(item); field.setValue(shown.get()); });
    }

    private void priceUnitBtn(Supplier<String> text, String hint, int top, int off, int w, Runnable change) {
        var c = addRenderableWidget(ToolkitButton.action(text.get(), b -> { change.run(); b.setMessage(Component.literal(text.get())); ToolkitConfig.get().save(); }, layout.bodyX() + off, layout.bodyY(), w, 20));
        c.setTooltip(Tooltip.create(Component.literal(hint))); controls.add(new Control(c, top, 20)); contentHeight = Math.max(contentHeight, top + 20);
    }

    private EditBox priceField(String name, int top, Supplier<String> read, DoubleConsumer write, boolean gcRate, Runnable clear) {
        labels.add(new Label(() -> name, top + 5, ToolkitTheme.palette().text(), 1, 6));
        var field = addRenderableWidget(new EditBox(font, layout.bodyX() + layout.bodyWidth() - 71, layout.bodyY(), 65, 14, Component.literal(name)) {
            @Override public void setFocused(boolean focused) {
                boolean lost = isFocused() && !focused; super.setFocused(focused);
                if (lost && (Double.isFinite(FishingEarnings.price(getValue())) || clear != null && getValue().isBlank())) {
                    String c = read.get(); if (c.length() <= 32 && !c.equals(getValue())) setValue(c);
                }
            }
        });
        field.setBordered(false); field.setTextShadow(false); field.setMaxLength(32); field.setValue(read.get()); field.setTextColor(ToolkitTheme.palette().text());
        field.setTooltip(Tooltip.create(Component.literal(gcRate ? "IGM for 1 GC · edits are shared · e.g. 80M" : name + " · edits are shared · accepts K, M and B")));
        field.setResponder(in -> {
            if (clear != null && in.isBlank()) { clear.run(); field.setTextColor(ToolkitTheme.palette().text()); return; }
            boolean same = in.equals(read.get()); double v = FishingEarnings.price(in); boolean ok = same || Double.isFinite(v) && (!gcRate || v > 0);
            field.setTextColor(ok ? ToolkitTheme.palette().text() : ToolkitTheme.palette().error());
            if (ok && !same) write.accept(v);
        });
        settingFields.add(field); controls.add(new Control(field, top + 4, 15)); contentHeight = Math.max(contentHeight, top + 20);
        return field;
    }

    private int haulFishRows(List<CurrentHaul.FishLine> rows, int top, ToolkitPalette colors) {
        int w = layout.bodyWidth(), half = (w - 8) / 2;
        boolean two = rows.size() > 1 && rows.stream().allMatch(r -> (font.width(haulName(r)) + font.width(haulAmt(r))) * ToolkitTheme.MENU_HELP_SCALE + 37 <= half);
        int cols = two ? 2 : 1, cw = two ? half : w;
        for (int i = 0; i < rows.size(); i++) {
            var r = rows.get(i);
            haulAmounts.add(new HaulAmount(ToolkitLayout.settingY(top - topicOffset + (i / cols) * 9), haulName(r), haulAmt(r), new ItemStack(r.fish().icon), r.color() == 0 ? colors.text() : r.color(), colors.muted(), i % cols * (cw + 8), cw, 11));
        }
        return top + ((rows.size() + cols - 1) / cols) * 9;
    }
    private static String haulName(CurrentHaul.FishLine r) { return String.format(Locale.ROOT, "%,d %s", r.count(), r.label()); }
    private static String haulAmt(CurrentHaul.FishLine r) { return r.unitPrice() == 0 ? "Value missing" : CompactMoney.display(r.igm()) + " IGM"; }
    private int emptyCard(int top, String title, String sub) {
        var p = ToolkitTheme.palette(); int rel = top - topicOffset; addPanel(top, 30);
        labels.add(new Label(() -> title, rel + 6, p.text(), 1, 8));
        labels.add(new Label(() -> sub, rel + 18, p.muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE, 8));
        return top + 36;
    }
    private void addPanel(int top, int h) { top -= topicOffset; panels.add(new Panel(ToolkitLayout.settingY(top), ToolkitLayout.settingY(top + h) - ToolkitLayout.settingY(top))); contentHeight = Math.max(contentHeight, top + h); }
    private void addHaulAmount(int top, String title, String amt, int tc, int ac) { top -= topicOffset; haulAmounts.add(new HaulAmount(ToolkitLayout.settingY(top), title, amt, ItemStack.EMPTY, tc, ac, 0, layout.bodyWidth(), HAUL_ROW_H)); contentHeight = Math.max(contentHeight, top + HAUL_ROW_H); }

    // --- Dropdowns ---

    private void openBiteSounds(Button a) { var fc = ToolkitMod.FISHING.settings(); openDropdown(a, List.of(BiteSound.values()), fc.biteSound, s -> s.label, s -> fc.biteSound = s); }
    private void openAudioSamples(Button a, ToolkitAudio.Cue cue) { var c = ToolkitConfig.get(); openDropdown(a, cue.choices, c.audioChoice(cue), s -> s.label, s -> c.selectAudio(cue, s)); }
    private <T> void openDropdown(Button a, List<T> choices, T cur, Function<T, String> lbl, Consumer<T> choose) {
        int sel = cur == null ? -1 : choices.indexOf(cur);
        dropdown = new Dropdown(a, choices.stream().map(lbl).toList(), sel, i -> choose.accept(choices.get(i)));
        firstOption = 0; highlightOption(Math.max(0, sel)); setFocused(a);
    }
    private int visibleOptions() { return Math.min(dropdown.labels().size(), Math.max(1, (height - 12) / OPTION_H)); }
    private void highlightOption(int i) { highlighted = Math.clamp(i, 0, dropdown.labels().size() - 1); firstOption = Math.clamp(firstOption, Math.max(0, highlighted - visibleOptions() + 1), highlighted); }
    private int dropdownWidth() { return Math.min(dropdown.anchor().getWidth(), Math.max(128, dropdown.labels().stream().mapToInt(font::width).max().orElse(0) + 32)); }
    private int dropdownY() { int h = visibleOptions() * OPTION_H + 4, below = dropdown.anchor().getBottom() + 2; return below + h <= height - 4 ? below : Math.max(4, dropdown.anchor().getY() - h - 2); }
    private int optionAt(double mx, double my) { int r = dropdown.anchor().getRight(), t = dropdownY() + 2; return mx < r - dropdownWidth() + 2 || mx >= r - 2 || my < t || my >= t + visibleOptions() * OPTION_H ? -1 : firstOption + (int) (my - t) / OPTION_H; }
    private void chooseOption(int i) { var d = dropdown; dropdown = null; d.choose().accept(i); persist(); }

    // --- Tick & Render ---

    @Override public void tick() {
        super.tick();
        if (page != 5 && dropdown == null && !isDragging()) {
            if (pricingRevision != PricingSync.revision() && !editingSetting()) { pricingRevision = PricingSync.revision(); boolean sf = getFocused() == searchBox; rebuildWidgets(); if (sf) setFocused(searchBox); }
            if (!ToolkitAppearance.menu().equals(appearance) && bindingTarget == 0 && (!(getFocused() instanceof EditBox) || getFocused() == searchBox)) { boolean sf = getFocused() == searchBox; rebuildWidgets(); if (sf) setFocused(searchBox); }
        }
        long now = System.currentTimeMillis();
        if (query.isBlank() && dropdown == null && bindingTarget == 0 && subPage == null) {
            String act = activeTopic();
            boolean showRate = page == 13 && "Rate tests".equals(act), actRate = showRate && (RateTracker.isPreparing() || RateTracker.isRunning() || RateTracker.isSettling());
            long iRev = ItemStatsTracker.history().revision(), bRev = BoosterStatsManager.history().revision();
            boolean actItem = page == 13 && "Item stats".equals(act) && (iRev != lastItemStatsRev || !ItemStatsTracker.history().activeSessions().isEmpty());
            boolean actBoost = page == 1 && "History".equals(act) && (bRev != lastBoosterRev || BoosterStatsManager.history().activeId() >= 0);
            if ((showRate && rateTestWasActive && !actRate) || ((actRate || actItem || actBoost) && now - statsUpdated >= (actRate ? 500 : 1000))) {
                statsUpdated = now; lastItemStatsRev = iRev; lastBoosterRev = bRev; refreshBody();
            }
        }
        if (!haulAmounts.isEmpty() && ToolkitConfig.get().liveFishPrices && haulMarket != FishMarketPrices.INSTANCE.state()) refreshBody();
    }

    boolean editingSetting() { return getFocused() instanceof EditBox && getFocused() != searchBox; }
    private int scrollbarX() { return layout.x() + layout.width() - 8; }
    private int scrollbarThumb(int track) { return Math.min(track, Math.max(16, (int) ((long) track * track / Math.max(1, contentHeight)))); }
    private int scrollbarThumbY(int track, int thumb, int max) { return layout.bodyY() + (max <= 0 ? 0 : (int) ((long) scroll * (track - thumb) / max)); }
    private void setScrollFromThumbY(double top, int track, int thumb, int max) { scroll = (int) Math.round(Math.clamp((top - layout.bodyY()) / Math.max(1, track - thumb), 0, 1) * max); updateControls(); }
    private void updateControls() {
        scroll = Math.clamp(scroll, 0, layout.maxScroll(contentHeight));
        for (var r : controls) { r.widget().setY(layout.bodyY() + r.top() - scroll); r.widget().visible = layout.fits(r.top(), r.rowHeight(), scroll); if (!r.widget().visible && getFocused() == r.widget()) setFocused(null); }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        if (page == 5) { renderLayout(g, mx, my, tick); return; }
        int x = layout.x(), y = layout.y(), w = layout.width(), h = layout.height(), rad = appearance.radius();
        var p = ToolkitTheme.palette();
        g.fill(0, 0, width, height, p.scrim());
        ToolkitTheme.shadow(g, x, y, w, h, rad);
        ToolkitTheme.rounded(g, x - 1, y - 1, w + 2, h + 2, rad + 1, p.border());
        ToolkitTheme.rounded(g, x, y, w, h, rad, p.panel());
        ToolkitTheme.brandHeader(g, x, y, w, layout.compact());
        if (!layout.compact()) {
            ToolkitTheme.rounded(g, x, y, 138, h, rad, p.sidebar()); g.fill(x + 128, y, x + 138, y + h, p.sidebar());
            ToolkitTheme.brandFrame(g, x, y, w, h, false);
            g.blit(LOGO, x + 10, y + 8, x + 40, y + 38, 0f, 1f, 0f, 1f);
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(appearance.title()), 84), x + 45, y + 12, p.text());
            ToolkitTheme.text(g, font, "v" + UpdateManager.getCurrentVersion(), x + 45, y + 24, p.muted());
            for (var sl : sidebarLabels) ToolkitTheme.text(g, font, sl.text(), x + 14, sl.y(), p.muted(), ToolkitTheme.MENU_HELP_SCALE);
            g.text(font, cachedHeaderTitle, layout.bodyX(), y + 14, p.text(), false);
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(cachedHeaderDesc), layout.bodyWidth() - 104), layout.bodyX(), y + 30, p.muted());
            if (!hasSubTabBar && topicBack == null) g.fill(layout.bodyX(), y + 44, layout.bodyX() + layout.bodyWidth(), y + 45, p.divider());
            g.fill(layout.bodyX(), layout.footerY() - 6, layout.bodyX() + layout.bodyWidth(), layout.footerY() - 5, p.divider());
            int sx = x + 10, sy = y + 46, sw = 118;
            ToolkitTheme.fillRound(g, sx, sy, sw, 19, 5, p.recessed());
            ToolkitTheme.outlineRound(g, sx, sy, sw, 19, 5, searchBox.isFocused() ? p.accent() : p.border());
            ToolkitTheme.navIcon(g, "search", sx + 6, sy + 5, searchBox.isFocused() ? p.accent() : p.muted());
            if (query.isEmpty() && !searchBox.isFocused()) {
                g.text(font, font.plainSubstrByWidth(appearance.searchPlaceholder(), searchBox.getWidth()), searchBox.getX(), searchBox.getY() + 3, p.muted(), false);
                ToolkitTheme.text(g, font, "^F", sx + sw - 16, sy + 6, p.muted(), ToolkitTheme.MENU_HELP_SCALE);
            }
        } else {
            ToolkitTheme.brandFrame(g, x, y, w, h, true);
            g.blit(LOGO, x + 8, y + 7, x + 26, y + 25, 0f, 1f, 0f, 1f);
            g.text(font, font.plainSubstrByWidth(appearance.compactTitle(), Math.max(0, w - 112)), x + 30, y + 12, p.text(), false);
            int sx = layout.bodyX(), sy = y + 58, sw = layout.bodyWidth() - (clearSearch != null && clearSearch.visible ? 24 : 0);
            ToolkitTheme.fillRound(g, sx, sy, sw, 18, 5, p.recessed());
            ToolkitTheme.outlineRound(g, sx, sy, sw, 18, 5, searchBox.isFocused() ? p.accent() : p.border());
            ToolkitTheme.navIcon(g, "search", sx + 6, sy + 4, searchBox.isFocused() ? p.accent() : p.muted());
            if (query.isEmpty() && !searchBox.isFocused()) g.text(font, font.plainSubstrByWidth(appearance.compactSearchPlaceholder(), searchBox.getWidth()), searchBox.getX(), searchBox.getY() + 2, p.muted(), false);
        }
        if (hasSubTabBar) {
            int by = y + (layout.compact() ? 79 : 44);
            ToolkitTheme.fillRound(g, layout.bodyX(), by, layout.bodyWidth(), 22, 5, p.recessed());
            ToolkitTheme.outlineRound(g, layout.bodyX(), by, layout.bodyWidth(), 22, 5, p.border());
        }
        g.enableScissor(layout.bodyX(), layout.bodyY(), layout.bodyX() + layout.bodyWidth(), layout.bodyY() + layout.viewport());
        for (var card : panels) { int off = card.top() - scroll; if (off < layout.viewport() && off + card.height() > 0) ToolkitTheme.card(g, layout.bodyX(), layout.bodyY() + off, layout.bodyWidth(), card.height(), 6, p.surface(), p.border()); }
        for (var r : haulAmounts) if (layout.fits(r.top(), r.height(), scroll)) {
            int ry = layout.bodyY() + r.top() - scroll, tx = layout.bodyX() + r.offset() + 7, rx = layout.bodyX() + r.offset() + r.width() - 7, ty = ry + 5;
            float sc = ToolkitTheme.MENU_TEXT_SCALE;
            if (!r.icon().isEmpty()) { ToolkitTheme.drawItem(g, r.icon(), tx, ry, 10); tx += 14; ty = ry + 2; sc = ToolkitTheme.MENU_HELP_SCALE; }
            int ax = rx - (int) Math.ceil(font.width(r.amount()) * sc);
            ToolkitTheme.text(g, font, font.substrByWidth(Component.literal(r.title()), (int) (Math.max(0, ax - tx - 8) / sc)).getString(), tx, ty, r.titleColor(), sc);
            ToolkitTheme.text(g, font, r.amount(), ax, ty, r.amountColor(), sc);
        }
        for (int dt : dividers) if (layout.fits(dt, 1, scroll)) g.fill(layout.bodyX() + 6, layout.bodyY() + dt - scroll, layout.bodyX() + layout.bodyWidth() - 6, layout.bodyY() + dt - scroll + 1, p.divider());
        for (var l : labels) {
            String t = l.text().get(); if (t.isEmpty() || !layout.fits(l.top(), (int) Math.ceil(10 * l.scale()), scroll)) continue;
            ToolkitTheme.text(g, font, font.substrByWidth(Component.literal(t), (int) ((layout.bodyWidth() - l.offset()) / l.scale())).getString(), layout.bodyX() + l.offset(), layout.bodyY() + l.top() - scroll, l.color(), l.scale());
        }
        for (var f : settingFields) if (f.visible) {
            ToolkitTheme.fillRound(g, f.getX() - 6, f.getY() - 4, f.getWidth() + 12, 20, 4, f.isFocused() ? p.panel() : p.recessed());
            ToolkitTheme.outlineRound(g, f.getX() - 6, f.getY() - 4, f.getWidth() + 12, 20, 4, f.isFocused() ? p.accent() : p.border());
        }
        g.disableScissor();
        int maxS = layout.maxScroll(contentHeight);
        if (maxS > 0) {
            int tr = layout.viewport(), th = scrollbarThumb(tr), ty = scrollbarThumbY(tr, th, maxS), bx = scrollbarX();
            ToolkitTheme.fillRound(g, bx, layout.bodyY(), 3, tr, 1, p.recessed());
            ToolkitTheme.fillRound(g, bx, ty, 3, th, 1, draggingScrollbar || (mx >= bx - 4 && mx <= bx + 6 && my >= layout.bodyY() && my <= layout.bodyY() + tr) ? p.accent() : p.muted());
        }
        super.extractRenderState(g, mx, my, tick);
        if (bindingTarget == 0 && dropdown == null) for (var e : statsItemTooltips.entrySet()) if (e.getKey().visible && e.getKey().isMouseOver(mx, my)) { g.setTooltipForNextFrame(font, e.getValue(), mx, my); break; }
        if (bindingTarget > 0) {
            ToolkitTheme.rounded(g, x, y, w, h, rad, p.panel());
            g.centeredText(font, Component.literal(switch (bindingTarget) { case 1 -> "Press your menu key"; case 2 -> "Press your blackout toggle key"; case 4 -> "Press your fullbright key"; case 5 -> "Press your chest scan & details key"; default -> "Press your sell all key"; }), x + w / 2, y + h / 2 - 12, p.text());
            g.centeredText(font, Component.literal("Escape cancels · Delete clears"), x + w / 2, y + h / 2 + 8, p.muted());
        }
        if (VisualAlertOverlay.isActive()) VisualAlertOverlay.render(g, width, height);
        if (dropdown != null) {
            int dw = dropdownWidth(), dx = dropdown.anchor().getRight() - dw, dy = dropdownY(), hov = optionAt(mx, my), rows = visibleOptions(), dh = rows * OPTION_H + 4;
            g.nextStratum(); ToolkitTheme.shadow(g, dx, dy, dw, dh, 3); ToolkitTheme.rounded(g, dx, dy, dw, dh, 3, p.border()); ToolkitTheme.rounded(g, dx + 1, dy + 1, dw - 2, dh - 2, 3, p.surface());
            for (int r = 0; r < rows; r++) {
                int idx = firstOption + r, rt = dy + 2 + r * OPTION_H; boolean sel = idx == dropdown.selected(), pt = idx == (hov >= 0 ? hov : highlighted);
                if (sel || pt) ToolkitTheme.rounded(g, dx + 2, rt, dw - 4, OPTION_H, 2, pt ? p.hover() : p.accentSurface());
                if (sel) g.fill(dx + 6, rt + 4, dx + 8, rt + 12, p.accent());
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(dropdown.labels().get(idx)), dw - 24), dx + 13, rt + 4, sel ? p.accent() : p.text());
            }
        }
    }

    // --- HUD Layout Editor (page == 5) ---

    private int dockX() { return (width - DOCK_W) / 2; }
    private int dockY() { return height - 39; }
    private int eyeX(int x, int w) { return x + w + 15 <= width ? x + w + 5 : Math.max(1, x - 14); }
    private int earningsCtrlX(int x, int w) { return x + w + 39 <= width ? x + w + 5 : Math.max(1, x - 39); }
    private static boolean hitEye(double mx, double my, int ex, int ey) { return mx >= ex && mx < ex + 10 && my >= ey && my < ey + 10; }
    private static boolean hitBox(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }
    private static boolean earningsRowVis(EarningsHudStack.Row r) { var c = ToolkitConfig.get(); return r == EarningsHudStack.Row.MONEY ? (c.cropEarningsHud || c.fishEarningsHud) : r == EarningsHudStack.Row.XP ? c.xpEarningsHud : c.cropHarvestHud; }

    private List<HudPart> hudParts() {
        var mc = Minecraft.getInstance(); var c = ToolkitConfig.get(); String bone = BoneLeggingsTracker.previewLabel();
        return List.of(
            new HudPart(2, BoosterStatsManager.averageLabel(), EarningsHud.editorX(mc, width), EarningsHud.editorY(height), c.cropEarningsHud || c.fishEarningsHud || c.xpEarningsHud || c.cropHarvestHud),
            new HudPart(6, bone, BoosterHudOverlay.boneLeggingsX(mc, bone), BoosterHudOverlay.boneLeggingsY(mc), c.boneLeggingsHud),
            new HudPart(7, "Treasure chests", TreasureChestTracker.x(mc, true), TreasureChestTracker.y(mc, true), c.treasureChestHud),
            new HudPart(8, "Voice & music", VoiceMusicHud.x(mc, true), VoiceMusicHud.y(mc), c.voiceMusicHud),
            new HudPart(RUNE_HUD_ID, "Rune cooldowns", RuneCooldownHud.x(width), RuneCooldownHud.previewY(height), c.runeCooldownHudVisible));
    }
    private int partW(HudPart p, Minecraft mc) { return switch (p.id()) { case RUNE_HUD_ID -> RuneCooldownHud.width(); case 8 -> VoiceMusicHud.width(mc, true); case 7 -> TreasureChestTracker.width(mc, true); case 6 -> BoneLeggingsTracker.getWidth(mc); case 2 -> EarningsHud.editorWidth(mc); default -> font.width(p.text()); }; }
    private int partH(HudPart p) { return switch (p.id()) { case RUNE_HUD_ID -> RuneCooldownHud.previewHeight(); case 8 -> VoiceMusicHud.height(); case 7 -> TreasureChestTracker.height(true); case 6 -> BoneLeggingsTracker.getHeight(); case 2 -> EarningsHud.editorHeight(); default -> 11; }; }
    private static String hudName(int id) { return switch (id) { case 1 -> "Booster timers"; case 2 -> "Earnings"; case 6 -> "Bone Leggings"; case 7 -> "Treasure chests"; case 8 -> "Voice & music"; case RUNE_HUD_ID -> "Rune cooldowns"; default -> "HUD element"; }; }
    private static boolean hudVis(int id) { var c = ToolkitConfig.get(); return switch (id) { case 1 -> c.boosterHud || c.xpBoosterHud; case 2 -> c.cropEarningsHud || c.fishEarningsHud || c.xpEarningsHud || c.cropHarvestHud; case 6 -> c.boneLeggingsHud; case 7 -> c.treasureChestHud; case 8 -> c.voiceMusicHud; case RUNE_HUD_ID -> c.runeCooldownHudVisible; default -> true; }; }

    private int hoveredHudId(double mx, double my, Minecraft mc, int bx, int by, List<HudPart> parts) {
        if (hitBox(mx, my, dockX(), dockY(), DOCK_W, DOCK_H)) return 0;
        var hud = ToolkitAppearance.hud(); int tx = eyeX(bx, hud.timerWidth());
        for (var t : BoosterTimers.Type.values()) { int ry = by + t.ordinal() * hud.timerSpacing(); if (hitEye(mx, my, tx, ry - 10) || hitBox(mx, my, bx - 4, ry - 12, hud.timerWidth() + 8, hud.timerHeight() + 17)) return 1; }
        for (var p : parts) {
            int pw = partW(p, mc), ph = partH(p), pad = p.id() >= 6 ? 2 : 3;
            if (p.id() == 2) {
                int cx = earningsCtrlX(p.x(), pw), cb = EarningsHud.editorControlY(p.y(), EarningsHudStack.Row.values().length - 1) + 10;
                if (hitBox(mx, my, cx, p.y() - 2, 34, Math.max(ph + 2, cb - p.y() + 2)) || hitBox(mx, my, p.x() - pad, p.y() - pad, pw + pad * 2, ph + pad * 2)) return 2;
            } else if (hitEye(mx, my, eyeX(p.x(), pw), p.y() - pad) || hitBox(mx, my, p.x() - pad, p.y() - pad, pw + pad * 2, ph + pad * 2)) return p.id();
        }
        return 0;
    }

    private void renderLayout(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var mc = Minecraft.getInstance(); g.fill(0, 0, width, height, 0x3506090E);
        var hud = ToolkitAppearance.hud(); var cfg = ToolkitConfig.get();
        int bx = BoosterHudOverlay.getBarX(width), by = BoosterHudOverlay.getBarY(mc);
        var parts = hudParts();
        if (dragging != 0) {
            int ax = bx, ay = by, aw = hud.timerWidth(), ah = hud.timerSpacing() + hud.timerHeight();
            if (dragging != 1) for (var p : parts) if (p.id() == dragging) { ax = p.x(); ay = p.y(); aw = partW(p, mc); ah = partH(p); break; }
            int cx = width / 2, cy = height / 2, dim = 0x22FFFFFF, act = 0xAAE5254A;
            g.fill(cx, 4, cx + 1, height - 4, Math.abs(ax + aw / 2 - cx) <= 2 ? act : dim);
            g.fill(4, cy, width - 4, cy + 1, Math.abs(ay + ah / 2 - cy) <= 2 ? act : dim);
            if (Math.abs(ax - 12) <= 2) g.fill(12, 4, 13, height - 4, act);
            if (Math.abs(ax + aw - (width - 12)) <= 2) g.fill(width - 12, 4, width - 11, height - 4, act);
            if (Math.abs(ay - 12) <= 2) g.fill(4, 12, width - 4, 13, act);
            if (Math.abs(ay + ah - (height - 12)) <= 2) g.fill(4, height - 12, width - 4, height - 11, act);
        }
        int hov = dragging == 0 ? hoveredHudId(mx, my, mc, bx, by, parts) : 0;
        if (dragging != 0) selectedHudId = dragging; else if (hov != 0) selectedHudId = hov;
        int actId = dragging != 0 ? dragging : hov != 0 ? hov : selectedHudId;
        int tx = eyeX(bx, hud.timerWidth());
        for (var t : BoosterTimers.Type.values()) {
            int ry = by + t.ordinal() * hud.timerSpacing(); boolean vis = t == BoosterTimers.Type.MONEY ? cfg.boosterHud : cfg.xpBoosterHud;
            BoosterHudOverlay.renderTimerBar(g, mc, bx, ry, t == BoosterTimers.Type.MONEY ? hud.moneyLabel() + " +39%: §f0m 42s" : hud.xpLabel() + " +150%: §f2m 10s", t == BoosterTimers.Type.MONEY ? .7f : .85f, t, false);
            BoosterHudOverlay.renderEditFrame(g, font, bx - 4, ry - 12, hud.timerWidth() + 8, hud.timerHeight() + 17, vis, actId == 1, actId == 1 && t.ordinal() == 0 ? "Booster timers" : null);
            BoosterHudOverlay.renderEyePill(g, tx, ry - 10, vis, hitEye(mx, my, tx, ry - 10));
        }
        for (var p : parts) {
            int pw = partW(p, mc), ph = partH(p); boolean pa = actId == p.id(); String badge = pa ? hudName(p.id()) : null;
            if (p.id() == 2) {
                var order = cfg.earningsHudOrder(); EarningsHud.renderEditorPreview(g, mc, p.x(), p.y());
                BoosterHudOverlay.renderEditFrame(g, font, p.x() - 2, p.y() - 2, pw + 4, ph + 4, p.visible(), pa, badge);
                int cx = earningsCtrlX(p.x(), pw);
                for (int i = 0; i < order.size(); i++) {
                    int py = EarningsHud.editorControlY(p.y(), i); boolean up = i > 0, dn = i < order.size() - 1;
                    BoosterHudOverlay.renderEyePill(g, cx, py, earningsRowVis(order.get(i)), hitEye(mx, my, cx, py));
                    BoosterHudOverlay.renderArrowPill(g, cx + 12, py, true, up, up && hitEye(mx, my, cx + 12, py));
                    BoosterHudOverlay.renderArrowPill(g, cx + 24, py, false, dn, dn && hitEye(mx, my, cx + 24, py));
                }
            } else {
                switch (p.id()) { case RUNE_HUD_ID -> RuneCooldownHud.preview(g, mc); case 8 -> VoiceMusicHud.render(g, mc, true); case 7 -> TreasureChestTracker.render(g, mc, true); case 6 -> BoneLeggingsTracker.renderWidget(g, mc, p.x(), p.y(), true); }
                BoosterHudOverlay.renderEditFrame(g, font, p.x() - 2, p.y() - 2, pw + 4, ph + 4, p.visible(), pa, badge);
                int ex = eyeX(p.x(), pw); BoosterHudOverlay.renderEyePill(g, ex, p.y() - 2, p.visible(), hitEye(mx, my, ex, p.y() - 2));
            }
        }
        int dx = dockX(), dy = dockY(), py = dy + 3, rx = dx + DOCK_PAD, doneX = rx + DOCK_PILL_W + DOCK_GAP;
        var pal = ToolkitTheme.palette();
        ToolkitTheme.shadow(g, dx, dy, DOCK_W, DOCK_H, 5); ToolkitTheme.fillRound(g, dx, dy, DOCK_W, DOCK_H, 5, pal.panel()); ToolkitTheme.outlineRound(g, dx, dy, DOCK_W, DOCK_H, 5, pal.border());
        boolean conf = System.currentTimeMillis() < layoutResetConfirmUntil;
        renderDockPill(g, conf ? "Confirm" : "Reset", rx, py, hitBox(mx, my, rx, py, DOCK_PILL_W, DOCK_PILL_H), conf);
        renderDockPill(g, "Done", doneX, py, hitBox(mx, my, doneX, py, DOCK_PILL_W, DOCK_PILL_H), !conf);
        String status = dragging != 0 ? "Moving: " + hudName(dragging) + " · Hold Shift to snap"
            : actId == RUNE_HUD_ID ? (cfg.runeCooldownHudStyle.matchesEarningsSize() ? "Matches earnings size (" + cfg.earningsHudSize + "%) · Drag to move" : cfg.runeCooldownHudSize + "% · Drag to move · Scroll to resize")
            : actId == 2 ? "Earnings (" + cfg.earningsHudSize + "%) · Drag · Scroll to resize · Eye / ^v"
            : hov != 0 ? hudName(hov) + " · " + (hudVis(hov) ? "Visible" : "Hidden") + " · Drag, arrows to nudge, click eye"
            : selectedHudId != 0 ? hudName(selectedHudId) + " · Arrows to nudge (Shift 5px) · Esc to return" : hud.editorHint();
        String st = font.plainSubstrByWidth(status, Math.max(0, width - 16));
        int sc = dragging != 0 || hov != 0 || selectedHudId != 0 ? ToolkitPalette.DARK.text() : ToolkitPalette.DARK.muted();
        if (actId == RUNE_HUD_ID) { int sw = font.width(st) + 12; ToolkitTheme.fillRound(g, (width - sw) / 2, height - 15, sw, 14, 4, pal.panel()); sc = pal.text(); }
        g.centeredText(font, Component.literal(st), width / 2, height - 12, sc);
        super.extractRenderState(g, mx, my, tick);
    }

    private void renderDockPill(GuiGraphicsExtractor g, String label, int x, int y, boolean hov, boolean pri) {
        var p = ToolkitTheme.palette();
        ToolkitTheme.fillRound(g, x, y, DOCK_PILL_W, DOCK_PILL_H, 3, hov ? p.hover() : pri ? p.accentSurface() : p.surface());
        ToolkitTheme.outlineRound(g, x, y, DOCK_PILL_W, DOCK_PILL_H, 3, pri ? p.accentTrack() : hov ? p.accent() : p.border());
        ToolkitTheme.text(g, font, label, x + (DOCK_PILL_W - ToolkitTheme.textWidth(font, label)) / 2, y + (DOCK_PILL_H - 8) / 2, pri ? p.accent() : p.text());
    }

    private void resetHudPositions() {
        var cfg = ToolkitConfig.get(); var c = ModConfig.getInstance();
        c.setPosition(ModConfig.Position.TOP_CENTER); c.setOffset(0, 0); c.setAveragePosition(12, 42);
        cfg.setEarningsHudOrder(EarningsHudStack.DEFAULT_ORDER);
        cfg.fishHudX = 12; cfg.fishHudY = 58; cfg.xpHudX = 12; cfg.xpHudY = 74; cfg.cropHarvestHudX = 12; cfg.cropHarvestHudY = 90;
        cfg.boneLeggingsHudX = -1; cfg.boneLeggingsHudY = 12; cfg.treasureHudX = -1; cfg.treasureHudY = 48; cfg.voiceHudX = 12; cfg.voiceHudY = 110;
        RuneCooldownHud.resetPosition(cfg); persist();
    }

    // --- Input handling ---

    @Override public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (dropdown != null) { if (v != 0) highlightOption(highlighted + (v < 0 ? 1 : -1)); return true; }
        if (page == 5 && v != 0 && dragging == 0) {
            var mc = Minecraft.getInstance(); int hov = hoveredHudId(mx, my, mc, BoosterHudOverlay.getBarX(width), BoosterHudOverlay.getBarY(mc), hudParts());
            if (hov == RUNE_HUD_ID) { RuneCooldownHud.changeSize(v > 0 ? 1 : -1); persist(); return true; }
            if (hov == 2) { EarningsHud.changeSize(v > 0 ? 1 : -1); persist(); return true; }
        }
        if (bindingTarget == 0 && page != 5 && mx >= layout.bodyX() && mx <= layout.bodyX() + layout.bodyWidth() && my >= layout.bodyY() && my < layout.footerY()) { scroll += (int) (-v * 26); updateControls(); return true; }
        return super.mouseScrolled(mx, my, h, v);
    }

    private boolean navigateBack() {
        if (page == 5) { go(layoutReturnPage); return true; }
        if (!query.isEmpty()) { searchBox.setValue(""); return true; }
        if (subPage != null) { exitSub(); return true; }
        if (page == 1 && "History".equals(activeTopic()) && boosterHistorySelectedId >= 0) { boosterHistorySelectedId = -1; scroll = boosterHistorySavedScroll; clearBody(); buildBody(); return true; }
        if (page == 13 && "Item stats".equals(activeTopic()) && statsProfileId != null) {
            if (statsSessionId != null) { statsSessionId = null; scroll = statsSessionScroll; refreshBody(); return true; }
            statsProfileId = null; scroll = 0; refreshBody(); return true;
        }
        return false;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (dropdown != null) {
            switch (e.key()) {
                case GLFW.GLFW_KEY_UP -> highlightOption(highlighted - 1);
                case GLFW.GLFW_KEY_DOWN -> highlightOption(highlighted + 1);
                case GLFW.GLFW_KEY_HOME -> highlightOption(0);
                case GLFW.GLFW_KEY_END -> highlightOption(dropdown.labels().size() - 1);
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> chooseOption(highlighted);
                case GLFW.GLFW_KEY_ESCAPE -> dropdown = null;
                case GLFW.GLFW_KEY_TAB -> { dropdown = null; return super.keyPressed(e); }
            }
            return true;
        }
        if (bindingTarget > 0) {
            if (e.key() != GLFW.GLFW_KEY_ESCAPE) {
                int k = e.key() == GLFW.GLFW_KEY_DELETE || e.key() == GLFW.GLFW_KEY_BACKSPACE ? GLFW.GLFW_KEY_UNKNOWN : e.key();
                KeyMapping t = switch (bindingTarget) { case 1 -> ToolkitMod.menuKey; case 2 -> ToolkitMod.blackoutKey; case 4 -> ToolkitMod.fullBrightKey; case 5 -> ToolkitMod.earningsDetailsKey; default -> ToolkitMod.sellAllKey; };
                t.setKey(InputConstants.Type.KEYSYM.getOrCreate(k)); KeyMapping.resetMapping(); Minecraft.getInstance().options.save();
            }
            bindingTarget = 0; return true;
        }
        if (page != 5 && e.key() == GLFW.GLFW_KEY_F && (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) { setFocused(searchBox); return true; }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE && navigateBack()) return true;
        if (page == 5 && selectedHudId != 0) {
            if (selectedHudId == RUNE_HUD_ID && (e.key() == GLFW.GLFW_KEY_MINUS || e.key() == GLFW.GLFW_KEY_KP_SUBTRACT || e.key() == GLFW.GLFW_KEY_EQUAL || e.key() == GLFW.GLFW_KEY_KP_ADD)) {
                RuneCooldownHud.changeSize(e.key() == GLFW.GLFW_KEY_MINUS || e.key() == GLFW.GLFW_KEY_KP_SUBTRACT ? -1 : 1); persist(); return true;
            }
            int st = shiftDown() || (e.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? 5 : 1;
            int dx = e.key() == GLFW.GLFW_KEY_LEFT ? -st : e.key() == GLFW.GLFW_KEY_RIGHT ? st : 0;
            int dy = e.key() == GLFW.GLFW_KEY_UP ? -st : e.key() == GLFW.GLFW_KEY_DOWN ? st : 0;
            if (dx != 0 || dy != 0) { nudgeHudPart(selectedHudId, dx, dy); persist(); return true; }
        }
        if (page != 5 && !(getFocused() instanceof EditBox) && (e.key() == GLFW.GLFW_KEY_PAGE_DOWN || e.key() == GLFW.GLFW_KEY_PAGE_UP)) {
            scroll += (e.key() == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1) * Math.max(24, layout.viewport() - 24); updateControls(); return true;
        }
        return super.keyPressed(e);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean handled) {
        if (dropdown != null) { int i = optionAt(e.x(), e.y()); if (i >= 0 && e.button() == 0) chooseOption(i); else dropdown = null; return true; }
        if (bindingTarget > 0) return true;
        if ((e.button() == 3 || e.button() == 4) && navigateBack()) return true;
        if (page == 5 && e.button() == 0) {
            int dx = dockX(), dy = dockY(), py = dy + 3, rx = dx + DOCK_PAD, doneX = rx + DOCK_PILL_W + DOCK_GAP;
            if (hitBox(e.x(), e.y(), rx, py, DOCK_PILL_W, DOCK_PILL_H)) {
                long now = System.currentTimeMillis();
                if (now < layoutResetConfirmUntil) { resetHudPositions(); layoutResetConfirmUntil = 0; } else layoutResetConfirmUntil = now + 3000L;
                return true;
            }
            layoutResetConfirmUntil = 0;
            if (hitBox(e.x(), e.y(), doneX, py, DOCK_PILL_W, DOCK_PILL_H)) { go(layoutReturnPage); return true; }
            if (hitBox(e.x(), e.y(), dx, dy, DOCK_W, DOCK_H)) return true;
            var mc = Minecraft.getInstance(); var cfg = ToolkitConfig.get(); var hud = ToolkitAppearance.hud();
            int bx = BoosterHudOverlay.getBarX(width), by = BoosterHudOverlay.getBarY(mc), tx = eyeX(bx, hud.timerWidth());
            for (var p : hudParts()) {
                int pw = partW(p, mc);
                if (p.id() == 2) {
                    int cx = earningsCtrlX(p.x(), pw); var order = cfg.earningsHudOrder();
                    for (int i = 0; i < order.size(); i++) {
                        var r = order.get(i); int ey = EarningsHud.editorControlY(p.y(), i);
                        if (hitEye(e.x(), e.y(), cx, ey)) {
                            selectedHudId = 2;
                            if (r == EarningsHudStack.Row.MONEY) { boolean n = !(cfg.cropEarningsHud || cfg.fishEarningsHud); cfg.cropEarningsHud = cfg.fishEarningsHud = n; }
                            else if (r == EarningsHudStack.Row.XP) cfg.xpEarningsHud = !cfg.xpEarningsHud; else cfg.cropHarvestHud = !cfg.cropHarvestHud;
                            persist(); return true;
                        }
                        if (i > 0 && hitEye(e.x(), e.y(), cx + 12, ey)) { selectedHudId = 2; cfg.moveEarningsHudRow(r, -1); persist(); return true; }
                        if (i < order.size() - 1 && hitEye(e.x(), e.y(), cx + 24, ey)) { selectedHudId = 2; cfg.moveEarningsHudRow(r, 1); persist(); return true; }
                    }
                    continue;
                }
                if (hitEye(e.x(), e.y(), eyeX(p.x(), pw), p.y() - 2)) {
                    selectedHudId = p.id();
                    if (p.id() == 6) cfg.boneLeggingsHud = !cfg.boneLeggingsHud; else if (p.id() == 7) cfg.treasureChestHud = !cfg.treasureChestHud;
                    else if (p.id() == 8) cfg.voiceMusicHud = !cfg.voiceMusicHud; else if (p.id() == RUNE_HUD_ID) cfg.runeCooldownHudVisible = !cfg.runeCooldownHudVisible;
                    persist(); return true;
                }
            }
            for (var t : BoosterTimers.Type.values()) if (hitEye(e.x(), e.y(), tx, by + t.ordinal() * hud.timerSpacing() - 10)) {
                selectedHudId = 1; if (t == BoosterTimers.Type.MONEY) cfg.boosterHud = !cfg.boosterHud; else cfg.xpBoosterHud = !cfg.xpBoosterHud; persist(); return true;
            }
            for (var p : hudParts()) {
                int pw = partW(p, mc), ph = partH(p), pad = p.id() >= 6 ? 2 : 3;
                if (hitBox(e.x(), e.y(), p.x() - pad, p.y() - pad, pw + pad * 2, ph + pad * 2)) { dragging = selectedHudId = p.id(); grabX = e.x() - p.x(); grabY = e.y() - p.y(); return true; }
            }
            if (hitBox(e.x(), e.y(), bx - 4, by - 12, hud.timerWidth() + 8, hud.timerSpacing() + hud.timerHeight() + 17)) {
                var c = ModConfig.getInstance(); c.setOffset(bx - 10, by - 16); c.setPosition(ModConfig.Position.TOP_LEFT); dragging = selectedHudId = 1; grabX = e.x() - bx; grabY = e.y() - by; return true;
            }
            selectedHudId = 0;
        }
        if (page != 5 && e.button() == 0) {
            int maxS = layout.maxScroll(contentHeight);
            if (maxS > 0 && e.x() >= scrollbarX() - 4 && e.x() <= scrollbarX() + 6 && e.y() >= layout.bodyY() && e.y() <= layout.bodyY() + layout.viewport()) {
                int tr = layout.viewport(), th = scrollbarThumb(tr), ty = scrollbarThumbY(tr, th, maxS);
                draggingScrollbar = true;
                if (e.y() >= ty && e.y() <= ty + th) scrollbarGrabOffset = (int) (e.y() - ty);
                else { scrollbarGrabOffset = th / 2; setScrollFromThumbY(e.y() - scrollbarGrabOffset, tr, th, maxS); }
                setDragging(true); return true;
            }
        }
        return super.mouseClicked(e, handled);
    }

    private boolean shiftDown() { long h = Minecraft.getInstance().getWindow().handle(); return GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS || GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS; }
    private int clampSnapX(int x, int w, int min, int max, boolean snap) {
        if (!snap) return Math.clamp(x, min, max);
        int cx = (width - w) / 2; if (Math.abs(x - cx) <= 3) return Math.clamp(cx, min, max);
        if (shiftDown()) { if (Math.abs(x - 12) <= 6) return Math.clamp(12, min, max); if (Math.abs(x + w - (width - 12)) <= 6) return Math.clamp(width - 12 - w, min, max); }
        return Math.clamp(x, min, max);
    }
    private int clampSnapY(int y, int h, int min, int max, boolean snap) {
        if (snap && shiftDown()) {
            int cy = (height - h) / 2; if (Math.abs(y - cy) <= 6) return Math.clamp(cy, min, max);
            if (Math.abs(y - 12) <= 6) return Math.clamp(12, min, max);
            if (Math.abs(y + h - (height - 12)) <= 6) return Math.clamp(height - 12 - h, min, max);
        }
        return Math.clamp(y, min, max);
    }
    private void nudgeHudPart(int id, int dx, int dy) {
        var mc = Minecraft.getInstance();
        if (id == 1) { moveHudPart(1, BoosterHudOverlay.getBarX(width) + dx, BoosterHudOverlay.getBarY(mc) + dy, false); return; }
        hudParts().stream().filter(p -> p.id() == id).findFirst().ifPresent(p -> moveHudPart(id, p.x() + dx, p.y() + dy, false));
    }
    private boolean moveHudPart(int id, int rx, int ry, boolean snap) {
        var mc = Minecraft.getInstance(); var cfg = ToolkitConfig.get();
        switch (id) {
            case RUNE_HUD_ID -> { int pw = RuneCooldownHud.width(), ph = RuneCooldownHud.previewHeight(); cfg.runeCooldownHudX = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); cfg.runeCooldownHudY = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); if (!cfg.runeCooldownHudStyle.isCustom()) cfg.runeCooldownHudStyle = RuneCooldownHud.Style.COMPACT; return true; }
            case 8 -> { int pw = VoiceMusicHud.width(mc, true), ph = VoiceMusicHud.height(); cfg.voiceHudX = clampSnapX(rx, pw, 4, Math.max(4, width - pw - 4), snap); cfg.voiceHudY = clampSnapY(ry, ph, 4, Math.max(4, height - ph - 4), snap); return true; }
            case 7 -> { int pw = TreasureChestTracker.width(mc, true), ph = TreasureChestTracker.height(true); cfg.treasureHudX = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); cfg.treasureHudY = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); return true; }
            case 6 -> { int pw = BoneLeggingsTracker.getWidth(mc), ph = BoneLeggingsTracker.getHeight(); cfg.boneLeggingsHudX = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); cfg.boneLeggingsHudY = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); return true; }
            case 2 -> { int pw = EarningsHud.editorWidth(mc), ph = EarningsHud.editorHeight(); ModConfig.getInstance().setAveragePosition(clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap), clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap)); return true; }
            case 1 -> { var h = ToolkitAppearance.hud(); int pw = h.timerWidth(), ph = h.timerSpacing() + h.timerHeight(); var mc2 = ModConfig.getInstance(); if (!snap) mc2.setPosition(ModConfig.Position.TOP_LEFT); mc2.setOffset(clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap) - 10, clampSnapY(ry, ph, 14, Math.max(14, height - 19 - h.timerHeight() - h.timerSpacing()), snap) - 16); return true; }
            default -> { return false; }
        }
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (page != 5 && draggingScrollbar) { int maxS = layout.maxScroll(contentHeight); if (maxS > 0) setScrollFromThumbY(e.y() - scrollbarGrabOffset, layout.viewport(), scrollbarThumb(layout.viewport()), maxS); return true; }
        if (dragging != 0 && moveHudPart(dragging, (int) (e.x() - grabX), (int) (e.y() - grabY), true)) return true;
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (draggingScrollbar) { draggingScrollbar = false; setDragging(false); return true; }
        if (dragging != 0) { dragging = 0; persist(); return true; }
        return super.mouseReleased(e);
    }

    // --- Inner button widgets & formatters ---

    private final class BreadcrumbButton extends Button {
        private final String back, cur;
        BreadcrumbButton(String back, String cur, Runnable onBack, int x, int y, int w) { super(x, y, w, 20, Component.literal(back + " / " + cur), b -> onBack.run(), DEFAULT_NARRATION); this.back = back; this.cur = cur; }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float t) { ToolkitButton.renderBreadcrumb(g, font, getX(), getY(), getWidth(), getHeight(), isHoveredOrFocused(), isFocused(), active, back, cur); }
    }

    private final class SearchHeaderButton extends Button {
        private final String heading;
        SearchHeaderButton(String h, int x, int y, int w, OnPress p) { super(x, y, w, 16, Component.literal(h), p, DEFAULT_NARRATION); heading = h; }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float t) {
            var p = ToolkitTheme.palette(); boolean hov = isHoveredOrFocused() && active;
            if (hov) { ToolkitTheme.fillRound(g, getX(), getY(), getWidth(), getHeight(), 3, p.surface()); ToolkitTheme.outlineRound(g, getX(), getY(), getWidth(), getHeight(), 3, isFocused() ? p.accent() : p.border()); }
            int c = hov ? p.accent() : p.muted();
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(heading), Math.max(0, getWidth() - 24)), getX() + 6, getY() + 4, c);
            ToolkitTheme.text(g, font, ">", getX() + getWidth() - 12, getY() + 4, c);
        }
    }

    private final class HistoryRowButton extends Button {
        private final BoosterHistory.Entry e;
        HistoryRowButton(BoosterHistory.Entry e, int x, int y, int w, OnPress p) { super(x, y, w, 28, Component.literal(e.source), p, DEFAULT_NARRATION); this.e = e; }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float t) {
            var p = ToolkitTheme.palette(); int x = getX(), y = getY(), w = getWidth(), h = getHeight(); boolean hov = isHoveredOrFocused() && active;
            ToolkitTheme.fillRound(g, x, y, w, h, 4, hov ? p.hover() : p.surface());
            ToolkitTheme.outlineRound(g, x, y, w, h, 4, isFocused() ? p.accent() : hov ? p.accentTrack() : p.border());
            ItemStack icon = historyIcon(e); int tx = x + (!icon.isEmpty() ? 28 : 8); if (!icon.isEmpty()) g.item(icon, x + 7, y + 6);
            String bonus = e.excluded ? "Unavailable" : "+" + BoosterStatsManager.formatMoney(e.bonus);
            int bx = x + w - 20 - ToolkitTheme.textWidth(font, bonus), mw = Math.max(20, bx - tx - 8);
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(e.source), mw), tx, y + 5, p.text());
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(e.percentage > 0 ? "+" + e.percentage + "% · " + (e.durationSeconds < 0 ? "?" : fmtDur(e.durationSeconds)) : e.effect), mw), tx, y + 16, p.muted());
            ToolkitTheme.text(g, font, bonus, bx, y + 10, p.accent());
            ToolkitTheme.text(g, font, ">", x + w - 12, y + 10, hov ? p.accent() : p.muted());
        }
    }

    private final class StylePreviewButton extends Button {
        private final String label, desc; private final BooleanSupplier sel; private final StageRenderer stage; private final boolean wide;
        StylePreviewButton(String l, String d, BooleanSupplier s, Runnable onSel, StageRenderer st, int x, int y, int w, int h, boolean wide) {
            super(x, y, w, h, Component.literal(l), b -> onSel.run(), DEFAULT_NARRATION); label = l; desc = d; sel = s; stage = st; this.wide = wide;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float t) {
            var p = ToolkitTheme.palette(); boolean selected = sel.getAsBoolean(), hov = isHoveredOrFocused() && active;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), bw = selected ? ToolkitTheme.textWidth(font, "Active") + 8 : 0;
            ToolkitTheme.card(g, x, y, w, h, 4, hov && !selected ? p.hover() : p.surface(), selected || isFocused() ? p.accent() : hov ? p.accentTrack() : p.border());
            if (selected) g.fill(x + 1, y + 4, x + 3, y + h - 4, p.accent());
            int sx, sy, sw, sh;
            if (wide && w >= 220) {
                sw = Math.min(182, Math.max(114, w / 2 - 4)); int lw = w - sw - 18, tmw = Math.max(20, lw - (selected ? bw + 4 : 0));
                String cl = ToolkitTheme.clipText(font, Component.literal(label), tmw);
                ToolkitTheme.text(g, font, cl, x + 8, y + 11, selected ? p.accent() : p.text());
                if (selected) { int bx = x + 8 + ToolkitTheme.textWidth(font, cl) + 6; if (bx + bw <= x + 8 + lw) { ToolkitTheme.fillRound(g, bx, y + 9, bw, 11, 3, p.accent()); ToolkitTheme.text(g, font, "Active", bx + 4, y + 11, 0xFFFFFFFF); } }
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(desc), lw), x + 8, y + 25, p.muted(), ToolkitTheme.MENU_HELP_SCALE);
                sx = x + w - sw - 6; sy = y + 5; sh = h - 10;
            } else {
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), Math.max(20, w - 14 - (selected ? bw + 4 : 0))), x + 7, y + 5, selected ? p.accent() : p.text());
                if (selected) { ToolkitTheme.fillRound(g, x + w - bw - 5, y + 3, bw, 11, 3, p.accent()); ToolkitTheme.text(g, font, "Active", x + w - bw - 1, y + 5, 0xFFFFFFFF); }
                sx = x + 6; sy = y + 17; sw = w - 12; sh = h - 22;
            }
            ToolkitTheme.fillRound(g, sx, sy, sw, sh, 3, 0xFF131720); ToolkitTheme.outlineRound(g, sx, sy, sw, sh, 3, p.border());
            g.enableScissor(sx + 1, sy + 1, sx + sw - 1, sy + sh - 1);
            stage.render(g, Minecraft.getInstance(), sx + 1, sy + 1, sw - 2, sh - 2);
            g.disableScissor();
        }
    }

    private ItemStack historyIcon(BoosterHistory.Entry e) { return Minecraft.getInstance().level == null ? ItemStack.EMPTY : boosterHistoryIcons.computeIfAbsent(e.id, k -> BoosterSources.icon(e)); }
    private static String fmtDur(long s) { return s < 60 ? s + "s" : s / 60 + "m " + s % 60 + "s"; }
    private static String statsTime(long ms) { long s = ms / 1000; return s >= 3600 ? String.format(Locale.ROOT, "%dh %02dm", s / 3600, s / 60 % 60) : s >= 60 ? String.format(Locale.ROOT, "%dm %02ds", s / 60, s % 60) : s + "s"; }
    private static double statsCropPrice() { var c = ToolkitConfig.get(); return c.realmCropIncome ? c.realmIgmPerMillion() : 0; }
    private static boolean statsWithBoosters() { return ModConfig.getInstance().includesBoostersInAverage(); }
    private static double statsIncome(ItemStatsHistory.Totals t) { var c = ToolkitConfig.get(); return t.income(!statsWithBoosters(), c.includeGoldShards, c.goldShardIgm(), statsCropPrice()); }
    private static String statsRate(ItemStatsHistory.Totals t, double v) { return BoosterStatsManager.formatMoney(t.hourly(v)) + "/h"; }
    private static String statsRate(ItemStatsHistory.Totals t) { return statsRate(t, statsIncome(t)); }
    private static String timerStatus(BoosterTimers.Type t) { long now = System.currentTimeMillis(); var tm = BoosterManager.timers; var c = tm.clock(t); return t.label + ": " + (c.active(now) ? "+" + tm.percentage(t) + "% · " + BoosterTimers.formatTime(c.remaining(now), c.hasTimer(now)) : "Inactive"); }
    private static String fishMarketStatus() { var m = FishMarketPrices.INSTANCE.state(); return m.unavailable() ? (m.hasSnapshot() ? "Offline · last market prices" : "Offline · saved manual prices") : m.hasSnapshot() ? "Live · refreshes on open and every 12h" : "Connecting · saved manual prices"; }
    private static String updateStatusText() { return switch (UpdateManager.getState()) { case IDLE -> "Status: Idle"; case CHECKING -> "Status: Checking for updates..."; case UPDATE_AVAILABLE -> "Update available: v" + UpdateManager.getLatestVersion(); case UP_TO_DATE -> "Status: Up to date"; case DOWNLOADING -> "Status: Downloading v" + UpdateManager.getLatestVersion() + "..."; case READY_RESTART -> "Update ready — restart Minecraft to apply"; case ERROR -> "Error: " + (UpdateManager.getLastError().isEmpty() ? "Update check failed" : UpdateManager.getLastError()); }; }
    private static String updateButtonText() { return switch (UpdateManager.getState()) { case CHECKING -> "Checking for updates..."; case UPDATE_AVAILABLE -> "Update to v" + UpdateManager.getLatestVersion(); case DOWNLOADING -> "Downloading..."; case READY_RESTART -> "Restart Game"; default -> "Check for updates"; }; }

    private void persist() { ToolkitConfig.get().save(); ModConfig.getInstance().save(); ToolkitMod.FISHING.settings().save(); }
    @Override public void removed() { rememberMenu(); persist(); Minecraft.getInstance().options.save(); }
    @Override public void onClose() { persist(); Minecraft.getInstance().setScreenAndShow(parent); }
    @Override public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }
}
