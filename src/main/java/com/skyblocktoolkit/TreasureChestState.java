package com.skyblocktoolkit;

import java.util.*;
import java.util.regex.*;

/** Passive server observations; unknown sources never become confirmed chest opens. */
public final class TreasureChestState {
    public static final long PERIOD=2*60*60*1000L;
    public enum Rarity {
        RARE("Rare",64,192,3), EPIC("Epic",96,256,3), LEGENDARY("Legendary",128,320,2), MYTHIC("Mythical",192,384,2);
        public final String label; public final int min,max,capacity;
        Rarity(String label,int min,int max,int capacity){this.label=label;this.min=min;this.max=max;this.capacity=capacity;}

        static Rarity fromBroadcast(String name) {
            String upper = name.toUpperCase(Locale.ROOT);
            return upper.equals("MYTHICAL") ? MYTHIC : valueOf(upper);
        }
    }
    public static final class Chest {
        public final Rarity rarity; public final String location; public final long at;
        public int confirmed,matched,possible;
        Chest(Rarity rarity,String location,long at){this.rarity=rarity;this.location=location;this.at=at;}
    }
    record Discovery(Rarity rarity, String location, int fewestLeft, int mostLeft) {}

    record HudRow(String text, Rarity rarity, String suffix, boolean note) {
        HudRow(String text, Rarity rarity, String suffix) { this(text, rarity, suffix, false); }
        static HudRow note(String text) { return new HudRow(text, null, null, true); }
        boolean reward() { return suffix != null; }
        boolean timer() { return rarity == null && !reward() && !note; }
        String displayText() { return reward() ? text + " " + suffix : text; }
    }
    private record Reward(HudRow row, long at) {}

