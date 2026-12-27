package com.skyblocktoolkit;
import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.moneybooster.EarningsHudStack;
import com.skyblocktoolkit.CurrentHaul.SellBonus;
import com.skyblocktoolkit.ToolkitAudio.Cue;
import com.skyblocktoolkit.ToolkitAudio.Sample;
public final class ToolkitConfig {
    // Menu switches are stored under their existing field names. Keep internal state private.
    private static final List<Field> SWITCHES = Arrays.stream(ToolkitConfig.class.getDeclaredFields())
        .filter(field -> field.getType() == boolean.class && !Modifier.isStatic(field.getModifiers()) && !Modifier.isPrivate(field.getModifiers()))
        .toList();
    private static final ToolkitConfig INSTANCE=new ToolkitConfig();
    public boolean boosterHud=true,chatEnabled=true,wordSelect=true,chatPauseOnSelect=true;
    public boolean xpBoosterHud=true,boosterReminder=false,boosterExpiringAlert=true,expiringFlash=false;
    public boolean lightMode=false;
    public boolean modernMenus=true;
    public boolean voiceMusicHud=false;
    boolean voiceStatusOnly, mcMmoCompact;
    public int voiceHudX=12,voiceHudY=110;
    public String startupServer=""; // Optional profile-specific auto-join; empty keeps the title screen.
    volatile boolean autoStageUpdates=false;
    public boolean startupServerPacks=true; // Accept packs only when auto-joining Complex.
    public boolean coconutSoundEnabled=true,coconutVisualAlert=true,coconutFlash=false,moneyVisualAlert=true,xpVisualAlert=true;
    public int coconutSoundThreshold=0;
    public boolean xpEarningsHud=false,xpIncludesBoosters=true,rateTestXp=false;
    public int xpHudX=12,xpHudY=74;
    public boolean cropEarningsHud=com.moneybooster.ModConfig.getInstance().isAverageEnabled();
    public boolean cropHarvestHud=true;
    public boolean includeGoldShards=false,includeVoteKeys=false,realmCropIncome=false;
    // Amounts are stored per item (per million for Realm crops) in the selected currency.
    public double goldShardPrice,voteKeyPrice,realmMoneyPerMillionCrops;
    public double codPrice,salmonPrice,pufferPrice,tropicalPrice;
    boolean liveFishPrices=true;
    boolean automaticPwarpOffers=true;
    boolean useLiveShopPrices;
    boolean dailyFishShopRefresh;
    long lastDailyFishShopRefresh;
    private long lastFishShopCheck;
    enum FishSaleSource {
        PLAYER_WARP("Player warp"), SERVER_SHOP("Server shop (/sell)");

