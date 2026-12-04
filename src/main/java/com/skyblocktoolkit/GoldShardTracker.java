package com.skyblocktoolkit;

import com.moneybooster.BoosterStatsManager;
import com.moneybooster.RateTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.HoeItem;
import java.util.Locale;
import java.util.regex.Pattern;

/** Gold shards are estimated item value, never a cash or booster ledger entry. */
public final class GoldShardTracker {
    private static final GoldShardEarnings earnings=new GoldShardEarnings();
    private static final Pattern SECTION_CODES=Pattern.compile("§.");
    private static final Pattern NON_ALNUM=Pattern.compile("[^\\p{L}\\p{N} ]");
    private static final Pattern GOLD_SHARD=Pattern.compile("(?i)Gold Shards?");
    private GoldShardTracker() {}
    public static void reset(){earnings.reset(System.currentTimeMillis());}
    public static void chat(String text){
        earnings.chat(GoldShardEarnings.parseReward(text),System.currentTimeMillis(),RateTracker.getActiveTestId());
        deliver();
    }
    public static void tick(Minecraft mc){
        if(mc.player==null)return;
        long count=0;
        var inventory=mc.player.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++){
            var stack=inventory.getItem(i);
            if(stack.isEmpty())continue;
            String raw=stack.getHoverName().getString();
            if(!raw.toLowerCase(Locale.ROOT).contains("shard"))continue;
            String name=NON_ALNUM.matcher(SECTION_CODES.matcher(raw).replaceAll("")).replaceAll("").strip();
            if(GOLD_SHARD.matcher(name).matches())count+=stack.getCount();
        }
        long now=System.currentTimeMillis();
        boolean farming=mc.gui.screen()==null&&mc.player.getMainHandItem().getItem() instanceof HoeItem
            &&(CropHarvestTracker.isActive(now)||mc.options.keyAttack.isDown());
        earnings.observe(count,farming,now,RateTracker.getActiveTestId());
        deliver();
    }
    private static void deliver(){for(var gain:earnings.drain()){
        RateTracker.onShardGain(gain.count(),gain.at(),gain.testId());
        ItemStatsTracker.shards(gain.count(),gain.at());
    }}
    public static double value(long count){var c=ToolkitConfig.get();return c.includeGoldShards?count*c.goldShardIgm():0;}
    public static double hourlyCount(long now){return earnings.perHour(now);}
    public static String label(){return "Gold shards: "+earnings.total()+" · "+CropHarvestTracker.format(earnings.perHour(System.currentTimeMillis()))+"/h";}
}
