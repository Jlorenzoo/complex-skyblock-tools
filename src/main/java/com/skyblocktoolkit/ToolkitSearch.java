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

        private boolean matches(String[] terms) {
            String haystack = (title() + " " + section + (subPage == null ? "" : " " + subPage) + " " + keywords).toLowerCase(Locale.ROOT);
            for (String term : terms) {
                if (!haystack.contains(term)) return false;
            }
            return true;
        }
    }

    public static final List<Entry> ENTRIES = List.of(
        // Page 2: Farming
        new Entry(2,"Crops & HUDs","Clear Harvest textures","crop visibility immature dim desaturate farm farming clear harvest textures"),
        new Entry(2,"Crops & HUDs","Crop earnings HUD","money average visibility farm farming crop earnings hud"),
        new Entry(2,"Crops & HUDs","Harvest per hour HUD","crops harvested crop/h harvest per hour hud farm farming rate"),
        new Entry(2,"Crops & HUDs","Include boosters in crop average","farming money base earnings crop average booster"),
        new Entry(2,"Crops & HUDs","Edit prices","farming crop prices values"),
        new Entry(2,"Crops & HUDs","Compare income: Rate tests","farming money compare income rate tests"),
        new Entry(2,"Shards & Realm","Include gold shards in income","gold shards farming realm holy cultivation money income toggle income sources"),
        new Entry(2,"Shards & Realm","Include Vote Keys in earnings HUD","votekey income crop earnings tripwire income sources"),
        new Entry(2,"Shards & Realm","Include Realm crop payments","crops harvest rate money per million realm farming income toggle income sources"),
        new Entry(2,"Shards & Realm","Edit farming prices","farming crop shard votekey realm prices income sources"),

        // Page 3: Fishing
        new Entry(3,"Regular","Fishing earnings HUD","money estimate visibility fishing earnings hud regular fishing"),
        new Entry(3,"Regular","Earnings window","fishing earnings window 60s 5m calculate fish value regular fishing"),
        new Entry(3,"Regular","Depleted area","warning alert enabled depleted area sound audio fishing regular fishing"),
        new Entry(3,"Regular","Catch popup","fish catch toast notification popup oni rod void rod regular fishing caught item count"),
        new Entry(3,"Regular","Catch popup options","Catch popup style","fish catch popup appearance floating pill borderless text glass badge style fishing"),
        new Entry(3,"Regular","Catch popup options","Catch popup position","fish catch popup placement above hotbar top left top right custom fishing"),
        new Entry(3,"Regular","Catch popup options","Preview catch popup","fish catch popup preview test fishing"),
        new Entry(3,"Regular","Catch popup options","Move catch popup","fish catch popup move drag hud position fishing"),
        new Entry(3,"Regular","Sounds & volume","Bite sound","bobber dip water strike double knock two taps muted splash hollow plop wooden tap low pitch pebble ripple cork short splash vanilla splash water drop low ping beep catch regular fishing"),
        new Entry(3,"Regular","Sounds & volume","Bite sound volume","bobber splash loudness regular rod regular fishing"),
        new Entry(3,"Regular","Sounds & volume","Preview bite sound","listen test fishing catch splash regular fishing"),
        new Entry(3,"Regular","Sounds & volume","Depleted alert sound","audio sound sample cue depleted area overfished warning regular fishing"),
        new Entry(3,"Regular","Sounds & volume","Fishing alert volume","sound audio volume fishing loudness regular fishing"),
        new Entry(3,"Regular","Sounds & volume","Preview depleted warning","warning depleted sound preview test fishing regular fishing"),
        new Entry(3,"Regular","Edit fish prices","player warp fish market prices regular fishing"),
        new Entry(3,"Void Rod","Ready to reel","depth alert enabled ready reel sound audio void rod seasonal fishing"),
        new Entry(3,"Void Rod","Snapped line (Void Rod)","snap alert enabled void rod line broken break audio sound seasonal fishing"),
        new Entry(3,"Void Rod","Reel depth","reel depth target blocks increase decrease void rod seasonal fishing"),
        new Entry(3,"Void Rod","Sounds & previews","Ready alert sound","audio sound sample cue ready reel void rod"),
        new Entry(3,"Void Rod","Sounds & previews","Snap alert sound","audio sound sample cue snapped line void rod"),
        new Entry(3,"Void Rod","Sounds & previews","Fishing alert volume","sound audio volume fishing loudness void rod"),
        new Entry(3,"Void Rod","Sounds & previews","Preview ready","reel ready sound preview test void rod seasonal fishing"),
        new Entry(3,"Void Rod","Sounds & previews","Preview snap","reel line snap sound preview test void rod seasonal fishing"),
        new Entry(3,"Oni Rod","Oni Rod full-energy chime","cursed energy boss bar maximum ready alert"),
        new Entry(3,"Oni Rod","Fishing earnings HUD","oni rod fishing earnings hud hourly"),
        new Entry(3,"Oni Rod","Chime sounds & previews","Two away sound","oni rod chime sound sample two away"),
        new Entry(3,"Oni Rod","Chime sounds & previews","One away sound","oni rod chime sound sample one away"),
        new Entry(3,"Oni Rod","Chime sounds & previews","Full energy sound","oni rod chime sound sample full cursed energy"),
        new Entry(3,"Oni Rod","Chime sounds & previews","Preview two away","listen test oni rod early charge chime two catches"),
        new Entry(3,"Oni Rod","Chime sounds & previews","Preview one away","listen test oni rod close charge chime one catch"),
        new Entry(3,"Oni Rod","Chime sounds & previews","Preview full energy","listen test oni rod full cursed energy chime"),
        new Entry(3,"Oni Rod","Edit fish prices","oni rod fish market prices"),

        // Page 1: Boosters
        new Entry(1,"Timers & alerts","Money timer","money booster visibility hud timer booster timers alerts"),
        new Entry(1,"Timers & alerts","XP timer","experience booster visibility hud timer xp booster timers alerts"),
        new Entry(1,"Timers & alerts","5-second reminder","five ending highlight soft reminder booster timers alerts"),
        new Entry(1,"Timers & alerts","Appearance & style","Show timer icons","money xp booster timer hud icons emerald bottle toggle"),
        new Entry(1,"Timers & alerts","Appearance & style","Booster timer style","money xp booster timer hud style unified card clean text slim strips badge pill classic bar preview"),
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
        new Entry(1,"Coconuts","Sound & previews","Coconut alert sound","audio sound sample cue coconut notification alerts"),
        new Entry(1,"Coconuts","Sound & previews","Preview sound","coconut alert sound test alerts"),
        new Entry(1,"Coconuts","Sound & previews","Preview coconut","coconut visual flash banner test preview alerts"),
        new Entry(1,"History","Filter","booster history filter money boosts consumables activation log"),
        new Entry(1,"History","Reset totals","booster history reset totals clear session bonus"),
        new Entry(1,"History","Rate tests","booster history hourly average base rate test tracker statistics"),

        // Page 15: Current Haul
        new Entry(ToolkitScreen.HAUL_PAGE,"Current Haul","Open Current Haul","chest shulker fish contents saved total estimate valuation server shop"),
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
        new Entry(13,"XP & Mining","XP per hour HUD","experience earnings visibility xp per hour hud mining"),
        new Entry(13,"XP & Mining","Include XP boosters","experience base average include xp boosters mining"),
        new Entry(13,"XP & Mining","Measure XP: Rate tests","xp mining measure rate tests"),

        // Page 14: Prices
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","1 GC in IGM","conversion exchange rate money value gc igm price currency farming"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","Realm crops","crops harvest rate money per 100k 1m million realm farming income price currency"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","Gold shard","gold shards farming fishing realm price value income piece stack shulker currency"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Farming & GC","Vote Key","fishing reward value votekey earnings piece stack shulker currency"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Fish estimate source","fishing earnings fish valuation server shop player warp pwarp"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/pw)","Use Fish Market prices","fishing automatic live sync prices player warp pwarp buyer"),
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
        new Entry(ToolkitScreen.PRICES_PAGE,"Fish (/sell)","Daily fish price refresh","automatic background idle shop 5"),
        new Entry(ToolkitScreen.PRICES_PAGE,"Shared","Refresh shared prices","sync global prices automatic community shared feed shared prices"),

        // Page 4: HUD & Overlays
        new Entry(4,"All HUDs","Edit HUD positions","hud layout edit move positions drag canvas screen all hud elements"),
        new Entry(4,"All HUDs","Reset HUD positions","layout reset defaults restore hud positions defaults all hud elements"),
        new Entry(4,"All HUDs","Money timer","money booster visibility hud timer overlay all hud elements"),
        new Entry(4,"All HUDs","XP timer","experience booster visibility hud timer xp overlay all hud elements"),
        new Entry(4,"All HUDs","Crop earnings","money average visibility farm farming crop earnings hud overlay all hud elements"),
        new Entry(4,"All HUDs","Fishing earnings","money estimate visibility fishing earnings hud overlay all hud elements"),
        new Entry(4,"All HUDs","XP per hour","experience earnings visibility xp per hour hud mining overlay all hud elements"),
        new Entry(4,"All HUDs","Harvest / hour","crops harvested crop/h harvest per hour hud farm farming rate overlay all hud elements"),
        new Entry(4,"All HUDs","Bone Leggings","bone leggings pants speed 6 vi hud overlay elements all hud elements"),
        new Entry(4,"All HUDs","Treasure chest timer","treasure chest spawn timer countdown tomb realm hud overlay all hud elements"),
        new Entry(4,"All HUDs","Voice & music status","spotify sonar microphone muted proximity group broadcast input music hud overlay all hud elements"),
        new Entry(4,"All HUDs","Rate test info","hourly average base rate test tracker statistics hud overlay all hud elements"),
        new Entry(4,"All HUDs","Potion icons","potion icons status effect hud vanilla top right boxes effects buff debuff all hud elements"),
        new Entry(4,"All HUDs","Catch popup","fish catch toast notification popup oni rod void rod hud overlay all hud elements"),
        new Entry(4,"All HUDs","Chef timer","chef kitchen ingredients deposit minion timer countdown alert popup hud overlay all hud elements"),
        new Entry(4,"Earnings & Voice","Earnings appearance","Show stat icons","earnings stats hud icons emerald xp wheat money toggle display top left"),
        new Entry(4,"Earnings & Voice","Earnings appearance","Earnings HUD style","earnings stats hud appearance style clean text unified card slim strips top bar classic pills borderless font preview"),
        new Entry(4,"Earnings & Voice","Earnings appearance","Earnings HUD size","earnings stats hud font size scale smaller larger resize top left"),
        new Entry(4,"Earnings & Voice","Earnings appearance","Move earnings HUD","earnings stats hud position drag placement reposition top left"),
        new Entry(4,"Earnings & Voice","Voice & music status","voice music spotify sonar microphone muted proximity group broadcast input music hud"),
        new Entry(4,"Runes & Gear","Show rune cooldowns","seasonal ability timer rune hud display toggle visibility hide disable enable cooldowns"),
        new Entry(4,"Runes & Gear","Rune appearance","Show tool icons","seasonal rune cooldown hud item tool icon boots hoe toggle display cooldowns"),
        new Entry(4,"Runes & Gear","Rune appearance","Rune cooldown display","seasonal cooldowns rune hud appearance style server custom compact bars detailed cards unified block modal inline bar earnings icon badges minimal text preview"),
        new Entry(4,"Runes & Gear","Rune appearance","Rune cooldown size","seasonal cooldowns rune hud appearance scale smaller larger resize"),
        new Entry(4,"Runes & Gear","Rune appearance","Move rune cooldowns","seasonal cooldowns rune hud position drag placement reposition"),
        new Entry(4,"Runes & Gear","Cooldown sounds","Soulmate","seasonal cooldowns ability timer rune cooldown ready alert audio sound chime"),
        new Entry(4,"Runes & Gear","Cooldown sounds","Shuffle Deck","seasonal cooldowns ability timer rune cooldown ready alert audio sound chime"),
        new Entry(4,"Runes & Gear","Cooldown sounds","Other seasonal abilities","seasonal cooldowns ability timer rune cooldown ready alert audio sound chime"),
        new Entry(4,"Runes & Gear","Cooldown sounds","Cooldown sound","seasonal cooldowns rune ability ready alert audio chime sample"),
        new Entry(4,"Runes & Gear","Cooldown sounds","Preview cooldown sound","seasonal cooldowns rune ability ready alert audio chime test"),
        new Entry(4,"Runes & Gear","HUD overlay","bone pants leggings speed 6 vi regen regeneration heart hud overlay top right seasonal armor on off"),
        new Entry(4,"Runes & Gear","Audio chime alert","bone pants leggings burning rush rune seasonal armor speed boost speed alert audio chime sound"),
        new Entry(4,"Runes & Gear","Bone Leggings style","Speed chime sound","bone pants leggings audio sound sample cue speed chime"),
        new Entry(4,"Runes & Gear","Bone Leggings style","Reposition HUD overlay","bone pants leggings move drag hud position"),
        new Entry(4,"Runes & Gear","Bone Leggings style","Always visible","bone pants leggings speed 6 vi preview always visible hud overlay"),
        new Entry(4,"Runes & Gear","Bone Leggings style","Display style","bone pants leggings display style effect badge icons speed running boot regen regeneration heart status toggle hud overlay"),
        new Entry(4,"Runes & Gear","Bone Leggings style","Subtle background","bone pants leggings background glass translucent dark hud overlay"),
        new Entry(4,"Treasure","Treasure chest timer","treasure chests spawn timer countdown tomb realm hud overlay"),
        new Entry(4,"Treasure","Auto-sync timer (/treasurechest)","treasure chests automatic background silent sync countdown menu"),
        new Entry(4,"Treasure","Only show last 30 seconds","treasure chests timer spawn countdown thirty seconds hide"),
        new Entry(4,"Treasure","Show discovered chests","treasure chests rarity spawn list details"),
        new Entry(4,"Treasure","Reward pool estimates","treasure chests gold shards opens ambiguous uncertain remaining"),
        new Entry(4,"Treasure","Appearance & timing","Show treasure icons","treasure chests hud icons chest shard star toggle"),
        new Entry(4,"Treasure","Appearance & timing","Treasure HUD style","treasure chests hud style unified card clean text slim strips compact badge classic card preview"),
        new Entry(4,"Treasure","Appearance & timing","Treasure background","treasure chests hud background panel"),
        new Entry(4,"Treasure","Appearance & timing","Chest details duration","treasure chests hide timeout seconds two minutes"),
        new Entry(4,"Treasure","Appearance & timing","Treasure HUD scale","treasure chests size scale"),
        new Entry(4,"Chef","Chef timer","chef kitchen ingredients deposit minion timer countdown alert popup"),
        new Entry(4,"Chef","Timer duration","chef kitchen length minutes seconds time custom set"),
        new Entry(4,"Chef","Show countdown HUD","chef kitchen countdown overlay hud visibility"),
        new Entry(4,"Chef","Chef HUD display","chef kitchen display mode all islands next chef only lowest time first single clutter"),
        new Entry(4,"Chef","Appearance","Chef HUD style","chef kitchen hud style unified card floating pills slim strips clean text compact badge classic preview"),
        new Entry(4,"Chef","Appearance","Show chef icon","chef kitchen hud campfire icon toggle"),
        new Entry(4,"Chef","Appearance","Chef HUD scale","chef kitchen hud size scale smaller larger resize"),
        new Entry(4,"Chef","On-screen popup","chef kitchen notification banner toast popup alert"),
        new Entry(4,"Chef","Screen border flash","chef kitchen flash border glow alert"),
        new Entry(4,"Chef","Sound alert","chef kitchen audio chime sound notification"),
        new Entry(4,"Chef","Chef alert sound","chef kitchen audio sound sample cue chime"),
        new Entry(4,"Chef","Preview popup","chef kitchen popup banner preview test"),
        new Entry(4,"Chef","Preview sound","chef kitchen sound chime preview test"),
        new Entry(4,"Chef","Edit HUD positions","chef kitchen move drag hud position"),
        new Entry(4,"Chef","Clear timer","chef kitchen reset stop cancel active timer"),

        // Page 6: Utilities
        new Entry(6,"Keybinds","Menu key","binding shortcut toolkit menu open gui key general"),
        new Entry(6,"Keybinds","Blackout toggle key","blackout dim binding shortcut wake key exit afk"),
        new Entry(6,"Keybinds","Sell all key","sellall command binding shortcut farming boosters general"),
        new Entry(6,"Keybinds","Fullbright key","fullbright lighting toggle binding shortcut key"),
        new Entry(6,"Keybinds","Chest scan & details key","binding shortcut earnings details hold expand crop money income hud breakdown chest scan haul backtick grave accent"),
        new Entry(6,"Display & AFK","Fullbright","fullbright gamma brightness lighting night vision dark light caves blackout"),
        new Entry(6,"Display & AFK","Potion icons","potion icons status effect hud vanilla top right boxes effects buff debuff blackout"),
        new Entry(6,"Display & AFK","Turn blackout on","dim screen audio afk blackout activate start"),
        new Entry(6,"Display & AFK","Opacity","dim screen opacity darkness transparency blackout"),
        new Entry(6,"Display & AFK","Wake hint","wake hint screen exit blackout instruction toggle key text"),
        new Entry(6,"Display & AFK","Overlay chat","overlay chat typing chatbox blackscreen blackout typing text input"),
        new Entry(6,"Display & AFK","Light mode","theme dark light mode red white crimson look blackout"),
        new Entry(6,"Chat & Sounds","Chat selection","enabled drag copy clipboard ctrl text select chat copy"),
        new Entry(6,"Chat & Sounds","Select word","double triple click word line expand selection chat copy"),
        new Entry(6,"Chat & Sounds","Chat appearance","Highlight color","selection theme style chat copy chat appearance"),
        new Entry(6,"Chat & Sounds","Chat appearance","Highlight strength","selection opacity alpha strength visibility chat copy chat appearance"),
        new Entry(6,"Chat & Sounds","Chat appearance","Chat size","scale font size height zoom chat copy chat appearance"),
        new Entry(6,"Chat & Sounds","Chat appearance","Chat width","width horizontal dimensions size chat copy chat appearance"),
        new Entry(6,"Chat & Sounds","Chat appearance","Chat opacity","opacity transparency background alpha chat copy chat appearance"),
        new Entry(6,"Chat & Sounds","Sale alert","notification enabled ah auction house sale sound"),
        new Entry(6,"Chat & Sounds","Volume","audio volume loudness auction sound"),
        new Entry(6,"Chat & Sounds","Sound Library & alerts","Auction sound","audio type sound orb bell chime auction"),
        new Entry(6,"Chat & Sounds","Sound Library & alerts","Preview sale sound","sound audio preview test auction"),
        new Entry(6,"Chat & Sounds","Sound Library & alerts","Sound amplification","gain amplification boost louder auction"),
        new Entry(6,"Chat & Sounds","Sound Library & alerts","Alert event","audio library sound choices fishing bite ready reel snapped line depleted oni coconut auction speed"),
        new Entry(6,"Chat & Sounds","Sound Library & alerts","Alert sound","change audio sound effect alternative classic sample auction"),
        new Entry(6,"Chat & Sounds","Sound Library & alerts","Preview alert sound","listen test every toolkit audio cue auction"),
        new Entry(6,"Updates","Auto-join","automatically connect server at launch complex hub skyblock off startup"),
        new Entry(6,"Updates","Auto-download resource pack","automatically accept download server textures complex skyblock hub startup"),
        new Entry(6,"Updates","Check for updates","mod version update manager download check releases startup")
    );

    public static List<Entry> find(String query) {
        String[] terms = query.toLowerCase(Locale.ROOT).strip().split("\\s+");
        return ENTRIES.stream().filter(entry -> entry.matches(terms)).toList();
    }

    private ToolkitSearch() {}
}
