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
        check(rows(s,4000).contains("203 shards (epic/legendary/mythical)"),"matching rarities appear inline in rarity order");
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
        check(details.equals(java.util.List.of("Epic · Tomb · 2 left", "150 shards (epic)")),"150 shards matches the only discovered chest with the timer hidden");
        check(s.lines(2000,120,true,true,false).getFirst().startsWith("Treasure"),"disabling preference restores countdown");
        reward(s,256,2500);
        check(rows(s,2500).contains("Epic · Tomb · 1 left"),"matched reward uses the second slot at the inclusive upper bound");
        reward(s,150,2600);
        check(rows(s,2600).contains("Epic · Tomb · 0 left"),"epic has a third opening");
        reward(s,150,2650);
        check(s.lines(2650,120,true,true).getLast().equals("150 shards (no match)"),"a full chest is excluded");
        s.accept("Pilot opened the Epic Treasure Chest in PHARAOH'S TOMB and received: Gold Shard 96x",2700);
        check(s.lines(2700,120,true,true).getLast().equals("96 shards (epic)")&&s.lines(2700,120,true,false).contains("Epic · Tomb · 2 left"),"direct evidence takes priority over an estimated slot at capacity");
        s.accept("A Rare Treasure Chest was discovered in PHARAOH'S REALM",3000);
        reward(s,150,3500);
        check(s.lines(3500,120,true,true).getLast().equals("150 shards (rare)"),"compatible chest in a different location still has space");
        reward(s,300,4000);
        check(s.lines(4000,120,true,true).getLast().equals("300 shards (no match)"),"an incompatible amount cannot fill an open slot");
        s.reset();spawn(s,"Epic",1000);
        s.accept("An Epic Treasure Chest was discovered in PHARAOH'S REALM",1100);
        reward(s,150,1500);
        check(rows(s,1500).contains("Epic · Realm · 2 or 3 left")&&rows(s,1500).contains("150 shards (epic)"),"same rarity in different locations stays ambiguous with one inline label");
        s.accept("Pilot opened the Treasure Chest and received: Vote Key 2x",2000);
        check(rows(s,2000).contains("Epic · Tomb · 1, 2 or 3 left")&&rows(s,2000).contains("150 shards (epic)\nVote Key 2x (epic)"),"multiple rewards retain their own labels and remain visible");
        reward(s,150,2200);
        check(rows(s,2200).contains("Epic · Tomb · 0, 1, 2 or 3 left"),"three ambiguous opens allow four remaining counts");
        s.accept("Pilot opened the Treasure Chest in PHARAOH'S REALM and received: Gold Shard 150x",2500);
        check(rows(s,2500).contains("Epic · Realm · 0, 1 or 2 left"),"the broadcast location narrows overlapping pools");
        s.reset();spawn(s,"Mythical",1000);spawn(s,"Legendary",1100);
        s.accept("Pilot opened the Mythical Treasure Chest in PHARAOH'S TOMB and received: Gold Shard 205x",1500);
        check(rows(s,1500).contains("205 shards (mythical)"),"Mythical also parses in discovery and opening broadcasts");
        reward(s,320,1600);reward(s,380,1700);
        reward(s,300,1800);reward(s,300,1900);reward(s,300,2000);
        check(rows(s,2000).contains("Legendary · Tomb · 0 left")&&s.lines(2000,120,true,true).getLast().equals("300 shards (no match)"),"legendary stops matching after two opens");
        s.reset();spawn(s,"Epic",1000);spawn(s,"Rare",1100);
        reward(s,110,2000);
        s.accept("Pilot opened the Treasure Chest and received: Pharaoh Sword",3000);
        check(rows(s,3000).contains("110 shards (rare/epic)\nPharaoh Sword (all)"),"bounded shard pools and shared loot display in broadcast order");
        spawn(s,"Legendary",10000);
        var afterExpiry=s.lines(32500,30,true,true);
        check(afterExpiry.getLast().equals("Pharaoh Sword (all)")&&!afterExpiry.contains("110 shards (rare/epic)"),"reward history entries expire independently");
        s.reset();spawn(s,"Rare",33000);
        check(!rows(s,33000).contains("Pharaoh Sword"),"disconnect clears reward history");
        check(!s.isSynced()&&!s.isEstimated(),"unsynced state before menu read");
        s.sync(120,1000);
        check(s.isSynced()&&!s.isEstimated(),"synced state after menu read");
        s.timer(125_000);
        check(s.isSynced()&&s.isEstimated(),"cycle rollover marks state estimated");
        check("complex".equals(ServerSession.normalizeServer("hub.mc-complex.com")),"Complex hub normalizes to shared complex session");
        check("complex".equals(ServerSession.normalizeServer("SKYBLOCK.MC-COMPLEX.COM:25565")),"Complex skyblock normalizes to same shared session");
        check("mp:play.example.net".equals(ServerSession.normalizeServer("play.example.net:25565")),"Other server strips default port");
        check(BackgroundTreasureMenu.needsSync(false,false,1000,0),"unsynced state needs background sync");
        check(BackgroundTreasureMenu.needsSync(true,true,1000,1000),"estimated state needs background sync");
        check(!BackgroundTreasureMenu.needsSync(true,false,1000+60_000,1000),"freshly synced state skips background sync");
        check(BackgroundTreasureMenu.needsSync(true,false,1000+31*60_000L,1000),"stale synced state refreshes after 30m");
        check(TreasureChestState.isMenuSpawned("§b✦ Time: §aTreasure Chest Spawned"),"parses Treasure Chest Spawned lore");
        check(!TreasureChestState.isMenuSpawned("§b✦ Time: 55m 37s"),"countdown lore is not spawned");
        s.reset();
        s.syncSpawned();
        check(s.isSynced()&&s.isSpawned(),"spawned state counts as synced");
        check(s.lines(5000,120,true,true,false).equals(java.util.List.of("Treasure · Spawned","(no data)")),"spawned without discovery broadcasts shows (no data)");
        check(s.lines(5000,120,true,true,true).isEmpty(),"last-30s mode hides spawned header and (no data) so it does not stay on screen permanently");
        spawn(s,"Rare",5000);
        check(s.lines(5100,120,true,true,false).equals(java.util.List.of("Treasure · Spawned","Rare · Tomb · 3 left")),"discovered chests replace (no data) while spawned");
        check(s.lines(5100,120,true,true,true).equals(java.util.List.of("Rare · Tomb · 3 left")),"last-30s mode still shows active discovered chests without permanent spawned header");
        s.sync(7190,6000);
        check(!s.isSpawned()&&s.timer(6000).contains("1:59:50"),"subsequent countdown sync clears spawned state");
        check(!BackgroundTreasureMenu.needsSync(true,false,true,1000+60_000L,1000),"freshly observed spawned state waits before polling");
        check(BackgroundTreasureMenu.needsSync(true,false,true,1000+121_000L,1000),"spawned state re-polls every 2m to catch the new countdown");
        // Edge-sticky HUD anchoring (left/right, top/bottom)
        check(HudAnchor.x(12, 100, 160, 640, 2, 12) == 12, "left-side HUD stays left-aligned when narrower");
        check(HudAnchor.x(471, 100, 160, 640, 2, 12) == 531, "right-side HUD stays right-aligned when narrower (471+160-100=531)");
        check(HudAnchor.x(471, 160, 160, 640, 2, 12) == 471, "right-side HUD matches saved X at preview width");
        check(HudAnchor.x(471, 200, 160, 640, 2, 12) == 431, "right-side HUD expands leftward when wider");
        check(HudAnchor.y(16, 20, 44, 420, 2) == 16, "top-side HUD stays top-aligned when shorter");
        check(HudAnchor.y(360, 20, 44, 420, 2) == 384, "bottom-side HUD stays bottom-aligned when shorter (360+44-20=384)");
        check(HudAnchor.y(360, 80, 44, 420, 2) == 324, "bottom-side HUD expands upward when taller");
        check(BackgroundTreasureMenu.isTreasureTitle("§6Treasure Chests")
                && BackgroundTreasureMenu.isTreasureTitle("§6\uE38B Treasure Chest \uE38B")
                && !BackgroundTreasureMenu.isTreasureTitle("Server Shop"),"treasure menu title filter");
        System.out.println("PASS: treasure clock, rarity order, broadcast parsing, reward history, rarity capacities, expiry, session persistence, auto-sync checks and disconnect");
    }
}
