package com.skyblocktoolkit;

public final class TreasureChestStateTest {
    private static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    private static void spawn(TreasureChestState s,String rarity,long t){s.accept("  A "+rarity+" Treasure Chest was discovered in PHARAOH'S TOMB ",t);}
    private static void reward(TreasureChestState s,int n,long t){s.accept(" Nciodsnf opened the Treasure Chest and received:  Gold Shard  "+n+"x ",t);}
    private static String rows(TreasureChestState s,long t){return String.join("\n",s.lines(t,120,true,true));}
    public static void main(String[] args){
        var s=new TreasureChestState();
        check(TreasureChestState.menuSeconds("§b✦ Time: 55m 37s")==3337,"screenshot timer");
        check(TreasureChestState.menuSeconds("Time: 1h 59m 59s")==7199,"hours");
        check(TreasureChestState.menuSeconds("Time: 0s")==0,"zero deadline");
        check(TreasureChestState.menuSeconds("Time: ")==-1&&TreasureChestState.menuSeconds("Time: 3h")==-1,"invalid lore");
        spawn(s,"Rare",1000);check(rows(s,2000).contains("open treasure menu"),"discoveries never invent clock");
        check(rows(s,2000).contains("Rare · Tomb · 3 left"),"rare has three opens");
        s.accept("[Pharaoh] Player: A Mythic Treasure Chest was discovered in PHARAOH'S TOMB",2000);
        s.accept("[Pharaoh] Player: Nciodsnf opened the Treasure Chest and received: Gold Shard 66x",2000);
        check(!rows(s,2000).contains("Mythic")&&!rows(s,2000).contains("66 shards"),"player chat excluded");
        for(String rarity:new String[]{"Mythic","Legendary","Epic"})spawn(s,rarity,3000);
        check(s.lines(3000,120,true,true).subList(1,5).equals(java.util.List.of(
            "Rare · Tomb · 3 left", "Epic · Tomb · 3 left", "Legendary · Tomb · 2 left", "Mythical · Tomb · 2 left")),
            "rarity order and capacity are independent of discovery order");
        reward(s,203,4000);
        check(rows(s,4000).contains("Epic · Tomb · 2 or 3 left")&&rows(s,4000).contains("Legendary · Tomb · 1 or 2 left")&&rows(s,4000).contains("Mythical · Tomb · 1 or 2 left"),"overlapping rewards show possible opens left");
        check(rows(s,4000).contains("203 shards\nPossible: Epic Tomb / Legendary Tomb / Mythical Tomb"),"matching chest names follow rarity order below the found item");
        check(rows(s,4000).contains("Rare · Tomb · 3 left"),"203 excludes rare");
        reward(s,380,5000);check(rows(s,5000).contains("Mythical · Tomb · 0 or 1 left"),"single match combines with earlier ambiguous reward");
        reward(s,380,6000);check(rows(s,6000).contains("Mythical · Tomb · 0 left"),"mythical has two opens");
        s.accept("Pilot opened the Rare Treasure Chest in PHARAOH'S TOMB and received: Gold Shard 64x",7000);
        check(rows(s,7000).contains("Rare · Tomb · 2 left"),"explicit source confirms open");
        s.accept("Pilot opened the Rare Treasure Chest in PHARAOH'S TOMB and received: Gold Shard 64x",8000);
        check(rows(s,8000).contains("Rare · Tomb · 1 left"),"identical rewards can be two real opens");
        reward(s,64,8500);check(rows(s,8500).contains("Rare · Tomb · 0 left"),"third rare open uses the last slot");
        check(s.lines(9000,120,true,false).contains("Mythical · Tomb · 2 left")&&s.lines(9000,120,true,false).stream().noneMatch(l->l.contains(" or ")||l.contains("shards")),"disable inference");
        check(s.lines(9000,120,false,true).size()==1,"hide details independently");
        check(s.lines(123000,120,true,true).size()==1,"details expire from discovery, not latest reward");
        s.sync(3337,10000);check(s.timer(10000).contains("0:55:37"),"authoritative sync");
        check(s.timer(3347000).contains("~2:00:00"),"subsequent period explicitly estimated");
        s.reset();check(rows(s,999999).contains("open treasure menu")&&s.lines(999999,120,true,true).size()==1,"disconnect clears stale clock and chest state");
        check(s.lines(1000,120,false,true,true).isEmpty(),"unsynced countdown hidden in final-30 mode");
        s.sync(31,1000);
        check(s.lines(1999,120,false,true,true).isEmpty(),"hidden immediately before 30 seconds");
        check(s.lines(2000,120,false,true,true).getFirst().contains("0:00:30"),"visible at exactly 30 seconds");
        check(s.lines(31999,120,false,true,true).getFirst().contains("0:00:01"),"visible until spawn");
        check(s.lines(32000,120,false,true,true).isEmpty(),"hidden again at cycle rollover");
        check(s.lines(7202000,120,false,true,true).getFirst().contains("~0:00:30"),"estimated cycles also respect threshold");
        s.reset();s.sync(300,1000);spawn(s,"Epic",1000);reward(s,150,1500);
        var details=s.lines(2000,120,true,true,true);
        check(details.equals(java.util.List.of("Epic · Tomb · 2 left", "150 shards · Epic Tomb")),"150 shards matches the only discovered chest with the timer hidden");
        check(s.lines(2000,120,true,true,false).getFirst().startsWith("Treasure"),"disabling preference restores countdown");
        reward(s,256,2500);
        check(rows(s,2500).contains("Epic · Tomb · 1 left"),"matched reward uses the second slot at the inclusive upper bound");
        reward(s,150,2600);
        check(rows(s,2600).contains("Epic · Tomb · 0 left"),"epic has a third opening");
        reward(s,150,2650);
        check(rows(s,2650).contains("150 shards · no matching chest"),"a full chest is excluded");
        s.accept("Pilot opened the Epic Treasure Chest in PHARAOH'S TOMB and received: Gold Shard 96x",2700);
        check(rows(s,2700).contains("96 shards · Epic Tomb")&&s.lines(2700,120,true,false).contains("Epic · Tomb · 2 left"),"direct evidence takes priority over an estimated slot at capacity");
        s.accept("A Rare Treasure Chest was discovered in PHARAOH'S REALM",3000);
        reward(s,150,3500);
        check(rows(s,3500).contains("150 shards · Rare Realm"),"compatible chest in a different location still has space");
        reward(s,300,4000);
        check(rows(s,4000).contains("300 shards · no matching chest"),"an incompatible amount cannot fill an open slot");
        s.reset();spawn(s,"Epic",1000);
        s.accept("An Epic Treasure Chest was discovered in PHARAOH'S REALM",1100);
        reward(s,150,1500);
        check(rows(s,1500).contains("150 shards\nPossible: Epic Tomb / Epic Realm"),"same rarity in different locations stays ambiguous");
        s.accept("Pilot opened the Treasure Chest and received: Vote Key 2x",2000);
        check(rows(s,2000).contains("Epic · Tomb · 1, 2 or 3 left")&&rows(s,2000).contains("Vote Key 2x\nPossible: Epic Tomb / Epic Realm"),"a second ambiguous reward may fill either slot and item names stay visible");
        reward(s,150,2200);
        check(rows(s,2200).contains("Epic · Tomb · 0, 1, 2 or 3 left"),"three ambiguous opens allow four remaining counts");
        s.accept("Pilot opened the Treasure Chest in PHARAOH'S REALM and received: Gold Shard 150x",2500);
        check(rows(s,2500).contains("150 shards · Epic Realm"),"the broadcast location narrows overlapping pools");
        s.reset();spawn(s,"Mythical",1000);spawn(s,"Legendary",1100);
        s.accept("Pilot opened the Mythical Treasure Chest in PHARAOH'S TOMB and received: Gold Shard 205x",1500);
        check(rows(s,1500).contains("205 shards · Mythical Tomb"),"Mythical also parses in discovery and opening broadcasts");
        reward(s,320,1600);reward(s,380,1700);
        reward(s,300,1800);reward(s,300,1900);reward(s,300,2000);
        check(rows(s,2000).contains("Legendary · Tomb · 0 left")&&rows(s,2000).contains("300 shards · no matching chest"),"legendary stops matching after two opens");
        System.out.println("PASS: treasure clock, rarity order, broadcast parsing, reward ambiguity, rarity capacities, expiry and disconnect");
    }
}
