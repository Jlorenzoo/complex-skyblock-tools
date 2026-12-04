package com.skyblocktoolkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.item.*;
import java.util.*;

/** Read-only inventory sensing. Histories resume automatically across switches and restarts. */
public final class ItemStatsTracker {
    private static final ItemStatsHistory HISTORY=new ItemStatsHistory(FabricLoader.getInstance().getConfigDir().resolve("skyblocktoolkit-item-stats.json"));
    private static final ItemStatsAutomation AUTOMATION=new ItemStatsAutomation(HISTORY);
    private record CachedObs(String fingerprint,String physicalId,String name,String encoded){}
    private static final ItemStack[] CACHED_STACKS=new ItemStack[36];
    private static final CachedObs[] CACHED_OBS=new CachedObs[36];
    private static final Map<String,ItemStack> ICON_CACHE=new HashMap<>();
    private static long checkedAt;
    private static Object level;
    private ItemStatsTracker(){}
    public static ItemStatsHistory history(){return HISTORY;}
    public static String currentItem(){String id=AUTOMATION.currentHand();return id!=null&&HISTORY.hasData(id,null)?id:null;}
    public static ItemStatsLocation location(Minecraft mc){
        if(mc.level==null)return ItemStatsLocation.UNKNOWN;
        var scoreboard=mc.level.getScoreboard();var objective=scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if(objective==null)return ItemStatsLocation.UNKNOWN;
        var lines=new ArrayList<String>();
        for(var score:scoreboard.listPlayerScores(objective))if(!score.isHidden())
            lines.add(PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(score.owner()),score.ownerName()).getString());
        if(!lines.isEmpty())lines.add(objective.getDisplayName().getString());
        return ItemStatsLocation.sidebar(lines);
    }
    public static String message(){long count=HISTORY.earningSessions();return HISTORY.error().isEmpty()?(count==0?"Automatic tracking · waiting for earnings":"Automatically recording "+count+(count==1?" earning tool":" earning tools")):HISTORY.error();}
    public static String scope(){
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null)return "";
        String server=mc.getCurrentServer()!=null?mc.getCurrentServer().ip:mc.getSingleplayerServer()!=null?mc.getSingleplayerServer().getWorldData().getLevelName():"offline";
        return server.toLowerCase(Locale.ROOT)+"/"+mc.player.getUUID();
    }
    private static JsonElement encodeJson(Minecraft mc,ItemStack stack){
        if(mc==null||mc.level==null||stack.isEmpty())return null;
        return ItemStack.CODEC.encodeStart(mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE),stack.copyWithCount(1)).result().orElse(null);
    }
    public static String encode(ItemStack stack){
        var json=encodeJson(Minecraft.getInstance(),stack);
        return json==null?null:json.toString();
    }
    public static ItemStack icon(ItemStatsHistory.Profile p){
        if(p.icon==null)return ItemStack.EMPTY;
        var currentLevel=Minecraft.getInstance().level;
        String cacheKey=(currentLevel!=null?"1:":"0:")+p.icon;
        ItemStack cached=ICON_CACHE.get(cacheKey);
        if(cached!=null)return cached.copy();
        try{
            var ops=currentLevel==null?JsonOps.INSTANCE:currentLevel.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            ItemStack parsed=ItemStack.CODEC.parse(ops,JsonParser.parseString(p.icon)).result().orElse(ItemStack.EMPTY);
            if(!parsed.isEmpty()){
                if(ICON_CACHE.size()>128)ICON_CACHE.clear();
                ICON_CACHE.put(cacheKey,parsed);
            }
            return parsed.copy();
        }catch(Exception ignored){return ItemStack.EMPTY;}
    }
    public static boolean trackable(ItemStack stack){
        return !stack.isEmpty()&&(stack.is(ItemTags.HOES)||stack.is(ItemTags.PICKAXES)||stack.is(ItemTags.AXES)||stack.is(ItemTags.SHOVELS)||stack.is(ItemTags.SWORDS)||stack.getItem() instanceof FishingRodItem
            ||ItemStatsEligibility.tool(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
    }
    public static void tick(Minecraft mc){sample(mc,false,false);}
    private static void sample(Minecraft mc,boolean force,boolean reward){
        long now=System.currentTimeMillis();
        if(!force&&mc.level==level&&now-checkedAt<250){HISTORY.tick(now);return;}
        checkedAt=now;
        if(mc.level!=level){
            level=mc.level;
            Arrays.fill(CACHED_STACKS,null);
            Arrays.fill(CACHED_OBS,null);
            ICON_CACHE.clear();
        }
        var observations=new ArrayList<ItemStatsAutomation.Observation>();boolean activity=false;boolean guiOpen=mc.gui!=null&&mc.gui.screen()!=null;
        if(mc.player!=null&&mc.level!=null){
            var inventory=mc.player.getInventory();int selected=inventory.getSelectedSlot();
            int slots=Math.min(36,inventory.getContainerSize());
            for(int i=0;i<slots;i++){
                var stack=inventory.getItem(i);
                if(!trackable(stack)){CACHED_STACKS[i]=null;CACHED_OBS[i]=null;continue;}
                observeSlot(mc,observations,i,stack,"inventory:"+i,i==selected?"HAND":null);
            }
            var hand=mc.player.getMainHandItem();
            activity=!guiOpen&&(mc.options.keyAttack.isDown()||mc.options.keyUse.isDown()
                ||hand.getItem() instanceof FishingRodItem&&mc.player.fishing!=null
                ||hand.getItem() instanceof HoeItem&&CropHarvestTracker.isActive(now));
            activity|=!guiOpen&&reward;
        }
        try{AUTOMATION.observe(scope(),mc.level,location(mc),observations,activity,guiOpen,now);}catch(Exception e){System.err.println("[Complexify] Item recognition: "+e.getMessage());}
    }
    private static void observeSlot(Minecraft mc,List<ItemStatsAutomation.Observation> observations,int slotIndex,ItemStack stack,String location,String slot){
        CachedObs cached=CACHED_OBS[slotIndex];
        ItemStack prev=CACHED_STACKS[slotIndex];
        if(prev==null||cached==null||!ItemStack.isSameItemSameComponents(stack,prev)){
            var json=encodeJson(mc,stack);
            if(json==null)return;
            cached=new CachedObs(ItemStatsIdentity.automaticFingerprint(json),ItemStatsIdentity.physicalId(json),stack.getHoverName().getString(),json.toString());
            CACHED_STACKS[slotIndex]=stack.copyWithCount(1);
            CACHED_OBS[slotIndex]=cached;
        }
        observations.add(new ItemStatsAutomation.Observation(location,slot,cached.fingerprint(),cached.physicalId(),cached.name(),cached.encoded()));
    }
    public static void money(double cash,int percentage,long from,long to){sample(Minecraft.getInstance(),true,false);HISTORY.money(cash,percentage,from,to);}
    public static void shards(long count,long at){var mc=Minecraft.getInstance();sample(mc,true,mc.player!=null&&mc.player.getMainHandItem().getItem() instanceof HoeItem);HISTORY.shards(count,at,ItemStatsEligibility::farming);}
    public static void oniShards(long count,long at,String rodName){
        sample(Minecraft.getInstance(),true,true);
        HISTORY.shards(count,at,p->ItemStatsEligibility.fishing(p)&&rodName.equals(p.name));
    }
    public static void fish(long count,double value,long at){var mc=Minecraft.getInstance();sample(mc,true,mc.player!=null&&mc.player.getMainHandItem().getItem() instanceof FishingRodItem);HISTORY.fish(count,value,at,ItemStatsEligibility::fishing);}
    public static void crops(long count,long at){var mc=Minecraft.getInstance();sample(mc,true,mc.player!=null&&mc.player.getMainHandItem().getItem() instanceof HoeItem);HISTORY.crops(count,at,ItemStatsEligibility::farming);}
    public static void shutdown(){AUTOMATION.end("Game closed");HISTORY.save(System.currentTimeMillis());}
}
