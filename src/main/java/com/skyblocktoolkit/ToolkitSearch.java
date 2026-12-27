package com.skyblocktoolkit;

import java.util.List;
import java.util.Locale;

/** Search terms and topic locations for controls in the settings hub. */
public final class ToolkitSearch {
    public record Entry(int page, String section, String subPage, String setting, String keywords) {
        Entry(int page, String section, String setting, String keywords) {
            this(page, section, null, setting, keywords);
        }

        public String category() { return ToolkitScreen.categoryTitle(page); }
        public String title() { return category() + " / " + setting; }

        public String heading() {
            String category = category();
            String topic = ToolkitScreen.sectionLabel(page, section);
            return category + (topic == null || category.equals(topic) ? "" : " / " + topic)
                    + (subPage == null ? "" : " / " + subPage);
        }

        private String searchText() {
            return (title() + " " + (section == null ? "" : section + " " + ToolkitScreen.sectionLabel(page, section))
                    + (subPage == null ? "" : " " + subPage) + " " + keywords).toLowerCase(Locale.ROOT);
        }
    }

    public static final List<Entry> ENTRIES = List.of(
        new Entry(ToolkitScreen.OVERVIEW_PAGE, null, "Open Overview", "main menu home dashboard pinned cards"),
        new Entry(ToolkitScreen.OVERVIEW_PAGE, null, "Edit grid", "dashboard widgets resize arrange move style activity banner"),
        new Entry(ToolkitScreen.OVERVIEW_PAGE, null, "Manage pins", "dashboard pin menu-only bank groups chef timers treasure chest spawn haul"),

        // Page 2: Trackers
        new Entry(2,"Trackers","Crop harvesting","crops harvested crop/h harvest per hour hud farm farming rate trackers"),
        new Entry(2,"Trackers","Money (crops)","money average visibility farm farming crop earnings hud trackers"),
        new Entry(2,"Trackers","Money (fishing)","money estimate visibility fishing earnings hud trackers"),
        new Entry(2,"Trackers","Gold shards","gold shards farming realm holy cultivation money income toggle trackers"),
        new Entry(2,"Trackers","Vote keys","votekey income crop earnings tripwire trackers"),
        new Entry(2,"Trackers","Realm crops","crops harvest rate money per million realm farming income toggle trackers"),
        new Entry(2,"Trackers","XP per hour","experience earnings visibility xp per hour hud mining trackers"),
        new Entry(2,"Bank tracker","Bank HUD","gold shard bank island minion refill deposit hud groups tracker"),
        new Entry(2,"Bank tracker","Only low banks","only show while under threshold gold shard bank island below red alert hud tracker"),
        new Entry(2,"Bank tracker","Alert threshold","gold shard bank threshold 500 shards below red alert tracker"),
        new Entry(2,"Bank tracker","HUD appearance","Show shard icons","gold shard bank hud icon nugget toggle appearance style minimal"),
        new Entry(2,"Bank tracker","HUD appearance","Bank HUD scale","gold shard bank hud scale size tracker appearance"),
        new Entry(2,"Bank tracker","HUD appearance","Bank HUD style","gold shard bank hud style appearance unified card text only preview"),
        new Entry(2,"Bank tracker","Add group","gold shard bank group islands create drag tracker"),
        new Entry(2,"Trackers","Money boosters","farming money base earnings crop average booster trackers"),
        new Entry(2,"Trackers","XP boosters","experience base average include xp boosters trackers"),

        // Page 3: Fishing
        new Entry(3,"Regular","Bite sound","bobber dip water strike double knock two taps muted splash hollow plop wooden tap low pitch pebble ripple cork short splash vanilla splash water drop low ping beep catch regular fishing"),
        new Entry(3,"Regular","Depleted area","warning alert enabled depleted area sound audio fishing regular fishing"),
        new Entry(3,"Regular","Depleted alert sound","audio sound sample cue depleted area overfished warning regular fishing"),
        new Entry(3,"Regular","Earnings window","fishing earnings window 60s 5m calculate fish value regular fishing"),
        new Entry(3,"Regular","Catch popup","fish catch toast notification popup oni rod void rod regular fishing caught item count"),
        new Entry(3,"Regular","Edit fish prices","player warp fish market prices regular fishing"),
        new Entry(3,"Void Rod","Ready to reel","depth alert enabled ready reel stop sinking meter blocks meters bossbar sound audio void rod seasonal fishing"),
        new Entry(3,"Void Rod","Ready alert sound","audio sound sample cue ready reel void rod"),
        new Entry(3,"Void Rod","Snapped line (Void Rod)","snap alert enabled void rod line broken break audio sound seasonal fishing"),
        new Entry(3,"Void Rod","Snap alert sound","audio sound sample cue snapped line void rod"),
        new Entry(3,"Oni Rod","Oni Rod full-energy chime","cursed energy boss bar maximum ready alert"),
        new Entry(3,"Oni Rod","Two away sound","oni rod chime sound sample two away"),
        new Entry(3,"Oni Rod","One away sound","oni rod chime sound sample one away"),
        new Entry(3,"Oni Rod","Full energy sound","oni rod chime sound sample full cursed energy"),
        new Entry(3,"Oni Rod","Edit fish prices","oni rod fish market prices"),

        // Page 1: Boosters
        new Entry(1,"Timers & alerts","Money timer","money booster visibility hud timer booster timers alerts"),
        new Entry(1,"Timers & alerts","XP timer","experience booster visibility hud timer xp booster timers alerts"),
        new Entry(1,"Timers & alerts","5-second reminder","five ending highlight soft reminder booster timers alerts"),
        new Entry(1,"Timers & alerts","Appearance & style","Show timer icons","money xp booster timer hud icons emerald bottle toggle"),
        new Entry(1,"Timers & alerts","Appearance & style","Booster timer style","money xp booster timer hud style unified card countdown dial circle preview"),
        new Entry(1,"Timers & alerts","Banners & flashes","Money alert","money booster activation title banner visual alert booster timers"),
        new Entry(1,"Timers & alerts","Banners & flashes","XP alert","xp experience booster activation title banner visual alert expire flash booster timers"),
        new Entry(1,"Timers & alerts","Banners & flashes","Ending banner","ending warning title banner booster expiring alert booster timers"),
        new Entry(1,"Timers & alerts","Banners & flashes","Ending screen flash","ending warning screen flash border glow booster expiring booster timers"),
        new Entry(1,"Timers & alerts","Banners & flashes","Preview money","money booster visual banner test preview booster timers"),
        new Entry(1,"Timers & alerts","Banners & flashes","Preview XP","xp experience visual flash banner test preview booster timers"),
        new Entry(1,"Timers & alerts","Banners & flashes","Preview ending","expiring ending warning flash banner test preview booster timers"),
        new Entry(1,"Coconuts","Coconut sound","money alert enabled coconut sound notification alerts"),
        new Entry(1,"Coconuts","Coconut banner","money alert title banner coconut notification visual alerts"),
        new Entry(1,"Coconuts","Coconut screen flash","money alert screen flash border glow coconut visual alerts"),
        new Entry(1,"Coconuts","Minimum boost (%)","coconut money percentage threshold alerts"),
        new Entry(1,"Coconuts","Coconut alert sound","audio sound sample cue coconut notification alerts"),
        new Entry(1,"Coconuts","Preview coconut","coconut visual flash banner test preview alerts"),
        new Entry(1,"History","Filter","booster history filter money boosts consumables activation log"),
        new Entry(1,"History","Reset totals","booster history reset totals clear session bonus"),
        new Entry(1,"History","Rate tests","booster history hourly average base rate test tracker statistics"),

        // Page 15: Current Haul
        new Entry(ToolkitScreen.HAUL_PAGE,"Current Haul","Open Current Haul","chest shulker hopper dispenser dropper fish contents saved total estimate valuation server shop"),
        new Entry(ToolkitScreen.HAUL_PAGE,"Current Haul","Sell bonuses","Sell bonuses","booster mission pharaoh pond outpost pvp event haul multiplier"),
        new Entry(ToolkitScreen.HAUL_PAGE,"Current Haul","Overlay style","Show overlay icons","chest haul side panel icons chest emerald diamond toggle"),
        new Entry(ToolkitScreen.HAUL_PAGE,"Current Haul","Overlay style","Chest overlay style","chest haul side panel style unified card clean text slim strips complexify card classic panel preview"),

        // Page 13: Stats
        new Entry(13,"Item stats","Current item","automatic tracking individual seasonal tool tier enchant session money cash shard history average item statistics"),
        new Entry(13,"Item stats","Area","location filter overworld realm unknown item statistics"),
        new Entry(13,"Rate tests","Money","rate tests money earnings hourly base rate"),
        new Entry(13,"Rate tests","Minecraft XP","rate tests minecraft xp hourly rate"),
        new Entry(13,"Rate tests","1 min","rate tests duration one minute 60s"),
        new Entry(13,"Rate tests","5 min","rate tests duration five minutes 5m"),
        new Entry(13,"Rate tests","Free run","rate tests duration free run unlimited"),
        new Entry(13,"Rate tests","Rate test HUD","hourly average base rate test tracker statistics hud"),
        new Entry(13,"Rate tests","Include XP boosters","rate tests experience base average include xp boosters"),
        new Entry(13,"Rate tests","Start test","rate tests start stop cancel countdown"),

        // Page 14: Prices
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","1 GC in IGM","conversion exchange rate money value gc igm price currency farming"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","Realm crops","crops harvest rate money per 100k 1m million realm farming income price currency"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","Gold shard","gold shards farming fishing realm price value income piece stack shulker currency"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","Vote Key","fishing reward value votekey earnings piece stack shulker currency"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Fish estimate source","fishing earnings fish valuation server shop player warp pwarp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Use Fish Market prices","fishing automatic live sync prices player warp pwarp buyer"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Fish Market offers","fish market website calculator edit add buyer warp pwarp stack shulker offers"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Observed player shops","auto recorded sign fish shop island buyer buy sell pwarp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Track opened fish shops","automatic shop prices scanner pwarp enable disable public observed prices"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Cod · 60%","cod price earnings calculate fish value fishing piece stack shulker player warp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Salmon · 25%","salmon price earnings calculate fish value fishing piece stack shulker player warp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Pufferfish · 13%","puffer price earnings calculate fish value fishing piece stack shulker player warp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Tropical fish · 2%","tropical price earnings calculate fish value fishing piece stack shulker player warp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Raw cod /sell","uncooked cod server shop fish price igm"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Raw salmon /sell","uncooked salmon server shop fish price igm"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Pufferfish /sell","pufferfish server shop fish price igm"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Tropical fish /sell","tropical server shop fish price igm"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Cooked cod /sell","server shop fish cooked cod payout haul"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Cooked salmon /sell","server shop fish cooked salmon payout haul"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Use current shop prices","dynamic live base server shop fish /sell"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Open Fish Shop","refresh fish prices /shop 5"),
        new Entry(ToolkitScreen.PRICES_PAGE,ToolkitScreen.FISH_HISTORY,"Open fish price history","daily average trend graph high low cooked cod cooked salmon pufferfish tropical fish sell prices"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Shared","Refresh shared prices","sync global prices automatic community shared feed shared prices"),

        // Page 4: HUD & Overlays
        new Entry(4,"HUD & Overlays","Booster timers","money booster visibility hud timer overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Earnings HUD","money average visibility farm farming crop earnings hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","mcMMO timers","skills ability green terra super breaker giga drill breaker tree feller skull splitter serrated strikes berserk hoe pickaxe"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Show mcMMO timers","skills hud active ability toggle"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Show held tool cooldown","ability recharge"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Skill timer style","mcmmo appearance skill bar tool badge"),
        new Entry(4,"HUD & Overlays","Voice & music","Voice HUD style","voice status line card appearance"),
        new Entry(4,"HUD & Overlays","Voice & music","Show voice status","music voice microphone hud toggle"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Ability","green terra super breaker giga drill breaker tree feller skull splitter serrated strikes berserk"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Active seconds","ability duration"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Cooldown seconds","ability recharge"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Clear this timer","cancel skill"),
        new Entry(4,"HUD & Overlays","mcMMO timers","Use defaults","restore skill durations"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","seasonal ability timer rune hud display toggle visibility hide disable enable cooldowns"),
        new Entry(4,"HUD & Overlays","Events HUD","events schedule countdown timer overlay individual live only"),
        new Entry(4,"HUD & Overlays","Events","Sync shared events","events automatic background refresh sync schedule"),
        new Entry(4,"HUD & Overlays","Events","Show event icons","event icons item sprites"),
        new Entry(4,"HUD & Overlays","Events","Events HUD style","event overlay appearance text card"),
        new Entry(4,"HUD & Overlays","Events","Events HUD scale","event overlay size"),
        new Entry(4,"HUD & Overlays","Treasure chest timer","treasure chest spawn timer countdown tomb realm hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Bone Leggings","bone leggings pants speed 6 vi hud overlay elements all hud elements"),
        new Entry(4,"HUD & Overlays","Chef timer","chef kitchen ingredients deposit minion timer countdown alert popup hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Catch popup","fish catch toast notification popup oni rod void rod hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Bank groups","gold shard bank island minion refill groups drag hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Auction & item overlays","auction house ah bid wars bw market price glow border highlight outline red green yellow seasonal item tier number digit tab overlay"),
        new Entry(4,"HUD & Overlays","Auction & item overlays","AH & BW price glow","auction house bid wars market average price glow border highlight outline red green yellow deal overpriced"),
        new Entry(4,"HUD & Overlays","Auction & item overlays","Yellow neutral range","auction house bid wars price percent threshold range yellow neutral average"),
        new Entry(4,"HUD & Overlays","Auction & item overlays","Seasonal item tier badge","seasonal crate exclusive item tier number digit corner overlay hold tab"),
        new Entry(4,"HUD & Overlays","XP timer","experience booster visibility hud timer xp overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Fishing earnings","money estimate visibility fishing earnings hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","XP per hour","experience earnings visibility xp per hour hud mining overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Harvest / hour","crops harvested crop/h harvest per hour hud farm farming rate overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Voice & music","spotify sonar microphone muted proximity group broadcast input music hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Rate test info","hourly average base rate test tracker statistics hud overlay all hud elements"),
        new Entry(4,"HUD & Overlays","Potion icons","potion icons status effect hud vanilla top right boxes effects buff debuff all hud elements"),
        new Entry(4,"HUD & Overlays","Earnings HUD","Show stat icons","earnings stats hud icons emerald xp wheat money toggle display top left"),
        new Entry(4,"HUD & Overlays","Earnings HUD","Earnings HUD style","earnings stats hud appearance style unified card top bar preview"),
        new Entry(4,"HUD & Overlays","Earnings HUD","Earnings HUD size","earnings stats hud font size scale smaller larger resize top left"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Show tool icons","seasonal rune cooldown hud item tool icon boots hoe toggle display cooldowns"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Rune cooldown display","seasonal cooldowns rune hud appearance style server custom unified block icon badges preview"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Rune cooldown size","seasonal cooldowns rune hud appearance scale smaller larger resize"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Soulmate","seasonal cooldowns ability timer rune cooldown ready alert audio sound chime"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Shuffle Deck","seasonal cooldowns ability timer rune cooldown ready alert audio sound chime"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Other seasonal abilities","seasonal cooldowns ability timer rune cooldown ready alert audio sound chime"),
        new Entry(4,"HUD & Overlays","Rune cooldowns","Cooldown sound","seasonal cooldowns rune ability ready alert audio chime sample"),
        new Entry(4,"HUD & Overlays","Bone Leggings","Audio chime alert","bone pants leggings burning rush rune seasonal armor speed boost speed alert audio chime sound"),
        new Entry(4,"HUD & Overlays","Bone Leggings","Speed chime sound","bone pants leggings audio sound sample cue speed chime"),
        new Entry(4,"HUD & Overlays","Bone Leggings","Always visible","bone pants leggings speed 6 vi preview always visible hud overlay"),
        new Entry(4,"HUD & Overlays","Bone Leggings","Display style","bone pants leggings display style effect badge icons speed running boot regen regeneration heart status toggle hud overlay"),
        new Entry(4,"HUD & Overlays","Bone Leggings","Subtle background","bone pants leggings background glass translucent dark hud overlay"),
        new Entry(4,"HUD & Overlays","Treasure chests","Auto-sync timer (/treasurechest)","treasure chests automatic background silent sync countdown menu"),
        new Entry(4,"HUD & Overlays","Treasure chests","Only show last 30s","treasure chests timer spawn countdown thirty seconds hide"),
        new Entry(4,"HUD & Overlays","Treasure chests","Discovered chests","treasure chests rarity spawn list details"),
        new Entry(4,"HUD & Overlays","Treasure chests","Reward estimates","treasure chests gold shards opens ambiguous uncertain remaining"),
        new Entry(4,"HUD & Overlays","Treasure chests","Show treasure icons","treasure chests hud icons chest shard star toggle"),
        new Entry(4,"HUD & Overlays","Treasure chests","Treasure HUD style","treasure chests hud style unified card clean text preview"),
        new Entry(4,"HUD & Overlays","Treasure chests","Treasure background","treasure chests hud background panel"),
        new Entry(4,"HUD & Overlays","Treasure chests","Chest details duration","treasure chests hide timeout seconds two minutes"),
        new Entry(4,"HUD & Overlays","Treasure chests","Treasure HUD scale","treasure chests size scale"),
        new Entry(4,"HUD & Overlays","Chef timer","Timer duration","chef kitchen length minutes seconds time custom set"),
        new Entry(4,"HUD & Overlays","Chef timer","Show countdown HUD","chef kitchen countdown overlay hud visibility"),
        new Entry(4,"HUD & Overlays","Chef timer","Chef HUD display","chef kitchen display mode all islands next chef only lowest time first single clutter"),
        new Entry(4,"HUD & Overlays","Chef timer","Chef HUD style","chef kitchen hud style unified card clean text preview"),
        new Entry(4,"HUD & Overlays","Chef timer","Show chef icon","chef kitchen hud campfire icon toggle"),
        new Entry(4,"HUD & Overlays","Chef timer","Chef HUD scale","chef kitchen hud size scale smaller larger resize"),
        new Entry(4,"HUD & Overlays","Chef timer","On-screen popup","chef kitchen notification banner toast popup alert"),
        new Entry(4,"HUD & Overlays","Chef timer","Screen border flash","chef kitchen flash border glow alert"),
        new Entry(4,"HUD & Overlays","Chef timer","Sound alert","chef kitchen audio chime sound notification"),
        new Entry(4,"HUD & Overlays","Chef timer","Chef alert sound","chef kitchen audio sound sample cue chime"),
        new Entry(4,"HUD & Overlays","Chef timer","Preview popup","chef kitchen popup banner preview test"),
        new Entry(4,"HUD & Overlays","Chef timer","Clear timer","chef kitchen reset stop cancel active timer"),
        new Entry(4,"HUD & Overlays","Catch popup","Catch popup style","fish catch popup appearance floating pill borderless text style fishing"),
        new Entry(4,"HUD & Overlays","Catch popup","Catch popup position","fish catch popup placement above hotbar top left top right custom fishing"),
        new Entry(4,"HUD & Overlays","Catch popup","Preview catch popup","fish catch popup preview test fishing"),

        // Page 6: Utilities
        new Entry(6,"Keybinds","Menu key","binding shortcut toolkit menu open gui key general conflict shared keybinds"),
        new Entry(6,"Keybinds","Blackout toggle key","blackout dim binding shortcut wake key exit afk"),
        new Entry(6,"Keybinds","Sell all key","sellall command binding shortcut farming boosters general"),
        new Entry(6,"Keybinds","Fullbright key","fullbright lighting toggle binding shortcut key"),
        new Entry(6,"Keybinds","Chest scan & details key","binding shortcut earnings details hold expand crop money income hud breakdown chest scan haul backtick grave accent"),
        new Entry(6,"Keybinds","Toggle Sneak","accessibility keybind chord sneak crouch hold toggle"),
        new Entry(6,"Keybinds","Toggle Sprint","accessibility keybind chord sprint run hold toggle"),
        new Entry(6,"Keybinds","Toggle Attack","accessibility keybind chord attack destroy mine break hold toggle"),
        new Entry(6,"Keybinds","Toggle Use","accessibility keybind chord use item interact right click hold toggle"),
        new Entry(6,"Display & AFK","Clear Harvest textures","crop visibility immature dim desaturate farm farming clear harvest textures display"),
        new Entry(6,"Display & AFK","Fullbright","fullbright gamma brightness lighting night vision dark light caves blackout"),
        new Entry(6,"Display & AFK","Potion icons","potion icons status effect hud vanilla top right boxes effects buff debuff blackout"),
        new Entry(6,"Display & AFK","Turn blackout on","dim screen audio afk blackout activate start"),
        new Entry(6,"Display & AFK","Opacity","dim screen opacity darkness transparency blackout"),
        new Entry(6,"Display & AFK","Wake hint","wake hint screen exit blackout instruction toggle key text"),
        new Entry(6,"Display & AFK","Overlay chat","overlay chat typing chatbox blackscreen blackout typing text input"),
        new Entry(6,"Display & AFK","Modern menus","vanilla minecraft panorama wallpaper title screen pause options modpack theme"),
        new Entry(6,"Display & AFK","Light mode","theme dark light mode red white crimson look blackout"),
        new Entry(6,"Sounds","Alert event","audio library sound choices fishing bite ready reel snapped line depleted oni coconut auction speed"),
        new Entry(6,"Sounds","Alert sound","change audio sound effect alternative classic sample auction sound library"),
        new Entry(6,"Sounds","Sale alert","notification enabled ah auction house sale sound"),
        new Entry(6,"Sounds","Auction sound","audio type sound orb bell chime auction"),
        new Entry(6,"Sounds","Sale alert volume","audio volume loudness auction sound"),
        new Entry(6,"Sounds","Preview sale sound","sound audio preview test auction"),
        new Entry(6,"Chat","Chat selection","enabled drag copy clipboard ctrl text select chat copy"),
        new Entry(6,"Chat","Select word","double triple click word line expand selection chat copy"),
        new Entry(6,"Chat","Pause chat while selecting","pause freeze scroll hover drag select copy chat incoming"),
        new Entry(6,"Chat","Chat appearance","Highlight color","selection theme style chat copy chat appearance"),
        new Entry(6,"Chat","Chat appearance","Highlight strength","selection opacity alpha strength visibility chat copy chat appearance"),
        new Entry(6,"Chat","Chat appearance","Chat size","scale font size height zoom chat copy chat appearance"),
        new Entry(6,"Chat","Chat appearance","Chat width","width horizontal dimensions size chat copy chat appearance"),
        new Entry(6,"Chat","Chat appearance","Chat opacity","opacity transparency background alpha chat copy chat appearance"),
        new Entry(6,"Updates","Auto-join","automatically connect server at launch complex hub skyblock off startup"),
        new Entry(6,"Updates","Auto-download resource pack","automatically accept download server textures complex skyblock hub startup"),
        new Entry(6,"Updates","Automatically queue mod updates","auto update newest patch background download restart"),
        new Entry(6,"Updates","Check for updates","mod version update manager download check releases startup")
    );

    private record IndexedEntry(Entry entry, String text) {
        boolean matches(String[] terms) {
            for (String term : terms) if (!text.contains(term)) return false;
            return true;
        }
    }

    private static final List<IndexedEntry> INDEX = ENTRIES.stream()
            .map(entry -> new IndexedEntry(entry, entry.searchText())).toList();

    public static List<Entry> find(String query) {
        String[] terms = query.toLowerCase(Locale.ROOT).strip().split("\\s+");
        return INDEX.stream().filter(entry -> entry.matches(terms)).map(IndexedEntry::entry).toList();
    }

    private ToolkitSearch() {}
}
