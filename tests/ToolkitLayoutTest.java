import com.skyblocktoolkit.ToolkitLayout;
import com.skyblocktoolkit.ToolkitSearch;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class ToolkitLayoutTest {
 public static void main(String[] args){
  for(int w:new int[]{240,320,426,640,960})for(int h:new int[]{180,240,360,540}){
   check(ToolkitLayout.of(w,h),w,h);check(ToolkitLayout.hub(w,h),w,h);check(ToolkitLayout.popup(w,h),w,h);
  }
  var roomy=ToolkitLayout.hub(960,540);
  if(roomy.width()!=600||roomy.height()!=400||roomy.bodyWidth()<420||roomy.compact())
   throw new AssertionError("Desktop hub reserves a generous content area");
  var desktopEdge=ToolkitLayout.hub(480+24,340+16);
  if(desktopEdge.compact()||desktopEdge.bodyX()!=desktopEdge.x()+154||desktopEdge.bodyY()!=desktopEdge.y()+72)
   throw new AssertionError("Full desktop sidebar geometry mismatch");
  var narrowCompact=ToolkitLayout.hub(479+24,340+16);
  var shortCompact=ToolkitLayout.hub(480+24,309+16);
  if(!narrowCompact.compact()||!shortCompact.compact()||narrowCompact.bodyX()!=narrowCompact.x()+14||narrowCompact.bodyY()!=narrowCompact.y()+108)
   throw new AssertionError("Compact hub thresholds and inset mismatch");
  if(!ToolkitLayout.hub(426,240).compact()||ToolkitLayout.settingY(48)-ToolkitLayout.settingY(24)!=30)
   throw new AssertionError("Compact navigation and relaxed setting spacing");

  // Verify the restructured 9-tab category map and moved/new search destinations.
  Map<Integer,String> expectedPages=Map.of(
   1,"Boosters",2,"Trackers",3,"Fishing",4,"HUD & Overlays",6,"Utilities",13,"Stats",14,"Prices",15,"Current Haul",16,"Overview"
  );
  Set<Integer> searchPages=ToolkitSearch.ENTRIES.stream().map(ToolkitSearch.Entry::page).collect(Collectors.toSet());
  if(!searchPages.equals(expectedPages.keySet()))
   throw new AssertionError("Expected 9 search pages "+expectedPages.keySet()+" but got "+searchPages);
  if(!ToolkitSearch.find("earnings hud style").stream().anyMatch(e->e.heading().equals("HUD & Overlays / Earnings HUD")))
   throw new AssertionError("Search paths omit duplicate category names");
  if(!ToolkitSearch.find("manage pins").getFirst().heading().equals("Overview"))
   throw new AssertionError("Sectionless results show just the category");
  if(!ToolkitSearch.find("cooked cod /sell").stream().anyMatch(e->e.heading().equals("Prices / Fish / Shop")))
   throw new AssertionError("Fish search results include the pane label");
  for(var entry:ToolkitSearch.ENTRIES){
   if(!expectedPages.get(entry.page()).equals(entry.category()))
    throw new AssertionError("Page/category mismatch for "+entry.title()+": "+entry.page()+" vs "+entry.category());
  }

  for(String query:new String[]{"sell all","SELL ALL","sellall","  sell   all  ","farming sell all"}){
   var results=ToolkitSearch.find(query);
   if(results.size()!=1||!results.getFirst().setting().equals("Sell all key")||results.getFirst().page()!=6)
    throw new AssertionError("Expected one canonical sell-all setting: "+query);
  }
  for(String query:new String[]{"fullbright key","crop average booster"}){
   if(ToolkitSearch.find(query).size()!=1)throw new AssertionError("Shared controls have one search destination: "+query);
  }
  if(ToolkitSearch.find("booster timers").stream().noneMatch(e->e.setting().equals("Money timer")&&e.page()==1))
   throw new AssertionError("Search matches the visible topic name");
  if(ToolkitSearch.find("booster history").stream().noneMatch(e->e.page()==1&&e.section().equals("History")&&e.setting().equals("Filter")))
   throw new AssertionError("Booster history entries must live on Boosters (page 1)");
  if(ToolkitSearch.find("rate tests").stream().noneMatch(e->e.page()==13&&e.section().equals("Rate tests")&&e.setting().equals("Start test")))
   throw new AssertionError("Rate tests entries must live on Stats (page 13)");
  if(ToolkitSearch.find("xp per hour").stream().noneMatch(e->e.page()==2&&e.section().equals("Trackers")))
   throw new AssertionError("XP per hour lives in Trackers (page 2)");
  if(ToolkitSearch.find("open current haul").stream().noneMatch(e->e.page()==15&&e.section().equals("Current Haul")))
   throw new AssertionError("Current Haul moved to Economy / Current Haul (page 15)");
  if(ToolkitSearch.find("1 gc in igm").stream().noneMatch(e->e.page()==14&&e.section().equals("Farming & GC"))
     ||ToolkitSearch.find("fish estimate source").stream().noneMatch(e->e.page()==14&&e.section().equals("Fish (/pw)"))
     ||ToolkitSearch.find("cooked cod /sell").stream().noneMatch(e->e.page()==14&&e.section().equals("Fish (/sell)")))
   throw new AssertionError("Prices (page 14) must expose all three price sections");
  if(ToolkitSearch.find("manage pins").stream().noneMatch(e->e.page()==16)
     ||ToolkitSearch.find("fish price history").stream().noneMatch(e->e.page()==14&&"Fish History".equals(e.section())))
   throw new AssertionError("Overview pins and the sell price chart have independent search routes");
  if(ToolkitSearch.find("voice & music").stream().noneMatch(e->e.page()==4&&e.section().equals("HUD & Overlays")))
   throw new AssertionError("Voice & music must appear in HUD & Overlays (page 4)");
  if(ToolkitSearch.find("keybinds blackout toggle key").stream().noneMatch(e->e.page()==6&&e.section().equals("Keybinds"))
     ||ToolkitSearch.find("keybinds chest scan & details key").stream().noneMatch(e->e.page()==6&&e.section().equals("Keybinds"))
     ||ToolkitSearch.find("earnings details key").stream().noneMatch(e->e.setting().equals("Chest scan & details key")))
   throw new AssertionError("Updated keybind labels must live in Utilities / Keybinds (page 6)");
  if(ToolkitSearch.find("alert event").stream().noneMatch(e->e.page()==6&&e.section().equals("Sounds")))
   throw new AssertionError("Sound Library lives in Utilities / Sounds (page 6)");
  if(ToolkitSearch.find("bite sound").stream().noneMatch(e->e.page()==3&&e.section().equals("Regular")&&e.subPage()==null)
     ||ToolkitSearch.find("depleted alert sound").stream().noneMatch(e->e.page()==3&&e.section().equals("Regular")&&e.subPage()==null))
   throw new AssertionError("Bite sound and depleted alert sound must live directly on Fishing / Regular (page 3)");
  if(ToolkitSearch.find("catch popup").stream().noneMatch(e->e.page()==3&&e.section().equals("Regular")&&e.setting().equals("Catch popup"))
     ||ToolkitSearch.find("catch popup").stream().noneMatch(e->e.page()==4&&e.section().equals("HUD & Overlays")&&e.setting().equals("Catch popup"))
     ||ToolkitSearch.find("catch popup position").stream().noneMatch(e->e.page()==4&&"Catch popup".equals(e.subPage())))
   throw new AssertionError("Catch popup settings must be searchable in Fishing (page 3) and HUD & Overlays (page 4)");
  if(ToolkitSearch.find("treasure chest timer").stream().noneMatch(e->e.page()==4&&e.section().equals("HUD & Overlays")))
   throw new AssertionError("Treasure chest timer must be searchable in HUD & Overlays (page 4)");
  if(ToolkitSearch.find("chef timer").stream().noneMatch(e->e.page()==4&&e.section().equals("HUD & Overlays"))
     ||ToolkitSearch.find("timer duration").stream().noneMatch(e->e.page()==4&&"Chef timer".equals(e.subPage())))
   throw new AssertionError("Chef timer settings must be searchable in HUD & Overlays (page 4)");
  if(ToolkitSearch.find("chat appearance").size()!=5)throw new AssertionError("Appearance group is discoverable by name");
  var minimum=ToolkitSearch.find("  MiNiMuM   boost ");
  if(minimum.size()!=1||!minimum.getFirst().setting().equals("Minimum boost (%)"))throw new AssertionError("Individual setting terms");
  if(!ToolkitSearch.find("coconut history").isEmpty())throw new AssertionError("Unrelated controls must not combine keywords");
  var fbResults = ToolkitSearch.find("fullbright");
  if(fbResults.isEmpty() || fbResults.stream().noneMatch(e -> e.setting().equals("Fullbright") && e.page() == 6))
    throw new AssertionError("Expected fullbright setting in utilities");
  if(!ToolkitSearch.find("no-such-setting").isEmpty())throw new AssertionError("No matches");
  System.out.println("PASS: 9-tab search structure, global setting search, canonical sell-all result, responsive bounds, fixed footer and scroll limits");
 }
 static void check(ToolkitLayout l,int w,int h){
   if(l.x()<0||l.y()<0||l.x()+l.width()>w||l.y()+l.height()>h)throw new AssertionError("frame bounds");
   if(l.bodyX()<l.x()||l.bodyX()+l.bodyWidth()>l.x()+l.width())throw new AssertionError("body bounds");
   if(l.bodyY()+l.viewport()>l.footerY()-10)throw new AssertionError("footer overlap");
   for(int content:new int[]{100,260,400}){
    int max=l.maxScroll(content);
    if(max<0||l.fits(-1,22,0))throw new AssertionError("scroll clipping");
    if(content>l.viewport()&&content-max!=l.viewport())throw new AssertionError("scroll limit");
   }
 }
}
