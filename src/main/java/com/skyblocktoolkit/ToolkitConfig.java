package com.skyblocktoolkit;
import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import com.moneybooster.EarningsHudStack;
import com.skyblocktoolkit.CurrentHaul.SellBonus;
import com.skyblocktoolkit.ToolkitAudio.Cue;
import com.skyblocktoolkit.ToolkitAudio.Sample;
public final class ToolkitConfig {
    private static final ToolkitConfig INSTANCE=new ToolkitConfig();
    public boolean boosterHud=true,chatEnabled=true,wordSelect=true;
    public boolean xpBoosterHud=true,boosterReminder=false,boosterExpiringAlert=true,expiringFlash=false;
    public boolean lightMode=false;
    public boolean voiceMusicHud=false;
    public int voiceHudX=12,voiceHudY=110;
    public String startupServer=""; // Optional profile-specific auto-join; empty keeps the title screen.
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
    boolean useLiveShopPrices;
    boolean dailyFishShopRefresh;
    long lastDailyFishShopRefresh;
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
    public final PriceSettings prices = new PriceSettings();
    private final EnumSet<SellBonus> haulSellBonuses = EnumSet.of(SellBonus.BOOSTER, SellBonus.MISSION, SellBonus.PHARAOH);
    public int cropHarvestHudX=12,cropHarvestHudY=90;
    public boolean fishEarningsHud=com.moneybooster.ModConfig.getInstance().isAverageEnabled(),rateTestHud=true;
    public boolean clearHarvest=true;
    public int fishHudX=12,fishHudY=58;
    private List<EarningsHudStack.Row> earningsHudOrder=EarningsHudStack.DEFAULT_ORDER;
    public EarningsHud.Style earningsHudStyle=EarningsHud.Style.CLEAN;
    public boolean earningsShowIcons=true;
    public int earningsHudSize=EarningsHud.DEFAULT_SIZE;
    public ChestHaul.Style haulOverlayStyle=ChestHaul.Style.CARD;
    public boolean haulOverlayShowIcons=true;
    public TreasureChestTracker.Style treasureHudStyle=TreasureChestTracker.Style.CARD;
    public boolean treasureShowIcons=true;
    public BoosterTimerHud.Style boosterHudStyle=BoosterTimerHud.Style.CARD;
    public boolean boosterShowIcons=true;
    public boolean ahSoundEnabled=true;
    private final EnumMap<Cue,Sample> alertSounds=new EnumMap<>(Cue.class);
    public double ahSoundVolume=1.0;
    public double readySoundGain=1.9,areaSoundGain=1.9,snapSoundGain=1.9,ahSoundGain=1.9;
    public double blackoutOpacity=1.0;
    public boolean blackoutHint=true;
    public boolean blackoutChatOverlay=false;
    public int highlight=0;
    public double highlightOpacity=.39;
    public boolean boneLeggingsSpeedAlert=true;
    public boolean soulmateCooldownSound,shuffleDeckCooldownSound,otherSeasonalCooldownSounds;
    RuneCooldownHud.Style runeCooldownHudStyle=RuneCooldownHud.Style.SERVER;
    boolean runeCooldownHudVisible=true;
    boolean runeCooldownShowIcons=true;
    int runeCooldownHudX=RuneCooldownHud.DEFAULT_X,runeCooldownHudY=RuneCooldownHud.DEFAULT_Y;
    int runeCooldownHudSize=RuneCooldownHud.DEFAULT_SIZE;
    public boolean boneLeggingsHud=true,boneLeggingsAlwaysVisible=false;
    public int boneLeggingsHudX=-1,boneLeggingsHudY=12;
    public int boneLeggingsHudStyle=0; // 0=Leggings & effect badge, 1=Icon & Mode, 2=Effect badge only, 3=Mode only
    public boolean boneLeggingsBackground=false;
    public boolean treasureChestHud=false,treasureLastThirtySeconds=false,treasureShowChests=true,treasureInferOpens=true,treasureBackground=true;
    public int treasureDetailsSeconds=120,treasureHudX=-1,treasureHudY=48;
    public double treasureScale=1;
    public boolean fullBright=false;
    public boolean showStatusEffects=true;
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
            if(j.has("boosterHud"))boosterHud=j.get("boosterHud").getAsBoolean();
            xpBoosterHud=j.has("xpBoosterHud")?j.get("xpBoosterHud").getAsBoolean():boosterHud;
            if(j.has("boosterReminder"))boosterReminder=j.get("boosterReminder").getAsBoolean();
            if(j.has("boosterExpiringAlert"))boosterExpiringAlert=j.get("boosterExpiringAlert").getAsBoolean();
            if(j.has("expiringFlash"))expiringFlash=j.get("expiringFlash").getAsBoolean();
            if(j.has("lightMode"))lightMode=j.get("lightMode").getAsBoolean();
            if(j.get("lastMenuView") instanceof JsonObject view)lastMenuView=view;
            if(j.has("voiceMusicHud"))voiceMusicHud=j.get("voiceMusicHud").getAsBoolean();
            if(j.has("voiceHudX"))voiceHudX=Math.clamp(j.get("voiceHudX").getAsInt(),4,10000);
            if(j.has("voiceHudY"))voiceHudY=Math.clamp(j.get("voiceHudY").getAsInt(),4,10000);
            if(j.has("coconutSoundEnabled"))coconutSoundEnabled=j.get("coconutSoundEnabled").getAsBoolean();
            if(j.has("coconutVisualAlert"))coconutVisualAlert=j.get("coconutVisualAlert").getAsBoolean();
            if(j.has("coconutFlash"))coconutFlash=j.get("coconutFlash").getAsBoolean();
            if(j.has("moneyVisualAlert"))moneyVisualAlert=j.get("moneyVisualAlert").getAsBoolean();
            if(j.has("xpVisualAlert"))xpVisualAlert=j.get("xpVisualAlert").getAsBoolean();
            if(j.has("coconutSoundThreshold"))coconutSoundThreshold=Math.clamp(j.get("coconutSoundThreshold").getAsInt(),0,100000);
            if(j.has("xpEarningsHud"))xpEarningsHud=j.get("xpEarningsHud").getAsBoolean();
            if(j.has("xpIncludesBoosters"))xpIncludesBoosters=j.get("xpIncludesBoosters").getAsBoolean();
            if(j.has("rateTestXp"))rateTestXp=j.get("rateTestXp").getAsBoolean();
            if(j.has("xpHudX"))xpHudX=Math.clamp(j.get("xpHudX").getAsInt(),0,10000);
            if(j.has("xpHudY"))xpHudY=Math.clamp(j.get("xpHudY").getAsInt(),0,10000);
            if(j.has("cropEarningsHud"))cropEarningsHud=j.get("cropEarningsHud").getAsBoolean();
            if(j.has("includeGoldShards"))includeGoldShards=j.get("includeGoldShards").getAsBoolean();
            if(j.has("includeVoteKeys"))includeVoteKeys=j.get("includeVoteKeys").getAsBoolean();
            if(j.has("realmCropIncome"))realmCropIncome=j.get("realmCropIncome").getAsBoolean();
            goldShardPrice=readPrice(j,"goldShardPrice");
            sharedPricesSaved=j.has("voteKeyPrice");
            voteKeyPrice=readPrice(j,"voteKeyPrice");
            realmMoneyPerMillionCrops=readPrice(j,"realmMoneyPerMillionCrops");
            prices.load(j);
            fishPricesSaved=j.has("codPrice");
            readFishPrices(j);
            if(j.get("liveFishPrices") instanceof JsonPrimitive live&&live.isBoolean())liveFishPrices=live.getAsBoolean();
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
            if(j.get("useLiveShopPrices") instanceof JsonPrimitive live&&live.isBoolean())useLiveShopPrices=live.getAsBoolean();
            if(j.get("dailyFishShopRefresh") instanceof JsonPrimitive daily&&daily.isBoolean())dailyFishShopRefresh=daily.getAsBoolean();
            if(j.get("lastDailyFishShopRefresh") instanceof JsonPrimitive last&&last.isNumber())lastDailyFishShopRefresh=Math.max(0,last.getAsLong());
            if(j.get("sharedPrices") instanceof JsonObject shared)sharedPriceBaseline=shared;
            if(j.get("haulSellBonuses") instanceof JsonObject bonuses){
                for(var bonus:SellBonus.values()){
                    if(bonuses.get(bonus.name()) instanceof JsonPrimitive enabled&&enabled.isBoolean())
                        setHaulSellBonus(bonus,enabled.getAsBoolean());
                }
            }
            if(j.has("cropHarvestHud"))cropHarvestHud=j.get("cropHarvestHud").getAsBoolean();
            if(j.has("cropHarvestHudX"))cropHarvestHudX=Math.clamp(j.get("cropHarvestHudX").getAsInt(),0,10000);
            if(j.has("cropHarvestHudY"))cropHarvestHudY=Math.clamp(j.get("cropHarvestHudY").getAsInt(),0,10000);
            if(j.has("fishEarningsHud"))fishEarningsHud=j.get("fishEarningsHud").getAsBoolean();
            if(j.has("rateTestHud"))rateTestHud=j.get("rateTestHud").getAsBoolean();
            if(j.has("clearHarvest"))clearHarvest=j.get("clearHarvest").getAsBoolean();
            if(j.has("fishHudX"))fishHudX=Math.clamp(j.get("fishHudX").getAsInt(),0,10000);
            if(j.has("fishHudY"))fishHudY=Math.clamp(j.get("fishHudY").getAsInt(),0,10000);
            if(j.get("earningsHudOrder") instanceof JsonArray orderArr){
                var names=new ArrayList<String>(orderArr.size());
                for(var el:orderArr)if(el.isJsonPrimitive()&&el.getAsJsonPrimitive().isString())names.add(el.getAsString());
                earningsHudOrder=EarningsHudStack.parseOrder(names);
            }
            if(j.has("earningsHudStyle"))earningsHudStyle=EarningsHud.Style.fromConfig(j.get("earningsHudStyle").getAsString());
            if(j.has("earningsShowIcons"))earningsShowIcons=j.get("earningsShowIcons").getAsBoolean();
            if(j.has("earningsHudSize"))earningsHudSize=EarningsHud.clampSize(j.get("earningsHudSize").getAsInt());
            if(j.has("haulOverlayStyle"))haulOverlayStyle=ChestHaul.Style.fromConfig(j.get("haulOverlayStyle").getAsString());
            if(j.has("haulOverlayShowIcons"))haulOverlayShowIcons=j.get("haulOverlayShowIcons").getAsBoolean();
            if(j.has("treasureHudStyle"))treasureHudStyle=TreasureChestTracker.Style.fromConfig(j.get("treasureHudStyle").getAsString());
            if(j.has("treasureShowIcons"))treasureShowIcons=j.get("treasureShowIcons").getAsBoolean();
            if(j.has("boosterHudStyle"))boosterHudStyle=BoosterTimerHud.Style.fromConfig(j.get("boosterHudStyle").getAsString());
            if(j.has("boosterShowIcons"))boosterShowIcons=j.get("boosterShowIcons").getAsBoolean();
            if(j.has("chatEnabled"))chatEnabled=j.get("chatEnabled").getAsBoolean();
            if(j.has("wordSelect"))wordSelect=j.get("wordSelect").getAsBoolean();
            if(j.has("ahSoundEnabled"))ahSoundEnabled=j.get("ahSoundEnabled").getAsBoolean();
            readAlertSounds(j);
            if(j.has("ahSoundVolume")){double v=j.get("ahSoundVolume").getAsDouble();if(Double.isFinite(v))ahSoundVolume=Math.clamp(v,0.0,1.0);}
            readySoundGain=readGain(j,"readySoundGain");areaSoundGain=readGain(j,"areaSoundGain");
            snapSoundGain=readGain(j,"snapSoundGain");ahSoundGain=readGain(j,"ahSoundGain");
            if(j.has("blackoutOpacity")){double v=j.get("blackoutOpacity").getAsDouble();if(Double.isFinite(v))blackoutOpacity=Math.clamp(v,0.0,1.0);}
            if(j.has("blackoutHint"))blackoutHint=j.get("blackoutHint").getAsBoolean();
            if(j.has("blackoutChatOverlay"))blackoutChatOverlay=j.get("blackoutChatOverlay").getAsBoolean();
            if(j.has("highlight"))highlight=Math.clamp(j.get("highlight").getAsInt(),0,3);
            if(j.has("highlightOpacity")){double v=j.get("highlightOpacity").getAsDouble();if(Double.isFinite(v))highlightOpacity=Math.clamp(v,.1,.8);}
            if(j.has("boneLeggingsSpeedAlert"))boneLeggingsSpeedAlert=j.get("boneLeggingsSpeedAlert").getAsBoolean();
            if(j.has("soulmateCooldownSound"))soulmateCooldownSound=j.get("soulmateCooldownSound").getAsBoolean();
            if(j.has("shuffleDeckCooldownSound"))shuffleDeckCooldownSound=j.get("shuffleDeckCooldownSound").getAsBoolean();
            if(j.has("otherSeasonalCooldownSounds"))otherSeasonalCooldownSounds=j.get("otherSeasonalCooldownSounds").getAsBoolean();
            if(j.has("runeCooldownHudStyle")){
                String style=j.get("runeCooldownHudStyle").getAsString();
                runeCooldownHudStyle=RuneCooldownHud.Style.fromConfig(style);
                runeCooldownHudVisible=!"HIDDEN".equals(style);
            }
            if(j.has("runeCooldownHudVisible"))runeCooldownHudVisible=j.get("runeCooldownHudVisible").getAsBoolean();
            if(j.has("runeCooldownShowIcons"))runeCooldownShowIcons=j.get("runeCooldownShowIcons").getAsBoolean();
            if(j.has("runeCooldownHudX"))runeCooldownHudX=Math.clamp(j.get("runeCooldownHudX").getAsInt(),2,10000);
            if(j.has("runeCooldownHudY"))runeCooldownHudY=Math.clamp(j.get("runeCooldownHudY").getAsInt(),2,10000);
            if(j.has("runeCooldownHudSize"))runeCooldownHudSize=RuneCooldownHud.clampSize(j.get("runeCooldownHudSize").getAsInt());
            if(j.has("boneLeggingsHud"))boneLeggingsHud=j.get("boneLeggingsHud").getAsBoolean();
            if(j.has("boneLeggingsAlwaysVisible"))boneLeggingsAlwaysVisible=j.get("boneLeggingsAlwaysVisible").getAsBoolean();
            if(j.has("boneLeggingsHudX"))boneLeggingsHudX=Math.clamp(j.get("boneLeggingsHudX").getAsInt(),-1,10000);
            if(j.has("boneLeggingsHudY"))boneLeggingsHudY=Math.clamp(j.get("boneLeggingsHudY").getAsInt(),0,10000);
            if(j.has("boneLeggingsHudStyle"))boneLeggingsHudStyle=Math.clamp(j.get("boneLeggingsHudStyle").getAsInt(),0,3);
            if(j.has("boneLeggingsBackground"))boneLeggingsBackground=j.get("boneLeggingsBackground").getAsBoolean();
            if(j.has("treasureChestHud"))treasureChestHud=j.get("treasureChestHud").getAsBoolean();
            if(j.has("treasureLastThirtySeconds"))treasureLastThirtySeconds=j.get("treasureLastThirtySeconds").getAsBoolean();
            if(j.has("treasureShowChests"))treasureShowChests=j.get("treasureShowChests").getAsBoolean();
            if(j.has("treasureInferOpens"))treasureInferOpens=j.get("treasureInferOpens").getAsBoolean();
            if(j.has("treasureBackground"))treasureBackground=j.get("treasureBackground").getAsBoolean();
            if(j.has("treasureDetailsSeconds"))treasureDetailsSeconds=Math.clamp(j.get("treasureDetailsSeconds").getAsInt(),30,300);
            if(j.has("treasureHudX"))treasureHudX=Math.clamp(j.get("treasureHudX").getAsInt(),-1,10000);
            if(j.has("treasureHudY"))treasureHudY=Math.clamp(j.get("treasureHudY").getAsInt(),0,10000);
            if(j.has("treasureScale")){double v=j.get("treasureScale").getAsDouble();if(Double.isFinite(v))treasureScale=Math.clamp(v,.6,1.5);}
            if(j.has("fullBright"))fullBright=j.get("fullBright").getAsBoolean();
            if(j.has("showStatusEffects"))showStatusEffects=j.get("showStatusEffects").getAsBoolean();
            if(j.has("startupServer")&&!j.get("startupServer").isJsonNull())startupServer=j.get("startupServer").getAsString().trim();
            if(j.has("startupServerPacks"))startupServerPacks=j.get("startupServerPacks").getAsBoolean();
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
        if(!settings.has("alertSounds")||!settings.get("alertSounds").isJsonObject())return;
        var saved=settings.getAsJsonObject("alertSounds");
        for(Cue cue:Cue.values()){
            if(!saved.has(cue.name())||!saved.get(cue.name()).isJsonPrimitive())continue;
            try{
                Sample sample=Sample.valueOf(saved.get(cue.name()).getAsString());
                if(cue.choices.contains(sample))alertSounds.put(cue,sample);
            }catch(IllegalArgumentException ignored){}
        }
    }
    public List<EarningsHudStack.Row> earningsHudOrder(){return earningsHudOrder;}
    public void setEarningsHudOrder(List<EarningsHudStack.Row> order){earningsHudOrder=EarningsHudStack.normalizeOrder(order);}
    public void moveEarningsHudRow(EarningsHudStack.Row row,int delta){earningsHudOrder=EarningsHudStack.move(earningsHudOrder,row,delta);}
    public Sample audioChoice(Cue cue){return alertSounds.getOrDefault(cue,cue.choices.getFirst());}
    void selectAudio(Cue cue,Sample sample){
        if(cue.choices.contains(sample))alertSounds.put(cue,sample);
    }
    public void save(){
        if(path==null)return;
        Path temp=null;try{
            var j=new JsonObject();j.addProperty("boosterHud",boosterHud);j.addProperty("chatEnabled",chatEnabled);j.addProperty("wordSelect",wordSelect);
            j.addProperty("xpBoosterHud",xpBoosterHud);j.addProperty("boosterReminder",boosterReminder);
            j.addProperty("boosterExpiringAlert",boosterExpiringAlert);
            j.addProperty("expiringFlash",expiringFlash);
            j.addProperty("lightMode",lightMode);
            j.add("lastMenuView",lastMenuView);
            j.addProperty("voiceMusicHud",voiceMusicHud);j.addProperty("voiceHudX",voiceHudX);j.addProperty("voiceHudY",voiceHudY);
            j.addProperty("startupServer",startupServer);j.addProperty("startupServerPacks",startupServerPacks);
            j.addProperty("coconutSoundEnabled",coconutSoundEnabled);j.addProperty("coconutVisualAlert",coconutVisualAlert);
            j.addProperty("coconutFlash",coconutFlash);
            j.addProperty("moneyVisualAlert",moneyVisualAlert);j.addProperty("xpVisualAlert",xpVisualAlert);
            j.addProperty("coconutSoundThreshold",coconutSoundThreshold);
            j.addProperty("xpEarningsHud",xpEarningsHud);j.addProperty("xpIncludesBoosters",xpIncludesBoosters);
            j.addProperty("rateTestXp",rateTestXp);j.addProperty("xpHudX",xpHudX);j.addProperty("xpHudY",xpHudY);
            j.addProperty("cropEarningsHud",cropEarningsHud);
            j.addProperty("cropHarvestHud",cropHarvestHud);
            j.addProperty("includeGoldShards",includeGoldShards);j.addProperty("includeVoteKeys",includeVoteKeys);j.addProperty("realmCropIncome",realmCropIncome);j.addProperty("goldShardPrice",goldShardPrice);
            j.addProperty("voteKeyPrice",voteKeyPrice);
            j.addProperty("realmMoneyPerMillionCrops",realmMoneyPerMillionCrops);
            j.addProperty("codPrice",codPrice);j.addProperty("salmonPrice",salmonPrice);
            j.addProperty("pufferPrice",pufferPrice);j.addProperty("tropicalPrice",tropicalPrice);
            j.addProperty("liveFishPrices",liveFishPrices);
            j.addProperty("fishSaleSource",fishSaleSource.name());
            var shop=new JsonObject();
            shopFishPrices.forEach((fish,amount)->shop.addProperty(fish.name(),amount));
            j.add("shopFishPrices",shop);
            var quotes=new JsonObject();
            shopFishQuotes.forEach((fish,quote)->quotes.add(fish.name(),quote.toJson()));
            j.add("shopFishQuotes",quotes);
            j.addProperty("useLiveShopPrices",useLiveShopPrices);
            j.addProperty("dailyFishShopRefresh",dailyFishShopRefresh);
            j.addProperty("lastDailyFishShopRefresh",lastDailyFishShopRefresh);
            j.add("sharedPrices",sharedPriceBaseline);
            j.add("priceSettings",prices.toJson());
            var bonuses=new JsonObject();
            for(var bonus:SellBonus.values())bonuses.addProperty(bonus.name(),haulSellBonusEnabled(bonus));
            j.add("haulSellBonuses",bonuses);
            j.addProperty("cropHarvestHudX",cropHarvestHudX);
            j.addProperty("cropHarvestHudY",cropHarvestHudY);
            j.addProperty("fishEarningsHud",fishEarningsHud);j.addProperty("rateTestHud",rateTestHud);
            j.addProperty("clearHarvest",clearHarvest);
            j.addProperty("fishHudX",fishHudX);j.addProperty("fishHudY",fishHudY);
            var orderArr=new JsonArray();
            for(var row:earningsHudOrder)orderArr.add(row.name());
            j.add("earningsHudOrder",orderArr);
            j.addProperty("earningsHudStyle",earningsHudStyle.name());
            j.addProperty("earningsShowIcons",earningsShowIcons);
            j.addProperty("earningsHudSize",earningsHudSize);
            j.addProperty("haulOverlayStyle",haulOverlayStyle.name());
            j.addProperty("haulOverlayShowIcons",haulOverlayShowIcons);
            j.addProperty("treasureHudStyle",treasureHudStyle.name());
            j.addProperty("treasureShowIcons",treasureShowIcons);
            j.addProperty("boosterHudStyle",boosterHudStyle.name());
            j.addProperty("boosterShowIcons",boosterShowIcons);
            j.addProperty("ahSoundEnabled",ahSoundEnabled);j.addProperty("ahSoundVolume",ahSoundVolume);
            var sounds=new JsonObject();
            alertSounds.forEach((cue,sample)->sounds.addProperty(cue.name(),sample.name()));
            j.add("alertSounds",sounds);
            j.addProperty("readySoundGain",readySoundGain);j.addProperty("areaSoundGain",areaSoundGain);
            j.addProperty("snapSoundGain",snapSoundGain);j.addProperty("ahSoundGain",ahSoundGain);
            j.addProperty("blackoutOpacity",blackoutOpacity);
            j.addProperty("blackoutHint",blackoutHint);
            j.addProperty("blackoutChatOverlay",blackoutChatOverlay);
            j.addProperty("highlight",highlight);j.addProperty("highlightOpacity",highlightOpacity);
            j.addProperty("boneLeggingsSpeedAlert",boneLeggingsSpeedAlert);
            j.addProperty("soulmateCooldownSound",soulmateCooldownSound);
            j.addProperty("shuffleDeckCooldownSound",shuffleDeckCooldownSound);
            j.addProperty("otherSeasonalCooldownSounds",otherSeasonalCooldownSounds);
            j.addProperty("runeCooldownHudStyle",runeCooldownHudStyle.name());
            j.addProperty("runeCooldownHudVisible",runeCooldownHudVisible);
            j.addProperty("runeCooldownShowIcons",runeCooldownShowIcons);
            j.addProperty("runeCooldownHudX",runeCooldownHudX);
            j.addProperty("runeCooldownHudY",runeCooldownHudY);
            j.addProperty("runeCooldownHudSize",runeCooldownHudSize);
            j.addProperty("boneLeggingsHud",boneLeggingsHud);
            j.addProperty("boneLeggingsAlwaysVisible",boneLeggingsAlwaysVisible);
            j.addProperty("boneLeggingsHudX",boneLeggingsHudX);
            j.addProperty("boneLeggingsHudY",boneLeggingsHudY);
            j.addProperty("boneLeggingsHudStyle",boneLeggingsHudStyle);
            j.addProperty("boneLeggingsBackground",boneLeggingsBackground);
            j.addProperty("treasureLastThirtySeconds",treasureLastThirtySeconds);
            j.addProperty("treasureChestHud",treasureChestHud);j.addProperty("treasureShowChests",treasureShowChests);
            j.addProperty("treasureInferOpens",treasureInferOpens);j.addProperty("treasureBackground",treasureBackground);
            j.addProperty("treasureDetailsSeconds",treasureDetailsSeconds);j.addProperty("treasureScale",treasureScale);
            j.addProperty("treasureHudX",treasureHudX);j.addProperty("treasureHudY",treasureHudY);
            j.addProperty("fullBright",fullBright);
            j.addProperty("showStatusEffects",showStatusEffects);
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