    private static final Comparator<Chest> BY_RARITY = Comparator.comparing(chest -> chest.rarity);
    private static final int MAX_RECENT_REWARDS = 36;
    private static final String RARITIES = "(Rare|Epic|Legendary|Mythic(?:al)?)";
    private static final Pattern SPAWN=Pattern.compile("^A[n]? " + RARITIES + " Treasure Chest was discovered in (.+)$",Pattern.CASE_INSENSITIVE);
    private static final Pattern OPEN=Pattern.compile("^([A-Za-z0-9_.]{1,32}) opened the (?:" + RARITIES + " )?Treasure Chest(?: in (PHARAOH'S (?:TOMB|REALM)))? and received: (.+)$",Pattern.CASE_INSENSITIVE);
    private static final Pattern SHARDS=Pattern.compile("Gold Shards?\\s+(\\d+)x",Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME=Pattern.compile("Time:\\s*(?:(\\d+)h\\s*)?(?:(\\d+)m\\s*)?(?:(\\d+)s)?",Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME_SPAWNED=Pattern.compile("Time:\\s*(?:Treasure\\s+Chests?\\s+)?Spawned\\b",Pattern.CASE_INSENSITIVE);
    private final List<Chest> chests=new ArrayList<>();
    private final Deque<Reward> rewards = new ArrayDeque<>();
    private long deadline;
    private boolean estimated;
    private boolean spawnedActive;
    public void reset(){chests.clear();rewards.clear();deadline=0;estimated=false;spawnedActive=false;}
    private static final Pattern DECORATION = Pattern.compile("[^\\p{L}\\p{N}_.:' /×-]");
    public static String clean(String s) {
        return ServerText.compact(DECORATION.matcher(ServerText.plain(s)).replaceAll("").strip());
    }
    public static boolean isMenuSpawned(String text){
        return text!=null&&TIME_SPAWNED.matcher(clean(text)).find();
    }
    public static long menuSeconds(String text){
        var m=TIME.matcher(clean(text));if(!m.find()||(m.group(1)==null&&m.group(2)==null&&m.group(3)==null))return -1;
        long seconds=0;for(int i=1;i<=3;i++)if(m.group(i)!=null){try{seconds+=Long.parseLong(m.group(i))*(i==1?3600:i==2?60:1);}catch(NumberFormatException e){return -1;}}
        return seconds<=7200?seconds:-1;
    }
    public void sync(long seconds,long now){if(seconds<0||seconds>7200)return;deadline=now+seconds*1000;estimated=false;spawnedActive=false;}
    public void syncSpawned(){deadline=0;estimated=false;spawnedActive=true;}
    public boolean isSynced(){return deadline!=0||spawnedActive;}
    public boolean isSpawned(){return spawnedActive;}
    public boolean isEstimated(){return estimated;}
    public long deadline(){return deadline;}
    public String timer(long now){
        if(spawnedActive)return "Treasure · Spawned";
        if(deadline==0)return "Treasure · open treasure menu to sync";
        if(now>=deadline){long cycles=(now-deadline)/PERIOD+1;deadline+=cycles*PERIOD;estimated=true;}
        long s=Math.max(0,(deadline-now+999)/1000);
        return "Treasure · "+(estimated?"~":"")+String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60)+(estimated?" estimated":"");
    }
    HudRow accept(String raw,long now){
        String text=clean(raw);var spawn=SPAWN.matcher(text);
        chests.removeIf(c->now-c.at>=PERIOD);
        if(spawn.matches()){
            Rarity rarity=Rarity.fromBroadcast(spawn.group(1));String place=spawn.group(2).toUpperCase(Locale.ROOT);
            if(!place.equals("PHARAOH'S TOMB")&&!place.equals("PHARAOH'S REALM"))return null;
            String location=place.endsWith("REALM")?"Realm":"Tomb";
            // A discovery is not proof of the global spawn clock. Only menu lore syncs it.
            if(chests.stream().anyMatch(c->c.rarity==rarity&&c.location.equals(location)&&now-c.at<3000))return null;
            if(chests.size()==12)chests.removeFirst();chests.add(new Chest(rarity,location,now));return null;
        }
        var open=OPEN.matcher(text);if(!open.matches())return null;
        EnumSet<Rarity> pools=EnumSet.allOf(Rarity.class);var shards=SHARDS.matcher(open.group(4));
        String detail=open.group(4);
        if(shards.find()){
            int amount;try{amount=Integer.parseInt(shards.group(1));}catch(NumberFormatException e){return null;}
            pools.removeIf(r->amount<r.min||amount>r.max);detail=amount+" shards";
        }
        if(open.group(2)!=null)pools.retainAll(EnumSet.of(Rarity.fromBroadcast(open.group(2))));
        String location=open.group(3)==null?null:open.group(3).toUpperCase(Locale.ROOT).endsWith("REALM")?"Realm":"Tomb";
        var candidates = chests.stream()
                .filter(c -> c.confirmed < c.rarity.capacity && pools.contains(c.rarity) && (location == null || c.location.equals(location)))
                .toList();
        boolean certain = location != null && pools.size() == 1 && candidates.size() == 1;
        // Direct evidence can take a slot previously filled by a tentative match.
        if (!certain) candidates = candidates.stream().filter(c -> c.matched < c.rarity.capacity).toList();
        EnumSet<Rarity> matching = EnumSet.noneOf(Rarity.class);
        for (var chest : candidates) {
            matching.add(chest.rarity);
            if (certain) chest.confirmed++;
            if (candidates.size() == 1) chest.matched = Math.min(chest.rarity.capacity, chest.matched + 1);
            chest.possible = Math.min(chest.rarity.capacity, chest.possible + 1);
        }

        String sources;
        if (matching.isEmpty()) sources = "no match";
        else if (matching.size() > 1 && pools.size() == Rarity.values().length && location == null) sources = "all";
        else sources = String.join("/", matching.stream().map(r -> r.label.toLowerCase(Locale.ROOT)).toList());
        if (rewards.size() == MAX_RECENT_REWARDS) rewards.removeFirst();
        var row = new HudRow(detail, null, "(" + sources + ")");
        rewards.addLast(new Reward(row, now));
        return row;
    }

    boolean retainsReward(HudRow row) {
        return rewards.stream().anyMatch(reward -> reward.row() == row);
    }
    public List<String> lines(long now,int seconds,boolean showChests,boolean infer){
        return lines(now,seconds,showChests,infer,false);
    }
    public List<String> lines(long now,int seconds,boolean showChests,boolean infer,boolean lastThirtySeconds){
        return hudRows(now, seconds, showChests, infer, lastThirtySeconds).stream().map(HudRow::displayText).toList();
    }

    private static boolean recent(Chest chest, long now, int seconds) {
        return now - chest.at < seconds * 1000L;
    }

    int discoveryCount(long now, int seconds) {
        int count = 0;
        for (var chest : chests) if (recent(chest, now, seconds)) count++;
        return count;
    }

    List<Discovery> discoveries(long now, int seconds, boolean infer) {
        return chests.stream().filter(c -> recent(c, now, seconds)).sorted(BY_RARITY)
                .map(c -> new Discovery(c.rarity, c.location,
                        c.rarity.capacity - (infer ? c.possible : c.confirmed),
                        c.rarity.capacity - (infer ? c.matched : c.confirmed)))
                .toList();
    }

    List<HudRow> hudRows(long now,int seconds,boolean showChests,boolean infer,boolean lastThirtySeconds){
        // Advance estimated cycles even while the countdown is hidden.
        String countdown=timer(now);
        List<HudRow> result=new ArrayList<>();
        boolean showTimerRow = !lastThirtySeconds || (!spawnedActive && deadline != 0 && deadline - now <= 30_000);
        if (showTimerRow) result.add(new HudRow(countdown, null, null));
        if (showChests) {
            long detailsDuration = seconds * 1000L;
            var visible = discoveries(now, seconds, infer);
            if (visible.isEmpty() && spawnedActive && !lastThirtySeconds) {
                result.add(HudRow.note("(no data)"));
            }
            for (var c : visible) {
                int mostLeft = c.mostLeft();
                int fewestLeft = c.fewestLeft();
                var count = new StringBuilder().append(fewestLeft);
                for (int left = fewestLeft + 1; left <= mostLeft; left++) {
                    count.append(left == mostLeft ? " or " : ", ").append(left);
                }
                result.add(new HudRow(c.rarity.label + " · " + c.location + " · " + count + " left", c.rarity, null));
            }
            if (infer && !visible.isEmpty()) {
                for (var reward : rewards) {
                    if (now - reward.at() < detailsDuration) result.add(reward.row());
                }
            }
        }
        return result;
    }
}