        final String label;
        FishSaleSource(String label){this.label=label;}
    }
    FishSaleSource fishSaleSource=FishSaleSource.PLAYER_WARP;
    private final EnumMap<PriceSettings.Item,Double> shopFishPrices=new EnumMap<>(PriceSettings.Item.class);
    private final EnumMap<ShopFishPrices,ShopFishPrices.Quote> shopFishQuotes=new EnumMap<>(ShopFishPrices.class);
    JsonObject sharedPriceBaseline=new JsonObject();
    JsonObject lastMenuView=new JsonObject();
    private java.util.Set<String> overviewPins=OverviewPins.read(null);
    OverviewGrid overviewGrid = OverviewGrid.DEFAULT;
    public final PriceSettings prices = new PriceSettings();
    private final EnumSet<SellBonus> haulSellBonuses = EnumSet.of(SellBonus.BOOSTER, SellBonus.MISSION, SellBonus.PHARAOH);
    public int cropHarvestHudX=12,cropHarvestHudY=90;
    public boolean fishEarningsHud=com.moneybooster.ModConfig.getInstance().isAverageEnabled(),rateTestHud=true;
    public boolean clearHarvest=true;
    public int fishHudX=12,fishHudY=58;
    public boolean catchPopupHud=true;
    public CatchPopupHud.Style catchPopupStyle=CatchPopupHud.Style.FLOATING_PILL;
    public com.fishingpings.CatchPopupState.Position catchPopupPosition=com.fishingpings.CatchPopupState.Position.ABOVE_HOTBAR;
    public int catchPopupHudX=-1,catchPopupHudY=-1;
    private List<EarningsHudStack.Row> earningsHudOrder=EarningsHudStack.DEFAULT_ORDER;
    public EarningsHud.Style earningsHudStyle=EarningsHud.Style.HORIZONTAL;
    public boolean earningsShowIcons=true;
    public int earningsHudSize=EarningsHud.DEFAULT_SIZE;
    public ChestHaul.Style haulOverlayStyle=ChestHaul.Style.CARD;
    public boolean haulOverlayShowIcons=true;
    public TreasureChestTracker.Style treasureHudStyle=TreasureChestTracker.Style.CARD;
    public boolean eventHud=false,eventAutoSync=true,eventIcons=true;
    public int eventHudX=12,eventHudY=150,eventHudScale=100;
    EventsHud.Style eventHudStyle=EventsHud.Style.CARD;
    HudSnapGrid.Mode hudGridMode=HudSnapGrid.Mode.SNAP;
    final Map<String,String> eventCatalog=new LinkedHashMap<>(Map.of(EventTileLayout.TREASURE,"Treasure Chests"));
    private final Map<String,EventHudPreference> eventPreferences=new LinkedHashMap<>();
    private final Map<String,String> eventItems=new LinkedHashMap<>(),eventModels=new LinkedHashMap<>();
    public boolean treasureShowIcons=true;
    public BoosterTimerHud.Style boosterHudStyle=BoosterTimerHud.Style.CARD;
    public boolean boosterShowIcons=true;
    public boolean ahSoundEnabled=true;
    private final EnumMap<Cue,Sample> alertSounds=new EnumMap<>(Cue.class);
    private final EnumMap<Cue,Float> alertVolumes=new EnumMap<>(Cue.class);
    private final Map<String,HudAnchor.Pin> hudAnchors=new LinkedHashMap<>();
    public double ahSoundVolume=1.0;
    public double readySoundGain=1.9,areaSoundGain=1.9,snapSoundGain=1.9,ahSoundGain=1.9;
    public double blackoutOpacity=1.0;
    public boolean blackoutHint=true;
    public boolean blackoutChatOverlay=false;
    public int highlight=0;
    public double highlightOpacity=.39;
    boolean mcMmoHud=true, mcMmoShowCooldown=true;
    int mcMmoX=12, mcMmoY=78;
    final EnumMap<McMmoTimers.Skill,Integer> mcMmoLengths = new EnumMap<>(McMmoTimers.Skill.class);
    final EnumMap<McMmoTimers.Skill,Integer> mcMmoCooldowns = new EnumMap<>(McMmoTimers.Skill.class);
    public boolean boneLeggingsSpeedAlert=true;
    public boolean soulmateCooldownSound,shuffleDeckCooldownSound,otherSeasonalCooldownSounds;
    RuneCooldownHud.Style runeCooldownHudStyle=RuneCooldownHud.Style.PANEL;
    boolean runeCooldownHudVisible=true;
    boolean runeCooldownShowIcons=true;
    int runeCooldownHudX=RuneCooldownHud.DEFAULT_X,runeCooldownHudY=RuneCooldownHud.DEFAULT_Y;
    int runeCooldownHudSize=RuneCooldownHud.DEFAULT_SIZE;
    public boolean boneLeggingsHud=true,boneLeggingsAlwaysVisible=false;
    public int boneLeggingsHudX=-1,boneLeggingsHudY=12;
    public int boneLeggingsHudStyle=0; // 0=Leggings & effect badge, 1=Icon & Mode, 2=Effect badge only, 3=Mode only
    public boolean boneLeggingsBackground=false;
    public boolean treasureChestHud=false,treasureAutoSync=true,treasureLastThirtySeconds=false,treasureShowChests=true,treasureInferOpens=true,treasureBackground=true;
    public int treasureDetailsSeconds=120,treasureHudX=-1,treasureHudY=48;
    public double treasureScale=1;
    public boolean chefTimerEnabled=true,chefTimerHud=true,chefTimerPopup=true,chefTimerFlash=false,chefTimerSound=true,chefShowIcons=true;
    public ChefTimerTracker.Style chefHudStyle=ChefTimerTracker.Style.CARD;
    public ChefTimerTracker.DisplayMode chefDisplayMode=ChefTimerTracker.DisplayMode.NEXT_ONLY;
    public double chefHudScale=1.0;
    public int chefTimerSeconds=ChefTimerState.DEFAULT_DURATION_SECONDS,chefHudX=-1,chefHudY=122;
    public boolean fullBright=false;
    public boolean showStatusEffects=true;
    public boolean ahPriceOutlines=true;
    public int ahPriceNeutralRange=AuctionSlotOverlay.DEFAULT_NEUTRAL_RANGE;
    public boolean seasonalTierOverlay=true;
    public boolean seasonalTierHoldTab=true;
    public boolean bankHudEnabled=true,bankOnlyBelowThreshold=false,bankShowIcons=true;
    public BankTracker.Style bankHudStyle=BankTracker.Style.CARD;
    public int bankThreshold=BankTrackerState.DEFAULT_THRESHOLD;
    public double bankHudScale=1.0;
    public String toggleCrouchChord = "", toggleSprintChord = "", toggleAttackChord = "", toggleUseChord = "";
    public static ToolkitConfig get(){return INSTANCE;}
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().serializeNulls().create();
    private final Path path;
    private String lastSavedJson;
    private ToolkitConfig(){
        Path p = null;
        try {
            var loader = FabricLoader.getInstance();
            if (loader != null) {
                var dir = loader.getConfigDir();
                if (dir != null) p = dir.resolve("skyblocktoolkit.json");
            }
        } catch (Throwable ignored) {}
        this.path = p;
        boolean sharedPricesSaved=false,fishPricesSaved=false;
        if(path!=null&&Files.exists(path))try{
            var j=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            readSwitches(j);
            if (!j.has("xpBoosterHud")) xpBoosterHud = boosterHud;
            if(j.get("lastMenuView") instanceof JsonObject view)lastMenuView=view;
            overviewGrid = OverviewGrid.read(j.get("overviewGrid"));
            overviewPins=j.has("overviewPinsVersion") ? OverviewPins.read(j.get("overviewPins"))
                : OverviewPins.readLegacy(j.get("overviewPins"));
            if(j.has("voiceHudX"))voiceHudX=Math.clamp(j.get("voiceHudX").getAsInt(),4,10000);
            if(j.has("voiceHudY"))voiceHudY=Math.clamp(j.get("voiceHudY").getAsInt(),4,10000);
            if(j.has("coconutSoundThreshold"))coconutSoundThreshold=Math.clamp(j.get("coconutSoundThreshold").getAsInt(),0,100000);
            if(j.has("xpHudX"))xpHudX=Math.clamp(j.get("xpHudX").getAsInt(),0,10000);
            if(j.has("xpHudY"))xpHudY=Math.clamp(j.get("xpHudY").getAsInt(),0,10000);
            goldShardPrice=readPrice(j,"goldShardPrice");
            sharedPricesSaved=j.has("voteKeyPrice");
            voteKeyPrice=readPrice(j,"voteKeyPrice");
            realmMoneyPerMillionCrops=readPrice(j,"realmMoneyPerMillionCrops");
            prices.load(j);
            fishPricesSaved=j.has("codPrice");
            readFishPrices(j);
            if(j.get("fishSaleSource") instanceof JsonPrimitive source&&source.isString()){
                try{fishSaleSource=FishSaleSource.valueOf(source.getAsString());}
                catch(IllegalArgumentException ignored){}
            }
            if(j.get("shopFishPrices") instanceof JsonObject shop){
                for(var fish:ShopFishPrices.values()){
                    if(shop.has(fish.name()))setShopFishPrice(fish.item,readPrice(shop,fish.name()));
                }
            }
            if(j.get("shopFishQuotes") instanceof JsonObject quotes)
                for(var fish:ShopFishPrices.values())
                    if(quotes.get(fish.name()) instanceof JsonObject quote)
                        applyShopQuote(fish, ShopFishPrices.Quote.fromJson(quote));
            if(j.get("lastDailyFishShopRefresh") instanceof JsonPrimitive last&&last.isNumber())lastDailyFishShopRefresh=Math.max(0,last.getAsLong());
            if(j.get("lastFishShopCheck") instanceof JsonPrimitive last&&last.isNumber())lastFishShopCheck=Math.max(0,last.getAsLong());
            if(j.get("sharedPrices") instanceof JsonObject shared)sharedPriceBaseline=shared;
            if(j.get("haulSellBonuses") instanceof JsonObject bonuses){
                for(var bonus:SellBonus.values()){
                    if(bonuses.get(bonus.name()) instanceof JsonPrimitive enabled&&enabled.isBoolean())
                        setHaulSellBonus(bonus,enabled.getAsBoolean());
                }
            }
            if(j.has("cropHarvestHudX"))cropHarvestHudX=Math.clamp(j.get("cropHarvestHudX").getAsInt(),0,10000);
            if(j.has("cropHarvestHudY"))cropHarvestHudY=Math.clamp(j.get("cropHarvestHudY").getAsInt(),0,10000);
            if(j.has("fishHudX"))fishHudX=Math.clamp(j.get("fishHudX").getAsInt(),0,10000);
            if(j.has("fishHudY"))fishHudY=Math.clamp(j.get("fishHudY").getAsInt(),0,10000);
            if(j.has("catchPopupHud"))catchPopupHud=j.get("catchPopupHud").getAsBoolean();
            if(j.has("catchPopupStyle"))catchPopupStyle=CatchPopupHud.Style.fromConfig(j.get("catchPopupStyle").getAsString());
            if(j.get("catchPopupPosition") instanceof JsonPrimitive pos&&pos.isString()){
                try{catchPopupPosition=com.fishingpings.CatchPopupState.Position.valueOf(pos.getAsString());}
                catch(IllegalArgumentException ignored){}
            }
            if(j.has("catchPopupHudX"))catchPopupHudX=Math.clamp(j.get("catchPopupHudX").getAsInt(),-1,10000);
            if(j.has("catchPopupHudY"))catchPopupHudY=Math.clamp(j.get("catchPopupHudY").getAsInt(),-1,10000);
            if(j.get("earningsHudOrder") instanceof JsonArray orderArr){
                var names=new ArrayList<String>(orderArr.size());
                for(var el:orderArr)if(el.isJsonPrimitive()&&el.getAsJsonPrimitive().isString())names.add(el.getAsString());
                earningsHudOrder=EarningsHudStack.parseOrder(names);
            }
            if(j.has("earningsHudStyle"))earningsHudStyle=EarningsHud.Style.fromConfig(j.get("earningsHudStyle").getAsString());
            if(j.has("earningsHudSize"))earningsHudSize=EarningsHud.clampSize(j.get("earningsHudSize").getAsInt());
            if(j.has("haulOverlayStyle"))haulOverlayStyle=ChestHaul.Style.fromConfig(j.get("haulOverlayStyle").getAsString());
            if(j.get("hudGridMode") instanceof JsonPrimitive gridMode && gridMode.isString())hudGridMode=HudSnapGrid.Mode.read(gridMode.getAsString());
            if(j.get("eventHudStyle") instanceof JsonPrimitive eventValue && eventValue.isString())eventHudStyle=EventsHud.Style.read(eventValue.getAsString());
            if(j.get("eventHudX") instanceof JsonPrimitive eventValue && eventValue.isNumber())eventHudX=Math.clamp(eventValue.getAsInt(),-1,10000);
            if(j.get("eventHudY") instanceof JsonPrimitive eventValue && eventValue.isNumber())eventHudY=Math.clamp(eventValue.getAsInt(),-1,10000);
            if(j.get("eventHudScale") instanceof JsonPrimitive eventValue && eventValue.isNumber())eventHudScale=Math.clamp(eventValue.getAsInt(),60,150);
            if(j.get("eventCatalog") instanceof JsonObject events)for(var entry:events.entrySet()){
                if(eventCatalog.size()>=EventTimers.MAX_EVENTS)break;
                if(!(entry.getValue() instanceof JsonObject e)||!(e.get("name") instanceof JsonPrimitive n)||!n.isString())continue;
                String label=EventTimers.name(n.getAsString()),id=EventTimers.key(label);
                if(id.isEmpty()||!id.equals(EventTimers.key(entry.getKey())))continue;
                eventCatalog.put(id,label);
                setEventPreference(id,EventHudPreference.read(e));
                if(e.get("item") instanceof JsonPrimitive i&&i.isString()&&i.getAsString().length()<=160)eventItems.put(id,i.getAsString());
                if(e.get("model") instanceof JsonPrimitive m&&m.isString()&&m.getAsString().length()<=160)eventModels.put(id,m.getAsString());
            }
            if(j.has("treasureHudStyle"))treasureHudStyle=TreasureChestTracker.Style.fromConfig(j.get("treasureHudStyle").getAsString());
            if(j.has("boosterHudStyle"))boosterHudStyle=BoosterTimerHud.Style.fromConfig(j.get("boosterHudStyle").getAsString());
            readAlertSounds(j);
            if(j.has("ahSoundVolume")){double v=j.get("ahSoundVolume").getAsDouble();if(Double.isFinite(v))ahSoundVolume=Math.clamp(v,0.0,1.0);}
            readySoundGain=readGain(j,"readySoundGain");areaSoundGain=readGain(j,"areaSoundGain");
            snapSoundGain=readGain(j,"snapSoundGain");ahSoundGain=readGain(j,"ahSoundGain");
            if(j.has("blackoutOpacity")){double v=j.get("blackoutOpacity").getAsDouble();if(Double.isFinite(v))blackoutOpacity=Math.clamp(v,0.0,1.0);}
            if(j.has("highlight"))highlight=Math.clamp(j.get("highlight").getAsInt(),0,3);
            if(j.has("highlightOpacity")){double v=j.get("highlightOpacity").getAsDouble();if(Double.isFinite(v))highlightOpacity=Math.clamp(v,.1,.8);}
            if(j.has("mcMmoX")) mcMmoX=Math.clamp(j.get("mcMmoX").getAsInt(),2,10000);
            if(j.has("mcMmoY")) mcMmoY=Math.clamp(j.get("mcMmoY").getAsInt(),2,10000);
            for (var skill : McMmoTimers.Skill.values()) {
                String key = "mcMmo_" + skill.name();
                if (j.has(key + "_active")) mcMmoLengths.put(skill, Math.clamp(j.get(key + "_active").getAsInt(), 1, McMmoTimers.MAX_ACTIVE));
                if (j.has(key + "_cooldown")) mcMmoCooldowns.put(skill, Math.clamp(j.get(key + "_cooldown").getAsInt(), 0, McMmoTimers.MAX_COOLDOWN));
            }
            if(j.has("runeCooldownHudStyle")){
                String style=j.get("runeCooldownHudStyle").getAsString();
                runeCooldownHudStyle=RuneCooldownHud.Style.fromConfig(style);
                if (!j.has("runeCooldownHudVisible")) runeCooldownHudVisible = !"HIDDEN".equals(style);
            }
            if(j.has("runeCooldownHudX"))runeCooldownHudX=Math.clamp(j.get("runeCooldownHudX").getAsInt(),2,10000);
            if(j.has("runeCooldownHudY"))runeCooldownHudY=Math.clamp(j.get("runeCooldownHudY").getAsInt(),2,10000);
            if(j.has("runeCooldownHudSize"))runeCooldownHudSize=RuneCooldownHud.clampSize(j.get("runeCooldownHudSize").getAsInt());
            if(j.has("boneLeggingsHudX"))boneLeggingsHudX=Math.clamp(j.get("boneLeggingsHudX").getAsInt(),-1,10000);
            if(j.has("boneLeggingsHudY"))boneLeggingsHudY=Math.clamp(j.get("boneLeggingsHudY").getAsInt(),0,10000);
            if(j.has("boneLeggingsHudStyle"))boneLeggingsHudStyle=Math.clamp(j.get("boneLeggingsHudStyle").getAsInt(),0,3);
            if(j.has("treasureDetailsSeconds"))treasureDetailsSeconds=Math.clamp(j.get("treasureDetailsSeconds").getAsInt(),30,300);
            if(j.has("treasureHudX"))treasureHudX=Math.clamp(j.get("treasureHudX").getAsInt(),-1,10000);
            if(j.has("treasureHudY"))treasureHudY=Math.clamp(j.get("treasureHudY").getAsInt(),0,10000);
            if(j.has("treasureScale")){double v=j.get("treasureScale").getAsDouble();if(Double.isFinite(v))treasureScale=Math.clamp(v,.6,1.5);}
            if(j.has("chefTimerSeconds"))chefTimerSeconds=Math.clamp(j.get("chefTimerSeconds").getAsInt(),ChefTimerState.MIN_DURATION_SECONDS,ChefTimerState.MAX_DURATION_SECONDS);
            if(j.has("chefHudStyle"))chefHudStyle=ChefTimerTracker.Style.fromConfig(j.get("chefHudStyle").getAsString());
            if(j.has("chefDisplayMode"))chefDisplayMode=ChefTimerTracker.DisplayMode.fromConfig(j.get("chefDisplayMode").getAsString());
            if(j.has("chefHudScale")){double v=j.get("chefHudScale").getAsDouble();if(Double.isFinite(v))chefHudScale=Math.clamp(v,.6,1.5);}
            if(j.has("chefHudX"))chefHudX=Math.clamp(j.get("chefHudX").getAsInt(),-1,10000);
            if(j.has("chefHudY"))chefHudY=Math.clamp(j.get("chefHudY").getAsInt(),0,10000);
            if(j.has("ahPriceNeutralRange"))ahPriceNeutralRange=AuctionSlotOverlay.clampNeutralRange(j.get("ahPriceNeutralRange").getAsInt());
            if(j.has("bankThreshold"))bankThreshold=Math.clamp(j.get("bankThreshold").getAsInt(),0,2500);
            if(j.has("bankHudStyle"))bankHudStyle=BankTracker.Style.fromConfig(j.get("bankHudStyle").getAsString());
            if(j.has("bankHudScale")){double v=j.get("bankHudScale").getAsDouble();if(Double.isFinite(v))bankHudScale=Math.clamp(v,.6,1.5);}
            if(j.get("hudAnchors") instanceof JsonObject anchors){
                for(var entry:anchors.entrySet()){
                    if(entry.getValue() instanceof JsonObject obj){
                        HudAnchor.Pin pin=HudAnchor.Pin.fromJson(obj);
                        if(pin!=null)hudAnchors.put(entry.getKey(),pin);
                    }
                }
            }
            if(j.has("startupServer")&&!j.get("startupServer").isJsonNull())startupServer=j.get("startupServer").getAsString().trim();
            toggleCrouchChord=readChord(j,"toggleCrouchChord");
            toggleSprintChord=readChord(j,"toggleSprintChord");
            toggleAttackChord=readChord(j,"toggleAttackChord");
            toggleUseChord=readChord(j,"toggleUseChord");
        }catch(Exception e){System.err.println("[SkyblockToolkit] Settings could not be read: "+e.getMessage());}
        if(path!=null&&(!sharedPricesSaved||!fishPricesSaved)){
            Path legacy=path.resolveSibling("fishingpings.json");
            if(Files.exists(legacy))try{
                var prices=JsonParser.parseString(Files.readString(legacy)).getAsJsonObject();
                if(!sharedPricesSaved){
                    if(goldShardPrice==0)goldShardPrice=readPrice(prices,"oniShardPrice");
                    voteKeyPrice=readPrice(prices,"oniVoteKeyPrice");
                }
                if(!fishPricesSaved)readFishPrices(prices);
            }catch(Exception e){System.err.println("[SkyblockToolkit] Legacy item prices could not be read: "+e.getMessage());}
        }
    }
    private void readSwitches(JsonObject settings) throws IllegalAccessException {
        for (Field field : SWITCHES) {
            String name = field.getName();
            if (!(settings.get(name) instanceof JsonPrimitive value)) continue;
            boolean strict = switch (name) {
                case "automaticPwarpOffers", "liveFishPrices", "useLiveShopPrices", "dailyFishShopRefresh" -> true;
                default -> false;
            };
            if (value.isBoolean() || !strict) field.setBoolean(this, value.getAsBoolean());
        }
    }

