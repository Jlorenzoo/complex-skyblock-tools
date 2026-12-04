package com.fishingpings;
import com.google.gson.*;
import com.skyblocktoolkit.ToolkitConfig;
import com.skyblocktoolkit.PriceSettings.Item;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
public final class FishingConfig {
    public boolean depthEnabled=true,warningEnabled=true,snapEnabled=true;
    public float volume=0.18f;
    public static final float MAX_BITE_SOUND_VOLUME=9f;
    public float biteSoundVolume=2f;
    public enum BiteSound {
        BOBBER_DIP("Bobber dip"), WATER_STRIKE("Water strike"),
        DOUBLE_KNOCK("Double knock"), MUTED_SPLASH("Muted splash"), HOLLOW_PLOP("Hollow plop"), WOODEN_TAP("Wooden tap"),
        PEBBLE("Pebble splash"), RIPPLE("Ripple tick"), CORK("Cork pop"),
        SHORT_SPLASH("Short splash"), VANILLA_SPLASH("Vanilla splash"), WATER_DROP("Water drop");

        public final String label;
        BiteSound(String label){this.label=label;}
        public BiteSound next(){
            var choices=values();
            return choices[(ordinal()+1)%choices.length];
        }
    }
    public BiteSound biteSound=BiteSound.PEBBLE;
    public boolean oniEnergyAlert=true;
    public double target=30;
    public int earningsWindow=60;
    public double averageFishPrice(){
        return FishingEarnings.weightedPrice(oniPrice(OniEarnings.Reward.COD),oniPrice(OniEarnings.Reward.SALMON),
                oniPrice(OniEarnings.Reward.PUFFERFISH),oniPrice(OniEarnings.Reward.TROPICAL_FISH));
    }
    public boolean hasPrices(){return averageFishPrice()>0;}
    public boolean hasOniPrices(){
        var toolkit=ToolkitConfig.get();
        return hasPrices()||toolkit.goldShardIgm()>0||toolkit.voteKeyIgm()>0;
    }
    double oniPrice(OniEarnings.Reward reward){
        var toolkit=ToolkitConfig.get();
        return switch(reward){
            case COD -> toolkit.fishIgm(Item.COD,toolkit.codPrice);
            case SALMON -> toolkit.fishIgm(Item.SALMON,toolkit.salmonPrice);
            case PUFFERFISH -> toolkit.fishIgm(Item.PUFFERFISH,toolkit.pufferPrice);
            case TROPICAL_FISH -> toolkit.fishIgm(Item.TROPICAL_FISH,toolkit.tropicalPrice);
            case GOLD_SHARD -> toolkit.goldShardIgm();
            case VOTE_KEY -> toolkit.voteKeyIgm();
        };
    }
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private final Path path=FabricLoader.getInstance().getConfigDir().resolve("fishingpings.json");
    private JsonObject originalSettings = new JsonObject();
    private String lastSavedJson;
    public FishingConfig(){
        if(Files.exists(path))try{
            var json=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            originalSettings=json;
            if(json.has("depthEnabled"))depthEnabled=json.get("depthEnabled").getAsBoolean();
            if(json.has("snapEnabled"))snapEnabled=json.get("snapEnabled").getAsBoolean();
            if(json.has("warningEnabled"))warningEnabled=json.get("warningEnabled").getAsBoolean();
            if(json.has("volume")){float v=json.get("volume").getAsFloat();if(Float.isFinite(v))volume=Math.clamp(v,0,3);}
            if(json.has("biteSoundVolume")){
                float value=json.get("biteSoundVolume").getAsFloat();
                if(Float.isFinite(value))biteSoundVolume=Math.clamp(value,0,MAX_BITE_SOUND_VOLUME);
            }
            if(json.has("oniEnergyAlert"))oniEnergyAlert=json.get("oniEnergyAlert").getAsBoolean();
            if(json.has("lowBitePing")&&!json.get("lowBitePing").getAsBoolean())biteSound=BiteSound.VANILLA_SPLASH;
            if(json.has("biteSound")&&json.get("biteSound").isJsonPrimitive()){
                String choice=json.get("biteSound").getAsString();
                try{biteSound=choice.equals("LOW_PING")?BiteSound.WATER_DROP:BiteSound.valueOf(choice);}
                catch(IllegalArgumentException ignored){}
            }
            if(json.has("earningsWindow"))earningsWindow=json.get("earningsWindow").getAsInt()==300?300:60;
            if(json.has("target")){double v=json.get("target").getAsDouble();if(Double.isFinite(v))target=Math.clamp(v,1,1000);}
        }catch(Exception e){System.err.println("[FishingPings] Could not load settings: "+e.getMessage());}
    }
    public void save(){
        Path temporary=null;
        try{
            // Keep old price keys available until the toolkit settings have been saved.
            var json=originalSettings.deepCopy();json.addProperty("depthEnabled",depthEnabled);json.addProperty("warningEnabled",warningEnabled);json.addProperty("snapEnabled",snapEnabled);json.addProperty("volume",volume);json.addProperty("target",target);json.addProperty("earningsWindow",earningsWindow);
            json.addProperty("biteSoundVolume",biteSoundVolume);
            json.addProperty("biteSound",biteSound.name());
            json.addProperty("oniEnergyAlert",oniEnergyAlert);
            String out=GSON.toJson(json)+"\n";
            if(out.equals(lastSavedJson)&&Files.exists(path))return;
            Files.createDirectories(path.getParent());temporary=Files.createTempFile(path.getParent(),"fishingpings-",".tmp");
            Files.writeString(temporary,out);
            try{Files.move(temporary,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}
            lastSavedJson=out;
        }catch(Exception e){System.err.println("[FishingPings] Could not save settings: "+e.getMessage());}
        finally{if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(Exception ignored){}}
    }
}
