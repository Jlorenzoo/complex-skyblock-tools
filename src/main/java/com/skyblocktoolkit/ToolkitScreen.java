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
    private McMmoTimers.Skill mcMmoSkill = McMmoTimers.Skill.TERRA;
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/logo.png");
    private static final DateTimeFormatter HISTORY_DATE = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss");
    private static final DateTimeFormatter STATS_DATE = DateTimeFormatter.ofPattern("dd MMM HH:mm");
    static final int PRICES_PAGE = 14, HAUL_PAGE = 15, OVERVIEW_PAGE = 16;
    static final String FISH_HISTORY = "Fish History";
    private static final String FISH_TAB = "Fish";
    private static final int FISH_SELECTOR_HEIGHT = 18, FISH_SELECTOR_SPACE = 22;
    private static final List<FishPane> FISH_PANES = List.of(
        new FishPane("Fish (/sell)", "Shop", "/sell", "Server shop prices & fish shop"),
        new FishPane("Fish (/pw)", "Player shops", "/pw", "Fish estimates, market sync & player offers"),
        new FishPane(FISH_HISTORY, "History", "Trend", "Daily server sell prices for four fish"));
    private static final int OPTION_H = 16, RUNE_HUD_ID = 9, CATCH_HUD_ID = 10, CHEF_HUD_ID = 11, EVENTS_HUD_ID = 12, MCMMO_HUD_ID = 13, HAUL_ROW_H = 16, HAUL_ROW_STEP = 13, BANK_HUD_ID = 20;
    private enum Dock { RESET, GRID, PREVIOUS, SOLO, NEXT, DONE }
    private static final Dock[] DOCK = Dock.values();
    private static final int DOCK_PILL_W = 44, DOCK_PILL_H = 18, DOCK_GAP = 4, DOCK_PAD = 4;
    private static final int DOCK_W = (DOCK_PILL_W + DOCK_GAP) * DOCK.length - DOCK_GAP + DOCK_PAD * 2;
    private static final int DOCK_H = DOCK_PILL_H + 6;
    private boolean soloHud;

    private record Dropdown(Button anchor, List<String> labels, int selected, IntConsumer choose, IntConsumer preview) {
        Dropdown(Button anchor, List<String> labels, int selected, IntConsumer choose) { this(anchor, labels, selected, choose, null); }
    }
    private record SubTab(String label, String compact, String summary) {}
    private record FishPane(String topic, String label, String compact, String summary) {}
    private record SearchTopic(int page, String heading, String section, String subPage) {}
    private record HaulAmount(int top, String title, String amount, ItemStack icon, int titleColor, int amountColor, int offset, int width, int height) {}
    private record Panel(int top, int height, int offset, int width) {
        Panel(int top, int height) { this(top, height, 0, -1); }
    }
    private record Control(AbstractWidget widget, int top, int rowHeight) { Control { top = ToolkitLayout.settingY(top); } }
    private record Label(Supplier<String> text, int top, int color, float scale, int offset, boolean bold) {
        Label { top = ToolkitLayout.settingY(top); scale *= ToolkitTheme.MENU_TEXT_SCALE; }
        Label(Supplier<String> text, int top, int color, float scale, int offset) { this(text, top, color, scale, offset, false); }
        Label(Supplier<String> text, int top, int color, float scale) { this(text, top, color, scale, 0, false); }
    }
    private record StylePreview(Panel bounds, Supplier<String> description, StageRenderer stage) {}
    private record ContentStage(int top, int height, StageRenderer render) {}
    private interface StageRenderer { void render(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h); }
    private record HudPart(int id, String text, int x, int y, boolean visible) {}

    private final Screen parent;
    private Dropdown dropdown;
    private int highlighted, firstOption, page, scroll, contentHeight, dragging, selectedHudId, bindingTarget, chordHeldKey, searchTop, savedScroll;
    private AccessibilityHotkeys.Action chordTarget;
    private int scrollbarGrabOffset, statsSessionScroll, boosterHistorySavedScroll, pricingRevision = PricingSync.revision();
    private int hudGuideX = HudSnapGrid.NO_GUIDE, hudGuideY = HudSnapGrid.NO_GUIDE;
    private boolean hudDragMoved;
    private boolean draggingScrollbar, confirmingHaulReset, rateTestWasActive, hasSubTabBar;
    private int fishContentInset;
    private String lastFishTopic = FISH_PANES.getFirst().topic();
    private double grabX, grabY;
    private long hudResetConfirmUntil, layoutResetConfirmUntil, boosterResetConfirmUntil, lastItemStatsRev = -1, lastBoosterRev = -1, boosterHistorySelectedId = -1, statsUpdated, bankDeleteConfirmUntil, lastBankRev = -1;
    private int bankSavedScroll;
    private ToolkitAppearance.Menu appearance;
    private MenuPlace detailReturn, editorReturn;
    private StylePreview stylePreview;
    private String statsProfileId, statsSessionId, subPage, query = "", cachedHeaderTitle = "", bankGroupDraft = "", bankSelectedGroupId, bankRenameDraft = "";
    private ItemStatsLocation statsArea;
    private ToolkitAudio.Cue audioCue = ToolkitAudio.Cue.BITE;
    private FishMarketPrices.State haulMarket;
    private ToolkitLayout layout;
    private Button topicBack, haulResetButton, clearSearch;
    private EditBox searchBox, bankNewGroupField, bankRenameField;
    private SearchTopic searchTopic;
    private Set<String> searchSettings;

    private final Map<Integer, String> selectedTopics = new HashMap<>();
    private final Map<Long, ItemStack> boosterHistoryIcons = new HashMap<>();
    private final Map<ToolkitButton, ItemStack> statsItemTooltips = new LinkedHashMap<>();
    private final List<Button> subTabButtons = new ArrayList<>();
    private final List<EditBox> settingFields = new ArrayList<>();
    private final List<ToolkitButton> navButtons = new ArrayList<>();
    private final List<Integer> dividers = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private final List<HaulAmount> haulAmounts = new ArrayList<>();
    private final List<Panel> panels = new ArrayList<>();
    private final List<ContentStage> contentStages = new ArrayList<>();

    private static final Map<Integer, List<SubTab>> SECTIONS = Map.of(
        2, List.of(
            new SubTab("Trackers", "Track", "Toggle what Complexify tracks across farming, fishing & XP"),
            new SubTab("Bank tracker", "Bank", "Per-island gold shard banks, groups & low alerts")),
        3, List.of(
            new SubTab("Regular", "Regular", "Bite sound, depleted area alert, earnings & catch popup"),
            new SubTab("Void Rod", "Void", seasonalSubtitle("void_rod", "Seasonal Fishing Rod · Bossbar depth, line-snap & sounds")),
            new SubTab("Oni Rod", "Oni", seasonalSubtitle("oni_rod", "Seasonal Fishing Rod · Cursed Energy chime & sounds"))),
        1, List.of(
            new SubTab("Timers & alerts", "Timers", "Money & XP timers, appearance & alert banners"),
            new SubTab("Coconuts", "Coconuts", "Sound, banners & minimum boost threshold"),
            new SubTab("History", "History", "Bonus earnings, coconut procs & item log")),
        13, List.of(
            new SubTab("Item stats", "Items", "Individual items, sessions & area breakdown"),
            new SubTab("Rate tests", "Rates", "Measure hourly money or Minecraft XP rate")),
        PRICES_PAGE, List.of(
            new SubTab("Farming & GC", "General", "GC exchange rate, Realm crops, shards & Vote Keys"),
            new SubTab(FISH_TAB, FISH_TAB, "Shop prices, player shops & price history"),
            new SubTab("Shared", "Sync", "Automatic updates for everyone using the mod")),
        6, List.of(
            new SubTab("Sounds", "Audio", "Sound Library, volumes & auction sale alerts"),
            new SubTab("Keybinds", "Keys", "Global keybinds & tooltip copy"),
            new SubTab("Display & AFK", "AFK", "Clear Harvest, fullbright, potion icons & AFK blackout"),
            new SubTab("Chat", "Chat", "Chat drag-select, copy, pause & appearance"),
            new SubTab("Updates", "Update", "Auto-join, resource packs & mod updates")));

    private record Category(int page, String title, String compact, String icon) {}

    private static final List<Category> CATEGORIES = List.of(
        new Category(OVERVIEW_PAGE, "Overview", "Home", "overview"),
        new Category(2, "Trackers", "Track", "farm"),
        new Category(3, "Fishing", "Rods", "fish"),
        new Category(1, "Boosters", "Boost", "boost"),
        new Category(HAUL_PAGE, "Current Haul", "Haul", "haul"),
        new Category(13, "Stats", "Stats", "stats"),
        new Category(PRICES_PAGE, "Prices", "Price", "prices"),
        new Category(4, "HUD & Overlays", "HUD", "hud"),
        new Category(6, "Utilities", "Utils", "utils")
    );

    static String categoryTitle(int page) {
        return CATEGORIES.stream().filter(category -> category.page() == page).findFirst().map(Category::title).orElse("");
    }

    private record MenuPlace(int page, String section, String detail, int scroll) {}

    private static final Gson MENU_VIEWS = new Gson();
    private record MenuView(int page, int scroll, int layoutReturnPage, Map<Integer, String> topics, String subPage, int subPageSavedScroll,
                            String query, int savedScroll, String statsProfileId, String statsSessionId, int statsSessionScroll,
                            ItemStatsLocation statsArea, long boosterHistorySelectedId, int boosterHistorySavedScroll,
                            MenuPlace detailReturn, MenuPlace editorReturn) {}

    public ToolkitScreen(Screen parent, int page) { this(parent, page, null); }
    public ToolkitScreen(Screen parent, int page, String topic) {
        super(Component.literal("Complexify"));
        this.parent = parent;
        if (page == 3 && "Current Haul".equals(topic)) { this.page = HAUL_PAGE; topic = null; }
        else this.page = routePage(page);
        if (this.page == 4 && topic != null) {
            subPage = switch (topic) {
                case "mcMMO timers" -> "mcMMO timers";
                case "Events" -> "Events";
                case "Bone Leggings", "Bone Pants" -> "Bone Leggings";
                case "Cooldowns", "Seasonal cooldowns", "Rune cooldowns" -> "Rune cooldowns";
                case "Treasure", "Treasure chests" -> "Treasure chests";
                case "Chef", "Chef timer" -> "Chef timer";
                default -> subPage;
            };
        }
        String resolved = resolveTopic(this.page, topic);
        if (resolved != null) selectedTopics.put(this.page, resolved);
        refreshMarketOnOpen(this.page);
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
        if (s.subPage != null) {
            if (s.page == 6 && "Sound Library & alerts".equals(s.subPage)) {
                s.selectedTopics.put(6, "Sounds");
                s.subPage = null;
            } else if ((s.page == 3 && ("Sounds & volume".equals(s.subPage) || "Sounds & previews".equals(s.subPage) || "Chime sounds & previews".equals(s.subPage)))
                    || (s.page == 1 && "Sound & previews".equals(s.subPage))) {
                s.subPage = null;
            }
        }
        s.detailReturn = view.detailReturn();
        if (s.detailReturn == null && s.subPage != null) {
            s.detailReturn = new MenuPlace(s.page, s.activeTopic(), null, Math.max(0, view.subPageSavedScroll()));
        }
        s.query = view.query() == null ? "" : view.query().substring(0, Math.min(80, view.query().length()));
        s.scroll = Math.max(0, view.scroll());
        s.savedScroll = Math.max(0, view.savedScroll());
        s.editorReturn = view.editorReturn();
        if (s.editorReturn == null && s.page == 5) {
            int returnPage = view.layoutReturnPage() == 5 ? 2 : routePage(view.layoutReturnPage());
            s.editorReturn = new MenuPlace(returnPage, s.selectedTopics.get(returnPage), null, 0);
        }
        s.statsProfileId = view.statsProfileId();
        s.statsSessionId = view.statsSessionId();
        s.statsSessionScroll = Math.max(0, view.statsSessionScroll());
        s.statsArea = view.statsArea();
        s.boosterHistorySelectedId = view.boosterHistorySelectedId();
        s.boosterHistorySavedScroll = Math.max(0, view.boosterHistorySavedScroll());
        return s;
    }

    private void rememberMenu() {
        var view = new MenuView(page, scroll, editorReturn == null ? 2 : editorReturn.page(), selectedTopics,
            subPage, detailReturn == null ? 0 : detailReturn.scroll(), query, savedScroll,
            statsProfileId, statsSessionId, statsSessionScroll, statsArea, boosterHistorySelectedId, boosterHistorySavedScroll,
            detailReturn, editorReturn);
        ToolkitConfig.get().lastMenuView = MENU_VIEWS.toJsonTree(view).getAsJsonObject();
    }

    private static int routePage(int p) {
        return switch (p) { case 1 -> 1; case 0 -> OVERVIEW_PAGE; case 2, 9, 11 -> 2; case 3, 12 -> 3; case 4, 8 -> 4; case 5 -> 5; case 6, 7, 10 -> 6; case 13, PRICES_PAGE, HAUL_PAGE, OVERVIEW_PAGE -> p; default -> Math.clamp(p, 1, 6); };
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
            case "Chef timer" -> "Chef";
            case "Display & Blackout (AFK)" -> "Display & AFK";
            case "Chat & tooltips", "Chat & Sounds" -> "Chat";
            case "Sounds", "Auction & sounds" -> "Sounds";
            case "Startup & updates" -> "Updates";
            default -> raw;
        };
        if (page == PRICES_PAGE && fishPane(mapped) != null) return mapped;
        return subTabs(page).stream().anyMatch(t -> t.label().equals(mapped)) ? mapped : null;
    }

    private static FishPane fishPane(String topic) {
        for (var pane : FISH_PANES) if (pane.topic().equals(topic)) return pane;
        return null;
    }

    static String sectionLabel(int page, String topic) {
        var fish = page == PRICES_PAGE ? fishPane(topic) : null;
        return fish != null ? FISH_TAB + " / " + fish.label() : topic;
    }

    private String activeTopic() {
        if (page == HAUL_PAGE) return "Current Haul";
        var tabs = subTabs();
        if (tabs.isEmpty()) return null;
        String chosen = selectedTopics.get(page);
        if (page == PRICES_PAGE) {
            String fishTopic = FISH_TAB.equals(chosen) ? lastFishTopic : chosen;
            if (fishPane(fishTopic) != null) {
                lastFishTopic = fishTopic;
                selectedTopics.put(page, fishTopic);
                return fishTopic;
            }
        }
        if (chosen != null && tabs.stream().anyMatch(t -> t.label().equals(chosen))) return chosen;
        String first = tabs.getFirst().label();
        selectedTopics.put(page, first);
        return first;
    }

    private boolean topic(String title) {
        return title.equals(searchTopic == null ? activeTopic() : searchTopic.section());
    }

    private boolean inSub(String name) {
        return name.equals(searchTopic == null ? subPage : searchTopic.subPage());
    }

    private boolean inMain() {
        return (searchTopic == null ? subPage : searchTopic.subPage()) == null;
    }

    private MenuPlace currentPlace() {
        return new MenuPlace(page, activeTopic(), subPage, scroll);
    }

    private void showPlace(MenuPlace place, boolean keepQuery) {
        boolean rebuild = page != place.page() || (!keepQuery && !query.isEmpty());
        page = place.page();
        if (place.section() != null && page != HAUL_PAGE) {
            String section = page == PRICES_PAGE ? resolveTopic(page, place.section()) : place.section();
            if (section != null) selectedTopics.put(page, section);
        }
        subPage = place.detail();
        scroll = place.scroll();
        bindingTarget = 0;
        chordTarget = null;
        chordHeldKey = 0;
        dropdown = null;
        if (!keepQuery) query = "";
        if (rebuild) rebuildWidgets();
        else { clearBody(); buildBody(); }
    }

    private boolean fromHudGrid() {
        return parent instanceof ToolkitScreen source && source.page == 5;
    }

    private void exitSub() {
        if (fromHudGrid() && detailReturn == null) { onClose(); return; }
        MenuPlace target = detailReturn;
        detailReturn = null;
        showPlace(target == null ? new MenuPlace(page, activeTopic(), null, 0) : target, false);
    }

    private void openTopic(String title) {
        String target = resolveTopic(page, title);
        if (target == null) return;
        if (page == PRICES_PAGE && FISH_TAB.equals(target)) {
            // The tab itself is already selected on any Fish pane.
            if (fishPane(activeTopic()) != null) return;
            target = lastFishTopic;
        }
        openTarget(page, target, null);
    }

    private void openTarget(int targetPage, String section, String detail) {
        String topic = resolveTopic(targetPage, section);
        if (targetPage == 1 && "History".equals(topic)) boosterHistorySelectedId = -1;
        if (targetPage == 13 && "Item stats".equals(topic)) { statsProfileId = null; statsSessionId = null; }
        if (!(targetPage == 2 && "Bank tracker".equals(topic))) { bankSelectedGroupId = null; bankRenameDraft = ""; bankDeleteConfirmUntil = 0; }
        if ((targetPage == HAUL_PAGE || (targetPage == PRICES_PAGE && "Fish (/pw)".equals(topic)))
            && ToolkitConfig.get().liveFishPrices) FishMarketPrices.INSTANCE.refresh(true);
        confirmingHaulReset = false;
        hudResetConfirmUntil = boosterResetConfirmUntil = 0;
        detailReturn = detail == null ? null : query.isBlank() ? currentPlace() : new MenuPlace(targetPage, topic, null, 0);
        showPlace(new MenuPlace(targetPage, topic, detail, 0), false);
    }

    private static void refreshMarketOnOpen(int page) {
        if ((page == HAUL_PAGE || page == PRICES_PAGE) && ToolkitConfig.get().liveFishPrices)
            FishMarketPrices.INSTANCE.refresh(true);
    }

    private void go(int next) {
        if (next == 5 && fromHudGrid()) { onClose(); return; }
        if (next != 5) overviewReturn = null;
        if (next == 5) {
            editorReturn = currentPlace();
            layoutResetConfirmUntil = 0;
            selectedHudId = 0;
            soloHud = false;
            showPlace(new MenuPlace(5, null, null, 0), true);
            return;
        }
        if (next == page) { statsProfileId = null; statsSessionId = null; boosterHistorySelectedId = -1; }
        bankSelectedGroupId = null;
        bankRenameDraft = "";
        bankDeleteConfirmUntil = 0;
        detailReturn = null;
        refreshMarketOnOpen(next);
        dragging = 0;
        confirmingHaulReset = false;
        hudResetConfirmUntil = boosterResetConfirmUntil = 0;
        showPlace(new MenuPlace(next, null, null, 0), false);
    }

    private void exitEditor() {
        MenuPlace target = editorReturn;
        editorReturn = null;
        dragging = 0;
        showPlace(target == null ? new MenuPlace(2, null, null, 0) : target, true);
    }

    private FooterUpdateButton footerUpdateButton;

    @Override protected void init() {
        appearance = ToolkitAppearance.menu();
        dropdown = null; draggingScrollbar = false;
        layout = ToolkitLayout.hub(width, height, appearance);
        topicBack = null; haulResetButton = null; bankNewGroupField = null; bankRenameField = null; subTabButtons.clear(); navButtons.clear();
        controls.clear(); statsItemTooltips.clear(); labels.clear(); dividers.clear(); haulAmounts.clear(); panels.clear(); contentStages.clear(); settingFields.clear(); stylePreview = null; overviewSnapshot = null; overviewButtons.clear(); contentHeight = 0;
        footerUpdateButton = null;
        hudPopup = null;
        if (page == 5) return;
        int x = layout.x(), y = layout.y(), w = layout.width();
        var cfg = ToolkitConfig.get();
        var themeBtn = addRenderableWidget(ToolkitButton.themeSwitch(b -> { cfg.lightMode = !cfg.lightMode; cfg.save(); rebuildWidgets(); }, x + w - 55, y + (layout.compact() ? 6 : 10), cfg.lightMode));
        themeBtn.setTooltip(Tooltip.create(Component.literal("Switch to " + (cfg.lightMode ? "dark" : "light") + " theme")));
        rebuildNavButtons();
        int editW = layout.compact() ? Math.min(88, Math.max(58, w / 3 - 8)) : 118;
        int editX = layout.compact() ? x + 12 : x + 10;
        addRenderableWidget(ToolkitButton.action(appearance.editHudLabel(), layout.compact() ? null : "edit_hud", b -> go(5), editX, layout.footerY() - 1, editW, 22));
        var close = addRenderableWidget(ToolkitButton.closeAction(appearance.closeLabel(), b -> onClose(),
                x + w - 30, y + (layout.compact() ? 6 : 10), 20));
        close.setTooltip(Tooltip.create(Component.literal(appearance.closeLabel())));
        int ux = layout.compact() ? editX + editW + 6 : layout.bodyX(), availW = x + w - 16 - ux;
        if (availW >= 40) {
            footerUpdateButton = addRenderableWidget(new FooterUpdateButton(ux, layout.footerY() - 1, Math.min(availW, 114)));
            footerUpdateButton.sync();
        }
        initSearch();
        buildBody();
        if (focusAppearance && stylePreview != null) {
            scroll = stylePreview.bounds().top() - ToolkitLayout.settingY(24);
            updateControls();
        }
        focusAppearance = false;
    }

    private void rebuildNavButtons() {
        for (var nav : navButtons) removeWidget(nav);
        navButtons.clear();
        int x = layout.x(), y = layout.y(), w = layout.width(), h = layout.height();
        boolean hl = query.isBlank();
        if (layout.compact()) {
            int totalW = w - 16, step = totalW / CATEGORIES.size();
            for (int i = 0; i < CATEGORIES.size(); i++) {
                var category = CATEGORIES.get(i);
                int bx = x + 8 + i * step, bw = i == CATEGORIES.size() - 1 ? totalW - i * step : step - 2;
                var nav = addRenderableWidget(ToolkitButton.nav(category.compact(), category.icon(), b -> go(category.page()), bx, y + 36, bw, 18, hl && page == category.page()));
                nav.setTooltip(Tooltip.create(Component.literal(category.title() + "  ·  " + SHORTCUT_MODIFIER + (i + 1))));
                navButtons.add(nav);
            }
            return;
        }
        boolean spacious = h >= 350;
        int pitch = spacious ? 25 : 20, curY = y + (spacious ? 74 : 68);
        for (int i = 0; i < CATEGORIES.size(); i++) {
            if (i == 1 || i == 4 || i == 7) curY += spacious ? 7 : 4;
            var category = CATEGORIES.get(i);
            var nav = addRenderableWidget(ToolkitButton.nav(category.title(), category.icon(), b -> go(category.page()), x + 10, curY, 118, spacious ? 21 : 19, hl && page == category.page()));
            nav.setTooltip(Tooltip.create(Component.literal(category.title() + "  ·  " + SHORTCUT_MODIFIER + (i + 1))));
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
        clearSearch = addRenderableWidget(ToolkitButton.closeAction("Clear search", b -> { searchBox.setValue(""); setFocused(searchBox); }, sx + sw - (cmp ? 19 : 18), sy + (cmp ? 0 : 2), cmp ? 18 : 15));
        clearSearch.setTooltip(Tooltip.create(Component.literal("Clear search (Escape)")));
        clearSearch.visible = !query.isBlank();
        searchBox.setResponder(text -> {
            boolean wasBlank = query.isBlank();
            if (wasBlank && !text.isBlank()) savedScroll = scroll;
            scroll = !wasBlank && text.isBlank() ? savedScroll : !text.isBlank() ? 0 : scroll;
            query = text; clearSearch.visible = !text.isBlank(); dropdown = null; bindingTarget = 0; chordTarget = null; chordHeldKey = 0;
            if (wasBlank != text.isBlank()) rebuildNavButtons();
            clearBody(); buildBody();
        });
    }

    private void clearBody() {
        draggingScrollbar = false;
        chordTarget = null;
        chordHeldKey = 0;
        removeBodyWidget(topicBack);
        topicBack = null;
        removeBodyWidget(haulResetButton);
        haulResetButton = null;
        bankNewGroupField = null;
        bankRenameField = null;
        overviewButtons.forEach(this::removeBodyWidget);
        subTabButtons.forEach(this::removeBodyWidget);
        subTabButtons.clear(); hasSubTabBar = false;
        controls.forEach(c -> removeBodyWidget(c.widget()));
        controls.clear(); statsItemTooltips.clear(); labels.clear(); dividers.clear(); haulAmounts.clear(); panels.clear(); contentStages.clear(); settingFields.clear(); stylePreview = null; overviewSnapshot = null; overviewButtons.clear(); contentHeight = 0;
    }

    private void removeBodyWidget(AbstractWidget widget) {
        if (widget == null) return;
        if (getFocused() == widget) setFocused(null);
        removeWidget(widget);
    }

    private void refreshBody() {
        String focused = getFocused() instanceof AbstractWidget w ? w.getMessage().getString() : null;
        clearBody(); buildBody();
        if (focused != null) for (var row : controls) if (row.widget().visible && row.widget().getMessage().getString().equals(focused)) { setFocused(row.widget()); break; }
    }

    private void buildSubHeader() {
        if (page == HAUL_PAGE && subPage == null && !CurrentHaul.get().entries().isEmpty()) {
            haulResetButton = addRenderableWidget(ToolkitButton.trashAction("Reset haul", b -> { confirmingHaulReset = true; scroll = 0; refreshBody(); }, layout.x() + layout.width() - 92, layout.y() + (layout.compact() ? 6 : 10), 22));
            haulResetButton.setTooltip(Tooltip.create(Component.literal("Reset haul")));
        }
        String topic = activeTopic();
        int barY = layout.y() + (layout.compact() ? 78 : 43);
        if (page == 2 && "Bank tracker".equals(topic) && bankSelectedGroupId != null) {
            var bg = BankTracker.groupById(bankSelectedGroupId);
            if (bg != null) {
                topicBack = addRenderableWidget(ToolkitButton.breadcrumb("< Bank tracker", bg.name, b -> {
                    bankSelectedGroupId = null; bankRenameDraft = ""; bankDeleteConfirmUntil = 0; scroll = bankSavedScroll; clearBody(); buildBody();
                }, layout.bodyX(), barY + 1, layout.bodyWidth()));
                return;
            }
            bankSelectedGroupId = null;
        }
        if (subPage != null) {
            int fromPage = detailReturn == null ? page : detailReturn.page();
            String from = sectionLabel(fromPage, detailReturn == null ? topic : detailReturn.section());
            String eventId = eventDetailId();
            String backLabel = eventId != null || page == 4 && "Events settings".equals(subPage)
                    ? "Events" : from == null ? categoryTitle(fromPage) : from;
            if (fromHudGrid() && detailReturn == null) backLabel = "Edit HUD";
            String detailLabel = eventId == null ? subPage : ToolkitConfig.get().eventCatalog.getOrDefault(eventId, "Event");
            topicBack = addRenderableWidget(ToolkitButton.breadcrumb("< " + backLabel, detailLabel, b -> exitSub(), layout.bodyX(), barY + 1, layout.bodyWidth()));
            return;
        }
        if (page == 1 && "History".equals(topic) && boosterHistorySelectedId >= 0 && BoosterStatsManager.history().find(boosterHistorySelectedId) != null) {
            topicBack = addRenderableWidget(ToolkitButton.breadcrumb("< History", "Activation details", b -> { boosterHistorySelectedId = -1; scroll = boosterHistorySavedScroll; clearBody(); buildBody(); }, layout.bodyX(), barY + 1, layout.bodyWidth()));
            return;
        }
        if (page == 13 && "Item stats".equals(topic) && statsProfileId != null && ItemStatsTracker.history().profile(statsProfileId) != null) {
            var p = ItemStatsTracker.history().profile(statsProfileId);
            if (statsSessionId != null && ItemStatsTracker.history().sessions(p.id).stream().anyMatch(s -> s.id.equals(statsSessionId)))
                topicBack = addRenderableWidget(ToolkitButton.breadcrumb("< " + p.title(), "Session", b -> { statsSessionId = null; scroll = statsSessionScroll; refreshBody(); }, layout.bodyX(), barY + 1, layout.bodyWidth()));
            else
                topicBack = addRenderableWidget(ToolkitButton.breadcrumb("< All items", p.title(), b -> { statsProfileId = null; scroll = 0; refreshBody(); }, layout.bodyX(), barY + 1, layout.bodyWidth()));
            return;
        }
        var tabs = subTabs();
        if (tabs.isEmpty()) {
            layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(), layout.bodyX(), layout.y() + (layout.compact() ? 82 : 52), layout.bodyWidth(), layout.footerY(), layout.compact());
            return;
        }
        hasSubTabBar = true;
        String visibleTopic = page == PRICES_PAGE && fishPane(topic) != null ? FISH_TAB : topic;
        int count = tabs.size(), innerW = layout.bodyWidth(), gap = 2, curX = layout.bodyX(), baseW = (innerW - (count - 1) * gap) / count, rem = (innerW - (count - 1) * gap) % count;
        for (int i = 0; i < count; i++) {
            var tab = tabs.get(i); int tw = baseW + (i < rem ? 1 : 0);
            String lbl = layout.compact() ? tab.compact() : tab.label();
            var btn = addRenderableWidget(ToolkitButton.subTab(lbl, b -> openTopic(tab.label()), curX, barY + 2, tw, 22, tab.label().equals(visibleTopic)));
            if (!lbl.equals(tab.label())) btn.setMessage(Component.literal(tab.label()));
            btn.setTooltip(Tooltip.create(Component.literal(tab.summary())));
            subTabButtons.add(btn); curX += tw + gap;
        }
    }

    private void buildFishSelector(FishPane selected) {
        // Keep the selector in reach while scrolling, except on very short GUI scales
        // where it should scroll away rather than squeezing out the first settings row.
        boolean pinned = layout.viewport() >= FISH_SELECTOR_SPACE + 38;
        int y = layout.bodyY(), x = layout.bodyX();
        int remaining = Math.min(layout.bodyWidth(), 212), gap = 3;
        for (int i = 0; i < FISH_PANES.size(); i++) {
            FishPane pane = FISH_PANES.get(i);
            int after = FISH_PANES.size() - i - 1;
            int w = (remaining - after * gap) / (after + 1);
            String label = ToolkitTheme.textWidth(font, pane.label()) + 10 <= w ? pane.label() : pane.compact();
            var control = addRenderableWidget(ToolkitButton.pill(label, b -> {
                if (pane != selected) openTopic(pane.topic());
            }, x, y, w, FISH_SELECTOR_HEIGHT, pane == selected));
            control.setMessage(Component.literal(pane.label()));
            control.setTooltip(Tooltip.create(Component.literal(pane.label() + " · " + pane.summary())));
            if (pinned) subTabButtons.add(control);
            else controls.add(new Control(control, 0, FISH_SELECTOR_HEIGHT));
            x += w + gap;
            remaining -= w + gap;
        }
        if (pinned) {
            layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(), layout.bodyX(),
                y + FISH_SELECTOR_SPACE, layout.bodyWidth(), layout.footerY(), layout.compact());
        } else {
            // Setting coordinates are scaled by ToolkitLayout.settingY after they are built.
            fishContentInset = 18;
        }
    }

    private void buildBody() {
        fishContentInset = 0;
        layout = ToolkitLayout.hub(width, height, appearance);
        if (!query.isBlank()) {
            layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(), layout.bodyX(), layout.y() + (layout.compact() ? 82 : 52), layout.bodyWidth(), layout.footerY(), layout.compact());
            cachedHeaderTitle = "Search";
            buildSearchResults();
        } else {
            buildSubHeader();
            String topic = activeTopic();
            var fish = page == PRICES_PAGE && subPage == null ? fishPane(topic) : null;
            if (fish != null) buildFishSelector(fish);
            cachedHeaderTitle = categoryTitle(page);
            if (topicBack != null) {
                // A detail page uses the header itself for back navigation.
                topicBack.setX(layout.bodyX());
                topicBack.setY(layout.y() + (layout.compact() ? 6 : 10));
                topicBack.setWidth(layout.bodyWidth() - 52);
                layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(),
                        layout.bodyX(), layout.y() + (layout.compact() ? 82 : 44), layout.bodyWidth(),
                        layout.footerY(), layout.compact());
            }
            buildTopic(page);
        }
        contentHeight = overviewSnapshot != null ? overviewSnapshot.height() : ToolkitLayout.settingY(contentHeight);
        updateControls();
    }

    private void buildTopic(int category) {
        switch (category) {
            case 1 -> boosters(); case 2 -> farming(); case 3 -> fishing(); case 4 -> hudOverlays();
            case 6 -> utilities(); case 13 -> stats(); case PRICES_PAGE -> prices(); case HAUL_PAGE -> haul();
            case OVERVIEW_PAGE -> overview();
        }
    }

    private void buildSearchResults() {
        var groups = new LinkedHashMap<SearchTopic, Set<String>>();
        for (var e : ToolkitSearch.find(query)) {
            groups.computeIfAbsent(new SearchTopic(e.page(), e.heading(), e.section(), e.subPage()), k -> new HashSet<>()).add(e.setting());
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
            var header = addRenderableWidget(new SearchHeaderButton(t.heading(), layout.bodyX(), layout.bodyY(), layout.bodyWidth(),
                b -> openTarget(t.page(), t.section(), t.subPage())));
            controls.add(new Control(header, searchTop, 16)); contentHeight = Math.max(contentHeight, searchTop + 16); searchTop += 18;
            searchTopic = t; searchSettings = entry.getValue();
            try { buildTopic(t.page()); } finally { searchTopic = null; searchSettings = null; }
            searchTop += 6;
        }
    }

    // --- Category builders (Main -> Sub -> Advanced/Appearance) ---

    private void farming() {
        if (topic("Bank tracker")) { bankTrackerPage(); return; }
        var tk = ToolkitConfig.get(); var money = ModConfig.getInstance();
        sectionHeading("Activities & income", 16);
        toggleCell("Crop harvesting", 30, 0, () -> tk.cropHarvestHud, () -> tk.cropHarvestHud = !tk.cropHarvestHud, ToolkitTheme.iconStack(Items.WHEAT));
        toggleCell("Money (crops)", 30, 1, () -> tk.cropEarningsHud, () -> tk.cropEarningsHud = !tk.cropEarningsHud, ToolkitTheme.iconStack(Items.EMERALD));
        toggleCell("Money (fishing)", 54, 0, () -> tk.fishEarningsHud, () -> tk.fishEarningsHud = !tk.fishEarningsHud, ToolkitTheme.iconStack(Items.COD));
        toggleCell("Gold shards", 54, 1, () -> tk.includeGoldShards, () -> tk.includeGoldShards = !tk.includeGoldShards, ToolkitTheme.iconStack(Items.GOLD_NUGGET));
        toggleCell("Vote keys", 78, 0, () -> tk.includeVoteKeys, () -> tk.includeVoteKeys = !tk.includeVoteKeys, ToolkitTheme.iconStack(Items.TRIPWIRE_HOOK));
        toggleCell("Realm crops", 78, 1, () -> tk.realmCropIncome, () -> tk.realmCropIncome = !tk.realmCropIncome, ToolkitTheme.iconStack(Items.GOLDEN_HOE));
        toggleCell("XP per hour", 102, 0, () -> tk.xpEarningsHud, () -> tk.xpEarningsHud = !tk.xpEarningsHud, ToolkitTheme.iconStack(Items.EXPERIENCE_BOTTLE));
        sectionHeading("Boosters in averages", 132);
        toggleCell("Money boosters", 146, 0, money::includesBoostersInAverage, money::toggleAverageBoosters, ToolkitTheme.waterPotionStack());
        toggleCell("XP boosters", 146, 1, () -> tk.xpIncludesBoosters, () -> tk.xpIncludesBoosters = !tk.xpIncludesBoosters, ToolkitTheme.jumpPotionStack());
    }

    private void bankTrackerPage() {
        var tk = ToolkitConfig.get();
        if (inSub("HUD appearance")) {
            toggle("Show shard icons", 16, () -> tk.bankShowIcons, () -> tk.bankShowIcons = !tk.bankShowIcons, ToolkitTheme.iconStack(Items.GOLD_NUGGET));
            setting("Bank HUD scale", 40, () -> Math.round(tk.bankHudScale * 100) + "%", () -> tk.bankHudScale = tk.bankHudScale >= 1.5 ? .6 : Math.min(1.5, Math.round((tk.bankHudScale + .1) * 10) / 10.0), ToolkitTheme.iconStack(Items.GOLD_NUGGET));

            int nextTop = styleSetting("Bank HUD style", 82, bankHudStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> BankTracker.renderStylePreview(g, mc, style, x, y, w, h, tk.bankShowIcons));
            if (searchTopic == null) button("Position in HUD", nextTop + 2, () -> go(5));
            return;
        }
        lastBankRev = BankTracker.STATE.revision();
        if (searchTopic == null && bankSelectedGroupId != null) {
            var selected = BankTracker.groupById(bankSelectedGroupId);
            if (selected != null) {
                bankGroupDetailPage(selected);
                return;
            }
            bankSelectedGroupId = null;
        }

        sectionHeading("HUD & alerts", 16);
        int half = (layout.bodyWidth() - 10) / 2;
        toggleAt("Bank HUD", "Show your Bank HUD groups in gameplay.", 30, 0, half, () -> tk.bankHudEnabled, () -> tk.bankHudEnabled = !tk.bankHudEnabled, ToolkitTheme.iconStack(Items.GOLD_NUGGET));
        toggleAt("Only low banks", "Only show islands below the alert threshold; hides groups when all are stocked.", 30, half + 10, layout.bodyWidth() - half - 10, () -> tk.bankOnlyBelowThreshold, () -> tk.bankOnlyBelowThreshold = !tk.bankOnlyBelowThreshold, ToolkitTheme.iconStack(Items.GOLD_NUGGET));
        intSlider("Alert threshold", 54, tk.bankThreshold, 0, 2500, "%,d shards", v -> tk.bankThreshold = Math.clamp(v, 0, 2500));
        drill("HUD appearance", 78, () -> tk.bankHudStyle.label + " · " + Math.round(tk.bankHudScale * 100) + "%", "HUD appearance");

        sectionHeading("HUD groups", 108);
        int createTop = settingTop("Add group", 122, 24);
        if (createTop >= 0) {
            int addW = layout.compact() ? 72 : 84, gap = 6;
            int fieldW = Math.max(60, layout.bodyWidth() - addW - gap - 12);
            var field = addRenderableWidget(new EditBox(font, layout.bodyX() + 6, layout.bodyY() + createTop + 3 - scroll, fieldW, 14, Component.literal("New group name")));
            field.setBordered(false); field.setTextShadow(false); field.setMaxLength(32);
            field.setValue(bankGroupDraft); field.setTextColor(ToolkitTheme.palette().text());
            field.setTooltip(Tooltip.create(Component.literal("Name for a new Bank HUD card (e.g. My Islands)")));
            field.setResponder(t -> bankGroupDraft = t);
            bankNewGroupField = field;
            settingFields.add(field); controls.add(new Control(field, createTop + 3, 14));
            addAction(() -> "Add group", createTop, layout.bodyWidth() - addW, addW, this::submitNewBankGroup, true);
            contentHeight = Math.max(contentHeight, createTop + 24);
        }
        if (searchTopic != null) return;

        var pal = ToolkitTheme.palette();
        var banks = BankTracker.STATE.banks();
        var groups = BankTracker.groups();
        float helpScale = ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE;
        int top = 148;
        if (groups.isEmpty()) {
            top = emptyCard(top, "No HUD groups yet.", "Create a group above, then assign islands below to show them on your HUD.");
        } else {
            for (var g : groups) {
                int rel = relativeTop(top);
                addPanel(top, 28);
                BankTracker.Group captured = g;
                int bodyR = layout.bodyX() + layout.bodyWidth();
                var rm = addRenderableWidget(ToolkitButton.closeAction("Delete " + g.name, b -> {
                    BankTracker.deleteGroup(captured);
                    persist();
                    refreshBody();
                }, bodyR - 23, layout.bodyY(), 18));
                rm.setTooltip(Tooltip.create(Component.literal("Delete " + g.name)));
                controls.add(new Control(rm, rel + 5, 18));

                var editBtn = addRenderableWidget(ToolkitButton.action("Edit", b -> {
                    bankSelectedGroupId = captured.id;
                    bankRenameDraft = captured.name;
                    bankSavedScroll = scroll;
                    bankDeleteConfirmUntil = 0;
                    scroll = 0;
                    clearBody();
                    buildBody();
                }, bodyR - 65, layout.bodyY(), 38, 20));
                editBtn.setTooltip(Tooltip.create(Component.literal("Rename, pick islands, or place on HUD")));
                controls.add(new Control(editBtn, rel + 4, 20));

                var visBtn = addRenderableWidget(ToolkitButton.pill(captured.visible ? "Shown" : "Hidden", b -> {
                    captured.visible = !captured.visible;
                    BankTracker.save();
                    persist();
                    refreshBody();
                }, bodyR - 115, layout.bodyY(), 46, 20, captured.visible));
                visBtn.setTooltip(Tooltip.create(Component.literal(captured.visible ? "Visible on HUD · click to hide" : "Hidden on HUD · click to show")));
                controls.add(new Control(visBtn, rel + 4, 20));

                int maxLeftW = Math.max(40, layout.bodyWidth() - 128);
                String titleLine = clipTo(g.name, maxLeftW, 1f);
                int count = g.islands.size();
                int lowCnt = BankTracker.lowCount(g, tk.bankThreshold);
                String subText = count == 0
                        ? "0 islands · click Edit or assign below"
                        : count + (count == 1 ? " island" : " islands") + (lowCnt > 0 ? " · " + lowCnt + " low" : "") + " · " + String.join(", ", g.islands);
                String subLine = clipTo(subText, maxLeftW, helpScale);
                labels.add(new Label(() -> titleLine, rel + 5, pal.text(), 1f, 8));
                labels.add(new Label(() -> subLine, rel + 15, lowCnt > 0 ? pal.error() : pal.muted(), helpScale, 8));
                top += 32;
            }
        }

        top += 4;
        sectionHeading(banks.isEmpty() ? "Tracked islands" : "Tracked islands · " + banks.size(), top);
        top += 14;
        if (banks.isEmpty()) {
            emptyCard(top, "No island banks tracked yet.", "Deposits and minion shard refills in chat appear here automatically.");
            return;
        }
        boolean twoCols = layout.bodyWidth() >= 340;
        int colGap = 6, colW = twoCols ? (layout.bodyWidth() - colGap) / 2 : layout.bodyWidth();
        int dropW = twoCols ? 74 : (layout.compact() ? 98 : 118);
        int closeSize = twoCols ? 16 : 18;
        for (int i = 0; i < banks.size(); i++) {
            var b = banks.get(i);
            int col = twoCols ? i % 2 : 0;
            int rowTop = top + (twoCols ? i / 2 : i) * 32;
            int colOff = col * (colW + colGap);
            int cellW = col == 1 ? layout.bodyWidth() - colOff : colW;
            int cellR = layout.bodyX() + colOff + cellW;
            int rel = relativeTop(rowTop);
            addPanel(rowTop, 28, colOff, cellW);
            String island = b.island();
            boolean low = BankTracker.STATE.isLow(b, tk.bankThreshold);
            BankTracker.Group assigned = BankTracker.groupFor(island);

            var rm = addRenderableWidget(ToolkitButton.closeAction("Remove " + island, u -> {
                BankTracker.removeIsland(island);
                refreshBody();
            }, cellR - closeSize - 4, layout.bodyY(), closeSize));
            rm.setTooltip(Tooltip.create(Component.literal("Forget " + island)));
            controls.add(new Control(rm, rel + (twoCols ? 6 : 5), closeSize));

            String btnLabel = assigned == null ? "Ungrouped" : assigned.name;
            var groupBtn = addRenderableWidget(ToolkitButton.pill(btnLabel, u -> openBankGroupDropdown(u, island, assigned),
                    cellR - closeSize - 7 - dropW, layout.bodyY(), dropW, 20, assigned != null));
            groupBtn.setTooltip(Tooltip.create(Component.literal("Assign " + island + " to a HUD group" + (assigned != null ? " (currently " + assigned.name + ")" : ""))));
            controls.add(new Control(groupBtn, rel + 4, 20));

            int maxLeftW = Math.max(36, cellW - closeSize - dropW - 18);
            String titleLine = clipTo(island, maxLeftW, 1f);
            String subText = String.format(Locale.ROOT, twoCols ? "%,d/%,d" : "%,d / %,d shards", b.balance(), b.capacity()) + (low ? " · LOW" : "");
            String subLine = clipTo(subText, maxLeftW, helpScale);
            labels.add(new Label(() -> titleLine, rel + 5, pal.text(), 1f, colOff + 7));
            labels.add(new Label(() -> subLine, rel + 15, low ? pal.error() : pal.muted(), helpScale, colOff + 7));
        }
    }

    private void submitNewBankGroup() {
        BankTracker.createGroup(bankGroupDraft);
        bankGroupDraft = "";
        persist();
        refreshBody();
    }

    private void submitRenameBankGroup() {
        var g = BankTracker.groupById(bankSelectedGroupId);
        if (g == null) return;
        BankTracker.renameGroup(g, bankRenameDraft);
        bankRenameDraft = g.name;
        persist();
        refreshBody();
    }

    private void openBankGroupDropdown(Button anchor, String island, BankTracker.Group current) {
        var groups = new ArrayList<>(BankTracker.groups());
        List<String> labelsList = new ArrayList<>(groups.size() + 2);
        labelsList.add("Ungrouped (hidden)");
        for (var g : groups) labelsList.add(g.name);
        labelsList.add("+ New group");
        int sel = current == null ? 0 : groups.indexOf(current) + 1;
        dropdown = new Dropdown(anchor, labelsList, sel, idx -> {
            if (idx == 0) {
                BankTracker.moveIsland(island, null);
                refreshBody();
            } else if (idx <= groups.size()) {
                BankTracker.moveIsland(island, groups.get(idx - 1));
                refreshBody();
            } else {
                var created = BankTracker.createGroup("");
                BankTracker.moveIsland(island, created);
                bankSelectedGroupId = created.id;
                bankRenameDraft = created.name;
                bankSavedScroll = scroll;
                bankDeleteConfirmUntil = 0;
                scroll = 0;
                clearBody();
                buildBody();
            }
        });
        firstOption = 0;
        highlightOption(Math.max(0, sel));
        setFocused(anchor);
    }

    private void bankGroupDetailPage(BankTracker.Group group) {
        var tk = ToolkitConfig.get();
        var pal = ToolkitTheme.palette();
        float helpScale = ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE;

        sectionHeading("Group settings", 16);
        int rt = relativeTop(30);
        int saveW = 60, gap = 6;
        int fieldW = Math.max(60, layout.bodyWidth() - saveW - gap - 12);
        var renameField = addRenderableWidget(new EditBox(font, layout.bodyX() + 6, layout.bodyY() + rt + 3 - scroll, fieldW, 14, Component.literal("Group name")));
        renameField.setBordered(false); renameField.setTextShadow(false); renameField.setMaxLength(32);
        renameField.setValue(bankRenameDraft.isEmpty() ? group.name : bankRenameDraft);
        renameField.setTextColor(pal.text());
        renameField.setTooltip(Tooltip.create(Component.literal("Edit group name and click Save")));
        renameField.setResponder(t -> bankRenameDraft = t);
        bankRenameField = renameField;
        settingFields.add(renameField); controls.add(new Control(renameField, rt + 3, 14));
        addAction(() -> "Save", rt, layout.bodyWidth() - saveW, saveW, this::submitRenameBankGroup, true);
        contentHeight = Math.max(contentHeight, rt + 24);

        toggle("Show on HUD", "Toggle this group's overlay card in gameplay.", 56, () -> group.visible, () -> { group.visible = !group.visible; BankTracker.save(); }, ToolkitTheme.iconStack(Items.GOLD_NUGGET));

        int btnW = (layout.bodyWidth() - 8) / 2;
        int actTop = relativeTop(80);
        addAction(() -> "Position in HUD", actTop, 0, btnW, () -> go(5));
        addAction(() -> System.currentTimeMillis() < bankDeleteConfirmUntil ? "Confirm delete" : "Delete group", actTop, btnW + 8, layout.bodyWidth() - btnW - 8, () -> {
            long now = System.currentTimeMillis();
            if (now < bankDeleteConfirmUntil) {
                BankTracker.deleteGroup(group);
                bankSelectedGroupId = null;
                bankRenameDraft = "";
                bankDeleteConfirmUntil = 0;
                scroll = bankSavedScroll;
                persist();
                clearBody();
                buildBody();
            } else {
                bankDeleteConfirmUntil = now + 3000L;
            }
        });

        sectionHeading("Islands in " + group.name, 108);
        var seen = new LinkedHashSet<String>();
        for (var b : BankTracker.STATE.banks()) seen.add(b.island());
        seen.addAll(group.islands);
        int top = 122;
        if (seen.isEmpty()) {
            emptyCard(top, "No island banks tracked yet.", "Deposits and minion shard refills in chat appear here automatically.");
            return;
        }
        List<String> islandList = new ArrayList<>(seen);
        boolean twoCols = layout.bodyWidth() >= 340;
        int colGap = 6, colW = twoCols ? (layout.bodyWidth() - colGap) / 2 : layout.bodyWidth();
        int pillW = twoCols ? 58 : 72;
        for (int i = 0; i < islandList.size(); i++) {
            String island = islandList.get(i);
            int col = twoCols ? i % 2 : 0;
            int rowTop = top + (twoCols ? i / 2 : i) * 32;
            int colOff = col * (colW + colGap);
            int cellW = col == 1 ? layout.bodyWidth() - colOff : colW;
            int cellR = layout.bodyX() + colOff + cellW;
            int rel = relativeTop(rowTop);
            addPanel(rowTop, 28, colOff, cellW);
            boolean inThis = group.islands.contains(island);
            BankTracker.Group other = BankTracker.groupFor(island);
            BankTrackerState.Bank bank = BankTracker.STATE.bank(island);
            boolean low = BankTracker.STATE.isLow(bank, tk.bankThreshold);
            String pillLabel = inThis ? "Included" : (other != null ? (twoCols ? "Move" : "Move here") : "Add");

            var pill = addRenderableWidget(ToolkitButton.pill(pillLabel, u -> {
                BankTracker.moveIsland(island, inThis ? null : group);
                persist();
                refreshBody();
            }, cellR - pillW - 5, layout.bodyY(), pillW, 20, inThis));
            if (!inThis && other != null) {
                pill.setTooltip(Tooltip.create(Component.literal("Move " + island + " from " + other.name + " to " + group.name)));
            }
            controls.add(new Control(pill, rel + 4, 20));

            int maxLeftW = Math.max(36, cellW - pillW - 18);
            String titleLine = clipTo(island, maxLeftW, 1f);
            String bal = bank == null ? "Waiting for chat" : String.format(Locale.ROOT, twoCols ? "%,d/%,d" : "%,d / %,d shards", bank.balance(), bank.capacity()) + (low ? " · LOW" : "");
            String subText = bal + (!inThis && other != null ? " · " + other.name : "");
            String subLine = clipTo(subText, maxLeftW, helpScale);
            labels.add(new Label(() -> titleLine, rel + 5, pal.text(), 1f, colOff + 7));
            labels.add(new Label(() -> subLine, rel + 15, low ? pal.error() : pal.muted(), helpScale, colOff + 7));
        }
    }

    private String clipTo(String text, int maxPx, float labelScale) {
        int scaledW = Math.max(0, (int) Math.floor(maxPx / Math.max(0.1f, labelScale)));
        return ToolkitTheme.clipText(font, Component.literal(text == null ? "" : text), scaledW);
    }

    private void fishing() {
        var f = ToolkitMod.FISHING; var fc = f.settings(); var tk = ToolkitConfig.get();
        if (topic("Regular")) {
            sectionHeading("Bite & alert sounds", 16);
            biteSoundBlock(30);
            toggle("Depleted area", "Alert when your fishing spot is overfished.", 80, () -> fc.warningEnabled, () -> { fc.warningEnabled = !fc.warningEnabled; f.warningChanged(); }, ToolkitTheme.iconStack(Items.BELL));
            soundBlock("Depleted alert sound", 104, ToolkitAudio.Cue.DEPLETED);
            sectionHeading("Earnings & catch popup", 156);
            setting("Earnings window", 170, () -> fc.earningsWindow == 60 ? "60 seconds" : "5 minutes", () -> fc.earningsWindow = fc.earningsWindow == 60 ? 300 : 60, ToolkitTheme.iconStack(Items.CLOCK));
            toggleWithDetail("Catch popup", null, 194, () -> tk.catchPopupHud, () -> tk.catchPopupHud = !tk.catchPopupHud,
                "Edit", 4, null, "Catch popup", ToolkitTheme.iconStack(Items.TROPICAL_FISH));
            link("Edit fish prices", 218, PRICES_PAGE, "Fish (/pw)");
        }
        if (topic("Void Rod")) {
            toggle("Ready to reel", "Play alert when the depth meter stops going down.", 16, () -> fc.depthEnabled, () -> fc.depthEnabled = !fc.depthEnabled, ToolkitTheme.customModelStack(Items.FISHING_ROD, 50f));
            soundBlock("Ready alert sound", 42, ToolkitAudio.Cue.READY);
            toggle("Snapped line (Void Rod)", "Alert when the Void Rod fishing line snaps.", 92, () -> fc.snapEnabled, () -> fc.snapEnabled = !fc.snapEnabled, ToolkitTheme.iconStack(Items.FISHING_ROD));
            soundBlock("Snap alert sound", 118, ToolkitAudio.Cue.SNAP);
            label(() -> {
                double obs = f.observedBossbarDepth();
                return Double.isFinite(obs)
                    ? String.format(Locale.ROOT, "Bossbar depth: %.1f blocks · alerts when it stops", obs)
                    : "Reads bossbar depth automatically — alerts when it stops going down";
            }, 168, ToolkitTheme.palette().muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE);
        }
        if (topic("Oni Rod")) {
            toggle("Oni Rod full-energy chime", "Two rising cues lead into the full-energy chime.", 16,
                () -> fc.oniEnergyAlert, () -> fc.oniEnergyAlert = !fc.oniEnergyAlert, ToolkitTheme.iconStack(Items.BLAZE_POWDER));
            soundBlock("Two away sound", 42, ToolkitAudio.Cue.ONI_TWO);
            soundBlock("One away sound", 90, ToolkitAudio.Cue.ONI_ONE);
            soundBlock("Full energy sound", 138, ToolkitAudio.Cue.ONI_FULL);
            link("Edit fish prices", 190, PRICES_PAGE, "Fish (/pw)");
        }
    }

    private void boosters() {
        var tk = ToolkitConfig.get();
        if (topic("Timers & alerts")) {
            if (inMain()) {
                toggleCell("Money timer", 16, 0, () -> tk.boosterHud, () -> tk.boosterHud = !tk.boosterHud, ToolkitTheme.waterPotionStack());
                toggleCell("XP timer", 16, 1, () -> tk.xpBoosterHud, () -> tk.xpBoosterHud = !tk.xpBoosterHud, ToolkitTheme.jumpPotionStack());
                toggle("5-second reminder", "Soft highlight when a visible timer is ending.", 40, () -> tk.boosterReminder, () -> tk.boosterReminder = !tk.boosterReminder, ToolkitTheme.iconStack(Items.CLOCK));
                drill("Appearance & style", 64, () -> tk.boosterHudStyle.label, "Appearance & style");
                int alertCount = (tk.moneyVisualAlert ? 1 : 0) + (tk.xpVisualAlert ? 1 : 0) + (tk.boosterExpiringAlert ? 1 : 0) + (tk.expiringFlash ? 1 : 0);
                drill("Banners & flashes", 88, () -> alertCount + " active", "Banners & flashes");
            }
            if (inSub("Appearance & style")) {
                toggle("Show timer icons", 16, () -> tk.boosterShowIcons, () -> tk.boosterShowIcons = !tk.boosterShowIcons);
                styleSetting("Booster timer style", 44, boosterHudStyles, style -> style.description,
                    (style, g, mc, x, y, w, h) -> BoosterTimerHud.renderStylePreview(g, mc, style, x, y, w, h, tk.boosterShowIcons));
            }
            if (inSub("Banners & flashes")) {
                toggle("Money alert", 16, () -> tk.moneyVisualAlert, () -> tk.moneyVisualAlert = !tk.moneyVisualAlert, ToolkitTheme.waterPotionStack());
                toggle("XP alert", 40, () -> tk.xpVisualAlert, () -> tk.xpVisualAlert = !tk.xpVisualAlert, ToolkitTheme.jumpPotionStack());
                toggle("Ending banner", 64, () -> tk.boosterExpiringAlert, () -> tk.boosterExpiringAlert = !tk.boosterExpiringAlert);
                toggle("Ending screen flash", 88, () -> tk.expiringFlash, () -> tk.expiringFlash = !tk.expiringFlash);
                pair(() -> "Preview money", VisualAlertOverlay::previewMoneyAlert, () -> "Preview XP", VisualAlertOverlay::previewXpAlert, 116);
                button("Preview ending", 140, VisualAlertOverlay::previewExpiringAlert);
            }
        }
        if (topic("Coconuts")) {
            var coco = ToolkitTheme.customModelStack(Items.COOKIE, 25f);
            toggleCell("Coconut sound", 16, 0, () -> tk.coconutSoundEnabled, () -> tk.coconutSoundEnabled = !tk.coconutSoundEnabled, coco);
            toggleCell("Coconut banner", 16, 1, () -> tk.coconutVisualAlert, () -> tk.coconutVisualAlert = !tk.coconutVisualAlert, coco);
            toggle("Coconut screen flash", 40, () -> tk.coconutFlash, () -> tk.coconutFlash = !tk.coconutFlash, ToolkitTheme.iconStack(Items.GLOWSTONE_DUST));
            thresholdField(64);
            soundBlock("Coconut alert sound", 92, ToolkitAudio.Cue.COCONUT);
            button("Preview coconut", 142, VisualAlertOverlay::previewCoconutAlert);
        }
        if (topic("History")) boosterHistory();
    }

    private void hudOverlays() {
        var cfg = ToolkitConfig.get();
        if (inMain()) {
            sectionHeading("Configurable HUDs", 16);
            toggleWithDetail("Booster timers", null, 30, () -> cfg.boosterHud, () -> cfg.boosterHud = !cfg.boosterHud,
                "Edit", 4, null, "Booster timers", ToolkitTheme.waterPotionStack());
            toggleWithDetail("Earnings HUD", null, 54, () -> cfg.cropEarningsHud, () -> cfg.cropEarningsHud = !cfg.cropEarningsHud,
                "Edit", 4, null, "Earnings HUD", ToolkitTheme.iconStack(Items.WHEAT));
            toggleWithDetail("Rune cooldowns", null, 78, () -> cfg.runeCooldownHudVisible, () -> cfg.runeCooldownHudVisible = !cfg.runeCooldownHudVisible,
                "Edit", 4, null, "Rune cooldowns", ToolkitTheme.iconStack(Items.AMETHYST_SHARD));
            toggleWithDetail("Treasure chest timer", "Auto-syncs & persists across teleports.", 102, () -> cfg.treasureChestHud, () -> cfg.treasureChestHud = !cfg.treasureChestHud,
                "Edit", 4, null, "Treasure chests", ToolkitTheme.iconStack(Items.CHEST_MINECART));
            toggleWithDetail("Bone Leggings", null, 126, () -> cfg.boneLeggingsHud, () -> cfg.boneLeggingsHud = !cfg.boneLeggingsHud,
                "Edit", 4, null, "Bone Leggings", BoneLeggingsTracker.getItemStack(Minecraft.getInstance()));
            toggleWithDetail("Chef timer", "Per-island timer; starts on ingredient deposit.", 150, () -> cfg.chefTimerEnabled, () -> { cfg.chefTimerEnabled = !cfg.chefTimerEnabled; if (!cfg.chefTimerEnabled) ChefTimerTracker.clear(); },
                "Edit", 4, null, "Chef timer", ToolkitTheme.iconStack(Items.CAKE));
            toggleWithDetail("Catch popup", null, 174, () -> cfg.catchPopupHud, () -> cfg.catchPopupHud = !cfg.catchPopupHud,
                "Edit", 4, null, "Catch popup", ToolkitTheme.iconStack(Items.TROPICAL_FISH));
            toggleWithDetail("Bank groups", "Per-island gold shard banks in draggable HUD groups.", 198, () -> cfg.bankHudEnabled, () -> cfg.bankHudEnabled = !cfg.bankHudEnabled,
                "Edit", 2, "Bank tracker", "Bank tracker", ToolkitTheme.iconStack(Items.GOLD_NUGGET));
            toggleWithDetail("Auction & item overlays", "AH/BW price glow & seasonal tier numbers.", 222,
                () -> cfg.ahPriceOutlines || cfg.seasonalTierOverlay,
                () -> {
                    boolean next = !(cfg.ahPriceOutlines || cfg.seasonalTierOverlay);
                    cfg.ahPriceOutlines = next;
                    cfg.seasonalTierOverlay = next;
                },
                "Edit", 4, null, "Auction & item overlays", ToolkitTheme.iconStack(Items.GOLD_INGOT));

            toggleWithDetail("Events HUD", "Countdowns from /events, with individual display modes.", 246,
                () -> cfg.eventHud, () -> cfg.eventHud = !cfg.eventHud,
                "Edit", 4, null, "Events", ToolkitTheme.iconStack(Items.CLOCK));
            toggleWithDetail("mcMMO timers", "Active skill and held tool cooldown.", 270,
                () -> cfg.mcMmoHud, () -> cfg.mcMmoHud = !cfg.mcMmoHud,
                "Edit", 4, null, "mcMMO timers", ToolkitTheme.iconStack(Items.DIAMOND_PICKAXE));
            sectionHeading("Quick toggles", 300);
            toggleCell("XP timer", 314, 0, () -> cfg.xpBoosterHud, () -> cfg.xpBoosterHud = !cfg.xpBoosterHud, ToolkitTheme.jumpPotionStack());
            toggleCell("Fishing earnings", 314, 1, () -> cfg.fishEarningsHud, () -> cfg.fishEarningsHud = !cfg.fishEarningsHud, ToolkitTheme.iconStack(Items.COD));
            toggleCell("XP per hour", 338, 0, () -> cfg.xpEarningsHud, () -> cfg.xpEarningsHud = !cfg.xpEarningsHud, ToolkitTheme.iconStack(Items.EXPERIENCE_BOTTLE));
            toggleCell("Harvest / hour", 338, 1, () -> cfg.cropHarvestHud, () -> cfg.cropHarvestHud = !cfg.cropHarvestHud, ToolkitTheme.iconStack(Items.GOLDEN_HOE));
            toggleCell("Voice & music", 362, 0, () -> cfg.voiceMusicHud, () -> cfg.voiceMusicHud = !cfg.voiceMusicHud, ToolkitTheme.iconStack(Items.MUSIC_DISC_CAT));
            toggleCell("Rate test info", 362, 1, () -> cfg.rateTestHud, () -> cfg.rateTestHud = !cfg.rateTestHud, ToolkitTheme.iconStack(Items.CLOCK));
            toggleCell("Potion icons", 386, 0, () -> cfg.showStatusEffects, () -> cfg.showStatusEffects = !cfg.showStatusEffects, ToolkitTheme.iconStack(Items.POTION));
            return;
        }
        if (inSub("Booster timers")) {
            toggleCell("Money timer", 16, 0, () -> cfg.boosterHud, () -> cfg.boosterHud = !cfg.boosterHud, ToolkitTheme.waterPotionStack());
            toggleCell("XP timer", 16, 1, () -> cfg.xpBoosterHud, () -> cfg.xpBoosterHud = !cfg.xpBoosterHud, ToolkitTheme.jumpPotionStack());
            toggleCell("5-second reminder", 40, 0, () -> cfg.boosterReminder, () -> cfg.boosterReminder = !cfg.boosterReminder, ToolkitTheme.iconStack(Items.CLOCK));
            toggleCell("Show timer icons", 40, 1, () -> cfg.boosterShowIcons, () -> cfg.boosterShowIcons = !cfg.boosterShowIcons);

            styleSetting("Booster timer style", 82, boosterHudStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> BoosterTimerHud.renderStylePreview(g, mc, style, x, y, w, h, cfg.boosterShowIcons));
        }
        if (inSub("Earnings HUD")) {
            toggleCell("Crop earnings", 16, 0, () -> cfg.cropEarningsHud, () -> cfg.cropEarningsHud = !cfg.cropEarningsHud, ToolkitTheme.iconStack(Items.WHEAT));
            toggleCell("Fishing earnings", 16, 1, () -> cfg.fishEarningsHud, () -> cfg.fishEarningsHud = !cfg.fishEarningsHud, ToolkitTheme.iconStack(Items.COD));
            toggleCell("XP per hour", 40, 0, () -> cfg.xpEarningsHud, () -> cfg.xpEarningsHud = !cfg.xpEarningsHud, ToolkitTheme.iconStack(Items.EXPERIENCE_BOTTLE));
            toggleCell("Harvest / hour", 40, 1, () -> cfg.cropHarvestHud, () -> cfg.cropHarvestHud = !cfg.cropHarvestHud, ToolkitTheme.iconStack(Items.GOLDEN_HOE));
            toggle("Show stat icons", 64, () -> cfg.earningsShowIcons, () -> cfg.earningsShowIcons = !cfg.earningsShowIcons);
            dropdown("Earnings HUD size", 88, () -> cfg.earningsHudSize + "%", a -> openDropdown(a, EarningsHud.SIZES, cfg.earningsHudSize, sz -> sz + "%", sz -> cfg.earningsHudSize = sz));

            styleSetting("Earnings HUD style", 130, earningsHudStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> EarningsHud.renderStylePreview(g, mc, style, x, y, w, h, cfg.earningsShowIcons));
        }
        if (inSub("mcMMO timers")) {
            toggle("Show mcMMO timers", 16, () -> cfg.mcMmoHud, () -> cfg.mcMmoHud = !cfg.mcMmoHud);
            toggle("Show held tool cooldown", 40, () -> cfg.mcMmoShowCooldown, () -> cfg.mcMmoShowCooldown = !cfg.mcMmoShowCooldown);
            sectionHeading("Timing estimates", 68);
            dropdown("Ability", 82, () -> mcMmoSkill.label, a -> openDropdown(a, List.of(McMmoTimers.Skill.values()),
                mcMmoSkill, s -> s.label, s -> { mcMmoSkill = s; refreshBody(); }));
            mcMmoField("Active seconds", 106, true);
            mcMmoField("Cooldown seconds", 130, false);
            hint("Right-click, then hit a matching block or mob.", 156);
            hint("~ marks estimates. Cooldown starts after use ends.", 168);
            pair(() -> "Clear this timer", () -> McMmoHud.TIMERS.clear(mcMmoSkill),
                () -> "Use defaults", () -> {
                    cfg.mcMmoLengths.remove(mcMmoSkill);
                    cfg.mcMmoCooldowns.remove(mcMmoSkill);
                    persist();
                    refreshBody();
                }, 184);
            styleSetting("Skill timer style", 212, skillStyles,
                small -> small ? "Tool, phase and time remaining" : "Skill name, phase and progress",
                (small, g, mc, x, y, w, h) -> McMmoHud.previewStyle(g, mc, x, y, w, h));
        }
        if (inSub("Voice & music")) {
            toggle("Show voice status", 16, () -> cfg.voiceMusicHud, () -> cfg.voiceMusicHud = !cfg.voiceMusicHud);
            styleSetting("Voice HUD style", 40, voiceStyles,
                small -> small ? "One line for the current voice state" : "Voice status with routing and music details",
                (small, g, mc, x, y, w, h) -> VoiceMusicHud.previewStyle(g, mc, x, y, w, h));
        }
        if (inSub("Rune cooldowns")) {
            toggle("Show tool icons", 16, () -> cfg.runeCooldownShowIcons, () -> cfg.runeCooldownShowIcons = !cfg.runeCooldownShowIcons);
            dropdown("Rune cooldown size", 40, () -> cfg.runeCooldownHudSize + "%", a -> openDropdown(a, RuneCooldownHud.SIZES, cfg.runeCooldownHudSize, sz -> sz + "%", sz -> {
                cfg.runeCooldownHudSize = sz; if (!cfg.runeCooldownHudStyle.isCustom()) cfg.runeCooldownHudStyle = RuneCooldownHud.Style.BADGES;
            }));
            sectionHeading("Cooldown sounds", 68);
            toggleCell("Soulmate", 82, 0, () -> cfg.soulmateCooldownSound, () -> cfg.soulmateCooldownSound = !cfg.soulmateCooldownSound);
            toggleCell("Shuffle Deck", 82, 1, () -> cfg.shuffleDeckCooldownSound, () -> cfg.shuffleDeckCooldownSound = !cfg.shuffleDeckCooldownSound);
            toggle("Other seasonal abilities", 106, () -> cfg.otherSeasonalCooldownSounds, () -> cfg.otherSeasonalCooldownSounds = !cfg.otherSeasonalCooldownSounds);
            soundBlock("Cooldown sound", 130, ToolkitAudio.Cue.SEASONAL_COOLDOWN);

            styleSetting("Rune cooldown display", 194, runeCooldownHudStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> RuneCooldownHud.renderStylePreview(g, mc, style, x, y, w, h, cfg.runeCooldownShowIcons));
        }
        String eventId = eventDetailId();
        if (eventId != null) {
            eventDetails(cfg, eventId);
            return;
        }
        if (inSub("Events") || inSub("Events settings")) {
            eventHudSettings(cfg);
            return;
        }
        if (inSub("Treasure chests")) treasureHudSettings(cfg, 16);
        if (inSub("Bone Leggings")) {
            toggleCell("Always visible", 16, 0, () -> cfg.boneLeggingsAlwaysVisible, () -> cfg.boneLeggingsAlwaysVisible = !cfg.boneLeggingsAlwaysVisible);
            toggleCell("Subtle background", 16, 1, () -> cfg.boneLeggingsBackground, () -> cfg.boneLeggingsBackground = !cfg.boneLeggingsBackground);
            toggle("Audio chime alert", 40, () -> cfg.boneLeggingsSpeedAlert, () -> cfg.boneLeggingsSpeedAlert = !cfg.boneLeggingsSpeedAlert);
            soundBlock("Speed chime sound", 64, ToolkitAudio.Cue.SPEED);
            styleSetting("Display style", 114, boneStyles,
                style -> style == 1 ? "Show the mode name beside the leggings" : "Show the effect on the leggings",
                (style, g, mc, x, y, w, h) -> ToolkitTheme.previewStage(g, x, y, w, h,
                    BoneLeggingsTracker.getWidth(mc), BoneLeggingsTracker.getHeight(), .5f, 1f,
                    () -> BoneLeggingsTracker.renderWidget(g, mc, 0, 0, true)));
        }
        if (inSub("Chef timer")) {
            chefDurationField(16);
            toggleCell("Show countdown HUD", 40, 0, () -> cfg.chefTimerHud, () -> cfg.chefTimerHud = !cfg.chefTimerHud);
            toggleCell("Show chef icon", 40, 1, () -> cfg.chefShowIcons, () -> cfg.chefShowIcons = !cfg.chefShowIcons);
            toggleCell("On-screen popup", 64, 0, () -> cfg.chefTimerPopup, () -> cfg.chefTimerPopup = !cfg.chefTimerPopup);
            toggleCell("Screen border flash", 64, 1, () -> cfg.chefTimerFlash, () -> cfg.chefTimerFlash = !cfg.chefTimerFlash);
            toggle("Sound alert", 88, () -> cfg.chefTimerSound, () -> cfg.chefTimerSound = !cfg.chefTimerSound);
            soundBlock("Chef alert sound", 112, ToolkitAudio.Cue.CHEF_TIMER);
            setting("Chef HUD display", 162, () -> cfg.chefDisplayMode.label, () -> cfg.chefDisplayMode = cfg.chefDisplayMode.next());
            setting("Chef HUD scale", 186, () -> Math.round(cfg.chefHudScale * 100) + "%",
                () -> cfg.chefHudScale = cfg.chefHudScale >= 1.5 ? .6 : Math.min(1.5, Math.round((cfg.chefHudScale + .1) * 10) / 10.0));
            pair(() -> "Preview popup", VisualAlertOverlay::previewChefAlert, () -> "Clear timer", ChefTimerTracker::clear, 210);

            styleSetting("Chef HUD style", 252, chefHudStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> ChefTimerTracker.renderStylePreview(g, mc, style, x, y, w, h, cfg.chefShowIcons, cfg.chefDisplayMode));
        }
        if (inSub("Catch popup")) {
            setting("Catch popup position", 16, () -> cfg.catchPopupPosition.label, () -> {
                cfg.catchPopupPosition = cfg.catchPopupPosition.nextPreset();
                cfg.catchPopupHudX = -1;
                cfg.catchPopupHudY = -1;
                cfg.clearHudAnchor("catchPopup");
            });
            button("Preview catch popup", 40, CatchPopupHud::preview);

            styleSetting("Catch popup style", 82, catchPopupStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> CatchPopupHud.renderStylePreview(g, mc, style, x, y, w, h));
        }
        if (inSub("Auction & item overlays")) {
            sectionHeading("Market price glow", 16);
            toggle("AH & BW price glow", "Hold Tab in /ah or /bw: subtle slot glow behind items (green below · amber near · red above avg).", 30,
                () -> cfg.ahPriceOutlines, () -> cfg.ahPriceOutlines = !cfg.ahPriceOutlines, ToolkitTheme.iconStack(Items.GOLD_INGOT));
            intSlider("Yellow neutral range", 62, cfg.ahPriceNeutralRange, AuctionSlotOverlay.MIN_NEUTRAL_RANGE, AuctionSlotOverlay.MAX_NEUTRAL_RANGE, "±%d%%",
                v -> cfg.ahPriceNeutralRange = AuctionSlotOverlay.clampNeutralRange(v));
            sectionHeading("Seasonal tier badges", 94);
            toggle("Seasonal item tier badge", "Hold Tab: crisp tier number in the top-left slot corner.", 108,
                () -> cfg.seasonalTierOverlay, () -> cfg.seasonalTierOverlay = !cfg.seasonalTierOverlay, ToolkitTheme.iconStack(Items.BONE));
        }
    }

    /** Check the loaded pack once per screen build, including rebinds through search. */
    private void keySetting(String name, int top, KeyMapping mapping, int target) {
        int row = settingTop(name, top, 24);
        if (row < 0) return;
        var shared = new LinkedHashSet<String>();
        if (!mapping.isUnbound()) {
            for (var other : Minecraft.getInstance().options.keyMappings) {
                if (other != mapping && mapping.same(other))
                    shared.add(Component.translatable(other.getName()).getString());
            }
        }
        String key = mapping.getTranslatedKeyMessage().getString();
        String value = shared.isEmpty() ? key : key + " · Shared";
        var button = ToolkitButton.setting(name, () -> value, b -> bindingTarget = target,
                layout.bodyX(), layout.bodyY() + row - scroll, layout.bodyWidth());
        if (!shared.isEmpty()) {
            button.warning();
            button.setTooltip(Tooltip.create(Component.literal(key + " is also bound to\n" + String.join("\n", shared))));
        }
        controls.add(new Control(addRenderableWidget(button), row, 24));
        contentHeight = Math.max(contentHeight, row + 24);
    }

    private void accessibilityKeySetting(AccessibilityHotkeys.Action action, int top) {
        int row = settingTop(action.settingLabel, top, 24);
        if (row < 0) return;
        var cfg = ToolkitConfig.get();
        var button = ToolkitButton.setting(action.settingLabel,
                () -> AccessibilityHotkeys.Chord.format(cfg.accessibilityChord(action)),
                b -> { chordTarget = action; chordHeldKey = 0; },
                layout.bodyX(), layout.bodyY() + row - scroll, layout.bodyWidth());
        button.setTooltip(Tooltip.create(Component.literal(
                "Click, then tap 1 key or hold a key + tap a 2nd key (e.g. ` + LShift)")));
        controls.add(new Control(addRenderableWidget(button), row, 24));
        contentHeight = Math.max(contentHeight, row + 24);
    }

    private void utilities() {
        var cfg = ToolkitConfig.get(); var opts = Minecraft.getInstance().options;
        if (topic("Keybinds")) {
            keySetting("Menu key", 16, ToolkitMod.menuKey, 1);
            keySetting("Blackout toggle key", 40, ToolkitMod.blackoutKey, 2);
            keySetting("Sell all key", 64, ToolkitMod.sellAllKey, 3);
            keySetting("Fullbright key", 88, ToolkitMod.fullBrightKey, 4);
            keySetting("Chest scan & details key", 112, ToolkitMod.earningsDetailsKey, 5);
            sectionHeading("Accessibility toggles (vanilla)", 142);
            var actions = AccessibilityHotkeys.Action.values();
            int[] tops = {158, 182, 206, 230};
            for (int i = 0; i < actions.length; i++) accessibilityKeySetting(actions[i], tops[i]);
            if (searchTopic == null) {
                addPanel(260, 34);
                cardText(() -> "Hold Tab over an item to pin its tooltip · Ctrl+C copies.", 266, ToolkitTheme.palette().text(), 1, 8);
                cardText(() -> "Hold Shift with Ctrl+C to copy plain text.", 279, ToolkitTheme.palette().muted(), 1, 8);
            }
        }
        if (topic("Display & AFK")) {
            sectionHeading("Display", 16);
            toggle("Modern menus", "Style the title, pause, world, server and options menus.", 30, () -> cfg.modernMenus, () -> cfg.modernMenus = !cfg.modernMenus, ToolkitTheme.iconStack(Items.PAINTING));
            toggle("Clear Harvest textures", "Dim immature crops to spot ready plants.", 54, ClearHarvest::isEnabled, () -> ClearHarvest.toggle(Minecraft.getInstance()), ToolkitTheme.iconStack(Items.WHEAT));
            toggle("Fullbright", "Full brightness across caves and dimensions.", 78, () -> cfg.fullBright, () -> cfg.fullBright = !cfg.fullBright, ToolkitTheme.iconStack(Items.GLOWSTONE_DUST));
            toggle("Potion icons", 102, () -> cfg.showStatusEffects, () -> cfg.showStatusEffects = !cfg.showStatusEffects, ToolkitTheme.iconStack(Items.POTION));
            sectionHeading("AFK Blackout", 132);
            button("Turn blackout on", 146, () -> { persist(); BlackoutManager.setActive(true); onClose(); });
            slider("Opacity", 170, cfg.blackoutOpacity, 1, v -> cfg.blackoutOpacity = v);
            toggleCell("Wake hint", 196, 0, () -> cfg.blackoutHint, () -> cfg.blackoutHint = !cfg.blackoutHint);
            toggleCell("Overlay chat", 196, 1, () -> cfg.blackoutChatOverlay, () -> cfg.blackoutChatOverlay = !cfg.blackoutChatOverlay);
            link("Keyboard shortcuts", 222, 6, "Keybinds");
            if (searchTopic != null) toggle("Light mode", 250, () -> cfg.lightMode, () -> { cfg.lightMode = !cfg.lightMode; cfg.save(); rebuildWidgets(); });
        }
        if (topic("Sounds")) {
            sectionHeading("Sound Library", 16);
            dropdown("Alert event", 30, () -> audioCue.label, a -> openDropdown(a, List.of(ToolkitAudio.Cue.values()), audioCue, c -> c.label, c -> audioCue = c));
            if (audioCue == ToolkitAudio.Cue.BITE) {
                biteSoundBlock(54);
            } else {
                soundBlock("Alert sound", 54, audioCue);
            }
            sectionHeading("Auction sale alerts", 108);
            toggle("Sale alert", 122, () -> cfg.ahSoundEnabled, () -> cfg.ahSoundEnabled = !cfg.ahSoundEnabled);
            dropdown("Auction sound", 146, () -> cfg.audioChoice(ToolkitAudio.Cue.AUCTION).label, a -> openAudioSamples(a, ToolkitAudio.Cue.AUCTION));
            slider("Sale alert volume", 170, cfg.ahSoundVolume, 1, v -> cfg.ahSoundVolume = v);
            button("Preview sale sound", 196, AhSaleNotifier::playPreviewSound);
        }
        if (topic("Chat")) {
            if (inMain()) {
                toggleWithDetail("Chat selection", "Drag to select · Ctrl+C / Cmd+C to copy", 16,
                    () -> cfg.chatEnabled, () -> cfg.chatEnabled = !cfg.chatEnabled, "Style", page, "Chat", "Chat appearance");
                toggle("Select word", "Double-click selects a word; triple-click selects a line.", 48, () -> cfg.wordSelect, () -> cfg.wordSelect = !cfg.wordSelect);
                toggle("Pause chat while selecting", "Freeze incoming chat scroll while hovering, dragging, or selecting text.", 74, () -> cfg.chatPauseOnSelect, () -> cfg.chatPauseOnSelect = !cfg.chatPauseOnSelect);
            }
            if (inSub("Chat appearance")) {
                setting("Highlight color", 16, cfg::highlightName, cfg::cycleHighlight);
                slider("Highlight strength", 40, (cfg.highlightOpacity - .1) / .7, 1, v -> cfg.highlightOpacity = .1 + v * .7);
                slider("Chat size", 66, opts.chatScale().get(), 1, v -> { opts.chatScale().set(Math.max(.1, v)); opts.save(); });
                slider("Chat width", 92, opts.chatWidth().get(), 1, v -> { opts.chatWidth().set(v); opts.save(); });
                slider("Chat opacity", 118, opts.chatOpacity().get(), 1, v -> { opts.chatOpacity().set(v); opts.save(); });
                label("Hold Tab over an item to pin its tooltip and copy with Ctrl+C.", 148);
            }
        }
        if (topic("Updates")) {
            dropdown("Auto-join", 16, () -> { var cur = StartupJoin.Destination.fromAddress(cfg.startupServer); return cur == null ? "Custom server" : cur.label; },
                a -> openDropdown(a, List.of(StartupJoin.Destination.values()), StartupJoin.Destination.fromAddress(cfg.startupServer), c -> c.label, c -> cfg.startupServer = c.address));
            toggle("Auto-download resource pack", "Accept packs when auto-joining Complex.", 44, () -> cfg.startupServerPacks, () -> cfg.startupServerPacks = !cfg.startupServerPacks);
            toggle("Automatically queue mod updates", "Download compatible patches in the background. Never restarts Minecraft.", 70,
                () -> cfg.autoStageUpdates, () -> {
                    cfg.autoStageUpdates = !cfg.autoStageUpdates;
                    UpdateManager.setAutoStage(cfg.autoStageUpdates);
                });
            if (searchTopic == null) {
                addPanel(94, 34);
                cardText(() -> "Mod version: v" + UpdateManager.getCurrentVersion(), 100, ToolkitTheme.palette().text(), 1, 8);
                cardText(ToolkitScreen::updateStatusText, 113, ToolkitTheme.palette().muted(), 1, 8);
            }
            int ct = settingTop("Check for updates", 134, 20);
            if (ct >= 0) {
                var btn = addAction(ToolkitScreen::updateButtonText, ct, 0, layout.bodyWidth(), () -> {
                    var st = UpdateManager.getState();
                    if (st == UpdateManager.State.UPDATE_AVAILABLE || st == UpdateManager.State.READY_RESTART)
                        UpdateManager.triggerUpdateFromCommand();
                    else if (st != UpdateManager.State.CHECKING && st != UpdateManager.State.DOWNLOADING) UpdateManager.checkForUpdatesAsync();
                }, UpdateManager.isUpdateAvailable());
                labels.add(new Label(() -> { var st = UpdateManager.getState(); btn.active = st != UpdateManager.State.CHECKING && st != UpdateManager.State.DOWNLOADING; return ""; }, ct, 0, 1));
            }
        }
    }

    private void stats() {
        if (topic("Item stats")) statsItems();
        if (topic("Rate tests")) rateTests();
        if (topic("XP & Mining")) {
            var tk = ToolkitConfig.get();
            toggle("XP per hour HUD", "Appears while you collect XP.", 16, () -> tk.xpEarningsHud, () -> tk.xpEarningsHud = !tk.xpEarningsHud);
            toggle("Include XP boosters", 48, () -> tk.xpIncludesBoosters, () -> tk.xpIncludesBoosters = !tk.xpIncludesBoosters);
            if (searchTopic == null) { addPanel(74, 22); cardText(XpTracker::averageLabel, 81, ToolkitTheme.palette().xpText(), 1, 8); }
            button("Measure XP: Rate tests", 104, () -> { tk.rateTestXp = true; openTopic("Rate tests"); });
        }
    }

    private void haul() {
        if (!topic("Current Haul")) return;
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
            styleSetting("Chest overlay style", 44, haulOverlayStyles, style -> style.description,
                    (style, g, mc, x, y, w, h) -> ChestHaul.renderStylePreview(g, mc, style, x, y, w, h, cfg.haulOverlayShowIcons));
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
            var profit = sale.profitDisplay(total);
            double vsBest = sale.boosterProfit();
            boolean complete = !sale.pricesMissing() && total.unknownBoxes() == 0;
            String verdict = sale.pricesMissing() ? "Prices missing" : !complete ? "Counted fish only"
                    : vsBest > 0 ? "Worth it" : vsBest == 0 ? "Break even" : profit.sign() > 0 ? "Unboosted /sell pays more" : "Skip booster";
            addHaulAmount(top, "Profit vs player shops", sale.pricesMissing() ? "—" : profit.text(), colors.text(),
                    profit.sign() > 0 ? colors.moneyText() : profit.sign() < 0 ? colors.error() : colors.text()); top += HAUL_ROW_STEP;
            addHaulAmount(top, verdict, "Cost " + CurrentHaul.SELL_BOOSTER_GC + " GC · " + CompactMoney.display(sale.boosterCost()) + " IGM", complete ? (vsBest > 0 ? colors.moneyText() : vsBest < 0 ? colors.error() : colors.muted()) : colors.muted(), colors.muted()); top += 15;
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
        label(key.isUnbound() ? "Set the Chest scan & details key in Keybinds." : "Hold " + key.getTranslatedKeyMessage().getString() + " in a container to add it.", top); top += 16;
        for (var entry : entries.reversed()) {
            int rel = relativeTop(top); addPanel(top, 29);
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

    private static final long OVERVIEW_REFRESH_MS = 200;
    private OverviewPage overviewSnapshot;
    private final List<ToolkitButton> overviewButtons = new ArrayList<>();
    private MenuPlace overviewReturn;
    private int overviewActionsX;
    private long overviewUpdated;

    private void overview() {
        var cfg = ToolkitConfig.get();
        if (searchTopic != null) {
            button("Open Overview", 4, () -> openTarget(OVERVIEW_PAGE, null, null));
            button("Manage pins", 29, () -> openTarget(OVERVIEW_PAGE, null, "Manage pins"));
            button("Edit grid", 54, this::editOverviewGrid);
            return;
        }
        if (inSub("Manage pins")) {
            hint("Pinned here only. Your in-game HUD stays as it is.", 6);
            int top = 23;
            for (var option : OverviewPage.pinOptions()) {
                toggle("Pin " + option.label(), option.description(), top, () -> OverviewPage.isPinned(cfg, option.id()),
                    () -> OverviewPage.togglePin(cfg, option.id()));
                top += 25;
            }
            return;
        }
        if (!layout.compact()) {
            layout = new ToolkitLayout(layout.x(), layout.y(), layout.width(), layout.height(), layout.bodyX(),
                    layout.y() + 40, layout.bodyWidth(), layout.footerY(), false);
        }
        overviewActions();
        lastBankRev = BankTracker.STATE.revision();
        overviewUpdated = System.currentTimeMillis();
        overviewSnapshot = new OverviewPage(cfg, font, layout, overviewUpdated);
        for (int i = 0; i < overviewSnapshot.size(); i++) {
            int index = i;
            var tile = overviewSnapshot.tile(i);
            var button = ToolkitButton.overview("Open " + tile.title(), layout.bodyX() + tile.left(), tile.width(),
                    b -> openOverviewTile(tile.id().equals(OverviewPage.SESSION) ? overviewSnapshot.bannerTarget() : tile.id()), (g, hot) -> overviewSnapshot.render(g, font, index,
                            layout.bodyX(), layout.bodyY() - scroll, layout.bodyY(), layout.bodyY() + layout.viewport(), hot));
            String details = overviewSnapshot.details(i);
            if (details != null) button.setTooltip(Tooltip.create(Component.literal(details)));
            overviewButtons.add(addRenderableWidget(button));
        }
    }

    private void editOverviewGrid() {
        Minecraft.getInstance().setScreenAndShow(new OverviewGridScreen(this));
    }

    private void overviewActions() {
        int right = layout.x() + layout.width() - 73;
        int y = layout.y() + (layout.compact() ? 6 : 10);
        int available = right - (layout.compact() ? layout.x() + 30 : layout.bodyX() + 70);
        int unit = Math.min(80, (available - 10) / 3);
        int historyWidth = Math.min(102, available - unit * 2 - 10);
        overviewActionsX = right - historyWidth - unit * 2 - 10;
        var history = ToolkitButton.action(historyWidth >= 91 ? "Fish price history" : "History", historyWidth >= 101 ? "stats" : null,
                b -> openTarget(PRICES_PAGE, FISH_HISTORY, null), overviewActionsX, y, historyWidth, 20).ghost();
        var edit = ToolkitButton.action("Edit grid", unit >= 70 ? "overview" : null,
                b -> editOverviewGrid(), right - unit * 2 - 5, y, unit, 20).ghost();
        ToolkitButton pins;
        if (layout.compact() && unit < 72) {
            int px = right - unit;
            ToolkitButton[] ref = new ToolkitButton[1];
            pins = ToolkitButton.overview("Manage pins", px, unit, b -> openTarget(OVERVIEW_PAGE, null, "Manage pins"), (g, hot) -> {
                var p = ToolkitTheme.palette();
                if (hot) ToolkitTheme.fillRound(g, px, y, unit, 20, 4, p.hover());
                if (ref[0] != null && ref[0].isFocused()) ToolkitTheme.outlineRound(g, px, y, unit, 20, 4, p.accent());
                String text = ToolkitTheme.clipText(font, Component.literal("Pins"), unit - 16);
                int tw = ToolkitTheme.textWidth(font, text);
                ToolkitTheme.text(g, font, text, px + (unit - tw) / 2, y + (20 - 8) / 2, p.text());
            });
            pins.setY(y);
            pins.setHeight(20);
            ref[0] = pins;
        } else {
            pins = ToolkitButton.action("Manage pins", b -> openTarget(OVERVIEW_PAGE, null, "Manage pins"),
                    right - unit, y, unit, 20).ghost();
        }
        for (var button : List.of(history, edit, pins)) {
            button.setTooltip(Tooltip.create(button.getMessage()));
            subTabButtons.add(addRenderableWidget(button));
        }
    }

    private void openOverviewTile(String id) {
        MenuPlace from = currentPlace();
        switch (id) {
            case OverviewPage.EMPTY -> openTarget(OVERVIEW_PAGE, null, "Manage pins");
            case OverviewPins.CHEFS -> openTarget(4, null, "Chef timer");
            case OverviewPins.TREASURE -> openTarget(4, null, "Treasure chests");
            case OverviewPage.SESSION -> openTarget(1, "History", null);
            case OverviewPins.HAUL -> openTarget(HAUL_PAGE, null, null);
            default -> {
                if (id.startsWith(OverviewPins.GROUP_PREFIX)) {
                    var group = BankTracker.groupById(id.substring(OverviewPins.GROUP_PREFIX.length()));
                    if (group != null) {
                        bankSelectedGroupId = group.id;
                        bankRenameDraft = group.name;
                        bankSavedScroll = 0;
                    }
                }
                openTarget(2, "Bank tracker", null);
            }
        }
        if (subPage == null) overviewReturn = from;
    }

    private void addContentStage(int top, int height, StageRenderer render) {
        if (height <= 0) return;
        int row = relativeTop(top);
        contentStages.add(new ContentStage(ToolkitLayout.settingY(row), height, render));
        contentHeight = Math.max(contentHeight, row + (int) Math.ceil(height / 1.25) + 2);
    }

    private void prices() {
        var cfg = ToolkitConfig.get(); var ps = cfg.prices;
        if (topic("Farming & GC")) {
            int gcTop = settingTop("1 GC in IGM", 16, 24);
            if (gcTop >= 0) priceField("1 GC in IGM", gcTop, () -> CompactMoney.price(ps.cashPerGc()), ps::setCashPerGc, true, null);
            label("Amounts accept K, M and B. Enter 0 to clear an item price.", 40);
            priceRow("Realm crops", PriceSettings.Item.REALM_CROPS, 58, () -> cfg.realmMoneyPerMillionCrops, v -> cfg.realmMoneyPerMillionCrops = v);
            priceRow("Gold shard", PriceSettings.Item.GOLD_SHARD, 84, () -> cfg.goldShardPrice, v -> cfg.goldShardPrice = v);
            priceRow("Vote Key", PriceSettings.Item.VOTE_KEY, 110, () -> cfg.voteKeyPrice, v -> cfg.voteKeyPrice = v);
        }
        if (topic("Fish (/pw)")) {
            dropdown("Fish estimate source", 16, () -> cfg.fishSaleSource.label, a -> openDropdown(a, List.of(ToolkitConfig.FishSaleSource.values()), cfg.fishSaleSource, s -> s.label, s -> cfg.fishSaleSource = s));
            label(() -> "Weighted value / fish: " + BoosterStatsManager.formatMoney(ToolkitMod.FISHING.settings().averageFishPrice()), 40, ToolkitTheme.palette().muted(), 1);
            label("Cod and salmon rates cover raw and cooked fish.", 54);
            toggle("Use Fish Market prices", 68, () -> cfg.liveFishPrices, () -> { cfg.liveFishPrices = !cfg.liveFishPrices; if (cfg.liveFishPrices) FishMarketPrices.INSTANCE.refresh(true); clearBody(); buildBody(); });
            button("Fish Market offers", cfg.liveFishPrices ? 108 : 94, () -> openPlayerWarpOffers(0));
            int observed = cfg.liveFishPrices ? 134 : 120;
            button("Observed player shops", observed, () -> Minecraft.getInstance().setScreenAndShow(new ObservedPwarpScreen(this)));
            toggle("Track opened fish shops", "Shares public offers from shops you open. Never trades automatically.", observed + 25,
                () -> cfg.automaticPwarpOffers, () -> cfg.automaticPwarpOffers = !cfg.automaticPwarpOffers);
            int y = observed + 55, sp = cfg.liveFishPrices ? 28 : 24;
            if (cfg.liveFishPrices) hintFor("Use Fish Market prices", ToolkitScreen::fishMarketStatus, 92);
            fishPriceRow("Cod · 60%", PriceSettings.Item.COD, y, () -> cfg.codPrice, v -> cfg.codPrice = v);
            fishPriceRow("Salmon · 25%", PriceSettings.Item.SALMON, y + sp, () -> cfg.salmonPrice, v -> cfg.salmonPrice = v);
            fishPriceRow("Pufferfish · 13%", PriceSettings.Item.PUFFERFISH, y + 2 * sp, () -> cfg.pufferPrice, v -> cfg.pufferPrice = v);
            fishPriceRow("Tropical fish · 2%", PriceSettings.Item.TROPICAL_FISH, y + 3 * sp, () -> cfg.tropicalPrice, v -> cfg.tropicalPrice = v);
        }
        if (topic("Fish (/sell)")) {
            toggle("Use current shop prices", 16, () -> cfg.useLiveShopPrices, () -> { cfg.useLiveShopPrices = !cfg.useLiveShopPrices; clearBody(); buildBody(); });
            label("Shared fish prices update hourly.", 42);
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
        if (topic(FISH_HISTORY)) {
            if (searchTopic != null) {
                button("Open fish price history", 4, () -> openTarget(PRICES_PAGE, FISH_HISTORY, null));
                return;
            }
            label("Shared fish prices update hourly.", 16);
            var shop = addAction(() -> "Open Fish Shop", relativeTop(40), 0, layout.bodyWidth() / 2,
                () -> ShopFishTracker.openList(Minecraft.getInstance()));
            shop.active = ShopFishTracker.available(Minecraft.getInstance());
            shop.setTooltip(Tooltip.create(Component.literal(shop.active ? "Read a fresh /shop 5 quote" : "Join Complex Skyblock to read /shop 5")));
            addContentStage(62, FishPriceHistoryPage.HEIGHT, FishPriceHistoryPage::render);
        }
        if (topic("Shared")) {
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
                int rel = relativeTop(16); controls.add(new Control(badge, rel, badge.getHeight())); contentHeight = Math.max(contentHeight, rel + badge.getHeight());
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
            int rel = relativeTop(top);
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
                int rel = relativeTop(top); controls.add(new Control(row, rel, 32)); contentHeight = Math.max(contentHeight, rel + 32); top += 36;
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
            int rel = relativeTop(top); controls.add(new Control(row, rel, row.getHeight())); contentHeight = Math.max(contentHeight, rel + row.getHeight()); top += row.getHeight() + 4;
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

    private static final String EVENT_DETAIL_PREFIX = "event-detail:";
    private static final List<EventTimers.Mode> EVENT_DISPLAY_MODES = List.of(EventTimers.Mode.ALWAYS,
            EventTimers.Mode.CLOCK, EventTimers.Mode.SOON, EventTimers.Mode.ACTIVE);

    private String eventDetailId() {
        return page == 4 && subPage != null && subPage.startsWith(EVENT_DETAIL_PREFIX)
                ? subPage.substring(EVENT_DETAIL_PREFIX.length()) : null;
    }

    private void treasureHudSettings(ToolkitConfig cfg, int top) {
        toggle("Auto-sync timer (/treasurechest)", top, () -> cfg.treasureAutoSync, () -> cfg.treasureAutoSync = !cfg.treasureAutoSync);
        toggleCell("Only show last 30s", top + 24, 0, () -> cfg.treasureLastThirtySeconds, () -> cfg.treasureLastThirtySeconds = !cfg.treasureLastThirtySeconds);
        toggleCell("Discovered chests", top + 24, 1, () -> cfg.treasureShowChests, () -> cfg.treasureShowChests = !cfg.treasureShowChests);
        toggleCell("Reward estimates", top + 48, 0, () -> cfg.treasureInferOpens, () -> cfg.treasureInferOpens = !cfg.treasureInferOpens);
        toggleCell("Show treasure icons", top + 48, 1, () -> cfg.treasureShowIcons, () -> cfg.treasureShowIcons = !cfg.treasureShowIcons);
        toggle("Treasure background", top + 72, () -> cfg.treasureBackground, () -> cfg.treasureBackground = !cfg.treasureBackground);
        setting("Chest details duration", top + 96, () -> cfg.treasureDetailsSeconds + "s", () -> cfg.treasureDetailsSeconds = cfg.treasureDetailsSeconds >= 300 ? 30 : cfg.treasureDetailsSeconds + 30);
        setting("Treasure HUD scale", top + 120, () -> Math.round(cfg.treasureScale * 100) + "%", () -> cfg.treasureScale = cfg.treasureScale >= 1.5 ? .6 : Math.min(1.5, Math.round((cfg.treasureScale + .1) * 10) / 10.0));

        styleSetting("Treasure HUD style", top + 162, treasureHudStyles, style -> style.description,
            (style, g, mc, x, y, w, h) -> TreasureChestTracker.renderStylePreview(g, mc, style, x, y, w, h, cfg.treasureShowIcons));
    }

    private void eventHudSettings(ToolkitConfig cfg) {
        toggle("Events HUD", 16, () -> cfg.eventHud, () -> cfg.eventHud = !cfg.eventHud, ToolkitTheme.iconStack(Items.CLOCK));
        int top = 43;
        if (searchTopic == null) {
            var ids = cfg.eventCatalog.keySet().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
            int cols = EventTileLayout.columns(layout.bodyWidth());
            for (int i = 0; i < ids.size(); i++) {
                var cell = EventTileLayout.cell(i, layout.bodyWidth());
                addEventTile(cfg, ids.get(i), top + cell.row() * EventTileLayout.ROW_STEP, cell);
            }
            top += Math.ceilDiv(ids.size(), cols) * EventTileLayout.ROW_STEP + 8;
            sectionHeading("General settings", top);
            top += 16;
        }
        eventAppearanceSettings(cfg, top);
    }

    private void openServerEventsButton(int top) {
        button("Open /events", top, () -> {
            var mc = Minecraft.getInstance();
            if (!ShopFishTracker.available(mc)) return;
            var listener = mc.getConnection();
            BackgroundEventsMenu.beforeManualOpen(listener);
            mc.setScreenAndShow(null);
            listener.sendCommand("events");
        });
    }

    private void eventAppearanceSettings(ToolkitConfig cfg, int top) {
        openServerEventsButton(top);
        toggleCell("Sync shared events", top + 24, 0, () -> cfg.eventAutoSync, () -> cfg.eventAutoSync = !cfg.eventAutoSync);
        toggleCell("Show event icons", top + 24, 1, () -> cfg.eventIcons, () -> cfg.eventIcons = !cfg.eventIcons);
        intSlider("Events HUD scale", top + 48, cfg.eventHudScale, 60, 150, "%d%%", scale -> cfg.eventHudScale = scale);
        int bottom = styleSetting("Events HUD style", top + 72, eventHudStyles, style -> style.description,
                (style, g, mc, x, y, w, h) -> EventsHud.preview(g, mc, style, x, y, w, h, cfg.eventIcons));
        if (cfg.eventCatalog.size() > 1 && searchTopic == null) {
            pair(() -> "Show all", () -> setAllEvents(cfg, true),
                 () -> "Hide all", () -> setAllEvents(cfg, false), bottom);
        }
    }

    private static void setAllEvents(ToolkitConfig cfg, boolean enabled) {
        cfg.eventCatalog.keySet().forEach(id -> cfg.setEventPreference(id, cfg.eventPreference(id).enabled(enabled)));
    }

    private void addEventTile(ToolkitConfig cfg, String id, int top, EventTileLayout.Cell cell) {
        int row = relativeTop(top), x = layout.bodyX() + cell.x(), y = layout.bodyY();
        int w = cell.w(), h = EventTileLayout.HEIGHT, toggleW = Math.min(24, w / 3);
        panels.add(new Panel(ToolkitLayout.settingY(row), h, cell.x(), w));
        var edit = addRenderableWidget(new EventEditTile(cfg, id, x, y, w - toggleW, h,
                button -> openTarget(4, null, EVENT_DETAIL_PREFIX + id)));
        var visibility = addRenderableWidget(new EventSwitchTile(cfg, id, x + w - toggleW, y, toggleW, h,
                button -> {
                    var pref = cfg.eventPreference(id);
                    cfg.setEventPreference(id, pref.enabled(!pref.enabled()));
                    persist();
                }));
        controls.add(new Control(edit, row, h));
        controls.add(new Control(visibility, row, h));
        contentHeight = Math.max(contentHeight, row + (int) Math.ceil(h / 1.25));
    }

    private void eventDetails(ToolkitConfig cfg, String id) {
        String name = cfg.eventCatalog.get(id);
        if (name == null) {
            hint("This event is no longer in your saved /events list.", 16);
            return;
        }
        toggle("Show " + name, 16, () -> cfg.eventPreference(id).enabled(),
                () -> cfg.setEventPreference(id, cfg.eventPreference(id).enabled(!cfg.eventPreference(id).enabled())),
                EventsHud.eventIcon(cfg, id));
        if (EventTileLayout.TREASURE.equals(id)) {
            treasureHudSettings(cfg, 43);
            return;
        }
        dropdown("Display mode", 40, () -> cfg.eventPreference(id).display().label,
                b -> openDropdown(b, EVENT_DISPLAY_MODES, cfg.eventPreference(id).display(), mode -> mode.label,
                        mode -> cfg.setEventPreference(id, cfg.eventPreference(id).display(mode))));
        toggle("Show this icon on the HUD", "The global Show event icons setting must also be on.", 64,
                () -> cfg.eventPreference(id).icon(),
                () -> cfg.setEventPreference(id, cfg.eventPreference(id).icon(!cfg.eventPreference(id).icon())));
    }

    // --- Reusable UI builders ---

    private int relativeTop(int top) {
        return page == HAUL_PAGE || page == OVERVIEW_PAGE || !query.isBlank() ? top : top - 16 + fishContentInset;
    }

    private int settingTop(String name, int top, int h) {
        if (searchTopic == null) return relativeTop(top);
        if (!searchSettings.contains(name)) return -1;
        int res = searchTop; searchTop += h; return res;
    }

    private void drill(String title, int top, Supplier<String> summary, String detail) {
        if (searchTopic != null) return;
        int row = relativeTop(top);
        var button = addRenderableWidget(ToolkitButton.setting(title, () -> summary.get() + "  >",
            b -> openTarget(page, activeTopic(), detail), layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
        controls.add(new Control(button, row, 24));
        contentHeight = Math.max(contentHeight, row + 24);
    }

    // The settings page and the grid edit the same choices, including the shared bank style.
    private record StyleChoices<T>(List<T> values, Supplier<T> current, Consumer<T> set, Function<T, String> label) {
        String name() { return label.apply(current.get()); }
        int index() { return values.indexOf(current.get()); }
        void select(int index) { set.accept(values.get(index)); }
        void cycle(int delta) {
            int i = index();
            select(i < 0 ? (delta > 0 ? 0 : values.size() - 1) : Math.floorMod(i + delta, values.size()));
        }
    }

    private final StyleChoices<BankTracker.Style> bankHudStyles = new StyleChoices<>(List.of(BankTracker.Style.CARD, BankTracker.Style.TEXT_ONLY),
            () -> ToolkitConfig.get().bankHudStyle, style -> ToolkitConfig.get().bankHudStyle = style, style -> style.label);
    private final StyleChoices<BoosterTimerHud.Style> boosterHudStyles = new StyleChoices<>(List.of(BoosterTimerHud.Style.CARD, BoosterTimerHud.Style.DIAL),
            () -> ToolkitConfig.get().boosterHudStyle, style -> ToolkitConfig.get().boosterHudStyle = style, style -> style.label);
    private final StyleChoices<EarningsHud.Style> earningsHudStyles = new StyleChoices<>(List.of(EarningsHud.Style.HORIZONTAL, EarningsHud.Style.PANEL),
            () -> ToolkitConfig.get().earningsHudStyle, style -> ToolkitConfig.get().earningsHudStyle = style, style -> style.label);
    private final StyleChoices<RuneCooldownHud.Style> runeCooldownHudStyles = new StyleChoices<>(List.of(RuneCooldownHud.Style.PANEL, RuneCooldownHud.Style.BADGES, RuneCooldownHud.Style.SERVER),
            () -> ToolkitConfig.get().runeCooldownHudStyle, style -> ToolkitConfig.get().runeCooldownHudStyle = style, style -> style.label);
    private final StyleChoices<ChefTimerTracker.Style> chefHudStyles = new StyleChoices<>(List.of(ChefTimerTracker.Style.CARD, ChefTimerTracker.Style.CLEAN),
            () -> ToolkitConfig.get().chefHudStyle, style -> ToolkitConfig.get().chefHudStyle = style, style -> style.label);
    private final StyleChoices<CatchPopupHud.Style> catchPopupStyles = new StyleChoices<>(List.of(CatchPopupHud.Style.FLOATING_PILL, CatchPopupHud.Style.CLEAN_FLOAT),
            () -> ToolkitConfig.get().catchPopupStyle, style -> ToolkitConfig.get().catchPopupStyle = style, style -> style.label);
    private final StyleChoices<ChestHaul.Style> haulOverlayStyles = new StyleChoices<>(List.of(ChestHaul.Style.values()),
            () -> ToolkitConfig.get().haulOverlayStyle, style -> ToolkitConfig.get().haulOverlayStyle = style, style -> style.label);
    private final StyleChoices<TreasureChestTracker.Style> treasureHudStyles = new StyleChoices<>(List.of(TreasureChestTracker.Style.CARD, TreasureChestTracker.Style.CLEAN),
            () -> ToolkitConfig.get().treasureHudStyle, style -> ToolkitConfig.get().treasureHudStyle = style, style -> style.label);
    private final StyleChoices<EventsHud.Style> eventHudStyles = new StyleChoices<>(List.of(EventsHud.Style.CARD, EventsHud.Style.TEXT),
            () -> ToolkitConfig.get().eventHudStyle, style -> ToolkitConfig.get().eventHudStyle = style, style -> style.label);
    private final StyleChoices<Integer> boneStyles = new StyleChoices<>(List.of(1, 0),
            () -> ToolkitConfig.get().boneLeggingsHudStyle, style -> ToolkitConfig.get().boneLeggingsHudStyle = style,
            BoneLeggingsTracker::styleName);

    private final StyleChoices<Boolean> voiceStyles = new StyleChoices<>(List.of(false, true),
            () -> ToolkitConfig.get().voiceStatusOnly, value -> ToolkitConfig.get().voiceStatusOnly = value,
            simple -> simple ? "Status line" : "Full card");
    private final StyleChoices<Boolean> skillStyles = new StyleChoices<>(List.of(false, true),
            () -> ToolkitConfig.get().mcMmoCompact, value -> ToolkitConfig.get().mcMmoCompact = value,
            simple -> simple ? "Tool badge" : "Skill bar");

    private <T> int styleSetting(String name, int top, StyleChoices<T> styles,
                                 Function<T, String> description, StageRendererFor<T> stage) {
        dropdown(name, top, styles::name, b -> openDropdown(b, styles.values(), styles.current().get(), styles.label(), styles.set()));
        int previewTop = top + 24, height = 68;
        if (searchTopic == null) {
            int row = relativeTop(previewTop);
            stylePreview = new StylePreview(new Panel(ToolkitLayout.settingY(row), height),
                () -> description.apply(styles.current().get()), (g, mc, x, y, w, h) -> stage.render(styles.current().get(), g, mc, x, y, w, h));
            contentHeight = Math.max(contentHeight, row + height);
        }
        return previewTop + height + 6;
    }

    private interface StageRendererFor<T> {
        void render(T item, GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h);
    }

    private void link(String title, int top, int target, String topic) { button(title, top, () -> openTarget(target, topic, null)); }
    private void sectionHeading(String name, int top) { if (searchTopic != null) return; int r = relativeTop(top); labels.add(new Label(() -> name, r + 1, ToolkitTheme.palette().muted(), .68f / ToolkitTheme.MENU_TEXT_SCALE, 6, true)); }
    private void label(Supplier<String> text, int top, int color, float scale) { if (searchTopic != null) return; top = relativeTop(top); labels.add(new Label(text, top, color, scale)); contentHeight = Math.max(contentHeight, top + (int) (10 * scale)); }
    private void label(String text, int top) { label(() -> text, top, ToolkitTheme.palette().muted(), 1); }
    private void cardText(Supplier<String> text, int top, int color, float scale, int offset) { top = relativeTop(top); labels.add(new Label(text, top, color, scale, offset)); contentHeight = Math.max(contentHeight, top + (int) (10 * scale)); }
    private void hint(String text, int top) { if (searchTopic != null) return; top = relativeTop(top); labels.add(new Label(() -> text, top, ToolkitTheme.palette().muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE, 6)); contentHeight = Math.max(contentHeight, top + 8); }
    private void hintFor(String owner, Supplier<String> text, int top) {
        int rt = searchTopic != null ? (searchSettings.contains(owner) ? searchTop : -1) : relativeTop(top);
        if (rt < 0) return;
        if (searchTopic != null) searchTop += 11;
        labels.add(new Label(text, rt, ToolkitTheme.palette().muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE, 6));
        contentHeight = Math.max(contentHeight, rt + 8);
    }

    private void button(String text, int top, Runnable action) {
        int w = Math.min(layout.bodyWidth(), Math.max((layout.bodyWidth() - 8) / 2, ToolkitTheme.textWidth(font, text) + 28));
        int rt = settingTop(text, top, 24); if (rt >= 0) addAction(() -> text, rt, 0, w, action, false);
    }
    private Button addAction(Supplier<String> text, int top, int offset, int w, Runnable action) { return addAction(text, top, offset, w, action, false); }
    private Button addAction(Supplier<String> text, int top, int offset, int w, Runnable action, boolean primary) {
        String init = text.get();
        Button b = addRenderableWidget(primary ? ToolkitButton.primaryAction(init, u -> { action.run(); persist(); updateControls(); }, layout.bodyX() + offset, layout.bodyY() + top - scroll, w, 24)
            : ToolkitButton.action(init, u -> { action.run(); persist(); updateControls(); }, layout.bodyX() + offset, layout.bodyY() + top - scroll, w, 24));
        controls.add(new Control(b, top, 24)); contentHeight = Math.max(contentHeight, top + 24);
        String[] last = {init};
        labels.add(new Label(() -> { String n = text.get(); if (!n.equals(last[0])) { last[0] = n; b.setMessage(Component.literal(n)); } return ""; }, top, 0, 1));
        return b;
    }
    private void pair(Supplier<String> a, Runnable aa, Supplier<String> b, Runnable bb, int top) {
        int aw = (layout.bodyWidth() - 8) / 2, bw = layout.bodyWidth() - 8 - aw;
        int ta = settingTop(a.get(), top, 24); if (ta >= 0) addAction(a, ta, 0, searchTopic == null ? aw : layout.bodyWidth(), aa, false);
        int tb = settingTop(b.get(), top, 24); if (tb >= 0) addAction(b, tb, searchTopic == null ? aw + 8 : 0, searchTopic == null ? bw : layout.bodyWidth(), bb, false);
    }
    private Button pillSetting(String name, int top, int offset, int w, boolean selected, Runnable action) {
        int rt = settingTop(name, top, 24); if (rt < 0) return null;
        var b = addRenderableWidget(ToolkitButton.pill(name, u -> action.run(), layout.bodyX() + (searchTopic == null ? offset : 0), layout.bodyY(), searchTopic == null ? w : layout.bodyWidth(), 24, selected));
        controls.add(new Control(b, rt, 24)); contentHeight = Math.max(contentHeight, rt + 24); return b;
    }
    private void toggle(String text, int top, BooleanSupplier state, Runnable change) {
        toggle(text, null, top, state, change, null);
    }

    private void toggle(String text, String description, int top, BooleanSupplier state, Runnable change) {
        toggle(text, description, top, state, change, null);
    }

    private void toggle(String text, int top, BooleanSupplier state, Runnable change, ItemStack sprite) {
        toggle(text, null, top, state, change, sprite);
    }

    private void toggle(String text, String description, int top, BooleanSupplier state, Runnable change, ItemStack sprite) {
        toggleAt(text, description, top, 0, layout.bodyWidth(), state, change, sprite);
    }

    private void toggleCell(String text, int top, int col, BooleanSupplier state, Runnable change) {
        toggleCell(text, top, col, state, change, null);
    }

    private void toggleCell(String text, int top, int col, BooleanSupplier state, Runnable change, ItemStack sprite) {
        int half = (layout.bodyWidth() - 10) / 2;
        toggleAt(text, null, top, col * (half + 10), half, state, change, sprite);
    }

    private void toggleWithDetail(String text, String description, int top, BooleanSupplier state, Runnable change,
                                  String action, int targetPage, String section, String detail) {
        toggleWithDetail(text, description, top, state, change, action, targetPage, section, detail, null);
    }

    private void toggleWithDetail(String text, String description, int top, BooleanSupplier state, Runnable change,
                                  String action, int targetPage, String section, String detail, ItemStack sprite) {
        int inset = 6;
        int buttonWidth = 24;
        int toggleWidth = layout.bodyWidth() - buttonWidth - inset;
        int h = toggleAt(text, description, top, 0, toggleWidth, state, change, sprite);
        if (searchTopic != null || h <= 0) return;
        var button = ToolkitButton.chevron(true, b -> openTarget(targetPage, section, detail),
            layout.bodyX() + toggleWidth + inset, layout.bodyY(), buttonWidth, h);
        var name = Component.literal(detail);
        button.setMessage(name);
        button.setTooltip(Tooltip.create(Component.literal(action + " " + detail)));
        addRenderableWidget(button);
        controls.add(new Control(button, relativeTop(top), h));
    }

    private int toggleAt(String text, String description, int top, int offset, int width, BooleanSupplier state, Runnable change, ItemStack sprite) {
        int row = settingTop(text, top, 26);
        if (row < 0) return 0;
        if (searchTopic != null) {
            offset = 0;
            width = layout.bodyWidth();
        }
        var button = ToolkitButton.toggle(text, description, b -> {
            change.run();
            persist();
            updateControls();
        }, layout.bodyX() + offset, layout.bodyY(), width, 24, state).sprite(sprite);
        if (description != null && !description.isBlank()) button.setTooltip(Tooltip.create(Component.literal(description)));
        int h = 24;
        addRenderableWidget(button);
        controls.add(new Control(button, row, h));
        contentHeight = Math.max(contentHeight, row + h);
        return h;
    }

    private void setting(String name, int top, Supplier<String> val, Runnable act) {
        setting(name, top, val, act, null);
    }

    private void setting(String name, int top, Supplier<String> val, Runnable act, ItemStack sprite) {
        int rt = settingTop(name, top, 24); if (rt < 0) return;
        var b = addRenderableWidget(ToolkitButton.setting(name, val, u -> { act.run(); persist(); }, layout.bodyX(), layout.bodyY() + rt - scroll, layout.bodyWidth()).sprite(sprite));
        controls.add(new Control(b, rt, 24)); contentHeight = Math.max(contentHeight, rt + 24);
    }

    private void soundBlock(String name, int top, ToolkitAudio.Cue cue) {
        var cfg = ToolkitConfig.get();
        dropdown(name, top, () -> cfg.audioChoice(cue).label, a -> openAudioSamples(a, cue));
        slider("Volume", top + 22, cfg.audioVolume(cue), 3.0, v -> cfg.setAudioVolume(cue, (float) v));
    }

    private void biteSoundBlock(int top) {
        var fc = ToolkitMod.FISHING.settings();
        dropdown("Bite sound", top, () -> fc.biteSound.label, this::openBiteSounds);
        slider("Volume", top + 22, fc.biteSoundVolume, FishingConfig.MAX_BITE_SOUND_VOLUME, v -> fc.biteSoundVolume = (float) v);
    }
    private void dropdown(String name, int top, Supplier<String> val, Consumer<Button> open) {
        int rt = settingTop(name, top, 24); if (rt < 0) return;
        var b = ToolkitButton.dropdown(name, val, open::accept, layout.bodyX(), layout.bodyY() + rt - scroll, layout.bodyWidth());
        b.expanded(() -> dropdown != null && dropdown.anchor() == b);
        addRenderableWidget(b); controls.add(new Control(b, rt, 24)); contentHeight = Math.max(contentHeight, rt + 24);
    }
    private void slider(String name, int top, double setting, double max, DoubleConsumer apply) {
        int rt = settingTop(name, top, 24); if (rt < 0) return;
        labels.add(new Label(() -> name, rt + 7, ToolkitTheme.palette().text(), 1, 6));
        var sl = addRenderableWidget(new AbstractSliderButton(layout.bodyX() + layout.bodyWidth() - 154, layout.bodyY() + rt - scroll, 154, 24, Component.literal(name), setting / max) {
            private int lastPct = -1; private String pctStr = "";
            protected void updateMessage() { setMessage(Component.literal(name + ": " + Math.round(value * max * 100) + "%")); }
            protected void applyValue() { apply.accept(value * max); updateMessage(); }
            private void move(double mx) { value = Math.clamp((mx - getX() - 8) / (getWidth() - 52), 0, 1); applyValue(); }
            public void onClick(MouseButtonEvent e, boolean dbl) { move(e.x()); }
            protected void onDrag(MouseButtonEvent e, double dx, double dy) { move(e.x()); }
            public void onRelease(MouseButtonEvent e) { super.onRelease(e); persist(); }
            public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float t) {
                var p = ToolkitTheme.palette();
                int pct = (int) Math.round(value * max * 100); if (pct != lastPct) { lastPct = pct; pctStr = pct + "%"; }
                boolean hot = isHoveredOrFocused();
                ToolkitTheme.text(g, font, pctStr, getRight() - 6 - ToolkitTheme.textWidth(font, pctStr), getY() + 8, hot ? p.accent() : p.muted());
                int s = getX() + 8, e = getRight() - 44, k = s + (int) ((e - s) * value), cy = getY() + 12;
                ToolkitTheme.fillRound(g, s, cy - 1, e - s, 2, 1, p.track());
                if (k > s) ToolkitTheme.fillRound(g, s, cy - 1, k - s, 2, 1, p.accentTrack());
                int d = hot ? 10 : 8, r = d / 2;
                if (hot) ToolkitTheme.circle(g, k - r - 1, cy - r - 1, d + 2, p.accent());
                ToolkitTheme.circle(g, k - r, cy - r, d, p.lightMode() ? p.accentTrack() : p.onAccent());
            }
        });
        sl.setMessage(Component.literal(name + ": " + Math.round(setting * 100) + "%"));
        controls.add(new Control(sl, rt, 24)); contentHeight = Math.max(contentHeight, rt + 24);
    }

    private void intSlider(String name, int top, int current, int min, int max, String fmt, java.util.function.IntConsumer apply) {
        int rt = settingTop(name, top, 24); if (rt < 0) return;
        labels.add(new Label(() -> name, rt + 7, ToolkitTheme.palette().text(), 1, 6));
        double norm = (double) (Math.clamp(current, min, max) - min) / Math.max(1, max - min);
        int slW = Math.min(188, Math.max(152, layout.bodyWidth() - 120));
        int valReserve = Math.max(46, ToolkitTheme.textWidth(font, String.format(Locale.ROOT, fmt, max)) + 18);
        var sl = addRenderableWidget(new AbstractSliderButton(layout.bodyX() + layout.bodyWidth() - slW, layout.bodyY() + rt - scroll, slW, 24, Component.literal(name), norm) {
            private int lastVal = Integer.MIN_VALUE; private String valStr = "";
            private int currentInt() { return min + (int) Math.round(value * (max - min)); }
            protected void updateMessage() { setMessage(Component.literal(name + ": " + String.format(Locale.ROOT, fmt, currentInt()))); }
            protected void applyValue() { apply.accept(currentInt()); updateMessage(); }
            private void move(double mx) { value = Math.clamp((mx - getX() - 8) / Math.max(1, getWidth() - valReserve - 8), 0, 1); applyValue(); }
            public void onClick(MouseButtonEvent e, boolean dbl) { move(e.x()); }
            protected void onDrag(MouseButtonEvent e, double dx, double dy) { move(e.x()); }
            public void onRelease(MouseButtonEvent e) { super.onRelease(e); persist(); }
            public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float t) {
                var p = ToolkitTheme.palette();
                int v = currentInt(); if (v != lastVal) { lastVal = v; valStr = String.format(Locale.ROOT, fmt, v); }
                boolean hot = isHoveredOrFocused();
                ToolkitTheme.text(g, font, valStr, getRight() - 6 - ToolkitTheme.textWidth(font, valStr), getY() + 8, hot ? p.accent() : p.muted());
                int s = getX() + 8, e = getRight() - valReserve, k = s + (int) ((e - s) * value), cy = getY() + 12;
                ToolkitTheme.fillRound(g, s, cy - 1, e - s, 2, 1, p.track());
                if (k > s) ToolkitTheme.fillRound(g, s, cy - 1, k - s, 2, 1, p.accentTrack());
                int d = hot ? 10 : 8, r = d / 2;
                if (hot) ToolkitTheme.circle(g, k - r - 1, cy - r - 1, d + 2, p.accent());
                ToolkitTheme.circle(g, k - r, cy - r, d, p.lightMode() ? p.accentTrack() : p.onAccent());
            }
        });
        sl.setMessage(Component.literal(name + ": " + String.format(Locale.ROOT, fmt, Math.clamp(current, min, max))));
        controls.add(new Control(sl, rt, 24)); contentHeight = Math.max(contentHeight, rt + 24);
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

    private void mcMmoField(String name, int top, boolean active) {
        int rt = settingTop(name, top, 24);
        if (rt < 0) return;
        var cfg = ToolkitConfig.get();
        var skill = mcMmoSkill;
        int min = active ? 1 : 0, max = active ? McMmoTimers.MAX_ACTIVE : McMmoTimers.MAX_COOLDOWN;
        int value = active ? McMmoHud.TIMERS.length(skill) : McMmoHud.TIMERS.cooldown(skill);
        labels.add(new Label(() -> name, rt + 6, ToolkitTheme.palette().text(), 1, 6));
        var field = addRenderableWidget(new EditBox(font, layout.bodyX() + layout.bodyWidth() - 64,
            layout.bodyY() + rt + 6 - scroll, 58, 14, Component.literal(name)));
        field.setBordered(false);
        field.setTextShadow(false);
        field.setMaxLength(4);
        field.setValue(Integer.toString(value));
        field.setTextColor(ToolkitTheme.palette().text());
        field.setTooltip(Tooltip.create(Component.literal(skill.label + " · " + min + " to " + max + " seconds")));
        field.setResponder(t -> {
            int v = t.matches("[0-9]+") ? Integer.parseInt(t) : -1;
            boolean valid = v >= min && v <= max;
            if (valid) (active ? cfg.mcMmoLengths : cfg.mcMmoCooldowns).put(skill, v);
            field.setTextColor(valid ? ToolkitTheme.palette().text() : ToolkitTheme.palette().error());
        });
        settingFields.add(field);
        controls.add(new Control(field, rt + 6, 14));
        contentHeight = Math.max(contentHeight, rt + 24);
    }

    private void chefDurationField(int top) {
        int rt = settingTop("Timer duration", top, 20); if (rt < 0) return;
        var cfg = ToolkitConfig.get();
        labels.add(new Label(() -> "Timer duration", rt + 5, ToolkitTheme.palette().text(), 1, 6));
        var field = addRenderableWidget(new EditBox(font, layout.bodyX() + layout.bodyWidth() - 86, layout.bodyY() + rt + 5 - scroll, 80, 14, Component.literal("Timer duration")) {
            @Override public void setFocused(boolean focused) {
                boolean lostFocus = isFocused() && !focused;
                super.setFocused(focused);
                if (lostFocus) {
                    int parsed = ChefTimerState.parseDurationSeconds(getValue());
                    if (parsed > 0) {
                        cfg.chefTimerSeconds = parsed;
                        String canonical = ChefTimerState.formatDurationSetting(parsed);
                        if (!canonical.equals(getValue())) setValue(canonical);
                        persist();
                    }
                }
            }
        });
        field.setBordered(false); field.setTextShadow(false); field.setMaxLength(16);
        field.setValue(ChefTimerState.formatDurationSetting(cfg.chefTimerSeconds));
        field.setTextColor(ToolkitTheme.palette().text());
        field.setTooltip(Tooltip.create(Component.literal("Chef timer length · e.g. 15m, 1h 30m, 90s or 15:00")));
        field.setResponder(t -> {
            int parsed = ChefTimerState.parseDurationSeconds(t);
            if (parsed > 0) { cfg.chefTimerSeconds = parsed; field.setTextColor(ToolkitTheme.palette().text()); }
            else field.setTextColor(ToolkitTheme.palette().error());
        });
        settingFields.add(field); controls.add(new Control(field, rt + 5, 14)); contentHeight = Math.max(contentHeight, rt + 22);
    }

    private void currentItemButton(int rawTop) {
        int rt = settingTop("Current item", rawTop, 20); if (rt < 0) return;
        var b = addAction(() -> "Current item", rt, 0, searchTopic == null ? (layout.bodyWidth() - 8) / 2 : layout.bodyWidth(), () -> {
            statsProfileId = ItemStatsTracker.currentItem(); statsSessionId = null; if (statsProfileId != null) statsArea = null; scroll = 0;
            detailReturn = null;
            showPlace(new MenuPlace(13, "Item stats", null, 0), false);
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
        int rel = relativeTop(top);
        var card = addRenderableWidget(ToolkitButton.statCard(title, val, detail, ToolkitTheme.iconStack(item), summary, layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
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

    private void openPlayerWarpOffers(int fish) {
        Minecraft.getInstance().setScreenAndShow(new PlayerWarpOffersScreen(this, fish));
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
        }, b -> openPlayerWarpOffers(switch (item) { case SALMON -> 1; case PUFFERFISH -> 2; case TROPICAL_FISH -> 3; default -> 0; }),
            layout.bodyX(), layout.bodyY(), layout.bodyWidth()));
        row.setTooltip(Tooltip.create(Component.literal("Open ranked Fish Market offers")));
        controls.add(new Control(row, rt, 20));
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
            haulAmounts.add(new HaulAmount(ToolkitLayout.settingY(relativeTop(top) + (i / cols) * 9), haulName(r), haulAmt(r), ToolkitTheme.iconStack(r.fish().icon), r.color() == 0 ? colors.text() : r.color(), colors.muted(), i % cols * (cw + 8), cw, 11));
        }
        return top + ((rows.size() + cols - 1) / cols) * 9;
    }
    private static String haulName(CurrentHaul.FishLine r) { return String.format(Locale.ROOT, "%,d %s", r.count(), r.label()); }
    private static String haulAmt(CurrentHaul.FishLine r) { return r.unitPrice() == 0 ? "Value missing" : CompactMoney.display(r.igm()) + " IGM"; }
    private int emptyCard(int top, String title, String sub) {
        var p = ToolkitTheme.palette(); int rel = relativeTop(top); addPanel(top, 30);
        labels.add(new Label(() -> title, rel + 6, p.text(), 1, 8));
        labels.add(new Label(() -> sub, rel + 18, p.muted(), ToolkitTheme.MENU_HELP_SCALE / ToolkitTheme.MENU_TEXT_SCALE, 8));
        return top + 36;
    }
    private void addPanel(int top, int h) { addPanel(top, h, 0, -1); }
    private void addPanel(int top, int h, int offset, int width) { top = relativeTop(top); panels.add(new Panel(ToolkitLayout.settingY(top), ToolkitLayout.settingY(top + h) - ToolkitLayout.settingY(top), offset, width)); contentHeight = Math.max(contentHeight, top + h); }
    private void addHaulAmount(int top, String title, String amt, int tc, int ac) { top = relativeTop(top); haulAmounts.add(new HaulAmount(ToolkitLayout.settingY(top), title, amt, ItemStack.EMPTY, tc, ac, 0, layout.bodyWidth(), HAUL_ROW_H)); contentHeight = Math.max(contentHeight, top + HAUL_ROW_H); }

    // --- Dropdowns ---

    private void openBiteSounds(Button a) {
        var f = ToolkitMod.FISHING; var fc = f.settings(); var choices = List.of(BiteSound.values());
        openDropdown(a, choices, fc.biteSound, s -> s.label, s -> fc.biteSound = s, f::previewBiteSound);
    }
    private void openAudioSamples(Button a, ToolkitAudio.Cue cue) {
        var c = ToolkitConfig.get();
        openDropdown(a, cue.choices, c.audioChoice(cue), s -> s.label, s -> c.selectAudio(cue, s), s -> ToolkitAudio.previewSample(cue, s));
    }
    private <T> void openDropdown(Button a, List<T> choices, T cur, Function<T, String> lbl, Consumer<T> choose) {
        openDropdown(a, choices, cur, lbl, choose, null);
    }
    private <T> void openDropdown(Button a, List<T> choices, T cur, Function<T, String> lbl, Consumer<T> choose, Consumer<T> preview) {
        int sel = cur == null ? -1 : choices.indexOf(cur);
        IntConsumer prev = preview == null ? null : i -> preview.accept(choices.get(i));
        dropdown = new Dropdown(a, choices.stream().map(lbl).toList(), sel, i -> choose.accept(choices.get(i)), prev);
        firstOption = 0; highlightOption(Math.max(0, sel)); setFocused(a);
    }
    private int visibleOptions() { return Math.min(dropdown.labels().size(), Math.max(1, (height - 12) / OPTION_H)); }
    private void highlightOption(int i) { highlighted = Math.clamp(i, 0, dropdown.labels().size() - 1); firstOption = Math.clamp(firstOption, Math.max(0, highlighted - visibleOptions() + 1), highlighted); }
    private int dropdownWidth() {
        int extra = dropdown.preview() != null ? 50 : 32;
        int needed = dropdown.labels().stream().mapToInt(l -> ToolkitTheme.textWidth(font, l)).max().orElse(0) + extra;
        int maxAvail = Math.max(dropdown.anchor().getWidth(), dropdown.anchor().getRight() - layout.bodyX());
        int preferred = Math.max(dropdown.anchor().getWidth(), Math.min(200, Math.max(136, needed)));
        return Math.min(maxAvail, preferred);
    }
    private int dropdownY() { int h = visibleOptions() * OPTION_H + 4, below = dropdown.anchor().getBottom() + 2; return below + h <= height - 4 ? below : Math.max(4, dropdown.anchor().getY() - h - 2); }
    private int optionAt(double mx, double my) { int r = dropdown.anchor().getRight(), t = dropdownY() + 2; return mx < r - dropdownWidth() + 2 || mx >= r - 2 || my < t || my >= t + visibleOptions() * OPTION_H ? -1 : firstOption + (int) (my - t) / OPTION_H; }
    private void chooseOption(int i) { var d = dropdown; dropdown = null; d.choose().accept(i); persist(); }

    // --- Tick & Render ---

    @Override public void tick() {
        super.tick();
        if (footerUpdateButton != null) footerUpdateButton.sync();
        if (page != 5 && dropdown == null && !isDragging()) {
            if (pricingRevision != PricingSync.revision() && !editingSetting()) { pricingRevision = PricingSync.revision(); boolean sf = getFocused() == searchBox; rebuildWidgets(); if (sf) setFocused(searchBox); }
            if (!ToolkitAppearance.menu().equals(appearance) && bindingTarget == 0 && chordTarget == null && (!(getFocused() instanceof EditBox) || getFocused() == searchBox)) { boolean sf = getFocused() == searchBox; rebuildWidgets(); if (sf) setFocused(searchBox); }
        }
        long now = System.currentTimeMillis();
        if (query.isBlank() && dropdown == null && bindingTarget == 0 && chordTarget == null && subPage == null) {
            String act = activeTopic();
            boolean showRate = page == 13 && "Rate tests".equals(act), actRate = showRate && (RateTracker.isPreparing() || RateTracker.isRunning() || RateTracker.isSettling());
            long iRev = ItemStatsTracker.history().revision(), bRev = BoosterStatsManager.history().revision();
            boolean actItem = page == 13 && "Item stats".equals(act) && (iRev != lastItemStatsRev || !ItemStatsTracker.history().activeSessions().isEmpty());
            boolean actBoost = page == 1 && "History".equals(act) && (bRev != lastBoosterRev || BoosterStatsManager.history().activeId() >= 0);
            if ((showRate && rateTestWasActive && !actRate) || ((actRate || actItem || actBoost) && now - statsUpdated >= (actRate ? 500 : 1000))) {
                statsUpdated = now; lastItemStatsRev = iRev; lastBoosterRev = bRev; refreshBody();
            }
            boolean bankChanged = BankTracker.STATE.revision() != lastBankRev;
            if (page == 2 && "Bank tracker".equals(act) && bankChanged && !editingSetting() && !isDragging()) {
                refreshBody();
            }
            if (overviewSnapshot != null && !isDragging() && (bankChanged || now < overviewUpdated || now - overviewUpdated >= OVERVIEW_REFRESH_MS)) {
                var next = new OverviewPage(ToolkitConfig.get(), font, layout, now);
                if (!next.sameLayout(overviewSnapshot)) {
                    refreshBody();
                } else {
                    for (int i = 0; i < next.size(); i++) {
                        String details = next.details(i);
                        if (!Objects.equals(details, overviewSnapshot.details(i))) {
                            overviewButtons.get(i).setTooltip(details == null ? null : Tooltip.create(Component.literal(details)));
                        }
                    }
                    overviewSnapshot = next;
                    overviewUpdated = now;
                    lastBankRev = BankTracker.STATE.revision();
                }
            }
        }
        if (!haulAmounts.isEmpty() && ToolkitConfig.get().liveFishPrices && haulMarket != FishMarketPrices.INSTANCE.state()) refreshBody();
    }

    boolean editingSetting() { return getFocused() instanceof EditBox && getFocused() != searchBox; }
    private static final String SHORTCUT_MODIFIER = System.getProperty("os.name", "").startsWith("Mac") ? "Cmd+" : "Ctrl+";

    private void renderSearch(GuiGraphicsExtractor g, ToolkitPalette p) {
        boolean compact = layout.compact(), focused = searchBox.isFocused();
        int x = searchBox.getX() - 18, y = searchBox.getY() - 3;
        int w = compact ? layout.bodyWidth() - (clearSearch.visible ? 24 : 0) : 118;
        int h = compact ? 18 : 19;
        ToolkitTheme.fillRound(g, x, y, w, h, 5, focused ? p.hubHover() : p.hubSurface());
        ToolkitTheme.outlineRound(g, x, y, w, h, 5, focused ? p.accent() : p.glassBorder());
        ToolkitTheme.navIcon(g, "search", x + 6, y + (h - 9) / 2, 9, focused ? p.accent() : p.muted());
        if (!query.isEmpty() || focused) return;

        String hint = compact ? appearance.compactSearchPlaceholder() : appearance.searchPlaceholder();
        ToolkitTheme.text(g, font, ToolkitTheme.ellipsize(font, ToolkitTheme.uiText(hint), w - 24, ToolkitTheme.MENU_TEXT_SCALE),
                searchBox.getX(), y + (h - 7) / 2, p.muted());
    }

    private int scrollbarX() { return layout.x() + layout.width() - 8; }
    private int scrollbarThumb(int track) { return Math.min(track, Math.max(16, (int) ((long) track * track / Math.max(1, contentHeight)))); }
    private int scrollbarThumbY(int track, int thumb, int max) { return layout.bodyY() + (max <= 0 ? 0 : (int) ((long) scroll * (track - thumb) / max)); }
    private void setScrollFromThumbY(double top, int track, int thumb, int max) { scroll = (int) Math.round(Math.clamp((top - layout.bodyY()) / Math.max(1, track - thumb), 0, 1) * max); updateControls(); }
    private void updateControls() {
        scroll = Math.clamp(scroll, 0, layout.maxScroll(contentHeight));
        // Clip the native hit targets as well as their artwork when a card scrolls under the header.
        for (int i = 0; i < overviewButtons.size(); i++) {
            var tile = overviewSnapshot.tile(i);
            var button = overviewButtons.get(i);
            int visibleHeight = tile.visibleHeight(scroll, layout.viewport());
            button.visible = visibleHeight > 0;
            button.setY(layout.bodyY() + tile.visibleTop(scroll));
            button.setHeight(visibleHeight);
            if (!button.visible && getFocused() == button) setFocused(null);
        }
        for (var r : controls) { r.widget().setY(layout.bodyY() + r.top() - scroll); r.widget().visible = layout.fits(r.top(), r.rowHeight(), scroll); if (!r.widget().visible && getFocused() == r.widget()) setFocused(null); }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        if (page == 5) { renderLayout(g, mx, my, tick); return; }
        if (Minecraft.getInstance().level == null && ToolkitConfig.get().modernMenus)
            PackMenus.wallpaper(g, width, height);
        int x = layout.x(), y = layout.y(), w = layout.width(), h = layout.height(), rad = appearance.radius();
        var p = ToolkitTheme.palette();
        g.fill(0, 0, width, height, p.lightMode() ? 0x260B0E16 : 0x4405070B);
        ToolkitTheme.shadow(g, x, y, w, h, rad);
        if (!layout.compact()) {
            g.enableScissor(x, y, x + 138, y + h);
            ToolkitTheme.rounded(g, x, y, 138 + rad, h, rad, p.hubSidebar());
            g.disableScissor();
            g.enableScissor(x + 138, y, x + w, y + h);
            ToolkitTheme.fillRound(g, x, y, w, h, rad, p.hubPanel());
            g.disableScissor();
            ToolkitTheme.outlineRound(g, x, y, w, h, rad, p.glassBorder());
            ToolkitTheme.brandFrame(g, x, y, w, h, false);
            g.blit(LOGO, x + 10, y + 8, x + 40, y + 38, 0f, 1f, 0f, 1f);
            ToolkitTheme.boldLabel(g, font, appearance.title(), x + 45, y + 17, 87, p.text(), .82f);
            int titleWidth = overviewSnapshot == null ? layout.bodyWidth() - 94 : overviewActionsX - layout.bodyX() - 12;
            if (topicBack == null) ToolkitTheme.boldLabel(g, font, cachedHeaderTitle, layout.bodyX(), y + 14, titleWidth, p.text(), 1.12f);
        } else {
            ToolkitTheme.fillRound(g, x, y, w, h, rad, p.hubPanel());
            ToolkitTheme.outlineRound(g, x, y, w, h, rad, p.glassBorder());
            ToolkitTheme.brandHeader(g, x, y, w, true);
            ToolkitTheme.brandFrame(g, x, y, w, h, true);
            if (topicBack == null) g.blit(LOGO, x + 8, y + 7, x + 26, y + 25, 0f, 1f, 0f, 1f);
            int titleWidth = overviewSnapshot == null ? w - 125 : overviewActionsX - x - 34;
            if (topicBack == null && titleWidth > 35) ToolkitTheme.boldLabel(g, font, overviewSnapshot == null ? cachedHeaderTitle : appearance.compactTitle(), x + 30, y + 12, titleWidth, p.text(), 1.0f);
        }
        renderSearch(g, p);
        if (hasSubTabBar) {
            int by = y + (layout.compact() ? 78 : 43);
            g.fill(layout.bodyX(), by + 23, layout.bodyX() + layout.bodyWidth(), by + 24, p.glassBorder());
        }
        g.enableScissor(layout.bodyX(), layout.bodyY(), layout.bodyX() + layout.bodyWidth(), layout.bodyY() + layout.viewport());
        for (var card : panels) {
            int off = card.top() - scroll;
            if (off < layout.viewport() && off + card.height() > 0) {
                int cw = card.width() < 0 ? layout.bodyWidth() : card.width();
                ToolkitTheme.fillRound(g, layout.bodyX() + card.offset(), layout.bodyY() + off, cw, card.height(), 6, p.hubSurface());
                ToolkitTheme.outlineRound(g, layout.bodyX() + card.offset(), layout.bodyY() + off, cw, card.height(), 6, p.glassBorder());
            }
        }
        for (var r : haulAmounts) if (layout.fits(r.top(), r.height(), scroll)) {
            int ry = layout.bodyY() + r.top() - scroll, tx = layout.bodyX() + r.offset() + 7, rx = layout.bodyX() + r.offset() + r.width() - 7, ty = ry + 5;
            float sc = ToolkitTheme.MENU_TEXT_SCALE;
            if (!r.icon().isEmpty()) { ToolkitTheme.drawItem(g, r.icon(), tx, ry, 10); tx += 14; ty = ry + 2; sc = ToolkitTheme.MENU_HELP_SCALE; }
            int ax = rx - (int) Math.ceil(font.width(r.amount()) * sc);
            ToolkitTheme.text(g, font, font.substrByWidth(Component.literal(r.title()), (int) (Math.max(0, ax - tx - 8) / sc)).getString(), tx, ty, r.titleColor(), sc);
            ToolkitTheme.text(g, font, r.amount(), ax, ty, r.amountColor(), sc);
        }
        for (int dt : dividers) if (layout.fits(dt, 1, scroll)) g.fill(layout.bodyX() + 6, layout.bodyY() + dt - scroll, layout.bodyX() + layout.bodyWidth() - 6, layout.bodyY() + dt - scroll + 1, p.glassBorder());
        for (var l : labels) {
            if (!layout.fits(l.top(), (int) Math.ceil(10 * l.scale()), scroll)) continue;
            String t = l.text().get();
            if (t.isEmpty()) continue;
            String clipped = font.substrByWidth(Component.literal(t), (int) ((layout.bodyWidth() - l.offset()) / l.scale())).getString();
            if (l.bold()) ToolkitTheme.drawBoldText(g, font, clipped, layout.bodyX() + l.offset(), layout.bodyY() + l.top() - scroll, l.color(), l.scale(), false);
            else ToolkitTheme.text(g, font, clipped, layout.bodyX() + l.offset(), layout.bodyY() + l.top() - scroll, l.color(), l.scale());
        }
        renderStylePreview(g, mx, my);
        for (var stage : contentStages) {
            int offset = stage.top() - scroll;
            if (offset >= layout.viewport() || offset + stage.height() <= 0) continue;
            stage.render().render(g, Minecraft.getInstance(), layout.bodyX(), layout.bodyY() + offset,
                layout.bodyWidth(), stage.height());
        }
        for (var f : settingFields) if (f.visible) {
            ToolkitTheme.fillRound(g, f.getX() - 6, f.getY() - 4, f.getWidth() + 12, 20, 5, f.isFocused() ? p.hubHover() : p.hubSurface());
            ToolkitTheme.outlineRound(g, f.getX() - 6, f.getY() - 4, f.getWidth() + 12, 20, 5, f.isFocused() ? p.accent() : p.glassBorder());
            if (f.getValue().isEmpty() && !f.isFocused()) {
                String ph = f == bankNewGroupField ? "Group name (e.g. My Islands)" : f == bankRenameField ? "Group name" : null;
                if (ph != null) ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(ph), f.getWidth()), f.getX(), f.getY() + 2, p.muted());
            }
        }
        g.disableScissor();
        int maxS = layout.maxScroll(contentHeight);
        if (maxS > 0) {
            int tr = layout.viewport(), th = scrollbarThumb(tr), ty = scrollbarThumbY(tr, th, maxS), bx = scrollbarX();
            boolean hotBar = draggingScrollbar || (mx >= bx - 4 && mx <= bx + 6 && my >= layout.bodyY() && my <= layout.bodyY() + tr);
            int thumbColor = hotBar ? (p.lightMode() ? 0x6614171F : 0x66FFFFFF) : (p.lightMode() ? 0x3614171F : 0x34FFFFFF);
            ToolkitTheme.fillRound(g, bx, ty, 2, th, 1, thumbColor);
        }
        super.extractRenderState(g, mx, my, tick);
        if (bindingTarget == 0 && chordTarget == null && dropdown == null) for (var e : statsItemTooltips.entrySet()) if (e.getKey().visible && e.getKey().isMouseOver(mx, my)) { g.setTooltipForNextFrame(font, e.getValue(), mx, my); break; }
        if (bindingTarget > 0) {
            ToolkitTheme.rounded(g, x, y, w, h, rad, p.hubPanel());
            ToolkitTheme.outlineRound(g, x, y, w, h, rad, p.glassBorder());
            g.centeredText(font, Component.literal(switch (bindingTarget) { case 1 -> "Press your menu key"; case 2 -> "Press your blackout toggle key"; case 4 -> "Press your fullbright key"; case 5 -> "Press your chest scan & details key"; default -> "Press your sell all key"; }), x + w / 2, y + h / 2 - 12, p.text());
            g.centeredText(font, Component.literal("Escape cancels · Delete clears"), x + w / 2, y + h / 2 + 8, p.muted());
        }
        if (chordTarget != null) {
            ToolkitTheme.rounded(g, x, y, w, h, rad, p.hubPanel());
            ToolkitTheme.outlineRound(g, x, y, w, h, rad, p.glassBorder());
            String prompt = chordHeldKey == 0
                    ? "Press a key or hold + tap for " + chordTarget.settingLabel
                    : "Holding " + AccessibilityHotkeys.Chord.keyName(chordHeldKey)
                        + " — tap 2nd key, or release for " + AccessibilityHotkeys.Chord.keyName(chordHeldKey);
            String clippedPrompt = ToolkitTheme.ellipsize(font, ToolkitTheme.uiBoldText(prompt), w - 24, 1.0f);
            int tw = ToolkitTheme.boldWidth(font, clippedPrompt, 1.0f);
            ToolkitTheme.drawBoldText(g, font, clippedPrompt, x + (w - tw) / 2f, y + h / 2f - 12, p.text(), 1.0f, false);
            String sub = "Escape cancels · Delete clears";
            ToolkitTheme.text(g, font, sub, x + (w - ToolkitTheme.textWidth(font, sub)) / 2, y + h / 2 + 8, p.muted());
        }
        if (VisualAlertOverlay.isActive()) VisualAlertOverlay.render(g, width, height);
        if (CatchPopupHud.isMenuPreviewActive()) CatchPopupHud.render(g, Minecraft.getInstance(), false);
        if (dropdown != null) {
            int dw = dropdownWidth(), dx = dropdown.anchor().getRight() - dw, dy = dropdownY(), hov = optionAt(mx, my), rows = visibleOptions(), dh = rows * OPTION_H + 4;
            boolean hasPreview = dropdown.preview() != null;
            g.nextStratum(); ToolkitTheme.shadow(g, dx, dy, dw, dh, 6); ToolkitTheme.fillRound(g, dx, dy, dw, dh, 6, p.hubSidebar()); ToolkitTheme.outlineRound(g, dx, dy, dw, dh, 6, p.glassBorder());
            for (int r = 0; r < rows; r++) {
                int idx = firstOption + r, rt = dy + 2 + r * OPTION_H; boolean sel = idx == dropdown.selected(), pt = idx == (hov >= 0 ? hov : highlighted);
                if (sel || pt) ToolkitTheme.rounded(g, dx + 2, rt, dw - 4, OPTION_H, 4, pt ? p.hubHover() : p.hubSurface());
                if (sel) ToolkitTheme.fillRound(g, dx + 6, rt + 4, 2, 8, 1, p.accentTrack());
                int textW = dw - (hasPreview ? 38 : 24);
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(dropdown.labels().get(idx)), textW), dx + 13, rt + 4, p.text());
                if (hasPreview) {
                    int px = dx + dw - 17, py = rt + 2;
                    boolean playHov = mx >= px - 1 && mx <= px + 14 && my >= rt && my < rt + OPTION_H;
                    if (playHov) ToolkitTheme.fillRound(g, px, py, 13, 12, 4, p.hubHover());
                    ToolkitTheme.navIcon(g, "play", px + 3, py + 3, 7, playHov ? p.accent() : p.text());
                }
            }
        }
    }

    // --- HUD Layout Editor (page == 5) ---

    private StyleChoices<?> hudStyles(int id) {
        if (id >= BANK_HUD_ID && id < BANK_HUD_ID + BankTracker.groups().size()) return bankHudStyles;
        return switch (id) {
            case 1 -> boosterHudStyles;
            case 2 -> earningsHudStyles;
            case 6 -> boneStyles;
            case 7 -> treasureHudStyles;
            case 8 -> voiceStyles;
            case MCMMO_HUD_ID -> skillStyles;
            case RUNE_HUD_ID -> runeCooldownHudStyles;
            case CATCH_HUD_ID -> catchPopupStyles;
            case EVENTS_HUD_ID -> eventHudStyles;
            case CHEF_HUD_ID -> chefHudStyles;
            default -> null;
        };
    }

    private static final int OPTIONS_W = 172, OPTIONS_H = 28, DOT_W = 14, DOT_H = 10;
    record HudOptions(int id, int x, int y, int top, int bottom) {}
    private record HudPopup(int x, int y, StyleChoices<?> styles) {}
    private HudPopup hudPopup;
    private boolean focusAppearance;

    private HudOptions options(int id, int x, int top, int w, int bottom) {
        int dx = x + w + DOT_W + 6 <= width ? x + w + 5 : Math.max(1, x - DOT_W - 5);
        return new HudOptions(id, dx, Math.clamp(top, 1, height - DOT_H - 1), top, bottom);
    }

    // Only the editor controls move when user anchors overlap on a smaller screen.
    private HudOptions freeSpot(HudOptions b, List<HudOptions> placed) {
        for (int step = 0; step < height; step += DOT_H + 2) {
            for (int sign = 1; sign >= -1; sign -= 2) {
                int y = b.y() + step * sign;
                if (y < 1 || y + DOT_H >= height - 2) continue;
                if (y + DOT_H >= dockY() && b.x() < dockX() + DOCK_W && b.x() + DOT_W > dockX()) continue;
                boolean blocked = false;
                for (var other : placed) {
                    if (Math.abs(b.x() - other.x()) < DOT_W + 1 && Math.abs(y - other.y()) < DOT_H + 1) {
                        blocked = true;
                        break;
                    }
                }
                if (!blocked) return step == 0 ? b : new HudOptions(b.id(), b.x(), y, b.top(), b.bottom());
            }
        }
        return b;
    }

    List<HudOptions> hudOptions() {
        var mc = Minecraft.getInstance();
        return hudOptions(mc, BoosterHudOverlay.getBarX(width), BoosterHudOverlay.getBarY(mc), hudParts());
    }

    private List<HudOptions> hudOptions(Minecraft mc, int bx, int by, List<HudPart> parts) {
        var buttons = new ArrayList<HudOptions>();
        var timer = ToolkitAppearance.hud();
        if (showTimers()) buttons.add(freeSpot(options(1, bx, by - 10, timer.timerWidth(),
                by + timer.timerSpacing() + 10), buttons));
        for (var part : parts) {
            int bottom = part.y() + partH(part) + 2;
            if (part.id() == 2) bottom = Math.max(bottom, EarningsHud.editorControlY(part.y(), 2) + 10);
            buttons.add(freeSpot(options(part.id(), part.x(), part.y() - 2, partW(part, mc), bottom), buttons));
        }
        return buttons;
    }

    private static HudOptions optionsAt(List<HudOptions> buttons, double mx, double my) {
        for (int i = buttons.size() - 1; i >= 0; i--) {
            var b = buttons.get(i);
            if (mx >= b.x() && mx < b.x() + DOT_W && my >= b.y() && my < b.y() + DOT_H) return b;
        }
        return null;
    }

    private void openHudPopup(HudOptions button) {
        selectedHudId = button.id();
        layoutResetConfirmUntil = 0;
        int x = Math.clamp(button.x() - OPTIONS_W / 2 + DOT_W / 2, 4, width - OPTIONS_W - 4);
        int y = Math.max(button.bottom(), button.y() + DOT_H) + 5;
        if (y + OPTIONS_H > dockY() - 4) y = Math.min(button.top(), button.y()) - OPTIONS_H - 5;
        if (y < 4) {
            // A tall stack leaves more room beside the controls.
            x = button.x() + DOT_W + OPTIONS_W + 8 < width ? button.x() + DOT_W + 4 : button.x() - OPTIONS_W - 4;
            x = Math.clamp(x, 4, width - OPTIONS_W - 4);
            y = Math.clamp(button.y(), 4, dockY() - OPTIONS_H - 4);
        }
        hudPopup = new HudPopup(x, y, hudStyles(button.id()));
        addRenderableWidget(ToolkitButton.chevron(false, b -> cycleDesign(-1), x + 3, y + 4, 20, 20))
                .setTooltip(Tooltip.create(Component.literal("Previous design")));
        addRenderableWidget(ToolkitButton.chevron(true, b -> cycleDesign(1), x + OPTIONS_W - 63, y + 4, 20, 20))
                .setTooltip(Tooltip.create(Component.literal("Next design")));
        addRenderableWidget(ToolkitButton.action("Edit", b -> editAppearance(), x + OPTIONS_W - 39, y + 4, 36, 20).ghost());
    }

    private void cycleDesign(int direction) {
        hudPopup.styles().cycle(direction);
        persist();
    }

    private void closeHudPopup() {
        hudPopup = null;
        setFocused(null);
        clearWidgets();
        setDragging(false);
    }

    private void editAppearance() {
        closeHudPopup();
        boolean bank = selectedHudId >= BANK_HUD_ID;
        var settings = new ToolkitScreen(this, bank ? 2 : 4, bank ? "Bank tracker" : null);
        settings.subPage = bank ? "HUD appearance" : selectedHudId == 2 ? "Earnings HUD" : hudName(selectedHudId);
        settings.focusAppearance = true;
        Minecraft.getInstance().setScreenAndShow(settings);
    }

    private void renderHudPopup(GuiGraphicsExtractor g) {
        var p = ToolkitTheme.palette();
        int x = hudPopup.x(), y = hudPopup.y();
        var styles = hudPopup.styles();
        g.nextStratum();
        ToolkitTheme.shadow(g, x, y, OPTIONS_W, OPTIONS_H, 6);
        ToolkitTheme.card(g, x, y, OPTIONS_W, OPTIONS_H, 6, p.panel(), p.border());
        g.fill(x + OPTIONS_W - 41, y + 6, x + OPTIONS_W - 40, y + OPTIONS_H - 6, p.border());
        String label = ToolkitTheme.ellipsize(font, ToolkitTheme.uiText(styles.name()), OPTIONS_W - 88, ToolkitTheme.MENU_TEXT_SCALE);
        ToolkitTheme.text(g, font, label, x + (OPTIONS_W - 40 - ToolkitTheme.textWidth(font, label)) / 2, y + 10, p.text());
    }

    private int dockX() { return (width - DOCK_W) / 2; }
    private int dockY() { return height - 32; }
    private int eyeX(int x, int w) { return x + w + 15 <= width ? x + w + 5 : Math.max(1, x - 14); }
    private int earningsCtrlX(int x, int w) { return x + w + 39 <= width ? x + w + 5 : Math.max(1, x - 39); }
    private static boolean hitEye(double mx, double my, int ex, int ey) { return mx >= ex && mx < ex + 10 && my >= ey && my < ey + 10; }
    private static boolean hitBox(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx <= x + w && my >= y && my <= y + h; }
    private static boolean earningsRowVis(EarningsHudStack.Row r) { var c = ToolkitConfig.get(); return r == EarningsHudStack.Row.MONEY ? (c.cropEarningsHud || c.fishEarningsHud) : r == EarningsHudStack.Row.XP ? c.xpEarningsHud : c.cropHarvestHud; }

    private boolean showTimers() { return (!soloHud && hudPopup == null) || selectedHudId == 1; }

    private List<HudPart> hudParts() {
        var parts = allHudParts();
        if (soloHud || hudPopup != null) parts.removeIf(part -> part.id() != selectedHudId);
        return parts;
    }

    private void toggleSolo() {
        if (selectedHudId == 0) selectedHudId = 2;
        soloHud = !soloHud;
    }

    private void stepHud(int delta) {
        var parts = allHudParts();
        int index = 0;
        for (int i = 0; i < parts.size(); i++) {
            if (parts.get(i).id() == selectedHudId) index = i + 1;
        }
        int next = Math.floorMod(index + delta, parts.size() + 1);
        selectedHudId = next == 0 ? 1 : parts.get(next - 1).id();
        soloHud = true;
    }

    private List<HudPart> allHudParts() {
        var mc = Minecraft.getInstance(); var c = ToolkitConfig.get(); String bone = BoneLeggingsTracker.previewLabel();
        var parts = new ArrayList<HudPart>(List.of(
            new HudPart(2, BoosterStatsManager.averageLabel(), EarningsHud.editorX(mc, width), EarningsHud.editorY(height), c.cropEarningsHud || c.fishEarningsHud || c.xpEarningsHud || c.cropHarvestHud),
            new HudPart(6, bone, BoosterHudOverlay.boneLeggingsX(mc, bone), BoosterHudOverlay.boneLeggingsY(mc), c.boneLeggingsHud),
            new HudPart(7, "Treasure chests", TreasureChestTracker.x(mc, true), TreasureChestTracker.y(mc, true), c.treasureChestHud),
            new HudPart(8, "Voice & music", VoiceMusicHud.x(mc, true), VoiceMusicHud.y(mc), c.voiceMusicHud),
            new HudPart(RUNE_HUD_ID, "Rune cooldowns", RuneCooldownHud.x(width), RuneCooldownHud.previewY(height), c.runeCooldownHudVisible),
            new HudPart(CATCH_HUD_ID, "Catch popup", CatchPopupHud.x(mc), CatchPopupHud.y(mc), c.catchPopupHud),
            new HudPart(EVENTS_HUD_ID, "Events", EventsHud.x(mc), EventsHud.y(mc), c.eventHud),
            new HudPart(MCMMO_HUD_ID, "mcMMO timers", McMmoHud.x(mc), McMmoHud.y(mc), c.mcMmoHud),
            new HudPart(CHEF_HUD_ID, "Chef timer", ChefTimerTracker.x(mc, true), ChefTimerTracker.y(mc), c.chefTimerEnabled && c.chefTimerHud)));
        if (c.treasureInEvents()) parts.removeIf(part -> part.id() == 7);
        var bankGroups = BankTracker.groups();
        for (int i = 0; i < bankGroups.size(); i++) {
            var g = bankGroups.get(i);
            parts.add(new HudPart(BANK_HUD_ID + i, "Bank · " + g.name, BankTracker.x(mc, g, true), BankTracker.y(mc, g, true), c.bankHudEnabled && g.visible));
        }
        return parts;
    }
    private int partW(HudPart p, Minecraft mc) { if (p.id() >= BANK_HUD_ID && p.id() < BANK_HUD_ID + BankTracker.groups().size()) return BankTracker.width(mc, BankTracker.groups().get(p.id() - BANK_HUD_ID), true); return switch (p.id()) { case MCMMO_HUD_ID -> McMmoHud.width(mc); case EVENTS_HUD_ID -> EventsHud.width(mc); case CHEF_HUD_ID -> ChefTimerTracker.width(mc, true); case CATCH_HUD_ID -> CatchPopupHud.width(mc); case RUNE_HUD_ID -> RuneCooldownHud.width(); case 8 -> VoiceMusicHud.width(mc, true); case 7 -> TreasureChestTracker.width(mc, true); case 6 -> BoneLeggingsTracker.getWidth(mc); case 2 -> EarningsHud.editorWidth(mc); default -> font.width(p.text()); }; }
    private int partH(HudPart p) { if (p.id() >= BANK_HUD_ID && p.id() < BANK_HUD_ID + BankTracker.groups().size()) return BankTracker.height(BankTracker.groups().get(p.id() - BANK_HUD_ID), true); return switch (p.id()) { case MCMMO_HUD_ID -> McMmoHud.HEIGHT; case EVENTS_HUD_ID -> EventsHud.height(Minecraft.getInstance()); case CHEF_HUD_ID -> ChefTimerTracker.height(); case CATCH_HUD_ID -> CatchPopupHud.height(); case RUNE_HUD_ID -> RuneCooldownHud.previewHeight(); case 8 -> VoiceMusicHud.height(); case 7 -> TreasureChestTracker.height(true); case 6 -> BoneLeggingsTracker.getHeight(); case 2 -> EarningsHud.editorHeight(); default -> 11; }; }
    private static String hudName(int id) { if (id >= BANK_HUD_ID && id < BANK_HUD_ID + BankTracker.groups().size()) return "Bank · " + BankTracker.groups().get(id - BANK_HUD_ID).name; return switch (id) { case 1 -> "Booster timers"; case 2 -> "Earnings"; case 6 -> "Bone Leggings"; case 7 -> "Treasure chests"; case 8 -> "Voice & music"; case RUNE_HUD_ID -> "Rune cooldowns"; case CATCH_HUD_ID -> "Catch popup"; case MCMMO_HUD_ID -> "mcMMO timers"; case EVENTS_HUD_ID -> "Events"; case CHEF_HUD_ID -> "Chef timer"; default -> "HUD element"; }; }
    private static boolean hudVis(int id) { if (id >= BANK_HUD_ID && id < BANK_HUD_ID + BankTracker.groups().size()) return ToolkitConfig.get().bankHudEnabled && BankTracker.groups().get(id - BANK_HUD_ID).visible; var c = ToolkitConfig.get(); return switch (id) { case 1 -> c.boosterHud || c.xpBoosterHud; case 2 -> c.cropEarningsHud || c.fishEarningsHud || c.xpEarningsHud || c.cropHarvestHud; case 6 -> c.boneLeggingsHud; case 7 -> c.treasureChestHud; case 8 -> c.voiceMusicHud; case RUNE_HUD_ID -> c.runeCooldownHudVisible; case CATCH_HUD_ID -> c.catchPopupHud; case MCMMO_HUD_ID -> c.mcMmoHud; case EVENTS_HUD_ID -> c.eventHud; case CHEF_HUD_ID -> c.chefTimerEnabled && c.chefTimerHud; default -> true; }; }

    private int hoveredHudId(double mx, double my, Minecraft mc, int bx, int by, List<HudPart> parts) {
        if (hitBox(mx, my, dockX(), dockY(), DOCK_W, DOCK_H)) return 0;
        var hud = ToolkitAppearance.hud();
        if (showTimers() && hitBox(mx, my, bx - 4, by - 12, hud.timerWidth() + 8,
                hud.timerSpacing() + hud.timerHeight() + 17)) return 1;
        for (var part : parts) {
            int pad = part.id() >= 6 ? 2 : 3;
            if (hitBox(mx, my, part.x() - pad, part.y() - pad,
                    partW(part, mc) + pad * 2, partH(part) + pad * 2)) return part.id();
        }
        return 0;
    }

    private void renderLayout(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var mc = Minecraft.getInstance(); g.fill(0, 0, width, height, 0x3506090E);
        var hud = ToolkitAppearance.hud(); var cfg = ToolkitConfig.get();
        int bx = BoosterHudOverlay.getBarX(width), by = BoosterHudOverlay.getBarY(mc);
        var parts = hudParts();
        if (cfg.hudGridMode.showsGrid()) renderHudGrid(g);
        if (dragging != 0 && hudDragMoved && cfg.hudGridMode.snaps(altDown())) {
            if (hudGuideX >= 0) g.fill(hudGuideX, 4, hudGuideX + 1, height - 4, 0xC0FF5C78);
            if (hudGuideY >= 0) g.fill(4, hudGuideY, width - 4, hudGuideY + 1, 0xC0FF5C78);
        }
        List<HudOptions> buttons = hudPopup == null && dragging == 0 ? hudOptions(mc, bx, by, parts) : List.of();
        var over = optionsAt(buttons, mx, my);
        int hov = dragging != 0 || hudPopup != null ? 0 : over != null ? over.id() : hoveredHudId(mx, my, mc, bx, by, parts);
        if (dragging != 0) selectedHudId = dragging; else if (hov != 0) selectedHudId = hov;
        int actId = dragging != 0 ? dragging : hov;
        // Bring the hovered preview above neighbours without changing hit order or saved anchors.
        if (actId > 1) parts.sort(java.util.Comparator.comparing(part -> part.id() == actId));
        int tx = eyeX(bx, hud.timerWidth());
        if (showTimers()) for (var t : BoosterTimers.Type.values()) {
            int ry = by + t.ordinal() * hud.timerSpacing(); boolean vis = t == BoosterTimers.Type.MONEY ? cfg.boosterHud : cfg.xpBoosterHud;
            BoosterHudOverlay.renderTimerBar(g, mc, bx, ry, t == BoosterTimers.Type.MONEY ? hud.moneyLabel() + " +39%: §f0m 42s" : hud.xpLabel() + " +150%: §f2m 10s", t == BoosterTimers.Type.MONEY ? .7f : .85f, t, false);
            // With no space above the first timer, the frame's fallback badge would cover the XP bar.
            String label = t.ordinal() == 0 && ry - 12 >= 13 ? "Booster timers" : null;
            if (actId == 1) BoosterHudOverlay.renderEditFrame(g, font, bx - 4, ry - 12, hud.timerWidth() + 8,
                    hud.timerHeight() + 17, vis, actId == 1, label);
            if (hudPopup != null) BoosterHudOverlay.renderEyePill(g, tx, ry - 10, vis, hitEye(mx, my, tx, ry - 10));
        }
        for (var p : parts) {
            int pw = partW(p, mc), ph = partH(p); boolean pa = actId == p.id(); String badge = pa ? hudName(p.id()) : null;
            if (pa) g.nextStratum();
            if (p.id() == 2) {
                var order = cfg.earningsHudOrder(); EarningsHud.renderEditorPreview(g, mc, p.x(), p.y());
                if (pa) BoosterHudOverlay.renderEditFrame(g, font, p.x() - 2, p.y() - 2, pw + 4, ph + 4, p.visible(), pa, badge);
                if (hudPopup == null) continue;
                int cx = earningsCtrlX(p.x(), pw);
                for (int i = 0; i < order.size(); i++) {
                    int py = EarningsHud.editorControlY(p.y(), i); boolean up = i > 0, dn = i < order.size() - 1;
                    BoosterHudOverlay.renderEyePill(g, cx, py, earningsRowVis(order.get(i)), hitEye(mx, my, cx, py));
                    BoosterHudOverlay.renderArrowPill(g, cx + 12, py, true, up, up && hitEye(mx, my, cx + 12, py));
                    BoosterHudOverlay.renderArrowPill(g, cx + 24, py, false, dn, dn && hitEye(mx, my, cx + 24, py));
                }
            } else {
                if (p.id() >= BANK_HUD_ID && p.id() < BANK_HUD_ID + BankTracker.groups().size()) BankTracker.renderGroup(g, mc, BankTracker.groups().get(p.id() - BANK_HUD_ID), true);
                else switch (p.id()) { case MCMMO_HUD_ID -> McMmoHud.render(g, mc, true); case EVENTS_HUD_ID -> EventsHud.render(g, mc, true); case CHEF_HUD_ID -> ChefTimerTracker.render(g, mc, true); case CATCH_HUD_ID -> CatchPopupHud.render(g, mc, true); case RUNE_HUD_ID -> RuneCooldownHud.preview(g, mc); case 8 -> VoiceMusicHud.render(g, mc, true); case 7 -> TreasureChestTracker.render(g, mc, true); case 6 -> BoneLeggingsTracker.renderWidget(g, mc, p.x(), p.y(), true); }
                if (pa) BoosterHudOverlay.renderEditFrame(g, font, p.x() - 2, p.y() - 2, pw + 4, ph + 4, p.visible(), pa, badge);
                if (hudPopup == null) continue;
                int ex = eyeX(p.x(), pw); BoosterHudOverlay.renderEyePill(g, ex, p.y() - 2, p.visible(), hitEye(mx, my, ex, p.y() - 2));
            }
        }
        var pal = ToolkitTheme.palette();
        g.nextStratum();
        for (var b : buttons) {
            boolean active = b == over;
            ToolkitTheme.card(g, b.x(), b.y(), DOT_W, DOT_H, 3, active ? pal.accentTrack() : pal.panel(),
                    active ? pal.accent() : pal.glassBorder());
            for (int dot = 2; dot < 12; dot += 4)
                ToolkitTheme.fillRound(g, b.x() + dot, b.y() + 4, 2, 2, 0, active ? pal.onAccent() : hudVis(b.id()) ? pal.text() : pal.muted());
        }
        if (hudPopup != null) {
            renderHudPopup(g);
            super.extractRenderState(g, mx, my, tick);
            return;
        }
        int dx = dockX(), dy = dockY();
        ToolkitTheme.shadow(g, dx, dy, DOCK_W, DOCK_H, 5);
        ToolkitTheme.card(g, dx, dy, DOCK_W, DOCK_H, 5, pal.panel(), pal.border());
        boolean conf = System.currentTimeMillis() < layoutResetConfirmUntil;
        for (var action : DOCK) {
            String label = switch (action) {
                case RESET -> conf ? "Confirm" : "Reset";
                case GRID -> cfg.hudGridMode.label;
                case PREVIOUS -> "<";
                case SOLO -> soloHud ? "Show all" : "Solo";
                case NEXT -> ">";
                case DONE -> "Done";
            };
            boolean active = switch (action) {
                case RESET -> conf;
                case GRID -> cfg.hudGridMode == HudSnapGrid.Mode.SNAP;
                case SOLO -> soloHud;
                case DONE -> !conf;
                default -> false;
            };
            renderDockPill(g, label, dockLeft(action), dy + 3, dockHit(action, mx, my), active);
        }
        if (dragging != 0) {
            String hint = hudName(dragging) + anchorHint(dragging);
            int hw = ToolkitTheme.textWidth(font, hint) + 12;
            ToolkitTheme.fillRound(g, (width - hw) / 2, dy - 16, hw, 13, 4, pal.panel());
            ToolkitTheme.text(g, font, hint, (width - hw) / 2 + 6, dy - 13, pal.text());
        }
        super.extractRenderState(g, mx, my, tick);
    }

    private void renderHudGrid(GuiGraphicsExtractor g) {
        int inset = HudSnapGrid.INSET;
        if (width <= inset * 2 || height <= inset * 2) return;
        for (int x = inset, i = 0; x <= width - inset; x += HudSnapGrid.STEP, i++) {
            g.fill(x, inset, x + 1, height - inset, i % HudSnapGrid.MAJOR_EVERY == 0 ? 0x18FFFFFF : 0x09FFFFFF);
        }
        for (int y = inset, i = 0; y <= height - inset; y += HudSnapGrid.STEP, i++) {
            g.fill(inset, y, width - inset, y + 1, i % HudSnapGrid.MAJOR_EVERY == 0 ? 0x18FFFFFF : 0x09FFFFFF);
        }
        g.fill(width - inset, inset, width - inset + 1, height - inset, 0x2BFFFFFF);
        g.fill(inset, height - inset, width - inset, height - inset + 1, 0x2BFFFFFF);
        g.fill(width / 2, inset, width / 2 + 1, height - inset, 0x29FFFFFF);
        g.fill(inset, height / 2, width - inset, height / 2 + 1, 0x29FFFFFF);
    }

    private int dockLeft(Dock action) {
        return dockX() + DOCK_PAD + action.ordinal() * (DOCK_PILL_W + DOCK_GAP);
    }

    private boolean dockHit(Dock action, double x, double y) {
        return hitBox(x, y, dockLeft(action), dockY() + 3, DOCK_PILL_W, DOCK_PILL_H);
    }

    private void handleDock(Dock action) {
        if (action != Dock.RESET) layoutResetConfirmUntil = 0;
        switch (action) {
            case RESET -> {
                long now = System.currentTimeMillis();
                if (now < layoutResetConfirmUntil) {
                    resetHudPositions();
                    layoutResetConfirmUntil = 0;
                } else layoutResetConfirmUntil = now + 3000L;
            }
            case GRID -> cycleHudGrid();
            case PREVIOUS -> stepHud(-1);
            case SOLO -> toggleSolo();
            case NEXT -> stepHud(1);
            case DONE -> exitEditor();
        }
    }

    private void cycleHudGrid() {
        var cfg = ToolkitConfig.get();
        cfg.hudGridMode = cfg.hudGridMode.next();
        hudGuideX = hudGuideY = HudSnapGrid.NO_GUIDE;
        persist();
    }

    private void renderDockPill(GuiGraphicsExtractor g, String label, int x, int y, boolean hov, boolean pri) {
        var p = ToolkitTheme.palette();
        if (hov || pri) ToolkitTheme.fillRound(g, x, y, DOCK_PILL_W, DOCK_PILL_H, 4, hov ? p.hover() : p.accentSurface());
        if (label.equals("<") || label.equals(">")) {
            ToolkitButton.drawChevron(g, x + DOCK_PILL_W / 2, y + DOCK_PILL_H / 2, label.equals(">"), hov ? p.accent() : p.muted());
            return;
        }
        ToolkitTheme.text(g, font, label, x + (DOCK_PILL_W - ToolkitTheme.textWidth(font, label)) / 2, y + (DOCK_PILL_H - 8) / 2, pri ? p.accent() : p.text());
    }

    private void resetHudPositions() {
        var cfg = ToolkitConfig.get(); var c = ModConfig.getInstance();
        c.setPosition(ModConfig.Position.TOP_CENTER); c.setOffset(0, 0); c.setAveragePosition(12, 12);
        cfg.setEarningsHudOrder(EarningsHudStack.DEFAULT_ORDER);
        cfg.fishHudX = 12; cfg.fishHudY = 58; cfg.xpHudX = 12; cfg.xpHudY = 74; cfg.cropHarvestHudX = 12; cfg.cropHarvestHudY = 90;
        cfg.boneLeggingsHudX = -1; cfg.boneLeggingsHudY = 12; cfg.treasureHudX = -1; cfg.treasureHudY = 48; cfg.voiceHudX = 12; cfg.voiceHudY = 110;
        cfg.catchPopupPosition = CatchPopupState.Position.ABOVE_HOTBAR; cfg.catchPopupHudX = -1; cfg.catchPopupHudY = -1;
        cfg.chefHudX = -1; cfg.chefHudY = 122;
        cfg.mcMmoX = 12; cfg.mcMmoY = 78;
        cfg.eventHudX = 12; cfg.eventHudY = 150;
        RuneCooldownHud.resetPosition(cfg);
        cfg.clearHudAnchors();
        for (var g : BankTracker.groups()) { g.x = -1; g.y = -1; g.anchor = null; }
        BankTracker.save();
        persist();
    }

    // --- Input handling ---

    @Override public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (hudPopup != null) return true;
        if (dropdown != null) { if (v != 0) highlightOption(highlighted + (v < 0 ? 1 : -1)); return true; }
        if (page == 5 && v != 0 && dragging == 0) {
            var mc = Minecraft.getInstance(); int hov = hoveredHudId(mx, my, mc, BoosterHudOverlay.getBarX(width), BoosterHudOverlay.getBarY(mc), hudParts());
            if (hov == RUNE_HUD_ID) { RuneCooldownHud.changeSize(v > 0 ? 1 : -1); persist(); return true; }
            if (hov == 2) { EarningsHud.changeSize(v > 0 ? 1 : -1); persist(); return true; }
        }
        boolean pinnedFishSelector = page == PRICES_PAGE && subPage == null && query.isBlank()
            && fishPane(activeTopic()) != null && fishContentInset == 0;
        int scrollTop = layout.bodyY() - (pinnedFishSelector ? FISH_SELECTOR_SPACE : 0);
        if (bindingTarget == 0 && chordTarget == null && page != 5 && mx >= layout.bodyX() && mx <= layout.bodyX() + layout.bodyWidth()
                && my >= scrollTop && my < layout.footerY()) {
            scroll += (int) (-v * 26);
            updateControls();
            return true;
        }
        return super.mouseScrolled(mx, my, h, v);
    }

    private boolean navigateBack() {
        if (page == 5) { exitEditor(); return true; }
        if (!query.isEmpty()) { searchBox.setValue(""); return true; }
        boolean activation = page == 1 && "History".equals(activeTopic()) && boosterHistorySelectedId >= 0;
        if (overviewReturn != null && subPage == null && !activation) {
            MenuPlace target = overviewReturn;
            overviewReturn = null;
            bankSelectedGroupId = null;
            showPlace(target, false);
            return true;
        }
        if (page == 2 && "Bank tracker".equals(activeTopic()) && bankSelectedGroupId != null) {
            bankSelectedGroupId = null; bankRenameDraft = ""; bankDeleteConfirmUntil = 0; scroll = bankSavedScroll; clearBody(); buildBody(); return true;
        }
        if (subPage != null) { exitSub(); return true; }
        if (activation) { boosterHistorySelectedId = -1; scroll = boosterHistorySavedScroll; clearBody(); buildBody(); return true; }
        if (page == 13 && "Item stats".equals(activeTopic()) && statsProfileId != null) {
            if (statsSessionId != null) { statsSessionId = null; scroll = statsSessionScroll; refreshBody(); return true; }
            statsProfileId = null; scroll = 0; refreshBody(); return true;
        }
        return false;
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (hudPopup != null) {
            switch (e.key()) {
                case GLFW.GLFW_KEY_ESCAPE -> closeHudPopup();
                case GLFW.GLFW_KEY_LEFT -> cycleDesign(-1);
                case GLFW.GLFW_KEY_RIGHT -> cycleDesign(1);
                default -> super.keyPressed(e);
            }
            return true;
        }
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
                t.setKey(InputConstants.Type.KEYSYM.getOrCreate(k));
                KeyMapping.resetMapping();
                Minecraft.getInstance().options.save();
                refreshBody();
            }
            bindingTarget = 0; return true;
        }
        if (chordTarget != null) {
            if (e.key() == GLFW.GLFW_KEY_ESCAPE) {
                chordTarget = null;
                chordHeldKey = 0;
            } else if (e.key() == GLFW.GLFW_KEY_DELETE || e.key() == GLFW.GLFW_KEY_BACKSPACE) {
                ToolkitConfig.get().setAccessibilityChord(chordTarget, "");
                chordTarget = null;
                chordHeldKey = 0;
                persist();
                refreshBody();
            } else if (chordHeldKey == 0) {
                if (e.key() > 0) chordHeldKey = e.key();
            } else if (e.key() > 0 && e.key() != chordHeldKey) {
                String serialized = new AccessibilityHotkeys.Chord(chordHeldKey, e.key()).serialize();
                ToolkitConfig.get().setAccessibilityChord(chordTarget, serialized);
                chordTarget = null;
                chordHeldKey = 0;
                persist();
                refreshBody();
            }
            return true;
        }
        if (page != 5 && (e.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0) {
            if (e.key() == GLFW.GLFW_KEY_F) { setFocused(searchBox); return true; }
            int tab = e.key() - GLFW.GLFW_KEY_1;
            if (tab >= 0 && tab < CATEGORIES.size() && !(getFocused() instanceof EditBox)
                    && (e.modifiers() & (GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SHIFT)) == 0) {
                go(CATEGORIES.get(tab).page());
                return true;
            }
        }
        if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER) {
            if (bankNewGroupField != null && getFocused() == bankNewGroupField) { submitNewBankGroup(); return true; }
            if (bankRenameField != null && getFocused() == bankRenameField) { submitRenameBankGroup(); return true; }
        }
        if (e.key() == GLFW.GLFW_KEY_ESCAPE && navigateBack()) return true;
        if (page == 5 && dragging == 0 && e.modifiers() == 0) {
            var action = switch (e.key()) {
                case GLFW.GLFW_KEY_G -> Dock.GRID;
                case GLFW.GLFW_KEY_F -> Dock.SOLO;
                case GLFW.GLFW_KEY_LEFT_BRACKET -> Dock.PREVIOUS;
                case GLFW.GLFW_KEY_RIGHT_BRACKET -> Dock.NEXT;
                default -> null;
            };
            if (action != null) { handleDock(action); return true; }
        }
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

    @Override public boolean keyReleased(KeyEvent e) {
        if (chordTarget != null && chordHeldKey > 0 && e.key() == chordHeldKey) {
            String serialized = new AccessibilityHotkeys.Chord(0, chordHeldKey).serialize();
            ToolkitConfig.get().setAccessibilityChord(chordTarget, serialized);
            chordTarget = null;
            chordHeldKey = 0;
            persist();
            refreshBody();
            return true;
        }
        return super.keyReleased(e);
    }

    private boolean clickVisibility(MouseButtonEvent e) {
        var mc = Minecraft.getInstance();
        var cfg = ToolkitConfig.get();
        var hud = ToolkitAppearance.hud();
        int tx = eyeX(BoosterHudOverlay.getBarX(width), hud.timerWidth()), by = BoosterHudOverlay.getBarY(mc);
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
                if (p.id() >= BANK_HUD_ID && p.id() < BANK_HUD_ID + BankTracker.groups().size()) { var g = BankTracker.groups().get(p.id() - BANK_HUD_ID); g.visible = !g.visible; BankTracker.save(); }
                else if (p.id() == 6) cfg.boneLeggingsHud = !cfg.boneLeggingsHud; else if (p.id() == 7) cfg.treasureChestHud = !cfg.treasureChestHud;
                else if (p.id() == 8) cfg.voiceMusicHud = !cfg.voiceMusicHud; else if (p.id() == RUNE_HUD_ID) cfg.runeCooldownHudVisible = !cfg.runeCooldownHudVisible;
                else if (p.id() == CATCH_HUD_ID) cfg.catchPopupHud = !cfg.catchPopupHud;
                else if (p.id() == MCMMO_HUD_ID) cfg.mcMmoHud = !cfg.mcMmoHud;
                else if (p.id() == EVENTS_HUD_ID) cfg.eventHud = !cfg.eventHud;
                else if (p.id() == CHEF_HUD_ID) { if (!cfg.chefTimerEnabled) { cfg.chefTimerEnabled = true; cfg.chefTimerHud = true; } else cfg.chefTimerHud = !cfg.chefTimerHud; }
                persist(); return true;
            }
        }
        if (showTimers()) for (var t : BoosterTimers.Type.values()) if (hitEye(e.x(), e.y(), tx, by + t.ordinal() * hud.timerSpacing() - 10)) {
            selectedHudId = 1; if (t == BoosterTimers.Type.MONEY) cfg.boosterHud = !cfg.boosterHud; else cfg.xpBoosterHud = !cfg.xpBoosterHud; persist(); return true;
        }
        return false;
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean handled) {
        if (hudPopup != null) {
            if (hitBox(e.x(), e.y(), hudPopup.x(), hudPopup.y(), OPTIONS_W, OPTIONS_H)) super.mouseClicked(e, handled);
            else if (e.button() != 0 || !clickVisibility(e)) closeHudPopup();
            return true;
        }
        if (dropdown != null) {
            int i = optionAt(e.x(), e.y());
            if (i >= 0 && e.button() == 0) {
                int playLeft = dropdown.anchor().getRight() - 19;
                if (dropdown.preview() != null && e.x() >= playLeft) {
                    dropdown.preview().accept(i);
                    return true;
                }
                chooseOption(i);
            } else {
                dropdown = null;
            }
            return true;
        }
        if (bindingTarget > 0 || chordTarget != null) return true;
        if ((e.button() == 3 || e.button() == 4) && navigateBack()) return true;
        if (page == 5 && e.button() == 0) {
            if (hitBox(e.x(), e.y(), dockX(), dockY(), DOCK_W, DOCK_H)) {
                for (var action : DOCK) if (dockHit(action, e.x(), e.y())) {
                    handleDock(action);
                    break;
                }
                return true;
            }
            layoutResetConfirmUntil = 0;
            var button = optionsAt(hudOptions(), e.x(), e.y());
            if (button != null) { openHudPopup(button); return true; }
            var parts = hudParts();
            var mc = Minecraft.getInstance(); var cfg = ToolkitConfig.get(); var hud = ToolkitAppearance.hud();
            int bx = BoosterHudOverlay.getBarX(width), by = BoosterHudOverlay.getBarY(mc);
            for (var p : parts) {
                int pw = partW(p, mc), ph = partH(p), pad = p.id() >= 6 ? 2 : 3;
                if (hitBox(e.x(), e.y(), p.x() - pad, p.y() - pad, pw + pad * 2, ph + pad * 2)) { dragging = selectedHudId = p.id(); hudDragMoved = false; grabX = e.x() - p.x(); grabY = e.y() - p.y(); return true; }
            }
            if (showTimers() && hitBox(e.x(), e.y(), bx - 4, by - 12, hud.timerWidth() + 8, hud.timerSpacing() + hud.timerHeight() + 17)) {
                var c = ModConfig.getInstance();
                int ox = bx - 10, oy = by - 16;
                c.setOffset(ox, oy); c.setPosition(ModConfig.Position.TOP_LEFT);
                cfg.setHudAnchor("booster", HudAnchor.Pin.capture(bx, by, hud.timerWidth(), hud.timerSpacing() + hud.timerHeight(), width, height, ox, oy));
                dragging = selectedHudId = 1; hudDragMoved = false; grabX = e.x() - bx; grabY = e.y() - by; return true;
            }
            if (!soloHud) selectedHudId = 0;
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
    private boolean altDown() {
        long h = Minecraft.getInstance().getWindow().handle();
        return GLFW.glfwGetKey(h, GLFW.GLFW_KEY_LEFT_ALT) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(h, GLFW.GLFW_KEY_RIGHT_ALT) == GLFW.GLFW_PRESS;
    }
    private int clampSnapX(int x, int w, int min, int max, boolean pointer) {
        var result = HudSnapGrid.place(x, w, width, min, max, pointer && ToolkitConfig.get().hudGridMode.snaps(altDown()));
        if (pointer) hudGuideX = result.guide();
        return result.position();
    }
    private int clampSnapY(int y, int h, int min, int max, boolean pointer) {
        var result = HudSnapGrid.place(y, h, height, min, max, pointer && ToolkitConfig.get().hudGridMode.snaps(altDown()));
        if (pointer) hudGuideY = result.guide();
        return result.position();
    }
    private void nudgeHudPart(int id, int dx, int dy) {
        var mc = Minecraft.getInstance();
        if (id == 1) { moveHudPart(1, BoosterHudOverlay.getBarX(width) + dx, BoosterHudOverlay.getBarY(mc) + dy, false); return; }
        hudParts().stream().filter(p -> p.id() == id).findFirst().ifPresent(p -> moveHudPart(id, p.x() + dx, p.y() + dy, false));
    }
    private static String anchorKey(int id) {
        return switch (id) {
            case 1 -> "booster";
            case 2 -> "earnings";
            case 6 -> "boneLeggings";
            case 7 -> "treasure";
            case 8 -> "voice";
            case RUNE_HUD_ID -> "runeCooldown";
            case CATCH_HUD_ID -> "catchPopup";
            case CHEF_HUD_ID -> "chef";
            case MCMMO_HUD_ID -> "mcMmo";
            case EVENTS_HUD_ID -> "events";
            default -> null;
        };
    }
    private static String anchorHint(int id) {
        HudAnchor.Pin pin = null;
        if (id >= BANK_HUD_ID && id < BANK_HUD_ID + BankTracker.groups().size()) {
            pin = BankTracker.groups().get(id - BANK_HUD_ID).anchor;
        } else {
            String key = anchorKey(id);
            if (key != null) pin = ToolkitConfig.get().hudAnchor(key);
        }
        return pin == null ? "" : " · " + pin.label();
    }
    private boolean moveHudPart(int id, int rx, int ry, boolean snap) {
        var mc = Minecraft.getInstance(); var cfg = ToolkitConfig.get();
        if (id >= BANK_HUD_ID && id < BANK_HUD_ID + BankTracker.groups().size()) {
            var g = BankTracker.groups().get(id - BANK_HUD_ID);
            int pw = BankTracker.width(mc, g, true), ph = BankTracker.height(g, true);
            int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap);
            int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap);
            g.x = nx; g.y = ny;
            g.anchor = HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny);
            BankTracker.save();
            return true;
        }
        switch (id) {
            case CATCH_HUD_ID -> { int pw = CatchPopupHud.width(mc), ph = CatchPopupHud.height(); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); cfg.catchPopupPosition = CatchPopupState.Position.CUSTOM; cfg.catchPopupHudX = nx; cfg.catchPopupHudY = ny; cfg.setHudAnchor("catchPopup", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); return true; }
            case MCMMO_HUD_ID -> {
                int pw = McMmoHud.width(mc), ph = McMmoHud.HEIGHT;
                int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap);
                int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap);
                cfg.mcMmoX = nx; cfg.mcMmoY = ny;
                cfg.setHudAnchor("mcMmo", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny));
                return true;
            }
            case EVENTS_HUD_ID -> {
                int pw = EventsHud.width(mc), ph = EventsHud.height(mc);
                int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap);
                int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap);
                cfg.eventHudX = nx; cfg.eventHudY = ny;
                cfg.setHudAnchor("events", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny));
                return true;
            }
            case CHEF_HUD_ID -> { int pw = ChefTimerTracker.width(mc, true), ph = ChefTimerTracker.height(); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); cfg.chefHudX = nx; cfg.chefHudY = ny; cfg.setHudAnchor("chef", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); return true; }
            case RUNE_HUD_ID -> { int pw = RuneCooldownHud.width(), ph = RuneCooldownHud.previewHeight(); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); cfg.runeCooldownHudX = nx; cfg.runeCooldownHudY = ny; cfg.setHudAnchor("runeCooldown", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); if (!cfg.runeCooldownHudStyle.isCustom()) cfg.runeCooldownHudStyle = RuneCooldownHud.Style.BADGES; return true; }
            case 8 -> { int pw = VoiceMusicHud.width(mc, true), ph = VoiceMusicHud.height(); int nx = clampSnapX(rx, pw, 4, Math.max(4, width - pw - 4), snap); int ny = clampSnapY(ry, ph, 4, Math.max(4, height - ph - 4), snap); cfg.voiceHudX = nx; cfg.voiceHudY = ny; cfg.setHudAnchor("voice", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); return true; }
            case 7 -> { int pw = TreasureChestTracker.width(mc, true), ph = TreasureChestTracker.height(true); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); cfg.treasureHudX = nx; cfg.treasureHudY = ny; cfg.setHudAnchor("treasure", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); return true; }
            case 6 -> { int pw = BoneLeggingsTracker.getWidth(mc), ph = BoneLeggingsTracker.getHeight(); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); cfg.boneLeggingsHudX = nx; cfg.boneLeggingsHudY = ny; cfg.setHudAnchor("boneLeggings", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); return true; }
            case 2 -> { int pw = EarningsHud.editorWidth(mc), ph = EarningsHud.editorHeight(); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 2, Math.max(2, height - ph - 2), snap); ModConfig.getInstance().setAveragePosition(nx, ny); cfg.setHudAnchor("earnings", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, nx, ny)); return true; }
            case 1 -> { var h = ToolkitAppearance.hud(); int pw = h.timerWidth(), ph = h.timerSpacing() + h.timerHeight(); var mc2 = ModConfig.getInstance(); if (!snap) mc2.setPosition(ModConfig.Position.TOP_LEFT); int nx = clampSnapX(rx, pw, 2, Math.max(2, width - pw - 2), snap); int ny = clampSnapY(ry, ph, 14, Math.max(14, height - 19 - ph), snap); int ox = nx - 10, oy = ny - 16; mc2.setOffset(ox, oy); cfg.setHudAnchor("booster", HudAnchor.Pin.capture(nx, ny, pw, ph, width, height, ox, oy)); return true; }
            default -> { return false; }
        }
    }

    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (page != 5 && draggingScrollbar) { int maxS = layout.maxScroll(contentHeight); if (maxS > 0) setScrollFromThumbY(e.y() - scrollbarGrabOffset, layout.viewport(), scrollbarThumb(layout.viewport()), maxS); return true; }
        if (dragging != 0 && moveHudPart(dragging, (int) (e.x() - grabX), (int) (e.y() - grabY), true)) {
            hudDragMoved = true;
            return true;
        }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (draggingScrollbar) { draggingScrollbar = false; setDragging(false); return true; }
        if (dragging != 0) {
            if (hudDragMoved) moveHudPart(dragging, (int) (e.x() - grabX), (int) (e.y() - grabY), true);
            dragging = 0;
            hudDragMoved = false;
            hudGuideX = hudGuideY = HudSnapGrid.NO_GUIDE;
            persist();
            return true;
        }
        return super.mouseReleased(e);
    }

    // --- Inner button widgets & formatters ---

    private final class FooterUpdateButton extends Button {
        private UpdateFeed.QueueNotice notice;

        FooterUpdateButton(int x, int y, int w) {
            super(x, y, w, 22, Component.literal("Update"), button -> {
                if (UpdateManager.queueNotice() == null && UpdateManager.getState() == UpdateManager.State.UPDATE_AVAILABLE)
                    UpdateManager.triggerUpdateFromCommand();
            }, DEFAULT_NARRATION);
        }

        void sync() {
            var next = UpdateManager.queueNotice();
            var state = UpdateManager.getState();
            visible = next != null || state == UpdateManager.State.UPDATE_AVAILABLE || state == UpdateManager.State.DOWNLOADING;
            active = next == null && state == UpdateManager.State.UPDATE_AVAILABLE;
            if (!java.util.Objects.equals(notice, next)) {
                notice = next;
                int rowHeight = ToolkitScreen.this.width < 380 ? 18 : 10;
                int limit = Math.clamp((ToolkitScreen.this.height - 44) / rowHeight, 2, 10);
                setTooltip(next == null ? null : Tooltip.create(Component.literal(String.join("\n", next.tooltip(limit)))));
            }
            String label = notice != null ? notice.count() + (notice.count() == 1 ? " update queued" : " updates queued")
                    : state == UpdateManager.State.DOWNLOADING ? (getWidth() < 84 ? "Updating…" : "Downloading…")
                    : getWidth() < 84 ? "Update" : "Update v" + UpdateManager.getLatestVersion();
            if (!getMessage().getString().equals(label)) setMessage(Component.literal(label));
        }

        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
            var p = ToolkitTheme.palette();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            if (notice == null) {
                int fill = active ? (isHoveredOrFocused() ? p.accent() : (p.accentTrack() & 0xFFFFFF) | 0xD8000000) : p.hubSurface();
                ToolkitTheme.fillRound(g, x, y, w, h, 5, fill);
                ToolkitTheme.outlineRound(g, x, y, w, h, 5, active ? (isFocused() ? p.text() : 0x28FFFFFF) : p.glassBorder());
                String label = ToolkitTheme.clipText(font, getMessage(), w - 12);
                ToolkitTheme.text(g, font, label, x + (w - ToolkitTheme.textWidth(font, label)) / 2, y + (h - 7) / 2,
                        active ? p.onAccent() : p.muted());
                return;
            }

            // Inactive on purpose: this indicates state and exposes a native hover tooltip, never restarts.
            ToolkitTheme.fillRound(g, x, y, w, h, 5, isHovered() ? p.hubHover() : p.hubSurface());
            ToolkitTheme.outlineRound(g, x, y, w, h, 5, p.glassBorder());
            String label = (w >= 75 ? "Queued " : "") + notice.count();
            int textWidth = ToolkitTheme.textWidth(font, label);
            int start = x + (w - textWidth - 13) / 2, cx = start + 3;
            int color = p.muted(), top = y + (h - 9) / 2;
            for (int i = 0; i < 4; i++) g.fill(cx - i, top + i, cx + i + 1, top + i + 1, color);
            g.fill(cx - 1, top + 4, cx + 2, top + 9, color);
            ToolkitTheme.text(g, font, label, start + 13, y + (h - 7) / 2, color);
        }
    }

    private final class EventEditTile extends Button {
        private final ToolkitConfig cfg;
        private final String id;
        private final String name;
        EventEditTile(ToolkitConfig cfg, String id, int x, int y, int w, int h, OnPress press) {
            super(x, y, w, h, Component.literal("Edit " + cfg.eventCatalog.get(id)), press, DEFAULT_NARRATION);
            this.cfg = cfg;
            this.id = id;
            name = cfg.eventCatalog.get(id);
            setTooltip(Tooltip.create(Component.literal(name + " · Edit display")));
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
            var p = ToolkitTheme.palette();
            int x = getX(), y = getY();
            if (isHoveredOrFocused()) ToolkitTheme.fillRound(g, x + 1, y + 1, getWidth() - 1, getHeight() - 2, 4, p.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, getWidth(), getHeight(), 4, p.accent());
            final float scale = .74f;
            ItemStack icon = EventsHud.eventIcon(cfg, id);
            int tx = x + 5;
            if (!icon.isEmpty()) {
                ToolkitTheme.drawItem(g, icon, tx, y + (getHeight() - 13) / 2, 13);
                tx += 17;
            }
            int max = x + getWidth() - tx - 3;
            if (max < 7) return;
            int color = cfg.eventPreference(id).enabled() ? p.text() : p.muted();
            ToolkitTheme.drawText(g, font, tileClip(name, max, scale), tx, y + (getHeight() - 8) / 2,
                    color, scale, false);
        }
    }

    private String tileClip(String text, int max, float scale) {
        if (ToolkitTheme.uiWidth(font, text, scale) <= max) return text;
        int cut = text.length();
        while (cut > 0 && ToolkitTheme.uiWidth(font, text.substring(0, cut) + "…", scale) > max)
            cut = text.offsetByCodePoints(cut, -1);
        return text.substring(0, cut) + "…";
    }

    private final class EventSwitchTile extends Button {
        private final ToolkitConfig cfg;
        private final String id;
        EventSwitchTile(ToolkitConfig cfg, String id, int x, int y, int w, int h, OnPress press) {
            super(x, y, w, h, Component.literal(cfg.eventCatalog.get(id)), press, DEFAULT_NARRATION);
            this.cfg = cfg;
            this.id = id;
            updateLabel();
        }
        private void updateLabel() {
            boolean on = cfg.eventPreference(id).enabled();
            setMessage(Component.literal((on ? "Hide " : "Show ") + cfg.eventCatalog.get(id) + " on HUD"));
            setTooltip(Tooltip.create(getMessage()));
        }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
            var p = ToolkitTheme.palette();
            boolean on = cfg.eventPreference(id).enabled();
            if (!getMessage().getString().startsWith(on ? "Hide " : "Show ")) updateLabel();
            int w = Math.min(18, getWidth() - 3);
            if (w < 7) return;
            int x = getX() + (getWidth() - w) / 2 - 1, y = getY() + (getHeight() - 10) / 2;
            if (isHoveredOrFocused()) ToolkitTheme.fillRound(g, x - 2, y - 2, w + 4, 14, 5, p.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x - 2, y - 2, w + 4, 14, 5, p.accent());
            ToolkitTheme.fillRound(g, x, y, w, 10, 5, on ? (p.accentTrack() & 0xFFFFFF) | 0xDE000000 : (p.lightMode() ? 0x1C14171F : 0x1AFFFFFF));
            if (!on) ToolkitTheme.outlineRound(g, x, y, w, 10, 5, p.glassBorder());
            ToolkitTheme.circle(g, on ? x + w - 8 : x + 2, y + 2, 6, on ? p.onAccent() : (p.lightMode() ? 0xFFFFFFFF : 0xD8FFFFFF));
        }
    }

    private final class SearchHeaderButton extends Button {
        private final String heading;
        SearchHeaderButton(String h, int x, int y, int w, OnPress p) { super(x, y, w, 16, Component.literal(h), p, DEFAULT_NARRATION); heading = h; }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float t) {
            var p = ToolkitTheme.palette(); boolean hov = isHoveredOrFocused() && active;
            if (hov) ToolkitTheme.fillRound(g, getX(), getY(), getWidth(), getHeight(), 4, p.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, getX(), getY(), getWidth(), getHeight(), 4, p.accent());
            int c = hov ? p.text() : p.muted();
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(heading), Math.max(0, getWidth() - 24)), getX() + 6, getY() + 4, c);
            ToolkitTheme.text(g, font, ">", getX() + getWidth() - 12, getY() + 4, c);
        }
    }

    private final class HistoryRowButton extends Button {
        private final BoosterHistory.Entry e;
        HistoryRowButton(BoosterHistory.Entry e, int x, int y, int w, OnPress p) { super(x, y, w, 28, Component.literal(e.source), p, DEFAULT_NARRATION); this.e = e; }
        @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float t) {
            var p = ToolkitTheme.palette(); int x = getX(), y = getY(), w = getWidth(), h = getHeight(); boolean hov = isHoveredOrFocused() && active;
            ToolkitTheme.fillRound(g, x, y, w, h, 5, hov ? p.hubHover() : p.hubSurface());
            ToolkitTheme.outlineRound(g, x, y, w, h, 5, isFocused() ? p.accent() : p.glassBorder());
            ItemStack icon = historyIcon(e); int tx = x + (!icon.isEmpty() ? 28 : 8); if (!icon.isEmpty()) g.item(icon, x + 7, y + 6);
            String bonus = e.excluded ? "Unavailable" : "+" + BoosterStatsManager.formatMoney(e.bonus);
            int bx = x + w - 20 - ToolkitTheme.textWidth(font, bonus), mw = Math.max(20, bx - tx - 8);
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(e.source), mw), tx, y + 5, p.text());
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(e.percentage > 0 ? "+" + e.percentage + "% · " + (e.durationSeconds < 0 ? "?" : fmtDur(e.durationSeconds)) : e.effect), mw), tx, y + 16, p.muted(), ToolkitTheme.MENU_HELP_SCALE);
            ToolkitTheme.text(g, font, bonus, bx, y + 10, p.accent());
            ToolkitTheme.text(g, font, ">", x + w - 12, y + 10, hov ? p.accent() : p.muted());
        }
    }

    private void renderStylePreview(GuiGraphicsExtractor graphics, int mx, int my) {
        if (stylePreview == null) return;
        var bounds = stylePreview.bounds();
        int offset = bounds.top() - scroll;
        if (offset >= layout.viewport() || offset + bounds.height() <= 0) return;
        int x = layout.bodyX(), y = layout.bodyY() + offset, w = layout.bodyWidth(), h = bounds.height();
        int previewX = x, previewY = y + 3, previewW = w, previewH = h - 6;
        ToolkitTheme.fillRound(graphics, previewX, previewY, previewW, previewH, 4, ToolkitPalette.DARK.panel());
        graphics.enableScissor(previewX, previewY, previewX + previewW, previewY + previewH);
        stylePreview.stage().render(graphics, Minecraft.getInstance(), previewX, previewY, previewW, previewH);
        graphics.disableScissor();
        if (dropdown == null && my >= layout.bodyY() && my < layout.bodyY() + layout.viewport()
                && hitBox(mx, my, previewX, previewY, previewW, previewH))
            graphics.setTooltipForNextFrame(font, Component.literal(stylePreview.description().get()), mx, my);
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
    private static String fishMarketStatus() { var m = FishMarketPrices.INSTANCE.state(); return m.unavailable() ? (m.hasSnapshot() ? "Offline · last market prices" : "Offline · saved manual prices") : m.hasSnapshot() ? "Live · refreshes on open and every minute" : "Connecting · saved manual prices"; }
    private static String updateStatusText() { return switch (UpdateManager.getState()) { case IDLE -> "Status: Idle"; case CHECKING -> "Status: Checking for updates..."; case UPDATE_AVAILABLE -> "Update available: v" + UpdateManager.getLatestVersion(); case UP_TO_DATE -> "Status: Up to date"; case DOWNLOADING -> "Status: Downloading v" + UpdateManager.getLatestVersion() + "..."; case READY_RESTART -> "Queued v" + UpdateManager.getLatestVersion() + " · applies on restart"; case ERROR -> "Error: " + (UpdateManager.getLastError().isEmpty() ? "Update check failed" : UpdateManager.getLastError()); }; }
    private static String updateButtonText() { return switch (UpdateManager.getState()) { case CHECKING -> "Checking for updates..."; case UPDATE_AVAILABLE -> "Update to v" + UpdateManager.getLatestVersion(); case DOWNLOADING -> "Downloading..."; case READY_RESTART -> "Check for a newer patch"; default -> "Check for updates"; }; }

    private void persist() { ToolkitConfig.get().save(); ModConfig.getInstance().save(); ToolkitMod.FISHING.settings().save(); }
    @Override public void removed() { rememberMenu(); persist(); Minecraft.getInstance().options.save(); }
    @Override public void onClose() { persist(); Minecraft.getInstance().setScreenAndShow(parent); }
    @Override public boolean isPauseScreen() { return parent != null && parent.isPauseScreen(); }
}