    private static String readChord(JsonObject json,String key){
        if(json.get(key) instanceof JsonPrimitive value&&value.isString()){
            return AccessibilityHotkeys.Chord.parse(value.getAsString()).serialize();
        }
        return "";
    }
    public String accessibilityChord(AccessibilityHotkeys.Action action){
        if(action==null)return "";
        return switch(action){
            case CROUCH->toggleCrouchChord;
            case SPRINT->toggleSprintChord;
            case ATTACK->toggleAttackChord;
            case USE->toggleUseChord;
        };
    }
    public void setAccessibilityChord(AccessibilityHotkeys.Action action,String chord){
        if(action==null)return;
        String normalized=AccessibilityHotkeys.Chord.parse(chord).serialize();
        switch(action){
            case CROUCH->toggleCrouchChord=normalized;
            case SPRINT->toggleSprintChord=normalized;
            case ATTACK->toggleAttackChord=normalized;
            case USE->toggleUseChord=normalized;
        }
    }
    private static double readPrice(JsonObject json,String key){
        var element=json.get(key);
        if(element==null||!element.isJsonPrimitive())return 0;
        try{
            double value=element.getAsDouble();
            return Double.isFinite(value)&&value>=0?value:0;
        }catch(NumberFormatException ignored){return 0;}
    }
    private void readFishPrices(JsonObject json){
        codPrice=readPrice(json,"codPrice");
        salmonPrice=readPrice(json,"salmonPrice");
        pufferPrice=readPrice(json,"pufferPrice");
        tropicalPrice=readPrice(json,"tropicalPrice");
    }
    public double goldShardIgm(){return prices.inIgm(PriceSettings.Item.GOLD_SHARD,goldShardPrice);}
    public double voteKeyIgm(){return prices.inIgm(PriceSettings.Item.VOTE_KEY,voteKeyPrice);}
    public double realmIgmPerMillion(){return prices.inIgm(PriceSettings.Item.REALM_CROPS,realmMoneyPerMillionCrops);}
    double shopFishPrice(PriceSettings.Item item){
        Double manual=shopFishPrices.get(item);
        if(manual!=null)return manual;
        var fish=ShopFishPrices.forItem(item);
        if(fish==null)return 0;
        var quote=shopFishQuotes.get(fish);
        if(quote==null)return fish.publishedBase;
        if(useLiveShopPrices&&quote.current()>0)return quote.current();
        return quote.base()>0?quote.base():fish.publishedBase;
    }
    void setShopFishPrice(PriceSettings.Item fish,double amount){shopFishPrices.put(fish,amount);}
    Double manualShopPrice(ShopFishPrices fish){return shopFishPrices.get(fish.item);}
    void clearShopFishPrice(ShopFishPrices fish){shopFishPrices.remove(fish.item);}
    ShopFishPrices.Quote shopQuote(ShopFishPrices fish){return shopFishQuotes.get(fish);}
    void applyShopQuote(ShopFishPrices fish,ShopFishPrices.Quote quote){
        if(quote==null)shopFishQuotes.remove(fish);
        else shopFishQuotes.put(fish,quote);
    }
    boolean observeShopFish(ShopFishPrices fish,ShopFishPrices.Quote quote){
        var old=shopFishQuotes.get(fish);
        double base=quote.base()>0||old==null?quote.base():old.base();
        double current=quote.current()>0||old==null?quote.current():old.current();
        if(old!=null&&old.base()==base&&old.current()==current)return false;
        applyShopQuote(fish,new ShopFishPrices.Quote(base,current,
                quote.current()>0||old==null?quote.observedAt():old.observedAt()));
        return true;
    }
    long lastFishShopCheck() {
        long latest = Math.max(lastFishShopCheck, lastDailyFishShopRefresh);
        for (var quote : shopFishQuotes.values()) latest = Math.max(latest, quote.observedAt());
        return latest;
    }
    boolean recordFishShopCheck(long observedAt) {
        if (observedAt <= lastFishShopCheck) return false;
        lastFishShopCheck = observedAt;
        return true;
    }
    boolean haulSellBonusEnabled(SellBonus bonus){return haulSellBonuses.contains(bonus);}
    void setHaulSellBonus(SellBonus bonus,boolean enabled){
        if(enabled)haulSellBonuses.add(bonus);
        else haulSellBonuses.remove(bonus);
    }
    public double fishIgm(PriceSettings.Item item,double savedPrice){
        if(fishSaleSource==FishSaleSource.SERVER_SHOP)return shopFishPrice(item);
        return playerFishIgm(item,savedPrice);
    }
    /** Player-shop (/pw) price per piece, ignoring the fishing estimate source. */
    public double playerFishIgm(PriceSettings.Item item,double savedPrice){
        return playerFishIgm(item,savedPrice,FishMarketPrices.INSTANCE.state());
    }
    double playerFishIgm(PriceSettings.Item item,double savedPrice,FishMarketPrices.State market){
        if(!liveFishPrices||!market.hasSnapshot())return prices.inIgm(item,savedPrice);
        var quote=market.quotes().get(item);
        return quote==null?0:quote.pieceIgm();
    }
    private static final int[] HIGHLIGHT_COLORS={0xE5254A,0x0078D7,0x89BBA0,0xC0C8D0};
    private static final String[] HIGHLIGHT_NAMES={"Crimson","Blue","Sage","White"};
    public int highlightColor(){return ((int)(highlightOpacity*255)<<24)|HIGHLIGHT_COLORS[Math.clamp(highlight,0,3)];}
    private static double readGain(JsonObject json,String key){
        if(!json.has(key))return 1.9;
        double value=json.get(key).getAsDouble();return Double.isFinite(value)?Math.clamp(value,0,3):1.9;
    }
    public String highlightName(){return HIGHLIGHT_NAMES[Math.clamp(highlight,0,3)];}
    public void cycleHighlight(){highlight=(Math.clamp(highlight,0,3)+1)%HIGHLIGHT_COLORS.length;}
    private void readAlertSounds(JsonObject settings){
        if(settings.has("ahSoundType")&&settings.get("ahSoundType").isJsonPrimitive()){
            try{
                int old=settings.get("ahSoundType").getAsInt();
                if(old>=1&&old<=4)alertSounds.put(Cue.AUCTION,Cue.AUCTION.choices.get(3+old));
            }catch(NumberFormatException ignored){}
        }
        if(settings.has("alertSounds")&&settings.get("alertSounds").isJsonObject()){
            var saved=settings.getAsJsonObject("alertSounds");
            for(Cue cue:Cue.values()){
                if(!saved.has(cue.name())||!saved.get(cue.name()).isJsonPrimitive())continue;
                try{
                    Sample sample=Sample.valueOf(saved.get(cue.name()).getAsString());
                    if(cue.choices.contains(sample))alertSounds.put(cue,sample);
                }catch(IllegalArgumentException ignored){}
            }
        }
        if(settings.has("alertVolumes")&&settings.get("alertVolumes").isJsonObject()){
            var vols=settings.getAsJsonObject("alertVolumes");
            for(Cue cue:Cue.values()){
                if(!vols.has(cue.name())||!vols.get(cue.name()).isJsonPrimitive())continue;
                try{
                    float v=vols.get(cue.name()).getAsFloat();
                    if(Float.isFinite(v))alertVolumes.put(cue,Math.clamp(v,0f,3f));
                }catch(RuntimeException ignored){}
            }
        }
    }
    public List<EarningsHudStack.Row> earningsHudOrder(){return earningsHudOrder;}
    public void setEarningsHudOrder(List<EarningsHudStack.Row> order){earningsHudOrder=EarningsHudStack.normalizeOrder(order);}
    public void moveEarningsHudRow(EarningsHudStack.Row row,int delta){earningsHudOrder=EarningsHudStack.move(earningsHudOrder,row,delta);}
    public Sample audioChoice(Cue cue){return alertSounds.getOrDefault(cue,cue.choices.getFirst());}
    void selectAudio(Cue cue,Sample sample){
        if(cue.choices.contains(sample))alertSounds.put(cue,sample);
    }
    public float audioVolume(Cue cue){return alertVolumes.getOrDefault(cue,1.0f);}
    public void setAudioVolume(Cue cue,float volume){alertVolumes.put(cue,Math.clamp(volume,0f,3f));}
    public HudAnchor.Pin hudAnchor(String id){return id==null?null:hudAnchors.get(id);}
    public void setHudAnchor(String id,HudAnchor.Pin pin){
        if(id==null)return;
        if(pin==null)hudAnchors.remove(id);
        else hudAnchors.put(id,pin);
    }
    public void clearHudAnchor(String id){if(id!=null)hudAnchors.remove(id);}
    public void clearHudAnchors(){hudAnchors.clear();}
    boolean treasureInEvents(){return EventTileLayout.embeddedTreasure(eventHud,eventPreference(EventTileLayout.TREASURE).enabled());}
    EventHudPreference eventPreference(String id){return eventPreferences.getOrDefault(id,EventHudPreference.DEFAULT);}
    void setEventPreference(String id,EventHudPreference preference){
        if(!eventCatalog.containsKey(id))return;
        if(preference.equals(EventHudPreference.DEFAULT))eventPreferences.remove(id);else eventPreferences.put(id,preference);
    }
    boolean rememberEventIcon(String id,String item,String model){
        if(!eventCatalog.containsKey(id))return false;
        String oldItem=eventItems.put(id,item);
        String oldModel=model==null ? eventModels.remove(id) : eventModels.put(id,model);
        return !java.util.Objects.equals(oldItem,item)||!java.util.Objects.equals(oldModel,model);
    }
    String eventItem(String id){return eventItems.get(id);}
    String eventModel(String id){return eventModels.get(id);}
    boolean isOverviewPinned(String id){return overviewPins.contains(id);}
    void toggleOverviewPin(String id){if(OverviewPins.toggle(overviewPins,id))save();}
    public void save(){
        if(path==null)return;
        Path temp=null;try{
            var j = new JsonObject();
            for (Field field : SWITCHES) j.addProperty(field.getName(), field.getBoolean(this));
            j.add("lastMenuView",lastMenuView);
            j.add("overviewGrid", overviewGrid.write());
            j.add("overviewPins",OverviewPins.write(overviewPins));
            j.addProperty("overviewPinsVersion",1);
            j.addProperty("voiceHudX",voiceHudX);j.addProperty("voiceHudY",voiceHudY);
            j.addProperty("startupServer",startupServer);
            j.addProperty("coconutSoundThreshold",coconutSoundThreshold);
            j.addProperty("xpHudX",xpHudX);j.addProperty("xpHudY",xpHudY);
            j.addProperty("goldShardPrice",goldShardPrice);
            j.addProperty("voteKeyPrice",voteKeyPrice);
            j.addProperty("realmMoneyPerMillionCrops",realmMoneyPerMillionCrops);
            j.addProperty("codPrice",codPrice);j.addProperty("salmonPrice",salmonPrice);
            j.addProperty("pufferPrice",pufferPrice);j.addProperty("tropicalPrice",tropicalPrice);
            j.addProperty("fishSaleSource",fishSaleSource.name());
            var shop=new JsonObject();
            shopFishPrices.forEach((fish,amount)->shop.addProperty(fish.name(),amount));
            j.add("shopFishPrices",shop);
            var quotes=new JsonObject();
            shopFishQuotes.forEach((fish,quote)->quotes.add(fish.name(),quote.toJson()));
            j.add("shopFishQuotes",quotes);
            j.addProperty("lastDailyFishShopRefresh",lastDailyFishShopRefresh);
            j.addProperty("lastFishShopCheck",lastFishShopCheck);
            j.add("sharedPrices",sharedPriceBaseline);
            j.add("priceSettings",prices.toJson());
            var bonuses=new JsonObject();
            for(var bonus:SellBonus.values())bonuses.addProperty(bonus.name(),haulSellBonusEnabled(bonus));
            j.add("haulSellBonuses",bonuses);
            j.addProperty("cropHarvestHudX",cropHarvestHudX);
            j.addProperty("cropHarvestHudY",cropHarvestHudY);
            j.addProperty("fishHudX",fishHudX);j.addProperty("fishHudY",fishHudY);
            j.addProperty("catchPopupHud",catchPopupHud);
            j.addProperty("catchPopupStyle",catchPopupStyle.name());
            j.addProperty("catchPopupPosition",catchPopupPosition.name());
            j.addProperty("catchPopupHudX",catchPopupHudX);j.addProperty("catchPopupHudY",catchPopupHudY);
            var orderArr=new JsonArray();
            for(var row:earningsHudOrder)orderArr.add(row.name());
            j.add("earningsHudOrder",orderArr);
            j.addProperty("earningsHudStyle",earningsHudStyle.name());
            j.addProperty("earningsHudSize",earningsHudSize);
            j.addProperty("haulOverlayStyle",haulOverlayStyle.name());
            j.addProperty("treasureHudStyle",treasureHudStyle.name());
            j.addProperty("eventHudStyle",eventHudStyle.name());
            j.addProperty("hudGridMode",hudGridMode.name());
            j.addProperty("eventHudX",eventHudX);j.addProperty("eventHudY",eventHudY);j.addProperty("eventHudScale",eventHudScale);
            var events=new JsonObject();
            eventCatalog.forEach((id,label)->{
                var e=new JsonObject();e.addProperty("name",label);eventPreference(id).write(e);
                if(eventItems.containsKey(id))e.addProperty("item",eventItems.get(id));
                if(eventModels.containsKey(id))e.addProperty("model",eventModels.get(id));
                events.add(id,e);
            });
            j.add("eventCatalog",events);
            j.addProperty("boosterHudStyle",boosterHudStyle.name());
            j.addProperty("ahSoundVolume",ahSoundVolume);
            var sounds=new JsonObject();
            alertSounds.forEach((cue,sample)->sounds.addProperty(cue.name(),sample.name()));
            j.add("alertSounds",sounds);
            j.addProperty("readySoundGain",readySoundGain);j.addProperty("areaSoundGain",areaSoundGain);
            j.addProperty("snapSoundGain",snapSoundGain);j.addProperty("ahSoundGain",ahSoundGain);
            j.addProperty("blackoutOpacity",blackoutOpacity);
            j.addProperty("highlight",highlight);j.addProperty("highlightOpacity",highlightOpacity);
            j.addProperty("mcMmoX", mcMmoX);
            j.addProperty("mcMmoY", mcMmoY);
            mcMmoLengths.forEach((s,v) -> j.addProperty("mcMmo_" + s.name() + "_active", v));
            mcMmoCooldowns.forEach((s,v) -> j.addProperty("mcMmo_" + s.name() + "_cooldown", v));
            j.addProperty("runeCooldownHudStyle",runeCooldownHudStyle.name());
            j.addProperty("runeCooldownHudX",runeCooldownHudX);
            j.addProperty("runeCooldownHudY",runeCooldownHudY);
            j.addProperty("runeCooldownHudSize",runeCooldownHudSize);
            j.addProperty("boneLeggingsHudX",boneLeggingsHudX);
            j.addProperty("boneLeggingsHudY",boneLeggingsHudY);
            j.addProperty("boneLeggingsHudStyle",boneLeggingsHudStyle);
            j.addProperty("treasureDetailsSeconds",treasureDetailsSeconds);j.addProperty("treasureScale",treasureScale);
            j.addProperty("treasureHudX",treasureHudX);j.addProperty("treasureHudY",treasureHudY);
            j.addProperty("chefTimerSeconds",chefTimerSeconds);
            j.addProperty("chefHudStyle",chefHudStyle.name());
            j.addProperty("chefDisplayMode",chefDisplayMode.name());
            j.addProperty("chefHudScale",chefHudScale);
            var vols=new JsonObject();
            alertVolumes.forEach((cue,v)->vols.addProperty(cue.name(),v));
            j.add("alertVolumes",vols);
            j.addProperty("chefHudX",chefHudX);j.addProperty("chefHudY",chefHudY);
            j.addProperty("ahPriceNeutralRange",ahPriceNeutralRange);
            j.addProperty("bankThreshold",bankThreshold);
            j.addProperty("bankHudStyle",bankHudStyle.name());
            j.addProperty("bankHudScale",bankHudScale);
            j.addProperty("toggleCrouchChord",toggleCrouchChord==null?"":toggleCrouchChord);
            j.addProperty("toggleSprintChord",toggleSprintChord==null?"":toggleSprintChord);
            j.addProperty("toggleAttackChord",toggleAttackChord==null?"":toggleAttackChord);
            j.addProperty("toggleUseChord",toggleUseChord==null?"":toggleUseChord);
            if(!hudAnchors.isEmpty()){
                var anchors=new JsonObject();
                hudAnchors.forEach((id,pin)->anchors.add(id,pin.toJson()));
                j.add("hudAnchors",anchors);
            }
            String json=GSON.toJson(j)+"\n";
            if(json.equals(lastSavedJson)&&Files.exists(path))return;
            Files.createDirectories(path.getParent());temp=Files.createTempFile(path.getParent(),"toolkit-",".tmp");
            Files.writeString(temp,json);
            try{Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING);}
            lastSavedJson=json;
        }catch(Exception e){System.err.println("[SkyblockToolkit] Settings could not be saved: "+e.getMessage());}
        finally{if(temp!=null)try{Files.deleteIfExists(temp);}catch(Exception ignored){}}
    }
}
