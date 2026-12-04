package com.skyblocktoolkit;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

import com.moneybooster.*;
import com.fishingpings.FishingConfig;
import com.fishingpings.FishingConfig.BiteSound;
import com.fishingpings.FishingEarnings;
import com.fishingpings.FishingSignals;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.mojang.blaze3d.platform.InputConstants;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.*;
import org.lwjgl.glfw.GLFW;

/** One navigation surface for all modules and their live HUD placement. */
public final class ToolkitScreen extends Screen {
    private static final Identifier LOGO=Identifier.fromNamespaceAndPath("skyblocktoolkit","textures/gui/logo.png");
    private static final DateTimeFormatter HISTORY_DATE=DateTimeFormatter.ofPattern("dd MMM HH:mm:ss");
    private final Screen parent;
    static final int PRICES_PAGE=14;
    private static final int OPTION_HEIGHT=16;
    private record Dropdown(Button anchor,List<String> labels,int selected,IntConsumer choose){}
    private Dropdown dropdown;
    private int highlighted,firstOption;
    private int page,scroll,contentHeight,dragging,selectedHudId,hudReturnPage=1;
    private boolean draggingScrollbar;
    private int scrollbarGrabOffset;
    private double grabX,grabY;
    private int bindingTarget; // 0=none, 1=menu, 2=blackout, 3=sellall, 4=fullbright, 5=earnings details
    private boolean confirmingHaulReset;
    private long hudResetConfirmUntil,layoutResetConfirmUntil,boosterResetConfirmUntil;
    private boolean openingPrices;
    private int pricingRevision=PricingSync.revision();
    private ToolkitAppearance.Menu appearance;
    private String statsProfileId,statsSessionId;
    private int statsSessionScroll;
    private long boosterHistorySelectedId=-1;
    private int boosterHistorySavedScroll;
    private final Map<Long,ItemStack> boosterHistoryIcons=new HashMap<>();
    private final Map<ToolkitButton,ItemStack> statsItemTooltips=new LinkedHashMap<>();
    private long statsUpdated;
    private ItemStatsLocation statsArea;
    private final Set<String> expandedDetails=new HashSet<>();
    private int topicOffset;
    private Button topicBack,haulResetButton;
    private final Map<Integer,String> selectedTopics=new HashMap<>();
    private record SearchTopic(int page,String category,String section){}
    private SearchTopic searchTopic;
    private Set<String> searchSettings;
    private int searchTop;
    private record Topic(String title,String summary){}
    private record SidebarLabel(String text,int y){}
    private final List<SidebarLabel> sidebarLabels=new ArrayList<>();

    private List<Topic> topics(){return topics(page);}

    private static List<Topic> topics(int page){return switch(page){
        case 1->List.of(
            new Topic("Booster timers & alerts","Money & XP timers, activation and ending alerts"),
            new Topic("Coconut alerts","Sound, banners and minimum boost"),
            new Topic("Booster history","Bonus earnings, coconut procs & item log"));
        case 2->List.of(
            new Topic("Crop visibility & HUDs","Clear Harvest, crop earnings & harvest rate"),
            new Topic("Income sources & shards","Gold shards, Vote Keys & Realm crop payments"));
        case 3->List.of(
            new Topic("Regular fishing","Bite sound, depleted area & fishing earnings"),
            new Topic("Void Rod",seasonalSubtitle("void_rod","Seasonal Fishing Rod · Reel depth alert & line-snap cues")),
            new Topic("Oni Rod",seasonalSubtitle("oni_rod","Seasonal Fishing Rod · Cursed Energy chime & earnings")),
            new Topic("Current Haul","Saved fish and their estimated /sell value"));
        case 13->List.of(
            new Topic("Item statistics","Individual items, sessions & area breakdown"),
            new Topic("Rate tests","Measure hourly money or Minecraft XP rate"),
            new Topic("XP & Mining","XP per hour HUD & booster accounting"));
        case PRICES_PAGE->List.of(
            new Topic("Currency & farming","GC exchange rate, Realm crops, shards & Vote Keys"),
            new Topic("Player Warp fish (/pw)","Fish estimate source, Fish Market sync & /pw rates"),
            new Topic("Server Shop fish (/sell)","Base prices, current prices & shop shortcuts"),
            new Topic("Shared prices","Automatic updates for everyone using the mod"));
        case 4->List.of(
            new Topic("All HUD elements","Toggle displays, edit positions & reset layout"),
            new Topic("Bone Leggings",seasonalSubtitle("bone_pants","Seasonal Armor Piece · Burning Rush Rune (all tiers)")),
            new Topic("Seasonal cooldowns","Sounds for Soulmate, Shuffle Deck & other runes"),
            new Topic("Treasure chests","Discovery details, estimates and appearance"),
            new Topic("Voice & music","See your microphone and music broadcast state"));
        case 6->List.of(
            new Topic("Keybinds","Global keybinds & tooltip copy"),
            new Topic("Display & Blackout (AFK)","Fullbright, potion icons & AFK blackout screen"),
            new Topic("Chat & tooltips","Drag select, copy, chat look & tooltip notes"),
            new Topic("Auction & sounds","Sale alerts, volume & Sound Library"),
            new Topic("Startup & updates","Auto-join, resource packs & mod updates"));
        default->List.of();
    };}

    private static String seasonalSubtitle(String id,String fallback){
        var item=SeasonalRegistry.find(id);
        return item!=null?item.subtitle():fallback;
    }

    private boolean topic(String title,int top){
        if(searchTopic!=null)return title.equals(searchTopic.section());
        if(!title.equals(selectedTopics.get(page)))return false;
        // Topic content starts below the fixed breadcrumb, at its first control.
        topicOffset=top+16;
        return true;
    }

    private void topicOverview(){
        var list=topics();
        boolean grid=!layout.compact()&&list.size()>5&&layout.bodyWidth()>=340;
        int gap=8,colW=grid?(layout.bodyWidth()-gap)/2:layout.bodyWidth();
        int top=0;
        for(int i=0;i<list.size();i++){
            var topic=list.get(i);
            String title=topic.title();
            var item=(page==3||page==4)?SeasonalRegistry.ITEMS.stream().filter(it->it.name().equals(title)).findFirst().orElse(null):null;
            int cardX=layout.bodyX()+(grid?(i%2)*(colW+gap):0);
            int rowTop=grid?(i/2)*38:top;
            var row=addRenderableWidget(item==null
                ?ToolkitButton.topic(title,topic.summary(),b->openTopic(title),cardX,layout.bodyY(),colW)
                :ToolkitButton.seasonalCard(title,item.subtitle(),item.icon(),false,b->openTopic(title),cardX,layout.bodyY(),colW));
            int height=item==null?40:32;
            controls.add(new Control(row,rowTop,height));contentHeight=Math.max(contentHeight,rowTop+height);
            if(!grid)top+=height;
        }
    }

    private void openTopic(String title){
        confirmingHaulReset=false;
        hudResetConfirmUntil=0;
        boosterResetConfirmUntil=0;
        if(page==1&&"Booster history".equals(title))boosterHistorySelectedId=-1;
        if(page==13&&"Item statistics".equals(title)){statsProfileId=null;statsSessionId=null;}
        if(((page==3&&"Current Haul".equals(title))||(page==PRICES_PAGE&&"Player Warp fish (/pw)".equals(title)))&&ToolkitConfig.get().liveFishPrices){
            FishMarketPrices.INSTANCE.refresh(true);
        }
        selectedTopics.put(page,title);scroll=0;bindingTarget=0;clearBody();buildBody();
        if(!controls.isEmpty())setFocused(controls.getFirst().widget());
    }

    private void backToTopics(){
        confirmingHaulReset=false;
        hudResetConfirmUntil=0;
        boosterResetConfirmUntil=0;
        String previous=selectedTopics.remove(page);scroll=0;bindingTarget=0;clearBody();buildBody();
        for(var row:controls)if(row.widget().getMessage().getString().equals(previous)){
            scroll=row.top();updateControls();setFocused(row.widget());break;
        }
    }

    private void exitBoosterHistoryDetail(){
        boosterHistorySelectedId=-1;
        scroll=boosterHistorySavedScroll;
        clearBody();buildBody();
    }

    private void topicBack(){
        String topic=selectedTopics.get(page);
        boolean haulTopic=page==3&&"Current Haul".equals(topic);
        boolean canReset=haulTopic&&!CurrentHaul.get().entries().isEmpty();
        int breadcrumbWidth=layout.bodyWidth()-(canReset?32:0);
        if(page==1&&"Booster history".equals(topic)&&boosterHistorySelectedId>=0&&BoosterStatsManager.history().find(boosterHistorySelectedId)!=null){
            topicBack=addRenderableWidget(fixedBreadcrumb("< Booster history","Activation details",this::exitBoosterHistoryDetail,layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
        }else if(page==13&&"Item statistics".equals(topic)&&statsProfileId!=null){
            var profile=ItemStatsTracker.history().profile(statsProfileId);
            if(profile!=null&&statsSessionId!=null&&ItemStatsTracker.history().sessions(profile.id).stream().anyMatch(s->s.id.equals(statsSessionId))){
                topicBack=addRenderableWidget(fixedBreadcrumb("< "+profile.title(),"Session",this::statsBackFromSession,layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
            }else if(profile!=null){
                topicBack=addRenderableWidget(fixedBreadcrumb("< All items",profile.title(),()->{statsProfileId=null;scroll=0;statsRefresh();},layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
            }else{
                topicBack=addRenderableWidget(ToolkitButton.breadcrumb(PAGES[page],topic,b->backToTopics(),layout.bodyX(),layout.bodyY(),breadcrumbWidth));
            }
        }else{
            topicBack=addRenderableWidget(ToolkitButton.breadcrumb(PAGES[page],topic,b->backToTopics(),layout.bodyX(),layout.bodyY(),breadcrumbWidth));
        }
        if(canReset){
            haulResetButton=addRenderableWidget(ToolkitButton.trashAction("Reset haul",b->{
                confirmingHaulReset=true;
                scroll=0;
                refreshHaul();
            },layout.bodyX()+layout.bodyWidth()-26,layout.bodyY(),26));
            haulResetButton.setTooltip(Tooltip.create(Component.literal("Reset haul")));
        }
        layout=new ToolkitLayout(layout.x(),layout.y(),layout.width(),layout.height(),layout.bodyX(),layout.bodyY()+(haulTopic&&layout.compact()?22:28),layout.bodyWidth(),layout.footerY(),layout.compact());
    }

    private Button fixedBreadcrumb(String backLabel,String currentLabel,Runnable onBack,int x,int y,int w){
        return new BreadcrumbButton(backLabel,currentLabel,onBack,x,y,w);
    }

    private final class BreadcrumbButton extends Button{
        private final String backLabel,currentLabel;
        BreadcrumbButton(String backLabel,String currentLabel,Runnable onBack,int x,int y,int w){
            super(x,y,w,20,Component.literal(backLabel+" / "+currentLabel),b->onBack.run(),DEFAULT_NARRATION);
            this.backLabel=backLabel;this.currentLabel=currentLabel;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
            ToolkitButton.renderBreadcrumb(g,font,getX(),getY(),getWidth(),getHeight(),isHoveredOrFocused(),isFocused(),active,backLabel,currentLabel);
        }
    }

    private final class SearchHeaderButton extends Button{
        private final String heading;
        SearchHeaderButton(String heading,int x,int y,int w,OnPress press){
            super(x,y,w,16,Component.literal(heading),press,DEFAULT_NARRATION);
            this.heading=heading;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
            var palette=ToolkitTheme.palette();
            boolean hover=isHoveredOrFocused()&&active;
            if(hover){
                ToolkitTheme.fillRound(g,getX(),getY(),getWidth(),getHeight(),3,palette.surface());
                ToolkitTheme.outlineRound(g,getX(),getY(),getWidth(),getHeight(),3,isFocused()?palette.accent():palette.border());
            }
            int color=hover?palette.accent():palette.muted();
            String clipped=ToolkitTheme.clipText(font,Component.literal(heading),Math.max(0,getWidth()-24));
            ToolkitTheme.text(g,font,clipped,getX()+6,getY()+4,color);
            ToolkitTheme.text(g,font,">",getX()+getWidth()-12,getY()+4,color);
        }
    }

    private final class HistoryRowButton extends Button{
        private final BoosterHistory.Entry entry;
        HistoryRowButton(BoosterHistory.Entry entry,int x,int y,int w,OnPress press){
            super(x,y,w,28,Component.literal(entry.source),press,DEFAULT_NARRATION);
            this.entry=entry;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
            var palette=ToolkitTheme.palette();
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            boolean hover=isHoveredOrFocused()&&active;
            int borderColor=isFocused()?palette.accent():hover?palette.accentTrack():palette.border();
            ToolkitTheme.fillRound(g,x,y,w,h,4,hover?palette.hover():palette.surface());
            ToolkitTheme.outlineRound(g,x,y,w,h,4,borderColor);
            ItemStack icon=historyIcon(entry);
            boolean hasIcon=!icon.isEmpty();
            if(hasIcon)g.item(icon,x+7,y+6);
            int textX=x+(hasIcon?28:8);
            String bonus=entry.excluded?"Unavailable":"+"+BoosterStatsManager.formatMoney(entry.bonus);
            int bonusW=ToolkitTheme.textWidth(font,bonus);
            int bonusX=x+w-20-bonusW;
            int maxW=Math.max(20,bonusX-textX-8);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(entry.source),maxW),textX,y+5,palette.text());
            String subtitle=entry.percentage>0?"+"+entry.percentage+"% · "+(entry.durationSeconds<0?"?":formatDuration(entry.durationSeconds)):entry.effect;
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(subtitle),maxW),textX,y+16,palette.muted());
            ToolkitTheme.text(g,font,bonus,bonusX,y+10,palette.accent());
            ToolkitTheme.text(g,font,">",x+w-12,y+10,hover?palette.accent():palette.muted());
        }
    }

    private boolean details(String title,int top){
        return details(title,top,layout.bodyWidth());
    }
    private boolean details(String title,int top,int width){
        if(searchTopic!=null)return true;
        String key=page+"/"+selectedTopics.get(page)+"/"+title;
        boolean open=expandedDetails.contains(key);
        int rowTop=top-topicOffset;
        var row=addRenderableWidget(ToolkitButton.disclosure(title,open,b->{
            if(open)expandedDetails.remove(key);else expandedDetails.add(key);
            clearBody();buildBody();
            for(var control:controls)if(control.widget().getMessage().getString().startsWith(title+": ")){setFocused(control.widget());break;}
        },layout.bodyX(),layout.bodyY(),width));
        controls.add(new Control(row,rowTop,20));contentHeight=Math.max(contentHeight,rowTop+20);
        return open;
    }
    private void link(String title,int top,int target,String topic){
        button(title,top,()->{if(target==page)openTopic(topic);else{selectedTopics.put(target,topic);go(target);}});
    }
    private String query="";
    private EditBox searchBox;
    private Button clearSearch;
    private int savedScroll,layoutReturnPage=1;
    private final List<EditBox> settingFields=new ArrayList<>();
    private final List<ToolkitButton> navButtons=new ArrayList<>();
    private final List<Integer> dividers=new ArrayList<>();
    private ToolkitLayout layout;
    private final List<Control> controls=new ArrayList<>();
    private final List<Label> labels=new ArrayList<>();
    private final List<HaulAmount> haulAmounts=new ArrayList<>();
    private final List<HaulPanel> haulPanels=new ArrayList<>();
    private FishMarketPrices.State haulMarket;
    private static final int HAUL_ROW_HEIGHT=16, HAUL_ROW_STEP=13;
    private record HaulAmount(int top, String title, String amount, ItemStack icon, int titleColor, int amountColor, int offset, int width, int height){}
    private record HaulPanel(int top,int height){}
    private record Control(AbstractWidget widget,int top,int rowHeight){
        Control {top=ToolkitLayout.settingY(top);}
    }
    private record Label(Supplier<String> text,int top,int color,float scale,int offset){
        Label {top=ToolkitLayout.settingY(top);scale*=ToolkitTheme.MENU_TEXT_SCALE;}
        Label(Supplier<String> text,int top,int color,float scale){this(text,top,color,scale,0);}
    }
    private static final String[] PAGES={"Boosters","Boosters","Farming","Fishing","HUD & Overlays","HUD layout","Utilities","","","","","","","Stats","Prices"};
    private static final String[] DESCRIPTIONS={
        "",
        "Timers, coconut alerts & booster history",
        "Crop visibility, HUDs & farming income",
        "Fishing alerts, seasonal rods & haul scans",
        "On-screen displays & layout configuration",
        "Interactive HUD placement canvas",
        "Keybinds, blackout, chat, sounds & updates","","","","","","",
        "Item statistics, rate tests & XP tracking",
        "Item values used by earnings estimates"
    };

    private static final Gson MENU_VIEWS=new Gson();
    private record MenuView(int page,int scroll,int layoutReturnPage,Map<Integer,String> topics,Set<String> expandedDetails,
                            String query,int savedScroll,String statsProfileId,String statsSessionId,int statsSessionScroll,
                            ItemStatsLocation statsArea,long boosterHistorySelectedId,int boosterHistorySavedScroll){}

    static ToolkitScreen reopen(Screen parent){
        MenuView view;
        try{
            view=MENU_VIEWS.fromJson(ToolkitConfig.get().lastMenuView,MenuView.class);
        }catch(JsonParseException invalid){
            view=null;
        }
        if(view==null||view.page()==0)return new ToolkitScreen(parent,0);
        var screen=new ToolkitScreen(parent,view.page());
        if(view.topics()!=null)view.topics().forEach((page,title)->{
            if(page!=null&&topics(page).stream().anyMatch(topic->topic.title().equals(title)))
                screen.selectedTopics.put(page,title);
        });
        if(view.expandedDetails()!=null)screen.expandedDetails.addAll(view.expandedDetails());
        screen.query=view.query()==null?"":view.query().substring(0,Math.min(80,view.query().length()));
        screen.scroll=Math.max(0,view.scroll());
        screen.savedScroll=Math.max(0,view.savedScroll());
        screen.layoutReturnPage=view.layoutReturnPage()==5?1:routePage(view.layoutReturnPage());
        screen.statsProfileId=view.statsProfileId();
        screen.statsSessionId=view.statsSessionId();
        screen.statsSessionScroll=Math.max(0,view.statsSessionScroll());
        screen.statsArea=view.statsArea();
        screen.boosterHistorySelectedId=view.boosterHistorySelectedId();
        screen.boosterHistorySavedScroll=Math.max(0,view.boosterHistorySavedScroll());
        return screen;
    }

    private void rememberMenu(){
        var view=new MenuView(page,scroll,layoutReturnPage,selectedTopics,expandedDetails,query,savedScroll,
                statsProfileId,statsSessionId,statsSessionScroll,statsArea,boosterHistorySelectedId,boosterHistorySavedScroll);
        ToolkitConfig.get().lastMenuView=MENU_VIEWS.toJsonTree(view).getAsJsonObject();
    }

    public ToolkitScreen(Screen parent,int page){
        this(parent,page,null);
    }

    public ToolkitScreen(Screen parent,int page,String topic){
        super(Component.literal("Complexify"));
        this.parent=parent;
        this.page=routePage(page);
        this.openingPrices=this.page==PRICES_PAGE;
        if(topic!=null&&!topic.isBlank()){
            this.selectedTopics.put(this.page,topic);
            if(((this.page==3&&"Current Haul".equals(topic))||(this.page==PRICES_PAGE&&"Player Warp fish (/pw)".equals(topic)))&&ToolkitConfig.get().liveFishPrices){
                FishMarketPrices.INSTANCE.refresh(true);
            }
        }
    }

    private static int routePage(int p){
        return switch(p){
            case 0,1->1;
            case 2,9,11->2;
            case 3,12->3;
            case 4,8->4;
            case 5->5;
            case 6,7,10->6;
            case 13,PRICES_PAGE->p;
            default->Math.clamp(p,1,6);
        };
    }

    @Override protected void init(){
        appearance=ToolkitAppearance.menu();
        dropdown=null;draggingScrollbar=false;
        if(openingPrices){
            openingPrices=false;
            if(ToolkitConfig.get().liveFishPrices)FishMarketPrices.INSTANCE.refresh(true);
        }
        layout=ToolkitLayout.hub(width,height,appearance);topicBack=null;haulResetButton=null;navButtons.clear();sidebarLabels.clear();controls.clear();statsItemTooltips.clear();labels.clear();dividers.clear();haulAmounts.clear();haulPanels.clear();settingFields.clear();contentHeight=0;
        if(page==5){initLayout();return;}
        int x=layout.x(),y=layout.y(),w=layout.width();
        addThemeButton(x,y,w);
        rebuildNavButtons();
        int editW=Math.min(96,Math.max(60,w/3-8));
        int closeW=Math.min(64,Math.max(48,w/4));
        int editX=x+12,closeX=x+w-12-closeW;
        addRenderableWidget(ToolkitButton.action(appearance.editHudLabel(),b->go(5),editX,layout.footerY(),editW,20));
        addRenderableWidget(ToolkitButton.action(appearance.closeLabel(),b->onClose(),closeX,layout.footerY(),closeW,20));
        if(UpdateManager.isUpdateAvailable()){
            int ux=editX+editW+6,availW=closeX-6-ux;
            if(availW>=52){
                String updateText=UpdateManager.getState()==UpdateManager.State.DOWNLOADING?(availW<84?"Updating...":"Downloading..."):
                                  UpdateManager.getState()==UpdateManager.State.READY_RESTART?(availW<84?"Restart":"Restart Game"):
                                  (availW<84?"Update":"Update v"+UpdateManager.getLatestVersion());
                addRenderableWidget(ToolkitButton.accentAction(updateText,b->{
                    UpdateManager.triggerUpdateFromCommand();
                    if(UpdateManager.getState()==UpdateManager.State.READY_RESTART)onClose();
                },ux,layout.footerY(),Math.min(availW,108),20));
            }
        }

        initSearch();
        buildBody();
    }

    private void rebuildNavButtons(){
        for(var nav:navButtons)removeWidget(nav);
        navButtons.clear();
        sidebarLabels.clear();
        int x=layout.x(),y=layout.y(),w=layout.width(),h=layout.height();
        int[] targets={1,2,3,13,PRICES_PAGE,4,6};
        String[] names={"Boosters","Farming","Fishing","Stats","Prices","HUD & Overlays","Utilities"};
        String[] compactNames={"Boost","Farm","Fish","Stats","Prices","HUD","Utils"};
        boolean highlightCategory=query.isBlank();
        if(layout.compact()){
            for(int i=0;i<targets.length;i++){
                final int target=targets[i];
                int bx=x+6+i*((w-12)/targets.length);
                int by=y+40,bw=(w-12)/targets.length-2;
                var nav=addRenderableWidget(ToolkitButton.nav(compactNames[i],button->go(target),bx,by,bw,20,highlightCategory&&page==target));
                nav.setTooltip(Tooltip.create(Component.literal(names[i])));
                navButtons.add(nav);
            }
            return;
        }
        boolean spacious=h>=340;
        int labelGap=spacious?10:6;
        int rowPitch=spacious?24:22;
        int curY=y+(spacious?78:76);
        int[] groupStarts={0,3,5};
        String[] groupTitles={"GAMEPLAY","ECONOMY","INTERFACE"};
        int groupIdx=0;
        for(int i=0;i<targets.length;i++){
            if(groupIdx<groupStarts.length&&i==groupStarts[groupIdx]){
                if(i>0)curY+=spacious?6:2;
                sidebarLabels.add(new SidebarLabel(groupTitles[groupIdx],curY));
                curY+=labelGap;
                groupIdx++;
            }
            final int target=targets[i];
            var nav=addRenderableWidget(ToolkitButton.nav(names[i],button->go(target),x+12,curY,112,20,highlightCategory&&page==target));
            nav.setTooltip(Tooltip.create(Component.literal(names[i])));
            navButtons.add(nav);
            curY+=rowPitch;
        }
    }

    private void go(int next){
        persist();
        if(next==page)selectedTopics.remove(page);
        if(next==5){
            layoutReturnPage=page==5?1:page;
            layoutResetConfirmUntil=0;
            selectedHudId=0;
        }
        page=next==0?1:next;
        openingPrices=page==PRICES_PAGE;
        scroll=0;dragging=0;draggingScrollbar=false;bindingTarget=0;confirmingHaulReset=false;
        hudResetConfirmUntil=0;boosterResetConfirmUntil=0;query="";
        rebuildWidgets();
    }

    private void initSearch(){
        int sx,sy,sw,editW,clearX,clearY,clearW,clearH;
        if(!layout.compact()){
            sx=layout.x()+12;sy=layout.y()+52;sw=112;
            editW=sw-28;clearW=20;clearH=16;
            clearX=sx+sw-22;clearY=sy+2;
        }else{
            sx=layout.bodyX();sy=layout.y()+68;sw=layout.bodyWidth();
            editW=sw-30;clearW=22;clearH=20;
            clearX=sx+sw-24;clearY=sy;
        }
        searchBox=addRenderableWidget(new EditBox(font,sx+6,sy+3,editW,14,Component.literal("Search all settings")));
        searchBox.setBordered(false);searchBox.setTextShadow(false);searchBox.setMaxLength(80);
        searchBox.setTextColor(ToolkitTheme.palette().text());
        searchBox.setTooltip(Tooltip.create(Component.literal("Search every category · Ctrl+F / Cmd+F")));
        searchBox.setValue(query);
        clearSearch=addRenderableWidget(ToolkitButton.action("X",b->{searchBox.setValue("");setFocused(searchBox);},clearX,clearY,clearW,clearH));
        clearSearch.setTooltip(Tooltip.create(Component.literal("Clear search (Escape)")));
        clearSearch.visible=!query.isBlank();
        searchBox.setResponder(text->{
            boolean wasBlank=query.isBlank();
            if(wasBlank&&!text.isBlank())savedScroll=scroll;
            if(!wasBlank&&text.isBlank())scroll=savedScroll;
            else if(!text.isBlank())scroll=0;
            query=text;
            clearSearch.visible=!text.isBlank();
            dropdown=null;bindingTarget=0;
            if(wasBlank!=text.isBlank())rebuildNavButtons();
            clearBody();buildBody();
        });
    }

    private void clearBody(){
        draggingScrollbar=false;
        if(topicBack!=null){removeWidget(topicBack);topicBack=null;}
        if(haulResetButton!=null){removeWidget(haulResetButton);haulResetButton=null;}
        for(var control:controls){
            if(getFocused()==control.widget())setFocused(null);
            removeWidget(control.widget());
        }
        controls.clear();statsItemTooltips.clear();labels.clear();dividers.clear();haulAmounts.clear();haulPanels.clear();settingFields.clear();contentHeight=0;
    }

    private void buildBody(){
        layout=ToolkitLayout.hub(width,height,appearance);
        topicOffset=0;
        if(!query.isBlank())buildSearchResults();
        else if(!selectedTopics.containsKey(page))topicOverview();
        else{
            topicBack();
            buildTopic(page);
        }
        contentHeight=ToolkitLayout.settingY(contentHeight);
        updateControls();
    }

    private void buildTopic(int category){
        switch(category){
            case 1->boosters();
            case 2->farming();
            case 3->fishing();
            case 4->hudOverlays();
            case 6->utilities();
            case 13->stats();
            case PRICES_PAGE->prices();
        }
    }

    private void buildSearchResults(){
        var groups=new LinkedHashMap<SearchTopic,Set<String>>();
        for(var entry:ToolkitSearch.find(query)){
            var group=new SearchTopic(entry.page(),entry.category(),entry.section());
            groups.computeIfAbsent(group,key->new HashSet<>()).add(entry.setting());
        }
        if(groups.isEmpty()){
            int top=emptyCard(0,"No settings matching \""+query.strip()+"\"","Try a quick suggestion or another keyword:");
            String[] suggestions={"sound","HUD","key","prices","blackout"};
            int gap=6,sx=0,rowTop=top;
            for(String term:suggestions){
                int pw=Math.min(layout.bodyWidth(),Math.max(44,ToolkitTheme.textWidth(font,term)+18));
                if(sx>0&&sx+pw>layout.bodyWidth()){sx=0;rowTop+=22;}
                var pill=addRenderableWidget(ToolkitButton.pill(term,b->{
                    searchBox.setValue(term);
                    setFocused(searchBox);
                },layout.bodyX()+sx,layout.bodyY(),pw,18,false));
                controls.add(new Control(pill,rowTop,18));
                contentHeight=Math.max(contentHeight,rowTop+18);
                sx+=pw+gap;
            }
            return;
        }
        searchTop=0;
        for(var group:groups.entrySet()){
            var topic=group.getKey();
            String heading=topic.category()+" / "+topic.section();
            var header=addRenderableWidget(new SearchHeaderButton(heading,layout.bodyX(),layout.bodyY(),layout.bodyWidth(),b->jumpToSearchTopic(topic)));
            controls.add(new Control(header,searchTop,16));
            contentHeight=Math.max(contentHeight,searchTop+16);
            searchTop+=18;
            searchTopic=topic;
            searchSettings=group.getValue();
            try{
                buildTopic(topic.page());
            }finally{
                searchTopic=null;
                searchSettings=null;
            }
            searchTop+=6;
        }
    }

    private void jumpToSearchTopic(SearchTopic topic){
        page=topic.page();
        openingPrices=page==PRICES_PAGE;
        if(page==1&&"Booster history".equals(topic.section()))boosterHistorySelectedId=-1;
        if(page==13&&"Item statistics".equals(topic.section())){statsProfileId=null;statsSessionId=null;}
        if(((page==3&&"Current Haul".equals(topic.section()))||(page==PRICES_PAGE&&"Player Warp fish (/pw)".equals(topic.section())))&&ToolkitConfig.get().liveFishPrices){
            FishMarketPrices.INSTANCE.refresh(true);
        }
        selectedTopics.put(page,topic.section());
        savedScroll=0;
        searchBox.setValue("");
    }

    /** Reuse the topic controls and their callbacks while laying out only matching rows. */
    private int settingTop(String name,int top,int height){
        if(searchTopic==null)return top-topicOffset;
        if(!searchSettings.contains(name))return -1;
        int result=searchTop;
        searchTop+=height;
        return result;
    }

    private void addThemeButton(int x,int y,int w){
        var cfg=ToolkitConfig.get();
        var button=addRenderableWidget(ToolkitButton.themeSwitch(b->{
            cfg.lightMode=!cfg.lightMode;persist();rebuildWidgets();
        },x+w-72,y+10,cfg.lightMode));
        button.setTooltip(Tooltip.create(Component.literal("Switch to "+(cfg.lightMode?"dark":"light")+" theme")));
    }

    private void label(Supplier<String> text,int top,int color,float scale){
        if(searchTopic!=null)return;
        top-=topicOffset;labels.add(new Label(text,top,color,scale));contentHeight=Math.max(contentHeight,top+(int)(10*scale));}
    private void label(String text,int top){label(()->text,top,ToolkitTheme.palette().muted(),1);}

    private void button(String text,int top,Runnable action){
        int half=(layout.bodyWidth()-8)/2;
        int w=Math.min(layout.bodyWidth(),Math.max(half,ToolkitTheme.textWidth(font,text)+24));
        button(()->text,top,0,w,action);
    }
    private void button(Supplier<String> text,int top,int offset,int w,Runnable action){
        top=settingTop(text.get(),top,20);
        if(top<0)return;
        addAction(text,top,searchTopic==null?offset:0,w,action);
    }
    private Button addAction(Supplier<String> text,int top,int offset,int w,Runnable action){
        Button b=addRenderableWidget(ToolkitButton.action(text.get(),unused->{action.run();persist();updateControls();},layout.bodyX()+offset,layout.bodyY()+top-scroll,w,20));
        controls.add(new Control(b,top,20));contentHeight=Math.max(contentHeight,top+20);
        // Button labels are refreshed through the same render-time supplier list.
        labels.add(new Label(()->{b.setMessage(Component.literal(text.get()));return "";},top,0,1));
        return b;
    }
    private void pair(Supplier<String> a,Runnable aa,Supplier<String> b,Runnable bb,int top){
        int aw=(layout.bodyWidth()-8)/2,bw=layout.bodyWidth()-8-aw;
        button(a,top,0,aw,aa);button(b,top,aw+8,bw,bb);
    }
    private void slider(String name,int top,double value,DoubleConsumer apply){
        slider(name,top,value,1,apply);
    }
    private void slider(String name,int top,double setting,double maximum,DoubleConsumer apply){
        sliderAt(name,top,setting,maximum,0,layout.bodyWidth(),apply);
    }
    private void sliderAt(String name,int top,double setting,double maximum,int offset,int fieldWidth,DoubleConsumer apply){
        top=settingTop(name,top,20);
        if(top<0)return;
        double normalized=setting/maximum;
        labels.add(new Label(()->name,top+6,ToolkitTheme.palette().text(),1,offset+6));
        AbstractSliderButton slider=addRenderableWidget(new AbstractSliderButton(layout.bodyX()+offset+fieldWidth-148,layout.bodyY()+top-scroll,148,20,Component.literal(name),normalized){
            protected void updateMessage(){setMessage(Component.literal(name+": "+Math.round(value*maximum*100)+"%"));}
            protected void applyValue(){apply.accept(value*maximum);updateMessage();}
            private void moveKnob(double mouseX){
                value=Math.clamp((mouseX-getX()-4)/(getWidth()-48),0,1);applyValue();updateMessage();
            }
            public void onClick(MouseButtonEvent e,boolean doubleClick){moveKnob(e.x());}
            protected void onDrag(MouseButtonEvent e,double dx,double dy){moveKnob(e.x());}
            public void onRelease(MouseButtonEvent e){super.onRelease(e);persist();}
            public void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float tick){
                var palette=ToolkitTheme.palette();
                int borderColor=isFocused()?palette.accent():isHovered()?palette.accentTrack():palette.border();
                ToolkitTheme.fillRound(g,getX(),getY(),getWidth(),getHeight(),4,isHoveredOrFocused()?palette.hover():palette.surface());
                ToolkitTheme.outlineRound(g,getX(),getY(),getWidth(),getHeight(),4,borderColor);
                String percent=Math.round(value*maximum*100)+"%";
                ToolkitTheme.text(g,font,percent,getRight()-6-ToolkitTheme.textWidth(font,percent),getY()+6,palette.muted());
                int end=getRight()-44,start=getX()+4,knob=start+(int)((end-start)*value),cy=getY()+10;
                g.fill(start,cy-1,end,cy+1,palette.track());g.fill(start,cy-1,knob,cy+1,palette.accentTrack());
                ToolkitTheme.rounded(g,knob-2,cy-3,4,6,2,palette.accent());
            }
        });slider.setMessage(Component.literal(name+": "+Math.round(setting*100)+"%"));controls.add(new Control(slider,top,20));contentHeight=Math.max(contentHeight,top+20);
    }
    private void toggle(String text,int top,BooleanSupplier state,Runnable action){toggleAt(text,top,0,layout.bodyWidth(),state,action);}
    private void toggle(String text,String description,int top,BooleanSupplier state,Runnable action){
        top=settingTop(text,top,28);
        if(top<0)return;
        var b=addRenderableWidget(ToolkitButton.toggle(text,description,unused->{action.run();persist();updateControls();},layout.bodyX(),layout.bodyY(),layout.bodyWidth(),state));
        controls.add(new Control(b,top,28));contentHeight=Math.max(contentHeight,top+23);
    }
    private void hint(String text,int top){
        if(searchTopic!=null)return;
        top-=topicOffset;
        labels.add(new Label(()->text,top,ToolkitTheme.palette().muted(),ToolkitTheme.MENU_HELP_SCALE/ToolkitTheme.MENU_TEXT_SCALE,6));
        contentHeight=Math.max(contentHeight,top+8);
    }
    private void hintFor(String ownerSetting,Supplier<String> text,int top){
        int resolvedTop;
        if(searchTopic!=null){
            if(!searchSettings.contains(ownerSetting))return;
            resolvedTop=searchTop;
            searchTop+=11;
        }else{
            resolvedTop=top-topicOffset;
        }
        labels.add(new Label(text,resolvedTop,ToolkitTheme.palette().muted(),ToolkitTheme.MENU_HELP_SCALE/ToolkitTheme.MENU_TEXT_SCALE,6));
        contentHeight=Math.max(contentHeight,resolvedTop+8);
    }
    private void toggleCell(String text,int top,int column,BooleanSupplier state,Runnable action){
        int half=(layout.bodyWidth()-10)/2;toggleAt(text,top,column*(half+10),half,state,action);
    }
    private void toggleAt(String text,int top,int offset,int width,BooleanSupplier state,Runnable action){
        top=settingTop(text,top,20);
        if(top<0)return;
        if(searchTopic!=null){offset=0;width=layout.bodyWidth();}
        var b=addRenderableWidget(ToolkitButton.toggle(text,unused->{action.run();persist();updateControls();},layout.bodyX()+offset,layout.bodyY()+top-scroll,width,20,state));
        controls.add(new Control(b,top,20));contentHeight=Math.max(contentHeight,top+20);
    }

    private void boosters(){
        var toolkit=ToolkitConfig.get();
        if(topic("Booster timers & alerts",0)){
            toggleCell("Money timer",16,0,()->toolkit.boosterHud,()->toolkit.boosterHud=!toolkit.boosterHud);
            toggleCell("XP timer",16,1,()->toolkit.xpBoosterHud,()->toolkit.xpBoosterHud=!toolkit.xpBoosterHud);
            label(()->timerStatus(BoosterTimers.Type.MONEY),42,ToolkitTheme.palette().moneyText(),1);
            label(()->timerStatus(BoosterTimers.Type.XP),56,ToolkitTheme.palette().xpText(),1);
            toggle("5-second reminder","Soft highlight when a visible timer is ending.",74,()->toolkit.boosterReminder,()->toolkit.boosterReminder=!toolkit.boosterReminder);
            if(details("Banners, flashes & previews",108)){
                toggle("Money alert",136,()->toolkit.moneyVisualAlert,()->toolkit.moneyVisualAlert=!toolkit.moneyVisualAlert);
                toggle("XP alert",160,()->toolkit.xpVisualAlert,()->toolkit.xpVisualAlert=!toolkit.xpVisualAlert);
                toggle("Ending banner",184,()->toolkit.boosterExpiringAlert,()->toolkit.boosterExpiringAlert=!toolkit.boosterExpiringAlert);
                toggle("Ending screen flash",208,()->toolkit.expiringFlash,()->toolkit.expiringFlash=!toolkit.expiringFlash);
                pair(()->"Preview money",VisualAlertOverlay::previewMoneyAlert,()->"Preview XP",VisualAlertOverlay::previewXpAlert,232);
                button("Preview ending",256,VisualAlertOverlay::previewExpiringAlert);
            }
        }
        if(topic("Coconut alerts",0)){
            toggleCell("Coconut sound",16,0,()->toolkit.coconutSoundEnabled,()->toolkit.coconutSoundEnabled=!toolkit.coconutSoundEnabled);
            toggleCell("Coconut banner",16,1,()->toolkit.coconutVisualAlert,()->toolkit.coconutVisualAlert=!toolkit.coconutVisualAlert);
            toggle("Coconut screen flash",40,()->toolkit.coconutFlash,()->toolkit.coconutFlash=!toolkit.coconutFlash);
            dropdown("Coconut alert sound",64,()->toolkit.audioChoice(ToolkitAudio.Cue.COCONUT).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.COCONUT));
            thresholdField(88);
            hintFor("Minimum boost (%)",()->"0 = every money boost",108);
            pair(()->"Preview sound",CoconutNotifier::preview,()->"Preview coconut",VisualAlertOverlay::previewCoconutAlert,124);
        }
        if(topic("Booster history",0)){
            boosterHistory();
        }
    }

    private void boosterHistory(){
        var history=BoosterStatsManager.history();
        BoosterHistory.Entry detail=boosterHistorySelectedId>=0?history.find(boosterHistorySelectedId):null;
        if(searchTopic==null&&detail!=null){
            var palette=ToolkitTheme.palette();
            ItemStack icon=historyIcon(detail);
            boolean hasIcon=!icon.isEmpty();
            if(hasIcon){
                var badge=addRenderableWidget(ToolkitButton.statCard(detail.source,detail.percentage>0?"+"+detail.percentage+"%":"No boost",detail.itemName,icon,true,layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
                int rel=16-topicOffset;
                controls.add(new Control(badge,rel,badge.getHeight()));
                contentHeight=Math.max(contentHeight,rel+badge.getHeight());
            }else{
                label(()->detail.source,16,palette.text(),1);
                label(detail.itemName,30);
            }
            int top=hasIcon?60:48;
            top=statsCard("Boost",detail.percentage>0?"+"+detail.percentage+"%":"No money boost","Announced: "+(detail.durationSeconds<0?"Unknown":formatDuration(detail.durationSeconds)),Items.EXPERIENCE_BOTTLE,top,false);
            top=statsCard("Booster bonus (est.)",detail.excluded?"Unavailable":"+"+BoosterStatsManager.formatMoney(detail.bonus),"Tracked: "+formatDuration(detail.elapsedSeconds(System.currentTimeMillis())),Items.EMERALD,top,false);
            label(()->detail.status+" · "+HISTORY_DATE.format(Instant.ofEpochMilli(detail.started).atZone(ZoneId.systemDefault())),top+4,palette.muted(),1);
            String note=detail.excluded?detail.exclusionReason:detail.percentage==0?"Effect: "+detail.effect:detail.inferredSource?"Source matched to an item used within 5s.":"Source: "+detail.source;
            label(()->note,top+18,palette.muted(),1);
            return;
        }
        if(searchTopic==null){
            var palette=ToolkitTheme.palette();
            var last=history.latestMoneyBooster();
            int total=BoosterStatsManager.getCoconutTotalEffects(),procs=BoosterStatsManager.getCoconutBoosterProcs();
            label(()->"Latest bonus: "+(last==null?"--":"+"+BoosterStatsManager.formatMoney(last.bonus)+(last.percentage>0?" ("+last.source+" · +"+last.percentage+"%)":"")),16,palette.accent(),1);
            label(()->"Session bonus: +"+BoosterStatsManager.formatMoney(BoosterStatsManager.getSessionBonusEarned())+" · Coconut boosts: "+procs+"/"+total,30,palette.text(),1);
        }
        var money=ModConfig.getInstance();
        setting("Filter",48,()->money.isHistoryMoneyOnly()?"Money boosts only":"All consumables",()->{money.toggleHistoryFilter();boosterHistorySelectedId=-1;});
        int half=(layout.bodyWidth()-8)/2;
        int resetTop=settingTop("Reset totals",72,20);
        if(resetTop>=0){
            addAction(()->System.currentTimeMillis()<boosterResetConfirmUntil?"Confirm reset":"Reset totals",resetTop,0,searchTopic==null?half:layout.bodyWidth(),()->{
                long now=System.currentTimeMillis();
                if(now<boosterResetConfirmUntil){
                    BoosterStatsManager.resetStats();
                    boosterResetConfirmUntil=0;
                    boosterHistorySelectedId=-1;
                }else{
                    boosterResetConfirmUntil=now+3000L;
                }
            });
        }
        int rateTop=settingTop("Rate tests",72,20);
        if(rateTop>=0){
            addAction(()->"Rate tests",rateTop,searchTopic==null?half+8:0,searchTopic==null?layout.bodyWidth()-8-half:layout.bodyWidth(),()->{selectedTopics.put(13,"Rate tests");go(13);});
        }
        if(searchTopic!=null)return;
        var list=history.newestFirst(money.isHistoryMoneyOnly());
        int top=98;
        if(list.isEmpty()){
            emptyCard(top,money.isHistoryMoneyOnly()?"No money boosts recorded yet.":"New item uses will appear here.",
                    "Older totals have no per-item records.");
            return;
        }
        for(var entry:list){
            int rel=top-topicOffset;
            var row=addRenderableWidget(new HistoryRowButton(entry,layout.bodyX(),layout.bodyY(),layout.bodyWidth(),b->{
                boosterHistorySavedScroll=scroll;
                boosterHistorySelectedId=entry.id;
                scroll=0;
                clearBody();buildBody();
            }));
            controls.add(new Control(row,rel,28));
            contentHeight=Math.max(contentHeight,rel+28);
            top+=32;
        }
    }

    private ItemStack historyIcon(BoosterHistory.Entry e){
        if(Minecraft.getInstance().level==null)return ItemStack.EMPTY;
        return boosterHistoryIcons.computeIfAbsent(e.id,k->BoosterSources.icon(e));
    }

    private static String formatDuration(long seconds){
        return seconds<60?seconds+"s":seconds/60+"m "+seconds%60+"s";
    }

    private void farming(){
        var toolkit=ToolkitConfig.get();var money=ModConfig.getInstance();
        if(topic("Crop visibility & HUDs",0)){
            toggle("Clear Harvest textures","Dim immature crops to spot ready plants.",16,ClearHarvest::isEnabled,()->ClearHarvest.toggle(Minecraft.getInstance()));
            toggle("Crop earnings HUD",48,()->toolkit.cropEarningsHud,()->toolkit.cropEarningsHud=!toolkit.cropEarningsHud);
            toggle("Harvest per hour HUD",72,()->toolkit.cropHarvestHud,()->toolkit.cropHarvestHud=!toolkit.cropHarvestHud);
            toggle("Include boosters in crop average",96,money::includesBoostersInAverage,money::toggleAverageBoosters);
            label(CropHarvestTracker::averageLabel,120,ToolkitTheme.palette().accent(),1);
            link("Edit prices",136,PRICES_PAGE,"Currency & farming");
            button("Compare income: Rate tests",164,()->{toolkit.rateTestXp=false;selectedTopics.put(13,"Rate tests");go(13);});
        }
        if(topic("Income sources & shards",0)){
            toggle("Include gold shards in income","Silent farming drops need a held hoe.",16,()->toolkit.includeGoldShards,()->toolkit.includeGoldShards=!toolkit.includeGoldShards);
            toggle("Include Vote Keys in earnings HUD",48,()->toolkit.includeVoteKeys,()->toolkit.includeVoteKeys=!toolkit.includeVoteKeys);
            toggle("Include Realm crop payments","Add harvest rate to earnings only in Realm.",72,()->toolkit.realmCropIncome,()->toolkit.realmCropIncome=!toolkit.realmCropIncome);
            label(GoldShardTracker::label,106,ToolkitTheme.palette().accent(),1);
            label(CropHarvestTracker::realmIncomeLabel,122,ToolkitTheme.palette().accent(),1);
            link("Edit farming prices",142,PRICES_PAGE,"Currency & farming");
        }
    }

    private void fishing(){
        var fishing=ToolkitMod.FISHING;var fishCfg=fishing.settings();var toolkit=ToolkitConfig.get();
        if(topic("Regular fishing",0)){
            toggle("Fishing earnings HUD",16,()->toolkit.fishEarningsHud,()->toolkit.fishEarningsHud=!toolkit.fishEarningsHud);
            setting("Earnings window",40,()->fishCfg.earningsWindow==60?"60 seconds":"5 minutes",()->fishCfg.earningsWindow=fishCfg.earningsWindow==60?300:60);
            label(()->fishCfg.hasPrices()?ToolkitMod.fishingLabel():"Set fish prices to estimate earnings.",64,ToolkitTheme.palette().text(),1);
            biteSoundDropdown("Bite sound",82);
            slider("Bite sound volume",106,fishCfg.biteSoundVolume,FishingConfig.MAX_BITE_SOUND_VOLUME,v->fishCfg.biteSoundVolume=(float)v);
            button("Preview bite sound",130,fishing::previewBite);
            toggle("Depleted area",156,()->fishCfg.warningEnabled,()->{fishCfg.warningEnabled=!fishCfg.warningEnabled;fishing.warningChanged();});
            dropdown("Depleted alert sound",180,()->toolkit.audioChoice(ToolkitAudio.Cue.DEPLETED).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.DEPLETED));
            slider("Fishing alert volume",204,fishCfg.volume,3,v->fishCfg.volume=(float)v);
            button("Preview depleted warning",228,fishing::previewWarning);
            link("Edit fish prices",254,PRICES_PAGE,"Player Warp fish (/pw)");
        }
        if(topic("Void Rod",0)){
            buildVoidRodSettings(16);
        }
        if(topic("Oni Rod",0)){
            buildOniRodSettings(16);
        }
        if(topic("Current Haul",0)){
            haul();
        }
    }

    private void stats(){
        if(topic("Item statistics",0)){
            statsItems();
        }
        if(topic("Rate tests",0)){
            rateTests();
        }
        if(topic("XP & Mining",0)){
            var toolkit=ToolkitConfig.get();
            toggle("XP per hour HUD","Appears while you collect XP.",16,()->toolkit.xpEarningsHud,()->toolkit.xpEarningsHud=!toolkit.xpEarningsHud);
            toggle("Include XP boosters",48,()->toolkit.xpIncludesBoosters,()->toolkit.xpIncludesBoosters=!toolkit.xpIncludesBoosters);
            label(XpTracker::averageLabel,76,ToolkitTheme.palette().xpText(),1);
            button("Measure XP: Rate tests",104,()->{toolkit.rateTestXp=true;openTopic("Rate tests");});
        }
    }

    private void rateTests(){
        var cfg=ToolkitConfig.get();
        boolean xp=RateTracker.isXpSelected();
        boolean busy=RateTracker.isPreparing()||RateTracker.isRunning();
        int half=(layout.bodyWidth()-8)/2;
        int moneyTop=settingTop("Money",16,20);
        if(moneyTop>=0){
            var b=addRenderableWidget(ToolkitButton.pill("Money",unused->{cfg.rateTestXp=false;persist();statsRefresh();},layout.bodyX(),layout.bodyY(),searchTopic==null?half:layout.bodyWidth(),20,!xp));
            controls.add(new Control(b,moneyTop,20));contentHeight=Math.max(contentHeight,moneyTop+20);
        }
        int xpTop=settingTop("Minecraft XP",16,20);
        if(xpTop>=0){
            var b=addRenderableWidget(ToolkitButton.pill("Minecraft XP",unused->{cfg.rateTestXp=true;persist();statsRefresh();},layout.bodyX()+(searchTopic==null?half+8:0),layout.bodyY(),searchTopic==null?layout.bodyWidth()-8-half:layout.bodyWidth(),20,xp));
            controls.add(new Control(b,xpTop,20));contentHeight=Math.max(contentHeight,xpTop+20);
        }
        var durations=RateTracker.Duration.values();
        String[] durNames={"1 min","5 min","Free run"};
        int third=(layout.bodyWidth()-12)/3;
        for(int i=0;i<durations.length;i++){
            final var dur=durations[i];
            int dTop=settingTop(durNames[i],40,20);
            if(dTop>=0){
                int dx=searchTopic==null?layout.bodyX()+i*(third+6):layout.bodyX();
                int dw=searchTopic==null?(i==2?layout.bodyWidth()-2*(third+6):third):layout.bodyWidth();
                var pill=addRenderableWidget(ToolkitButton.pill(durNames[i],unused->{RateTracker.setSelectedDuration(dur);statsRefresh();},dx,layout.bodyY(),dw,20,RateTracker.getSelectedDuration()==dur));
                pill.active=!busy&&!RateTracker.isSettling();
                controls.add(new Control(pill,dTop,20));contentHeight=Math.max(contentHeight,dTop+20);
            }
        }
        toggle("Rate test HUD",66,()->cfg.rateTestHud,()->cfg.rateTestHud=!cfg.rateTestHud);
        int nextTop=90;
        if(xp||searchTopic!=null){
            toggle("Include XP boosters",90,()->cfg.xpIncludesBoosters,()->cfg.xpIncludesBoosters=!cfg.xpIncludesBoosters);
            nextTop=114;
        }
        if(searchTopic==null){
            var palette=ToolkitTheme.palette();
            String status=RateTracker.isPreparing()?"Starting in "+RateTracker.getPrepCountdownSeconds()+"s"
                :RateTracker.isRunning()?"Running · "+RateTracker.getElapsedSeconds()+"s"
                :RateTracker.isSettling()&&!xp?"Settling shop transactions..."
                :RateTracker.isCompleted()?"Completed · "+RateTracker.getElapsedSeconds()+"s":"Ready to start";
            label(()->status,nextTop,palette.text(),1);
            boolean boosted=cfg.xpIncludesBoosters;
            String rateLabel=xp?(boosted?"XP rate / hour":"Base XP / hour"):(cfg.includeGoldShards?"Base + shards / hour":"Base rate / hour");
            String gainedLabel=xp?(boosted?"XP gained":"Base XP gained"):(cfg.includeGoldShards?"Base + shard value":"Base earned");
            String gainedVal=xp?XpTracker.format(RateTracker.getXpEarned(boosted)):BoosterStatsManager.formatMoney(RateTracker.getBaseEarned());
            String thirdLabel=xp?"XP booster bonus":"Shop trades excluded";
            String thirdVal=xp?XpTracker.format(RateTracker.getXpEarned(true)-RateTracker.getXpEarned(false)):String.valueOf(RateTracker.getExcludedTransactions());
            label(()->rateLabel+": "+RateTracker.formatDisplayedRate(),nextTop+16,palette.accent(),1);
            label(()->gainedLabel+": "+gainedVal,nextTop+30,palette.text(),1);
            label(()->thirdLabel+": "+thirdVal,nextTop+44,palette.muted(),1);
            hint(xp?"XP bar points; losses are ignored.":(RateTracker.isMoneyEstimated()?"~ Rounded balance; ":"Base rate; ")+RateTracker.getShardsEarned()+" shards ("+(cfg.includeGoldShards?"included":"excluded")+").",nextTop+60);
            nextTop+=78;
        }
        int startTop=settingTop("Start test",nextTop,20);
        if(startTop>=0){
            var startBtn=addAction(()->RateTracker.isPreparing()?"Cancel countdown":busy?"Stop test":"Start test",startTop,0,layout.bodyWidth(),()->{
                if(RateTracker.isRunning()||RateTracker.isPreparing()){
                    RateTracker.stop();
                    statsRefresh();
                }else{
                    RateTracker.startCountdown();
                    persist();
                    Minecraft.getInstance().setScreenAndShow(null);
                }
            });
            startBtn.active=!RateTracker.isSettling()&&Minecraft.getInstance().level!=null;
        }
    }

    private void statsRefresh(){
        String focused=getFocused() instanceof AbstractWidget w?w.getMessage().getString():null;
        clearBody();buildBody();
        if(focused!=null)for(var row:controls)if(row.widget().visible&&row.widget().getMessage().getString().equals(focused)){setFocused(row.widget());break;}
    }

    private void statsNextArea(){statsArea=statsArea==null?ItemStatsLocation.OVERWORLD:statsArea==ItemStatsLocation.OVERWORLD?ItemStatsLocation.REALM:statsArea==ItemStatsLocation.REALM?ItemStatsLocation.UNKNOWN:null;scroll=0;statsRefresh();}
    private String statsAreaName(){return statsArea==null?"All":statsArea==ItemStatsLocation.REALM?"Realm":statsArea==ItemStatsLocation.UNKNOWN?"Unknown":statsArea.label();}
    private ItemStatsHistory.Totals statsTotals(String id){return ItemStatsTracker.history().totals(id,statsArea);}

    @Override public void tick(){
        super.tick();
        if(pricingRevision!=PricingSync.revision()&&!editingSetting()&&dropdown==null&&!isDragging()&&page!=5){
            pricingRevision=PricingSync.revision();
            boolean searchFocused=getFocused()==searchBox;
            rebuildWidgets();
            if(searchFocused)setFocused(searchBox);
        }
        if(page!=5&&!ToolkitAppearance.menu().equals(appearance)&&dropdown==null&&bindingTarget==0&&!isDragging()){
            // Keep an active settings field intact until the player finishes editing.
            if(!(getFocused() instanceof EditBox)||getFocused()==searchBox){
                boolean searchFocused=getFocused()==searchBox;
                rebuildWidgets();
                if(searchFocused)setFocused(searchBox);
            }
        }
        long now=System.currentTimeMillis();
        if(query.isBlank()&&dropdown==null&&bindingTarget==0){
            long interval=(page==13&&"Rate tests".equals(selectedTopics.get(13))&&(RateTracker.isPreparing()||RateTracker.isRunning()||RateTracker.isSettling()))?500:1000;
            if((page==13||(page==1&&"Booster history".equals(selectedTopics.get(1))))&&now-statsUpdated>=interval){
                statsUpdated=now;
                statsRefresh();
            }
        }
        if(!haulAmounts.isEmpty()&&ToolkitConfig.get().liveFishPrices&&haulMarket!=FishMarketPrices.INSTANCE.state())refreshHaul();
    }

    boolean editingSetting(){return getFocused() instanceof EditBox&&getFocused()!=searchBox;}

    private static String statsTime(long ms){
        long seconds=ms/1000;
        if(seconds>=3600)return String.format(Locale.ROOT,"%dh %02dm",seconds/3600,seconds/60%60);
        if(seconds>=60)return String.format(Locale.ROOT,"%dm %02ds",seconds/60,seconds%60);
        return seconds+"s";
    }
    private static String statsDate(long ms){return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd MMM HH:mm"));}
    private static String statsMoney(double cash){return BoosterStatsManager.formatMoney(cash);}
    private static double statsCropPrice(){var config=ToolkitConfig.get();return config.realmCropIncome?config.realmIgmPerMillion():0;}
    private static boolean statsWithBoosters(){return ModConfig.getInstance().includesBoostersInAverage();}
    private static double statsIncome(ItemStatsHistory.Totals totals){
        var config=ToolkitConfig.get();
        return totals.income(!statsWithBoosters(),config.includeGoldShards,config.goldShardIgm(),statsCropPrice());
    }
    private static String statsRate(ItemStatsHistory.Totals totals,double value){return statsMoney(totals.hourly(value))+"/h";}
    private static String statsRate(ItemStatsHistory.Totals totals){return statsRate(totals,statsIncome(totals));}
    private static String statsCount(long count,String unit){return String.format(Locale.ROOT,"%,d %s",count,unit);}

    private int statsCard(String title,String value,String detail,Item item,int top,boolean summary){
        int relTop=top-topicOffset;
        var card=addRenderableWidget(ToolkitButton.statCard(title,value,detail,new ItemStack(item),summary,layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
        controls.add(new Control(card,relTop,card.getHeight()));
        contentHeight=Math.max(contentHeight,relTop+card.getHeight());
        return top+card.getHeight()+4;
    }

    private void statsBackFromSession(){
        statsSessionId=null;scroll=statsSessionScroll;statsRefresh();
    }

    private void statsSession(ItemStatsHistory.Session session,ItemStatsHistory.Profile profile){
        var palette=ToolkitTheme.palette();
        var totals=session.totals();
        var config=ToolkitConfig.get();
        double cash=statsWithBoosters()?totals.cash():totals.baseCash();
        double cropValue=totals.realmCropValue(statsCropPrice());
        double shardValue=config.includeGoldShards?totals.shards()*config.goldShardIgm():0;
        label(()->profile.title(),16,palette.text(),1);
        label(statsDate(session.started)+" · "+statsTime(totals.elapsed())+" · "+session.location.label()+" · "+session.status,30);
        int top=statsCard("Income per hour",statsRate(totals),statsMoney(statsIncome(totals))+" total · "+(statsWithBoosters()?"With boosters":"Without boosters"),Items.GOLD_INGOT,46,true);
        label(()->"Income breakdown",top+4,palette.text(),1);
        top+=18;
        if(totals.cash()>0){
            String split=statsRate(totals,totals.baseCash())+" base · "+statsRate(totals,Math.max(0,totals.cash()-totals.baseCash()))+" booster";
            top=statsCard("Cash",statsRate(totals,cash),split,Items.EMERALD,top,false);
        }
        if(cropValue>0){
            top=statsCard("Realm crops",statsRate(totals,cropValue),statsCount(totals.realmCrops(),"harvested")+" · "+statsMoney(cropValue)+" estimated",Items.WHEAT,top,false);
        }
        if(shardValue>0){
            top=statsCard("Gold shards",statsRate(totals,shardValue),statsCount(totals.shards(),"collected")+" · "+CropHarvestTracker.format(totals.hourly(totals.shards()))+" shards/h",Items.GOLD_NUGGET,top,false);
        }
        if(totals.cash()==0&&cropValue==0&&shardValue==0){
            label("No income from the enabled sources in this session.",top);
            top+=16;
        }
        boolean showShardCounts=totals.shards()>0&&shardValue==0;
        if(totals.crops()==0&&!showShardCounts&&totals.fish()==0)return;
        label(()->"Harvest & drops",top+4,palette.text(),1);
        top+=18;
        if(totals.crops()>0){
            String rate=CropHarvestTracker.format(totals.hourly(totals.crops()))+" crops/h";
            top=statsCard("Crops harvested",rate,statsCount(totals.crops(),"harvested"),Items.WHEAT,top,false);
        }
        if(showShardCounts){
            String rate=CropHarvestTracker.format(totals.hourly(totals.shards()))+" shards/h";
            String detail=statsCount(totals.shards(),"collected")+" · "+(config.includeGoldShards?"Set a shard price":"Excluded from income");
            top=statsCard("Gold shards",rate,detail,Items.GOLD_NUGGET,top,false);
        }
        if(totals.fish()>0){
            String rate=CropHarvestTracker.format(totals.hourly(totals.fish()))+" fish/h";
            String detail=statsCount(totals.fish(),"caught");
            if(totals.fishValue()>0)detail+=" · "+statsRate(totals,totals.fishValue())+" saved estimate";
            statsCard("Fish caught",rate,detail,Items.COD,top,false);
        }
    }

    private void currentItemButton(int rawTop){
        int top=settingTop("Current item",rawTop,20);
        if(top<0)return;
        int w=searchTopic==null?(layout.bodyWidth()-8)/2:layout.bodyWidth();
        var button=addAction(()->"Current item",top,0,w,()->{
            statsProfileId=ItemStatsTracker.currentItem();
            statsSessionId=null;
            if(statsProfileId!=null)statsArea=null;
            scroll=0;
            if(query.isBlank())statsRefresh();
            else{
                selectedTopics.put(13,"Item statistics");
                page=13;
                searchBox.setValue("");
            }
        });
        button.active=ItemStatsTracker.currentItem()!=null;
        button.setTooltip(Tooltip.create(Component.literal("Available after the held tool records earnings.")));
    }

    private void statsAreaButton(int rawTop,int offset,int w){
        int top=settingTop("Area",rawTop,20);
        if(top<0)return;
        addAction(()->"Area: "+statsAreaName(),top,searchTopic==null?offset:0,searchTopic==null?w:layout.bodyWidth(),this::statsNextArea);
    }

    private void statsItems(){
        if(searchTopic!=null){
            currentItemButton(16);
            statsAreaButton(16,0,layout.bodyWidth());
            return;
        }
        var history=ItemStatsTracker.history();var profile=history.profile(statsProfileId);
        if(profile==null){
            statsProfileId=null;statsSessionId=null;
            currentItemButton(16);
            int w=(layout.bodyWidth()-8)/2;
            statsAreaButton(16,w+8,w);
            label("Items appear after their first earnings, harvest or catch.",44);
            label(ItemStatsTracker::message,60,ToolkitTheme.palette().muted(),0.85f);
            int top=76;
            var profiles=history.visibleProfiles(ItemStatsTracker.scope(),statsArea);
            if(profiles.isEmpty())emptyCard(top,"No earnings recorded here yet.","Tracking starts automatically on first drop or catch.");
            for(var p:profiles){
                var totals=statsTotals(p.id);
                String drops=totals.shards()>0||totals.fish()==0?totals.shards()+" shards":totals.fish()+" catches";
                String subtitle=totals.sessions()+" sessions · "+statsRate(totals)+" · "+drops;
                var stack=ItemStatsTracker.icon(p);
                var row=addRenderableWidget(ToolkitButton.seasonalCard(p.title(),subtitle,stack,history.recording(p.id),b->{statsProfileId=p.id;scroll=0;statsRefresh();},layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
                if(!stack.isEmpty())statsItemTooltips.put(row,stack);
                else row.setTooltip(Tooltip.create(Component.literal(p.name+" · Saved item details unavailable")));
                int rel=top-topicOffset;
                controls.add(new Control(row,rel,32));contentHeight=Math.max(contentHeight,rel+32);top+=36;
            }
            return;
        }
        if(statsSessionId!=null){
            var session=history.sessions(profile.id).stream().filter(s->s.id.equals(statsSessionId)).findFirst().orElse(null);
            if(session!=null){statsSession(session,profile);return;}
            statsSessionId=null;
        }
        statsAreaButton(16,0,layout.bodyWidth());
        var palette=ToolkitTheme.palette();
        var totals=statsTotals(profile.id);
        label(()->profile.title(),44,palette.text(),1);
        String summary=totals.sessions()+(totals.sessions()==1?" session":" sessions")+" · "+statsTime(totals.elapsed());
        if(history.recording(profile.id))summary+=" · Recording";
        int top=statsCard("Average income per hour",statsRate(totals),summary,Items.GOLD_INGOT,60,true);
        label(()->"Sessions",top+5,palette.text(),1);
        top+=19;
        var sessions=history.sessions(profile.id,statsArea);
        if(sessions.isEmpty())emptyCard(top,"No sessions in this area yet.","Switch Area above or keep farming or fishing here.");
        for(var session:sessions){
            var row=addRenderableWidget(ToolkitButton.sessionCard(statsDate(session.started),statsTime(session.elapsed()),statsRate(session.totals()),
                b->{statsSessionScroll=scroll;statsSessionId=session.id;scroll=0;statsRefresh();},layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
            int rel=top-topicOffset;
            controls.add(new Control(row,rel,row.getHeight()));
            contentHeight=Math.max(contentHeight,rel+row.getHeight());
            top+=row.getHeight()+4;
        }
    }

    private void haul(){
        if(searchTopic!=null){
            button("Open Current Haul",16,()->{selectedTopics.put(3,"Current Haul");page=3;searchBox.setValue("");});
            if(searchSettings.contains("Sell bonuses")){
                button("Sell bonuses",40,()->{
                    expandedDetails.add("3/Current Haul/Sell bonuses");
                    selectedTopics.put(3,"Current Haul");page=3;searchBox.setValue("");
                });
            }
            return;
        }
        var haul=CurrentHaul.get();
        var config=ToolkitConfig.get();
        var total=haul.totals();
        haulMarket=FishMarketPrices.INSTANCE.state();
        var value=total.value(config);
        var colors=ToolkitTheme.palette();
        int top=16;
        if(confirmingHaulReset){
            label("Reset all saved scans?",top);
            pair(()->"Confirm reset",()->{haul.reset();confirmingHaulReset=false;scroll=0;refreshHaul();},
                    ()->"Cancel",()->{confirmingHaulReset=false;refreshHaul();},top+12);
            top+=39;
        }
        if(total.fish()>0){
            var players=total.playerShops(config,haulMarket);
            var sale=CurrentHaul.estimateSell(value,players,config);
            int panelTop=top;
            top=haulFishRows(total.breakdown(config),top+2,colors)+(layout.compact()?1:4);
            String sellStatus=value.partial()?" · partial":"";
            addHaulAmount(top,"Base /sell"+sellStatus,CompactMoney.display(value.igm())+" IGM",colors.muted(),colors.text());
            top+=HAUL_ROW_STEP;
            addHaulAmount(top,"/sell with bonuses ("+sale.percent()+"%)"+sellStatus,
                    CompactMoney.display(sale.gross())+" IGM",colors.text(),colors.accent());
            top+=HAUL_ROW_STEP;
            String shopTotal=players.unpricedFish()==total.fish()?"Price missing":CompactMoney.display(players.igm())+" IGM";
            if(!players.partial())shopTotal+=" · "+players.gcOffer(config.prices);
            addHaulAmount(top,players.partial()?"Player shops · partial":"Player shops (best)",shopTotal,colors.text(),colors.accent());
            top+=14;
            addHaulPanel(panelTop,top-panelTop);

            top+=6;
            int profitTop=top;
            top+=2;
            double profit=sale.boosterProfit();
            boolean complete=!value.partial()&&!players.partial();
            String verdict=!complete?"Prices missing":profit>0?"Worth it":profit<0?"Skip booster":"Break even";
            String gain=complete?(profit>0?"+":"")+CompactMoney.display(profit)+" IGM":"—";
            int profitColor=complete?(profit>0?colors.moneyText():profit<0?colors.error():colors.text()):colors.text();
            int verdictColor=complete?(profit>0?colors.moneyText():profit<0?colors.error():colors.muted()):colors.muted();
            addHaulAmount(top,"Booster profit",gain,colors.text(),profitColor);
            top+=HAUL_ROW_STEP;
            String cost="Cost "+CurrentHaul.SELL_BOOSTER_GC+" GC · "+CompactMoney.display(sale.boosterCost())+" IGM";
            addHaulAmount(top,verdict,cost,verdictColor,colors.muted());
            top+=15;
            addHaulPanel(profitTop,top-profitTop);
            top+=7;
        }else{
            top=emptyCard(top,"No fish scanned yet.","Scans calculate /sell bonuses and player-shop profit.");
        }
        int pricesWidth=Math.min(108,layout.bodyWidth()/3);
        int pricesX=layout.bodyWidth()-pricesWidth;
        boolean showBonuses=details("Sell bonuses",top,pricesX-8);
        button(()->"Edit fish prices",top,pricesX,pricesWidth,()->{selectedTopics.put(PRICES_PAGE,"Server Shop fish (/sell)");go(PRICES_PAGE);});
        top+=26;
        if(showBonuses){
            for(var bonus:CurrentHaul.SellBonus.values()){
                toggle(bonus.label,top,()->config.haulSellBonusEnabled(bonus),()->{
                    config.setHaulSellBonus(bonus,!config.haulSellBonusEnabled(bonus));
                    refreshHaul();
                });
                top+=22;
            }
        }
        var entries=haul.entries();
        if(!entries.isEmpty()){
            label("Saved scans · "+entries.size(),top);
            top+=14;
        }
        if(value.unpricedFish()>0){label(value.unpricedFish()+" fish missing /sell values",top);top+=12;}
        if(value.unknownBoxes()>0){
            long boxes=value.unknownBoxes();
            label(boxes+" shulker"+(boxes==1?"":"s")+" without data",top);
            top+=12;
        }
        if(!haul.error().isEmpty()){
            label(haul::error,top,colors.error(),1);
            top+=14;
        }
        var key=ToolkitMod.earningsDetailsKey;
        label(key.isUnbound()?"Set the Chest scan & details key in Keybinds."
                :"Hold "+key.getTranslatedKeyMessage().getString()+" in an open chest to add it.",top);
        top+=16;
        for(var entry:entries.reversed())top=haulScanCard(haul,entry,config,colors,top);
    }

    private int haulFishRows(List<CurrentHaul.FishLine> rows,int top,ToolkitPalette colors){
        int width=layout.bodyWidth();
        int columnGap=8;
        int halfWidth=(width-columnGap)/2;
        boolean twoColumns=rows.size()>1&&rows.stream().allMatch(row->
                (font.width(haulFishName(row))+font.width(haulFishAmount(row)))*ToolkitTheme.MENU_HELP_SCALE+37<=halfWidth);
        int columns=twoColumns?2:1,cellWidth=twoColumns?halfWidth:width;
        int rowStep=9;
        for(int i=0;i<rows.size();i++){
            var row=rows.get(i);
            int offset=i%columns*(cellWidth+columnGap);
            haulAmounts.add(new HaulAmount(ToolkitLayout.settingY(top-topicOffset+(i/columns)*rowStep),
                    haulFishName(row),haulFishAmount(row),new ItemStack(row.fish().icon),
                    row.color()==0?colors.text():row.color(),colors.muted(),offset,cellWidth,11));
        }
        return top+((rows.size()+columns-1)/columns)*rowStep;
    }

    private static String haulFishName(CurrentHaul.FishLine row){
        return String.format(Locale.ROOT,"%,d %s",row.count(),row.label());
    }

    private static String haulFishAmount(CurrentHaul.FishLine row){
        return row.unitPrice()==0?"Value missing":CompactMoney.display(row.igm())+" IGM";
    }

    private int haulScanCard(CurrentHaul haul,CurrentHaul.Entry entry,ToolkitConfig config,ToolkitPalette colors,int top){
        int relativeTop=top-topicOffset;
        addHaulPanel(top,29);
        String name=ToolkitTheme.clipText(font,Component.literal(entry.name()),Math.max(0,layout.bodyWidth()-36));
        labels.add(new Label(()->name,relativeTop+5,colors.text(),1,8));
        var value=entry.contents().value(config);
        String metadata=String.format(Locale.ROOT,"%,d fish · %s IGM%s · %s",entry.contents().fish(),
                CompactMoney.display(value.igm()),value.partial()?" (partial)":"",entry.time());
        labels.add(new Label(()->metadata,relativeTop+16,colors.muted(),1,8));
        var remove=addRenderableWidget(ToolkitButton.closeAction("Remove scan #"+entry.id(),b->{
            haul.remove(entry.id());
            refreshHaul();
        },layout.bodyX()+layout.bodyWidth()-21,layout.bodyY(),18));
        remove.setTooltip(Tooltip.create(Component.literal("Remove "+entry.name())));
        controls.add(new Control(remove,relativeTop+1,18));
        return top+34;
    }

    private int emptyCard(int top,String title,String subtitle){
        var palette=ToolkitTheme.palette();
        int rel=top-topicOffset;
        addHaulPanel(top,30);
        labels.add(new Label(()->title,rel+6,palette.text(),1,8));
        labels.add(new Label(()->subtitle,rel+18,palette.muted(),ToolkitTheme.MENU_HELP_SCALE/ToolkitTheme.MENU_TEXT_SCALE,8));
        return top+36;
    }

    private void addHaulPanel(int top,int height){
        top-=topicOffset;
        haulPanels.add(new HaulPanel(ToolkitLayout.settingY(top),ToolkitLayout.settingY(top+height)-ToolkitLayout.settingY(top)));
        contentHeight=Math.max(contentHeight,top+height);
    }

    private void addHaulAmount(int top,String title,String amount,int titleColor,int amountColor){
        top-=topicOffset;
        haulAmounts.add(new HaulAmount(ToolkitLayout.settingY(top),title,amount,ItemStack.EMPTY,
                titleColor,amountColor,0,layout.bodyWidth(),HAUL_ROW_HEIGHT));
        contentHeight=Math.max(contentHeight,top+HAUL_ROW_HEIGHT);
    }

    private void extractHaulAmounts(GuiGraphicsExtractor g){
        int left=layout.bodyX();
        for(var row:haulAmounts){
            if(!layout.fits(row.top(),row.height(),scroll))continue;
            int y=layout.bodyY()+row.top()-scroll;
            int titleX=left+row.offset()+7, right=left+row.offset()+row.width()-7;
            int textY=y+5;
            float scale=ToolkitTheme.MENU_TEXT_SCALE;
            if(!row.icon().isEmpty()){
                g.pose().pushMatrix();
                g.pose().translate(titleX,y);
                g.pose().scale(.625f,.625f);
                g.item(row.icon(),0,0);
                g.pose().popMatrix();
                titleX+=14;
                textY=y+2;
                scale=ToolkitTheme.MENU_HELP_SCALE;
            }
            int amountX=right-(int)Math.ceil(font.width(row.amount())*scale);
            int titleWidth=(int)(Math.max(0,amountX-titleX-8)/scale);
            String title=font.substrByWidth(Component.literal(row.title()),titleWidth).getString();
            ToolkitTheme.text(g,font,title,titleX,textY,row.titleColor(),scale);
            ToolkitTheme.text(g,font,row.amount(),amountX,textY,row.amountColor(),scale);
        }
    }

    private void extractHaulPanels(GuiGraphicsExtractor g){
        var colors=ToolkitTheme.palette();
        int left=layout.bodyX(),width=layout.bodyWidth();
        for(var card:haulPanels){
            int offset=card.top()-scroll;
            if(offset>=layout.viewport()||offset+card.height()<=0)continue;
            int y=layout.bodyY()+offset;
            ToolkitTheme.fillRound(g,left,y,width,card.height(),4,colors.surface());
            ToolkitTheme.outlineRound(g,left,y,width,card.height(),4,colors.border());
        }
    }

    private void refreshHaul(){
        String focused=getFocused() instanceof AbstractWidget w?w.getMessage().getString():null;
        clearBody();buildBody();
        if(focused!=null)for(var row:controls)if(row.widget().visible&&row.widget().getMessage().getString().equals(focused)){
            setFocused(row.widget());break;
        }
    }

    public int buildVoidRodSettings(int top){
        var fishing=ToolkitMod.FISHING;var fishCfg=fishing.settings();var toolkit=ToolkitConfig.get();
        toggleCell("Ready to reel",top,0,()->fishCfg.depthEnabled,()->fishCfg.depthEnabled=!fishCfg.depthEnabled);
        toggleCell("Snapped line (Void Rod)",top,1,()->fishCfg.snapEnabled,()->fishCfg.snapEnabled=!fishCfg.snapEnabled);
        top+=24;
        dropdown("Ready alert sound",top,()->toolkit.audioChoice(ToolkitAudio.Cue.READY).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.READY));
        top+=24;
        dropdown("Snap alert sound",top,()->toolkit.audioChoice(ToolkitAudio.Cue.SNAP).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.SNAP));
        top+=24;
        label("Target depth for the Void Rod reel alert.",top);
        top+=14;
        reelDepth(top);
        top+=38;
        slider("Fishing alert volume",top,fishCfg.volume,3,v->fishCfg.volume=(float)v);
        top+=24;
        pair(()->"Preview ready",fishing::previewDepth,()->"Preview snap",fishing::previewSnap,top);
        top+=24;
        return top;
    }

    private void reelDepth(int top){
        top=settingTop("Reel depth",top,38);
        if(top<0)return;
        var config=ToolkitMod.FISHING.settings();
        labels.add(new Label(()->"Reel depth: "+(int)config.target+" blocks",top,ToolkitTheme.palette().text(),1,6));
        int w=(layout.bodyWidth()-8)/2;
        addAction(()->"- 1 block",top+14,0,w,()->config.target=Math.max(1,config.target-1));
        addAction(()->"+ 1 block",top+14,w+8,w,()->config.target=Math.min(1000,config.target+1));
    }

    public int buildOniRodSettings(int top){
        var fishing=ToolkitMod.FISHING;
        var fishCfg=fishing.settings();
        var toolkit=ToolkitConfig.get();
        toggle("Oni Rod full-energy chime","Two rising cues lead into the full-energy chime.",top,()->fishCfg.oniEnergyAlert,()->fishCfg.oniEnergyAlert=!fishCfg.oniEnergyAlert);
        toggle("Fishing earnings HUD",top+32,()->toolkit.fishEarningsHud,()->toolkit.fishEarningsHud=!toolkit.fishEarningsHud);
        label("Fishing HUD uses up to 1 hour of Oni rewards.",top+56);
        int next=top+76;
        if(details("Chime sound selection",next)){
            dropdown("Two away sound",next+28,()->toolkit.audioChoice(ToolkitAudio.Cue.ONI_TWO).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.ONI_TWO));
            dropdown("One away sound",next+52,()->toolkit.audioChoice(ToolkitAudio.Cue.ONI_ONE).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.ONI_ONE));
            dropdown("Full energy sound",next+76,()->toolkit.audioChoice(ToolkitAudio.Cue.ONI_FULL).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.ONI_FULL));
            next+=104;
        }else{
            next+=26;
        }
        pair(()->"Preview two away",()->fishing.previewOniCue(FishingSignals.OniCue.TWO_AWAY),
            ()->"Preview one away",()->fishing.previewOniCue(FishingSignals.OniCue.ONE_AWAY),next);
        button("Preview full energy",next+24,()->fishing.previewOniCue(FishingSignals.OniCue.FULL));
        link("Edit fish prices",next+48,PRICES_PAGE,"Player Warp fish (/pw)");
        return next+72;
    }

    public int buildBoneLeggingsSettings(int top){
        var cfg=ToolkitConfig.get();
        toggle("HUD overlay",top,()->cfg.boneLeggingsHud,()->cfg.boneLeggingsHud=!cfg.boneLeggingsHud);
        toggle("Audio chime alert",top+24,()->cfg.boneLeggingsSpeedAlert,()->cfg.boneLeggingsSpeedAlert=!cfg.boneLeggingsSpeedAlert);
        dropdown("Speed chime sound",top+48,()->cfg.audioChoice(ToolkitAudio.Cue.SPEED).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.SPEED));
        button("Reposition HUD overlay",top+72,()->go(5));
        if(details("Display appearance",top+104)){
            toggle("Always visible",top+132,()->cfg.boneLeggingsAlwaysVisible,()->cfg.boneLeggingsAlwaysVisible=!cfg.boneLeggingsAlwaysVisible);
            setting("Display style",top+156,()->BoneLeggingsTracker.styleName(cfg.boneLeggingsHudStyle),()->cfg.boneLeggingsHudStyle=(cfg.boneLeggingsHudStyle+1)%4);
            toggle("Subtle background",top+180,()->cfg.boneLeggingsBackground,()->cfg.boneLeggingsBackground=!cfg.boneLeggingsBackground);
            hintFor("Subtle background",()->"Uses Minecraft's Speed / Regen effect icons.",top+204);
            return top+224;
        }
        return top+128;
    }

    private void hudOverlays(){
        var cfg=ToolkitConfig.get();
        if(topic("All HUD elements",0)){
            int half=(layout.bodyWidth()-8)/2;
            int editTop=settingTop("Edit HUD positions",16,20);
            if(editTop>=0){
                addAction(()->"Edit HUD positions",editTop,0,searchTopic==null?half:layout.bodyWidth(),()->go(5));
            }
            int resetTop=settingTop("Reset HUD positions",16,20);
            if(resetTop>=0){
                addAction(()->System.currentTimeMillis()<hudResetConfirmUntil?"Confirm reset":"Reset HUD positions",resetTop,searchTopic==null?half+8:0,searchTopic==null?layout.bodyWidth()-8-half:layout.bodyWidth(),()->{
                    long now=System.currentTimeMillis();
                    if(now<hudResetConfirmUntil){
                        resetHudPositions();
                        hudResetConfirmUntil=0;
                    }else{
                        hudResetConfirmUntil=now+3000L;
                    }
                });
            }
            toggleCell("Money timer",44,0,()->cfg.boosterHud,()->cfg.boosterHud=!cfg.boosterHud);
            toggleCell("XP timer",44,1,()->cfg.xpBoosterHud,()->cfg.xpBoosterHud=!cfg.xpBoosterHud);
            toggleCell("Crop earnings",68,0,()->cfg.cropEarningsHud,()->cfg.cropEarningsHud=!cfg.cropEarningsHud);
            toggleCell("Fishing earnings",68,1,()->cfg.fishEarningsHud,()->cfg.fishEarningsHud=!cfg.fishEarningsHud);
            toggleCell("XP per hour",92,0,()->cfg.xpEarningsHud,()->cfg.xpEarningsHud=!cfg.xpEarningsHud);
            toggleCell("Harvest / hour",92,1,()->cfg.cropHarvestHud,()->cfg.cropHarvestHud=!cfg.cropHarvestHud);
            toggleCell("Bone Leggings",116,0,()->cfg.boneLeggingsHud,()->cfg.boneLeggingsHud=!cfg.boneLeggingsHud);
            toggleCell("Treasure chest timer",116,1,()->cfg.treasureChestHud,()->cfg.treasureChestHud=!cfg.treasureChestHud);
            toggleCell("Voice & music status",140,0,()->cfg.voiceMusicHud,()->cfg.voiceMusicHud=!cfg.voiceMusicHud);
            toggleCell("Rate test info",140,1,()->cfg.rateTestHud,()->cfg.rateTestHud=!cfg.rateTestHud);
            toggleCell("Potion icons",164,0,()->cfg.showStatusEffects,()->cfg.showStatusEffects=!cfg.showStatusEffects);
        }
        if(topic("Bone Leggings",0)){
            buildBoneLeggingsSettings(16);
        }
        if(topic("Seasonal cooldowns",0)){
            toggle("Soulmate","Play a sound when the ability is ready again.",16,
                ()->cfg.soulmateCooldownSound,()->cfg.soulmateCooldownSound=!cfg.soulmateCooldownSound);
            toggle("Shuffle Deck",48,()->cfg.shuffleDeckCooldownSound,()->cfg.shuffleDeckCooldownSound=!cfg.shuffleDeckCooldownSound);
            toggle("Other seasonal abilities",72,()->cfg.otherSeasonalCooldownSounds,()->cfg.otherSeasonalCooldownSounds=!cfg.otherSeasonalCooldownSounds);
            var cue=ToolkitAudio.Cue.SEASONAL_COOLDOWN;
            dropdown("Cooldown sound",104,()->cfg.audioChoice(cue).label,anchor->openAudioSamples(anchor,cue));
            button("Preview cooldown sound",128,()->ToolkitAudio.preview(cue));
        }
        if(topic("Treasure chests",0)){
            toggle("Treasure chest timer","Open the treasure menu to sync the countdown.",16,()->cfg.treasureChestHud,()->cfg.treasureChestHud=!cfg.treasureChestHud);
            toggle("Only show last 30 seconds",48,()->cfg.treasureLastThirtySeconds,()->cfg.treasureLastThirtySeconds=!cfg.treasureLastThirtySeconds);
            toggle("Show discovered chests",72,()->cfg.treasureShowChests,()->cfg.treasureShowChests=!cfg.treasureShowChests);
            toggle("Reward pool estimates",96,()->cfg.treasureInferOpens,()->cfg.treasureInferOpens=!cfg.treasureInferOpens);
            int next=156;
            if(details("Appearance & timing",128)){
                toggle("Treasure background",156,()->cfg.treasureBackground,()->cfg.treasureBackground=!cfg.treasureBackground);
                setting("Chest details duration",180,()->cfg.treasureDetailsSeconds+"s",()->cfg.treasureDetailsSeconds=cfg.treasureDetailsSeconds>=300?30:cfg.treasureDetailsSeconds+30);
                setting("Treasure HUD scale",204,()->Math.round(cfg.treasureScale*100)+"%",()->cfg.treasureScale=cfg.treasureScale>=1.5?.6:Math.min(1.5,Math.round((cfg.treasureScale+.1)*10)/10.0));
                next=232;
            }
            if(details("How tracking works",next)){
                label("Later two-hour cycles are marked as estimates.",next+28);
                label("0–1 opens: zero confirmed, one possible.",next+44);
                label("Unassigned rewards may belong to unseen chests.",next+60);
                label("Discoveries and rewards are tracked while online.",next+76);
            }
        }
        if(topic("Voice & music",0)){
            toggle("Voice & music status","Shows source switches, mute state and input warnings.",16,()->cfg.voiceMusicHud,()->cfg.voiceMusicHud=!cfg.voiceMusicHud);
            label("Use Sonar Stream as the voice microphone for music.",56);
            label("Voice-chat mute stops every source in the mix.",76);
            label("Sonar source switches select music, mic or both.",96);
            label("Status shows routing; it does not confirm delivery.",116);
            button("Edit HUD positions",148,()->go(5));
        }
    }

    private ToolkitAudio.Cue audioCue=ToolkitAudio.Cue.BITE;
    private void utilities(){
        var cfg=ToolkitConfig.get();var options=Minecraft.getInstance().options;
        if(topic("Keybinds",0)){
            setting("Menu key",16,()->ToolkitMod.menuKey.getTranslatedKeyMessage().getString(),()->bindingTarget=1);
            setting("Blackout toggle key",40,()->ToolkitMod.blackoutKey.getTranslatedKeyMessage().getString(),()->bindingTarget=2);
            setting("Sell all key",64,()->ToolkitMod.sellAllKey.getTranslatedKeyMessage().getString(),()->bindingTarget=3);
            setting("Fullbright key",88,()->ToolkitMod.fullBrightKey.getTranslatedKeyMessage().getString(),()->bindingTarget=4);
            setting("Chest scan & details key",112,()->ToolkitMod.earningsDetailsKey.getTranslatedKeyMessage().getString(),()->bindingTarget=5);
            label("Copy tooltip text",143);
            hint("Hold Tab to pin tooltip text and copy colors with Ctrl+C.",157);
            hint("Add Shift to copy plain text.",170);
        }
        if(topic("Display & Blackout (AFK)",0)){
            toggle("Fullbright","Full brightness across caves and dimensions.",16,()->cfg.fullBright,()->cfg.fullBright=!cfg.fullBright);
            toggle("Potion icons",48,()->cfg.showStatusEffects,()->cfg.showStatusEffects=!cfg.showStatusEffects);
            button("Turn blackout on",74,()->{persist();BlackoutManager.setActive(true);onClose();});
            slider("Opacity",98,cfg.blackoutOpacity,1,v->cfg.blackoutOpacity=v);
            toggle("Wake hint",122,()->cfg.blackoutHint,()->cfg.blackoutHint=!cfg.blackoutHint);
            toggle("Overlay chat",146,()->cfg.blackoutChatOverlay,()->cfg.blackoutChatOverlay=!cfg.blackoutChatOverlay);
            link("Keyboard shortcuts",174,6,"Keybinds");
            label("Dim the game while keeping audio active.",202);
            if(searchTopic!=null){
                toggle("Light mode",226,()->cfg.lightMode,()->{cfg.lightMode=!cfg.lightMode;persist();rebuildWidgets();});
            }
        }
        if(topic("Chat & tooltips",0)){
            toggle("Chat selection","Drag to select · Ctrl+C / Cmd+C to copy",16,()->cfg.chatEnabled,()->cfg.chatEnabled=!cfg.chatEnabled);
            toggle("Select word","Double-click selects a word; triple-click selects a line.",48,()->cfg.wordSelect,()->cfg.wordSelect=!cfg.wordSelect);
            int next=112;
            if(details("Chat appearance",84)){
                setting("Highlight color",112,cfg::highlightName,cfg::cycleHighlight);
                slider("Highlight strength",136,(cfg.highlightOpacity-.1)/.7,1,v->cfg.highlightOpacity=.1+v*.7);
                slider("Chat size",160,options.chatScale().get(),1,v->options.chatScale().set(Math.max(.1,v)));
                slider("Chat width",184,options.chatWidth().get(),1,v->options.chatWidth().set(v));
                slider("Chat opacity",208,options.chatOpacity().get(),1,v->options.chatOpacity().set(v));
                next=236;
            }
            label("Hold Tab over an item to pin its tooltip and copy with Ctrl+C.",next);
        }
        if(topic("Auction & sounds",0)){
            toggle("Sale alert",16,()->cfg.ahSoundEnabled,()->cfg.ahSoundEnabled=!cfg.ahSoundEnabled);
            var cue=ToolkitAudio.Cue.AUCTION;
            dropdown("Auction sound",40,()->cfg.audioChoice(cue).label,anchor->openAudioSamples(anchor,cue));
            slider("Volume",64,cfg.ahSoundVolume,1,v->cfg.ahSoundVolume=v);
            button("Preview sale sound",88,AhSaleNotifier::playPreviewSound);
            int next=148;
            if(details("Extra volume boost",120)){
                slider("Sound amplification",148,cfg.ahSoundGain,3,v->cfg.ahSoundGain=v);
                next=180;
            }
            priceHeading("Sound Library",next);
            int lib=next+14;
            dropdown("Alert event",lib,()->audioCue.label,
                anchor->openDropdown(anchor,List.of(ToolkitAudio.Cue.values()),audioCue,c->c.label,c->audioCue=c));
            dropdown("Alert sound",lib+24,
                ()->audioCue==ToolkitAudio.Cue.BITE?ToolkitMod.FISHING.settings().biteSound.label:cfg.audioChoice(audioCue).label,
                anchor->{
                    if(audioCue==ToolkitAudio.Cue.BITE)openBiteSounds(anchor);
                    else openAudioSamples(anchor,audioCue);
                });
            button("Preview alert sound",lib+48,()->ToolkitAudio.preview(audioCue));
            hintFor("Preview alert sound",()->"Previews use your current volume settings.",lib+74);
        }
        if(topic("Startup & updates",0)){
            dropdown("Auto-join",16,()->{
                var current=StartupJoin.Destination.fromAddress(cfg.startupServer);
                return current==null?"Custom server":current.label;
            },anchor->openDropdown(anchor,List.of(StartupJoin.Destination.values()),
                StartupJoin.Destination.fromAddress(cfg.startupServer),
                choice->choice.label,choice->cfg.startupServer=choice.address));
            toggle("Auto-download resource pack","Accept packs when auto-joining Complex.",44,
                ()->cfg.startupServerPacks,()->cfg.startupServerPacks=!cfg.startupServerPacks);
            hintFor("Auto-download resource pack",()->"Applies the next time Minecraft starts.",78);
            label(()->"Mod version: v"+UpdateManager.getCurrentVersion(),98,ToolkitTheme.palette().text(),1);
            label(ToolkitScreen::updateStatusText,112,ToolkitTheme.palette().muted(),1);
            int checkTop=settingTop("Check for updates",132,20);
            if(checkTop>=0){
                var btn=addAction(ToolkitScreen::updateButtonText,checkTop,0,layout.bodyWidth(),()->{
                    var st=UpdateManager.getState();
                    if(st==UpdateManager.State.UPDATE_AVAILABLE){
                        UpdateManager.triggerUpdateFromCommand();
                    }else if(st==UpdateManager.State.READY_RESTART){
                        UpdateManager.triggerUpdateFromCommand();
                        onClose();
                    }else if(st!=UpdateManager.State.CHECKING&&st!=UpdateManager.State.DOWNLOADING){
                        UpdateManager.checkForUpdatesAsync();
                    }
                });
                labels.add(new Label(()->{
                    var st=UpdateManager.getState();
                    btn.active=st!=UpdateManager.State.CHECKING&&st!=UpdateManager.State.DOWNLOADING;
                    return "";
                },checkTop,0,1));
            }
        }
    }

    private static String updateStatusText(){
        return switch(UpdateManager.getState()){
            case IDLE -> "Status: Idle";
            case CHECKING -> "Status: Checking for updates...";
            case UPDATE_AVAILABLE -> "Update available: v"+UpdateManager.getLatestVersion();
            case UP_TO_DATE -> "Status: Up to date";
            case DOWNLOADING -> "Status: Downloading v"+UpdateManager.getLatestVersion()+"...";
            case READY_RESTART -> "Update ready — restart Minecraft to apply";
            case ERROR -> "Error: "+(UpdateManager.getLastError().isEmpty()?"Update check failed":UpdateManager.getLastError());
        };
    }

    private static String updateButtonText(){
        return switch(UpdateManager.getState()){
            case CHECKING -> "Checking for updates...";
            case UPDATE_AVAILABLE -> "Update to v"+UpdateManager.getLatestVersion();
            case DOWNLOADING -> "Downloading...";
            case READY_RESTART -> "Restart Game";
            default -> "Check for updates";
        };
    }

    private void thresholdField(int top){
        top=settingTop("Minimum boost (%)",top,20);
        if(top<0)return;
        var cfg=ToolkitConfig.get();
        labels.add(new Label(()->"Minimum boost (%)",top+5,ToolkitTheme.palette().text(),1,6));
        EditBox field=addRenderableWidget(new EditBox(font,layout.bodyX()+layout.bodyWidth()-64,layout.bodyY()+top+5-scroll,58,14,Component.literal("Minimum coconut money booster percentage")));
        field.setBordered(false);field.setTextShadow(false);field.setTextColorUneditable(ToolkitTheme.palette().muted());
        field.setMaxLength(6);field.setValue(Integer.toString(cfg.coconutSoundThreshold));
        field.setTextColor(ToolkitTheme.palette().text());
        field.setResponder(text->{
            try{
                int value=Integer.parseInt(text);
                if(value<0||value>100000)throw new NumberFormatException();
                cfg.coconutSoundThreshold=value;field.setTextColor(ToolkitTheme.palette().text());
            }catch(NumberFormatException e){field.setTextColor(ToolkitTheme.palette().error());}
        });
        field.setTooltip(Tooltip.create(Component.literal("0 alerts for every coconut money boost. Enter 0 to 100000; invalid input keeps the last valid value.")));
        settingFields.add(field);controls.add(new Control(field,top+5,14));contentHeight=Math.max(contentHeight,top+22);
    }

    private void setting(String name,int top,Supplier<String> value,Runnable action){
        top=settingTop(name,top,20);
        if(top<0)return;
        var button=addRenderableWidget(ToolkitButton.setting(name,value,b->{action.run();persist();},layout.bodyX(),layout.bodyY()+top-scroll,layout.bodyWidth()));
        controls.add(new Control(button,top,20));contentHeight=Math.max(contentHeight,top+20);
    }
    private void biteSoundDropdown(String name,int top){
        dropdown(name,top,()->ToolkitMod.FISHING.settings().biteSound.label,this::openBiteSounds);
    }
    private void openBiteSounds(Button anchor){
        var fishing=ToolkitMod.FISHING.settings();
        openDropdown(anchor,List.of(BiteSound.values()),fishing.biteSound,sound->sound.label,sound->fishing.biteSound=sound);
    }
    private void openAudioSamples(Button anchor,ToolkitAudio.Cue cue){
        var cfg=ToolkitConfig.get();
        openDropdown(anchor,cue.choices,cfg.audioChoice(cue),sound->sound.label,sound->cfg.selectAudio(cue,sound));
    }
    private void dropdown(String name,int top,Supplier<String> value,Consumer<Button> open){
        top=settingTop(name,top,20);
        if(top<0)return;
        var button=ToolkitButton.dropdown(name,value,open::accept,layout.bodyX(),layout.bodyY()+top-scroll,layout.bodyWidth());
        button.expanded(()->dropdown!=null&&dropdown.anchor()==button);
        addRenderableWidget(button);
        controls.add(new Control(button,top,20));contentHeight=Math.max(contentHeight,top+20);
    }
    private <T> void openDropdown(Button anchor,List<T> choices,T current,Function<T,String> label,Consumer<T> choose){
        int selected=current==null?-1:choices.indexOf(current);
        dropdown=new Dropdown(anchor,choices.stream().map(label).toList(),selected,index->choose.accept(choices.get(index)));
        firstOption=0;
        highlightOption(Math.max(0,selected));
        setFocused(anchor);
    }
    private int visibleOptions(){return Math.min(dropdown.labels().size(),Math.max(1,(height-12)/OPTION_HEIGHT));}
    private void highlightOption(int index){
        highlighted=Math.clamp(index,0,dropdown.labels().size()-1);
        firstOption=Math.clamp(firstOption,Math.max(0,highlighted-visibleOptions()+1),highlighted);
    }
    private int dropdownWidth(){
        int widest=dropdown.labels().stream().mapToInt(font::width).max().orElse(0);
        return Math.min(dropdown.anchor().getWidth(),Math.max(128,widest+32));
    }
    private int dropdownY(){
        int listHeight=visibleOptions()*OPTION_HEIGHT+4;
        int below=dropdown.anchor().getBottom()+2;
        int above=dropdown.anchor().getY()-listHeight-2;
        return below+listHeight<=height-4?below:Math.max(4,above);
    }
    private int optionAt(double mx,double my){
        int right=dropdown.anchor().getRight(),top=dropdownY()+2;
        if(mx<right-dropdownWidth()+2||mx>=right-2||my<top||my>=top+visibleOptions()*OPTION_HEIGHT)return -1;
        return firstOption+(int)(my-top)/OPTION_HEIGHT;
    }
    private void chooseOption(int index){
        var choice=dropdown;
        dropdown=null;
        choice.choose().accept(index);
        persist();
    }
    private void renderDropdown(GuiGraphicsExtractor g,int mx,int my){
        var palette=ToolkitTheme.palette();
        int w=dropdownWidth(),x=dropdown.anchor().getRight()-w,y=dropdownY(),hover=optionAt(mx,my);
        int rows=visibleOptions(),h=rows*OPTION_HEIGHT+4;
        g.nextStratum();
        ToolkitTheme.shadow(g,x,y,w,h,3);
        ToolkitTheme.rounded(g,x,y,w,h,3,palette.border());
        ToolkitTheme.rounded(g,x+1,y+1,w-2,h-2,3,palette.surface());
        for(int row=0;row<rows;row++){
            int index=firstOption+row,top=y+2+row*OPTION_HEIGHT;
            boolean selected=index==dropdown.selected();
            boolean pointed=index==(hover>=0?hover:highlighted);
            if(selected||pointed){
                ToolkitTheme.rounded(g,x+2,top,w-4,OPTION_HEIGHT,2,pointed?palette.hover():palette.accentSurface());
            }
            if(selected)g.fill(x+6,top+4,x+8,top+12,palette.accent());
            String label=ToolkitTheme.clipText(font,Component.literal(dropdown.labels().get(index)),w-24);
            ToolkitTheme.text(g,font,label,x+13,top+4,selected?palette.accent():palette.text());
        }
    }

    private String timerStatus(BoosterTimers.Type type){
        long now=System.currentTimeMillis();var timers=BoosterManager.timers;var clock=timers.clock(type);
        return type.label+": "+(clock.active(now)?"+"+timers.percentage(type)+"% · "+BoosterTimers.formatTime(clock.remaining(now),clock.hasTimer(now)):"Inactive");
    }

    private void prices(){
        var config=ToolkitConfig.get();
        var prices=config.prices;
        if(topic("Currency & farming",0)){
            int gcTop=settingTop("1 GC in IGM",16,24);
            if(gcTop>=0)priceField("1 GC in IGM",gcTop,()->CompactMoney.price(prices.cashPerGc()),prices::setCashPerGc,true);
            label("Amounts accept K, M and B. Enter 0 to clear an item price.",40);
            priceRow("Realm crops",PriceSettings.Item.REALM_CROPS,58,()->config.realmMoneyPerMillionCrops,v->config.realmMoneyPerMillionCrops=v);
            priceRow("Gold shard",PriceSettings.Item.GOLD_SHARD,84,()->config.goldShardPrice,v->config.goldShardPrice=v);
            priceRow("Vote Key",PriceSettings.Item.VOTE_KEY,110,()->config.voteKeyPrice,v->config.voteKeyPrice=v);
        }
        if(topic("Player Warp fish (/pw)",0)){
            dropdown("Fish estimate source",16,()->config.fishSaleSource.label,anchor->openDropdown(anchor,
                    List.of(ToolkitConfig.FishSaleSource.values()),config.fishSaleSource,source->source.label,source->config.fishSaleSource=source));
            label(()->"Weighted value / fish: "+BoosterStatsManager.formatMoney(ToolkitMod.FISHING.settings().averageFishPrice()),
                    40,ToolkitTheme.palette().muted(),1);
            label("Cod and salmon rates cover raw and cooked fish.",54);
            toggle("Use Fish Market prices",68,()->config.liveFishPrices,()->{
                config.liveFishPrices=!config.liveFishPrices;
                if(config.liveFishPrices)FishMarketPrices.INSTANCE.refresh(true);
                clearBody();buildBody();
            });
            int firstFish=94;
            int spacing=24;
            if(config.liveFishPrices){
                hintFor("Use Fish Market prices",ToolkitScreen::fishMarketStatus,92);
                firstFish=106;
                spacing=28;
            }
            fishPriceRow("Cod · 60%",PriceSettings.Item.COD,firstFish,()->config.codPrice,v->config.codPrice=v);
            fishPriceRow("Salmon · 25%",PriceSettings.Item.SALMON,firstFish+spacing,()->config.salmonPrice,v->config.salmonPrice=v);
            fishPriceRow("Pufferfish · 13%",PriceSettings.Item.PUFFERFISH,firstFish+2*spacing,()->config.pufferPrice,v->config.pufferPrice=v);
            fishPriceRow("Tropical fish · 2%",PriceSettings.Item.TROPICAL_FISH,firstFish+3*spacing,()->config.tropicalPrice,v->config.tropicalPrice=v);
        }
        if(topic("Server Shop fish (/sell)",0)){
            toggle("Use current shop prices",16,()->config.useLiveShopPrices,()->{
                config.useLiveShopPrices=!config.useLiveShopPrices;
                clearBody();buildBody();
            });
            shopFishPriceRow("Raw cod /sell",ShopFishPrices.COD,42);
            shopFishPriceRow("Raw salmon /sell",ShopFishPrices.SALMON,72);
            shopFishPriceRow("Pufferfish /sell",ShopFishPrices.PUFFERFISH,102);
            shopFishPriceRow("Tropical fish /sell",ShopFishPrices.TROPICAL_FISH,132);
            shopFishPriceRow("Cooked cod /sell",ShopFishPrices.COOKED_COD,162);
            shopFishPriceRow("Cooked salmon /sell",ShopFishPrices.COOKED_SALMON,192);
        }
        if(topic("Shared prices",0))sharedPriceControls();
    }

    private void shopFishPriceRow(String name,ShopFishPrices fish,int top){
        top=settingTop(name,top,30);
        if(top<0)return;
        var config=ToolkitConfig.get();
        var field=priceField(name,top,()->CompactMoney.plain(config.shopFishPrice(fish.item)),amount->config.setShopFishPrice(fish.item,amount),false);
        field.setTooltip(Tooltip.create(Component.literal("IGM per fish. Edits are shared. Reading a fresh price with Open Shop clears the override.")));
        var shop=addAction(()->"Open Shop",top,layout.bodyWidth()-145,63,()->ShopFishTracker.open(Minecraft.getInstance(),fish));
        shop.active=ShopFishTracker.available(Minecraft.getInstance());
        shop.setTooltip(Tooltip.create(Component.literal(shop.active?"/"+fish.command():"Join Complex Skyblock to open /"+fish.command())));
        labels.add(new Label(()->shopFishStatus(config,fish),top+21,ToolkitTheme.palette().muted(),.85f,6));
        contentHeight=Math.max(contentHeight,top+30);
    }

    private static String shopFishStatus(ToolkitConfig config,ShopFishPrices fish){
        var quote=config.shopQuote(fish);
        boolean manual=config.manualShopPrice(fish)!=null;
        if(!manual&&quote==null)return "";
        String base=CompactMoney.plain(quote==null||quote.base()==0?fish.publishedBase:quote.base());
        String current=quote==null||quote.current()==0?"":" · Last seen "+CompactMoney.plain(quote.current());
        return (manual?"Manual · ":"")+"Base "+base+current;
    }

    private void sharedPriceControls(){
        label("Price edits sync automatically to everyone.",16);
        label(PricingSync::status,29,ToolkitTheme.palette().muted(),1);
        button("Refresh shared prices",48,PricingSync::refresh);
    }

    private static String fishMarketStatus(){
        var market=FishMarketPrices.INSTANCE.state();
        if(market.unavailable())return market.hasSnapshot()?"Offline · last market prices":"Offline · saved manual prices";
        return market.hasSnapshot()?"Live · refreshes on open and every 12h":"Connecting · saved manual prices";
    }

    private void fishPriceRow(String name,PriceSettings.Item item,int top,DoubleSupplier read,DoubleConsumer write){
        var config=ToolkitConfig.get();
        if(!config.liveFishPrices){
            priceRow(name,item,top,read,write);
            return;
        }
        top=settingTop(name,top,28);
        if(top<0)return;
        Supplier<String> amount=()->{
            var market=FishMarketPrices.INSTANCE.state();
            if(market.hasSnapshot()){
                var quote=market.quotes().get(item);
                return quote==null?"No offer":CompactMoney.price(quote.shulkerIgm())+" IGM / shulker";
            }
            double saved=config.prices.inIgm(item,read.getAsDouble());
            return saved>0?CompactMoney.batchPrice(saved,PriceSettings.ItemUnit.SHULKER.count)+" IGM / shulker":"No price";
        };
        var row=addRenderableWidget(ToolkitButton.setting(name,amount,b->{},layout.bodyX(),layout.bodyY(),layout.bodyWidth()));
        row.active=false;
        controls.add(new Control(row,top,20));
        labels.add(new Label(()->{
            var market=FishMarketPrices.INSTANCE.state();
            var quote=market.hasSnapshot()?market.quotes().get(item):null;
            return quote==null?"":"/pw "+quote.warp();
        },top+17,ToolkitTheme.palette().muted(),.85f,6));
        contentHeight=Math.max(contentHeight,top+26);
    }

    private void priceHeading(String name,int top){
        if(searchTopic!=null)return;
        int relTop=top-topicOffset;
        labels.add(new Label(()->name,relTop,ToolkitTheme.palette().text(),1,6));
        dividers.add(ToolkitLayout.settingY(relTop+9));
    }

    private void priceRow(String name,PriceSettings.Item item,int top,DoubleSupplier read,DoubleConsumer write){
        top=settingTop(name,top,24);
        if(top<0)return;
        var prices=ToolkitConfig.get().prices;
        boolean realm=item==PriceSettings.Item.REALM_CROPS;
        DoubleSupplier batchFactor=()->prices.batchSize(item)/(realm ? 1_000_000.0 : 1.0);
        Supplier<String> shownPrice=()->CompactMoney.batchPrice(read.getAsDouble(),batchFactor.getAsDouble());
        EditBox field=priceField(name,top,shownPrice,value->write.accept(value/batchFactor.getAsDouble()),false);
        int right=layout.bodyWidth();
        priceUnitButton(()->prices.usesGc(item)?"GC":"IGM",name+" currency · click to switch between IGM and GC",
                top,right-119,36,()->{
                    write.accept(prices.switchCurrency(item,read.getAsDouble()));
                    field.setValue(shownPrice.get());
                });
        Supplier<String> unitLabel=realm
                ? ()->prices.realmBatch()==100_000?"per 100K":"per 1M"
                : ()->prices.itemUnit(item).label;
        String unitHint=realm ? "Switch between 100K and 1M crops"
                : "Switch between 1 piece, 64 per stack and 1,728 per shulker";
        priceUnitButton(unitLabel,name+" · "+unitHint,top,right-179,54,()->{
            prices.cycleBatch(item);
            field.setValue(shownPrice.get());
        });
    }

    private void priceUnitButton(Supplier<String> text,String hint,int top,int offset,int width,Runnable change){
        var control=addRenderableWidget(ToolkitButton.action(text.get(),b->{
            change.run();
            b.setMessage(Component.literal(text.get()));
            ToolkitConfig.get().save();
        },layout.bodyX()+offset,layout.bodyY(),width,20));
        control.setTooltip(Tooltip.create(Component.literal(hint)));
        controls.add(new Control(control,top,20));
        contentHeight=Math.max(contentHeight,top+20);
    }

    private EditBox priceField(String name,int top,Supplier<String> read,DoubleConsumer write,boolean gcRate){
        labels.add(new Label(()->name,top+5,ToolkitTheme.palette().text(),1,6));
        int maxLength=32;
        EditBox field=addRenderableWidget(new EditBox(font,layout.bodyX()+layout.bodyWidth()-71,layout.bodyY(),65,14,Component.literal(name)){
            @Override public void setFocused(boolean focused){
                boolean lostFocus=isFocused()&&!focused;
                super.setFocused(focused);
                if(lostFocus&&Double.isFinite(FishingEarnings.price(getValue()))){
                    String compact=read.get();
                    if(compact.length()<=maxLength&&!compact.equals(getValue()))setValue(compact);
                }
            }
        });
        field.setBordered(false);
        field.setTextShadow(false);
        field.setMaxLength(maxLength);
        field.setValue(read.get());
        field.setTextColor(ToolkitTheme.palette().text());
        field.setTooltip(Tooltip.create(Component.literal(gcRate
                ? "IGM for 1 GC · edits are shared · enter an amount such as 80M"
                : name+" · edits are shared · accepts K, M and B")));
        field.setResponder(input->{
            // Switching units refreshes the field from the stored amount without rounding it again.
            boolean unchanged=input.equals(read.get());
            double value=FishingEarnings.price(input);
            boolean valid=unchanged||Double.isFinite(value)&&(!gcRate||value>0);
            field.setTextColor(valid?ToolkitTheme.palette().text():ToolkitTheme.palette().error());
            if(valid&&!unchanged)write.accept(value);
        });
        settingFields.add(field);
        controls.add(new Control(field,top+4,15));
        contentHeight=Math.max(contentHeight,top+20);
        return field;
    }

    private void resetHudPositions(){
        var cfg=ToolkitConfig.get();
        var c=ModConfig.getInstance();c.setPosition(ModConfig.Position.TOP_CENTER);c.setOffset(0,0);c.setAveragePosition(12,42);
        cfg.fishHudX=12;cfg.fishHudY=58;cfg.xpHudX=12;cfg.xpHudY=74;cfg.cropHarvestHudX=12;cfg.cropHarvestHudY=90;
        cfg.boneLeggingsHudX=-1;cfg.boneLeggingsHudY=12;cfg.treasureHudX=-1;cfg.treasureHudY=48;cfg.voiceHudX=12;cfg.voiceHudY=110;
        persist();
    }

    private static final int LAYOUT_PILL_W=56,LAYOUT_PILL_H=18,LAYOUT_PILL_GAP=6,LAYOUT_DOCK_PAD=4;
    private static final int LAYOUT_DOCK_W=LAYOUT_PILL_W*2+LAYOUT_PILL_GAP+LAYOUT_DOCK_PAD*2,LAYOUT_DOCK_H=LAYOUT_PILL_H+6;
    private int layoutDockX(){return (width-LAYOUT_DOCK_W)/2;}
    private int layoutDockY(){return height-39;}
    private void initLayout(){} // Only canvas-drawn pills live here so screen.children() stays empty.
    private int eyeX(int x,int elementWidth){return x+elementWidth+15<=width?x+elementWidth+5:Math.max(1,x-14);}
    private int scrollbarX(){return layout.x()+layout.width()-8;}
    private int scrollbarThumb(int track){return Math.min(track,Math.max(16,(int)((long)track*track/Math.max(1,contentHeight))));}
    private int scrollbarThumbY(int track,int thumb,int max){return layout.bodyY()+(max<=0?0:(int)((long)scroll*(track-thumb)/max));}
    private void setScrollFromThumbY(double thumbTop,int track,int thumb,int max){
        int travel=Math.max(1,track-thumb);
        double frac=Math.clamp((thumbTop-layout.bodyY())/travel,0.0,1.0);
        scroll=(int)Math.round(frac*max);
        updateControls();
    }
    private void updateControls(){
        scroll=Math.clamp(scroll,0,layout.maxScroll(contentHeight));
        for(var row:controls){row.widget().setY(layout.bodyY()+row.top()-scroll);row.widget().visible=layout.fits(row.top(),row.rowHeight(),scroll);
            if(!row.widget().visible&&getFocused()==row.widget())setFocused(null);
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick){
        if(page==5){renderLayout(g,mx,my,tick);return;}
        updateControls();int x=layout.x(),y=layout.y(),w=layout.width(),h=layout.height();
        int radius=appearance.radius();
        var p=ToolkitTheme.palette();
        g.fill(0,0,width,height,p.scrim());
        ToolkitTheme.rounded(g,x-2,y+3,w+4,h+2,radius+1,p.shadow());
        ToolkitTheme.rounded(g,x-1,y-1,w+2,h+2,radius+1,p.border());
        ToolkitTheme.rounded(g,x,y,w,h,radius,p.panel());
        ToolkitTheme.brandHeader(g,x,y,w,layout.compact());
        if(!layout.compact()){
            ToolkitTheme.rounded(g,x,y,132,h,radius,p.sidebar());g.fill(x+124,y,x+132,y+h,p.sidebar());
            ToolkitTheme.brandFrame(g,x,y,w,h,false);
            g.blit(LOGO,x+10,y+8,x+44,y+42,0f,1f,0f,1f);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(appearance.title()),79),x+49,y+15,p.text());
            ToolkitTheme.text(g,font,"v"+UpdateManager.getCurrentVersion(),x+49,y+28,p.muted());
            for(var sl:sidebarLabels){
                ToolkitTheme.text(g,font,sl.text(),x+16,sl.y(),p.muted(),ToolkitTheme.MENU_HELP_SCALE);
            }
            g.text(font,query.isBlank()?(page<PAGES.length?PAGES[page]:""):"Search settings",layout.bodyX(),y+20,p.text(),false);
            String desc=query.isBlank()?topics().stream().filter(t->t.title().equals(selectedTopics.get(page))).map(Topic::summary).findFirst().orElse(page<DESCRIPTIONS.length?DESCRIPTIONS[page]:""):"Across all categories";
            if(query.isBlank()&&page==1&&"Booster history".equals(selectedTopics.get(1))&&boosterHistorySelectedId>=0){
                desc="Extra booster earnings · shop trades excluded";
            }
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(desc),layout.bodyWidth()-100),layout.bodyX(),y+39,p.muted());
            g.fill(layout.bodyX(),y+55,layout.bodyX()+layout.bodyWidth(),y+56,p.border());
            int sx=x+12,sy=y+52,sw=112;
            ToolkitTheme.fillRound(g,sx,sy,sw,20,3,p.surface());
            ToolkitTheme.outlineRound(g,sx,sy,sw,20,3,searchBox.isFocused()?p.accent():p.border());
            if(query.isEmpty()&&!searchBox.isFocused())g.text(font,font.plainSubstrByWidth(appearance.searchPlaceholder(),searchBox.getWidth()),searchBox.getX(),searchBox.getY()+3,p.muted(),false);
        }else{
            ToolkitTheme.brandFrame(g,x,y,w,h,true);
            g.blit(LOGO,x+8,y+10,x+26,y+28,0f,1f,0f,1f);
            g.text(font,font.plainSubstrByWidth(appearance.compactTitle(),Math.max(0,w-108)),x+30,y+15,p.text(),false);
            int sx=layout.bodyX(),sy=y+68,sw=layout.bodyWidth();
            int sboxW=sw-(clearSearch!=null&&clearSearch.visible?26:0);
            ToolkitTheme.fillRound(g,sx,sy,sboxW,20,3,p.surface());
            ToolkitTheme.outlineRound(g,sx,sy,sboxW,20,3,searchBox.isFocused()?p.accent():p.border());
            if(query.isEmpty()&&!searchBox.isFocused())g.text(font,font.plainSubstrByWidth(appearance.compactSearchPlaceholder(),searchBox.getWidth()),searchBox.getX(),searchBox.getY()+3,p.muted(),false);
        }
        g.enableScissor(layout.bodyX(),layout.bodyY(),layout.bodyX()+layout.bodyWidth(),layout.bodyY()+layout.viewport());
        extractHaulPanels(g);
        extractHaulAmounts(g);
        for(int divTop:dividers){
            if(!layout.fits(divTop,1,scroll))continue;
            int dy=layout.bodyY()+divTop-scroll;
            g.fill(layout.bodyX()+6,dy,layout.bodyX()+layout.bodyWidth()-6,dy+1,p.divider());
        }
        for(var label:labels){String text=label.text().get();if(text.isEmpty()||!layout.fits(label.top(),(int)Math.ceil(10*label.scale()),scroll))continue;
            g.pose().pushMatrix();g.pose().translate(layout.bodyX()+label.offset(),layout.bodyY()+label.top()-scroll);g.pose().scale(label.scale(),label.scale());
            String clipped=font.substrByWidth(Component.literal(text),(int)((layout.bodyWidth()-label.offset())/label.scale())).getString();
            g.text(font,clipped,0,0,label.color(),false);g.pose().popMatrix();
        }
        for(var field:settingFields)if(field.visible){
            int fx=field.getX()-6,fy=field.getY()-4,fw=field.getWidth()+12;
            ToolkitTheme.fillRound(g,fx,fy,fw,20,3,field.isFocused()?p.panel():p.sidebar());
            ToolkitTheme.outlineRound(g,fx,fy,fw,20,3,field.isFocused()?p.accent():p.border());
        }
        g.disableScissor();
        int maxScroll=layout.maxScroll(contentHeight);
        if(maxScroll>0){
            int track=layout.viewport(),thumb=scrollbarThumb(track),ty=scrollbarThumbY(track,thumb,maxScroll),barX=scrollbarX();
            boolean hoverBar=mx>=barX-4&&mx<=barX+6&&my>=layout.bodyY()&&my<=layout.bodyY()+track;
            ToolkitTheme.fillRound(g,barX,layout.bodyY(),3,track,1,p.surface());
            ToolkitTheme.fillRound(g,barX,ty,3,thumb,1,draggingScrollbar||hoverBar?p.accent():p.muted());
        }
        super.extractRenderState(g,mx,my,tick);

        if(bindingTarget==0&&dropdown==null){
            for(var entry:statsItemTooltips.entrySet()){
                if(entry.getKey().visible&&entry.getKey().isMouseOver(mx,my)){
                    g.setTooltipForNextFrame(font,entry.getValue(),mx,my);
                    break;
                }
            }
        }

        if(bindingTarget>0){
            ToolkitTheme.rounded(g,x,y,w,h,radius,p.panel());
            g.centeredText(font,Component.literal(switch(bindingTarget){case 1->"Press your menu key";case 2->"Press your blackout toggle key";case 4->"Press your fullbright key";case 5->"Press your chest scan & details key";default->"Press your sell all key";}),x+w/2,y+h/2-12,p.text());
            g.centeredText(font,Component.literal("Escape cancels · Delete clears"),x+w/2,y+h/2+8,p.muted());
        }
        if(VisualAlertOverlay.isActive()){
            VisualAlertOverlay.render(g,width,height);
        }
        if(dropdown!=null)renderDropdown(g,mx,my);
    }

    private record HudPart(int id,String text,int x,int y,boolean visible){}
    private List<HudPart> hudParts(){
        var mc=Minecraft.getInstance();var cfg=ToolkitConfig.get();
        String crops=BoosterStatsManager.averageLabel(),fish=ToolkitMod.fishingLabel();
        if(fish.isEmpty())fish="Fishing est. ("+(ToolkitMod.FISHING.settings().earningsWindow==300?"5m":"60s")+"): $0/h";
        String harvest=CropHarvestTracker.averageLabel();
        String bone=BoneLeggingsTracker.previewLabel();
        return List.of(new HudPart(2,crops,BoosterHudOverlay.averageX(mc,crops),BoosterHudOverlay.averageY(mc),cfg.cropEarningsHud),
            new HudPart(3,fish,BoosterHudOverlay.fishX(mc,fish),BoosterHudOverlay.fishY(mc),cfg.fishEarningsHud),
            new HudPart(4,XpTracker.averageLabel(),BoosterHudOverlay.xpX(mc,XpTracker.averageLabel()),BoosterHudOverlay.xpY(mc),cfg.xpEarningsHud),
            new HudPart(5,harvest,BoosterHudOverlay.cropHarvestX(mc,harvest),BoosterHudOverlay.cropHarvestY(mc),cfg.cropHarvestHud),
            new HudPart(6,bone,BoosterHudOverlay.boneLeggingsX(mc,bone),BoosterHudOverlay.boneLeggingsY(mc),cfg.boneLeggingsHud),
            new HudPart(7,"Treasure chests",TreasureChestTracker.x(mc,true),TreasureChestTracker.y(mc,true),cfg.treasureChestHud),
            new HudPart(8,"Voice & music",VoiceMusicHud.x(mc,true),VoiceMusicHud.y(mc),cfg.voiceMusicHud));
    }
    private int partWidth(HudPart part,Minecraft mc){
        return switch(part.id()){
            case 8->VoiceMusicHud.width(mc,true);
            case 7->TreasureChestTracker.width(mc,true);
            case 6->BoneLeggingsTracker.getWidth(mc);
            case 2->BoosterHudOverlay.averageWidth(mc,part.text());
            default->font.width(part.text());
        };
    }
    private int partHeight(HudPart part){
        return switch(part.id()){
            case 8->VoiceMusicHud.height();
            case 7->TreasureChestTracker.height(true);
            case 6->BoneLeggingsTracker.getHeight();
            default->11;
        };
    }
    private static String hudPartName(int id){
        return switch(id){
            case 1->"Booster timers";
            case 2->"Crop earnings";
            case 3->"Fishing earnings";
            case 4->"XP per hour";
            case 5->"Harvest / hour";
            case 6->"Bone Leggings";
            case 7->"Treasure chests";
            case 8->"Voice & music";
            default->"HUD element";
        };
    }
    private static boolean isHudPartVisible(int id){
        var cfg=ToolkitConfig.get();
        return switch(id){
            case 1->cfg.boosterHud||cfg.xpBoosterHud;
            case 2->cfg.cropEarningsHud;
            case 3->cfg.fishEarningsHud;
            case 4->cfg.xpEarningsHud;
            case 5->cfg.cropHarvestHud;
            case 6->cfg.boneLeggingsHud;
            case 7->cfg.treasureChestHud;
            case 8->cfg.voiceMusicHud;
            default->true;
        };
    }
    private static boolean hitEye(double mx,double my,int ex,int ey){
        return mx>=ex&&mx<ex+10&&my>=ey&&my<ey+10;
    }
    private static boolean hitBox(double mx,double my,int x,int y,int w,int h){
        return mx>=x&&mx<=x+w&&my>=y&&my<=y+h;
    }
    private int hoveredHudId(double mx,double my,Minecraft mc,int bx,int by,List<HudPart> parts){
        if(hitBox(mx,my,layoutDockX(),layoutDockY(),LAYOUT_DOCK_W,LAYOUT_DOCK_H))return 0;
        var hud=ToolkitAppearance.hud();
        int tx=eyeX(bx,hud.timerWidth());
        for(var type:BoosterTimers.Type.values()){
            int rowY=by+type.ordinal()*hud.timerSpacing();
            if(hitEye(mx,my,tx,rowY-10)||hitBox(mx,my,bx-4,rowY-12,hud.timerWidth()+8,hud.timerHeight()+17))return 1;
        }
        for(var part:parts){
            int pw=partWidth(part,mc),ph=partHeight(part),pad=part.id()>=6?2:3;
            if(hitEye(mx,my,eyeX(part.x(),pw),part.y()-pad)||hitBox(mx,my,part.x()-pad,part.y()-pad,pw+pad*2,ph+pad*2))return part.id();
        }
        return 0;
    }
    private void renderSnapGuides(GuiGraphicsExtractor g,Minecraft mc,int bx,int by,List<HudPart> parts){
        var hud=ToolkitAppearance.hud();
        int ax=bx,ay=by,aw=hud.timerWidth(),ah=hud.timerSpacing()+hud.timerHeight();
        if(dragging!=1)for(var part:parts)if(part.id()==dragging){ax=part.x();ay=part.y();aw=partWidth(part,mc);ah=partHeight(part);break;}
        int cx=width/2,cy=height/2;
        boolean matchCX=Math.abs(ax+aw/2-cx)<=2,matchCY=Math.abs(ay+ah/2-cy)<=2;
        boolean matchL=Math.abs(ax-12)<=2,matchR=Math.abs(ax+aw-(width-12))<=2;
        boolean matchT=Math.abs(ay-12)<=2,matchB=Math.abs(ay+ah-(height-12))<=2;
        int guideDim=0x22FFFFFF,guideActive=0xAAE5254A;
        g.fill(cx,4,cx+1,height-4,matchCX?guideActive:guideDim);
        g.fill(4,cy,width-4,cy+1,matchCY?guideActive:guideDim);
        if(matchL)g.fill(12,4,13,height-4,guideActive);
        if(matchR)g.fill(width-12,4,width-11,height-4,guideActive);
        if(matchT)g.fill(4,12,width-4,13,guideActive);
        if(matchB)g.fill(4,height-12,width-4,height-11,guideActive);
    }
    private void renderLayout(GuiGraphicsExtractor g,int mx,int my,float tick){
        var mc=Minecraft.getInstance();g.fill(0,0,width,height,0x3506090E);
        var hud=ToolkitAppearance.hud();
        int bx=BoosterHudOverlay.getBarX(width),by=BoosterHudOverlay.getBarY(mc);
        var cfg=ToolkitConfig.get();
        var parts=hudParts();
        if(dragging!=0)renderSnapGuides(g,mc,bx,by,parts);
        int hoveredId=dragging==0?hoveredHudId(mx,my,mc,bx,by,parts):0;
        if(dragging!=0)selectedHudId=dragging;
        else if(hoveredId!=0)selectedHudId=hoveredId;
        int activeId=dragging!=0?dragging:hoveredId!=0?hoveredId:selectedHudId;
        int tx=eyeX(bx,hud.timerWidth());
        for(var type:BoosterTimers.Type.values()){
            int rowY=by+type.ordinal()*hud.timerSpacing();
            boolean visible=type==BoosterTimers.Type.MONEY?cfg.boosterHud:cfg.xpBoosterHud;
            String label=type==BoosterTimers.Type.MONEY?hud.moneyLabel()+" +39%: §f0m 42s":hud.xpLabel()+" +150%: §f2m 10s";
            BoosterHudOverlay.renderTimerBar(g,mc,bx,rowY,label,type==BoosterTimers.Type.MONEY?.7f:.85f,type,false);
            boolean rowActive=activeId==1;
            String badge=rowActive&&type.ordinal()==0?"Booster timers":null;
            BoosterHudOverlay.renderEditFrame(g,font,bx-4,rowY-12,hud.timerWidth()+8,hud.timerHeight()+17,visible,rowActive,badge);
            BoosterHudOverlay.renderEyePill(g,tx,rowY-10,visible,hitEye(mx,my,tx,rowY-10));
        }
        for(var part:parts){
            int pw=partWidth(part,mc),ph=partHeight(part);
            boolean partActive=activeId==part.id();
            String badge=partActive?hudPartName(part.id()):null;
            if(part.id()==8){
                VoiceMusicHud.render(g,mc,true);
                BoosterHudOverlay.renderEditFrame(g,font,part.x()-2,part.y()-2,pw+4,ph+4,part.visible(),partActive,badge);
                int ex=eyeX(part.x(),pw);BoosterHudOverlay.renderEyePill(g,ex,part.y()-2,part.visible(),hitEye(mx,my,ex,part.y()-2));
            }else if(part.id()==7){
                TreasureChestTracker.render(g,mc,true);
                BoosterHudOverlay.renderEditFrame(g,font,part.x()-2,part.y()-2,pw+4,ph+4,part.visible(),partActive,badge);
                int ex=eyeX(part.x(),pw);BoosterHudOverlay.renderEyePill(g,ex,part.y()-2,part.visible(),hitEye(mx,my,ex,part.y()-2));
            }else if(part.id()==6){
                BoneLeggingsTracker.renderWidget(g,mc,part.x(),part.y(),true);
                BoosterHudOverlay.renderEditFrame(g,font,part.x()-2,part.y()-2,pw+4,ph+4,part.visible(),partActive,badge);
                int ex=eyeX(part.x(),pw);BoosterHudOverlay.renderEyePill(g,ex,part.y()-2,part.visible(),hitEye(mx,my,ex,part.y()-2));
            }else{
                if(part.id()==2)BoosterHudOverlay.renderAverage(g,mc,part.text(),part.x(),part.y());
                else BoosterHudOverlay.renderReadout(g,font,part.text(),part.x(),part.y(),hud.readoutColorOr(ToolkitPalette.DARK.text()));
                BoosterHudOverlay.renderEditFrame(g,font,part.x()-3,part.y()-3,pw+6,15,part.visible(),partActive,badge);
                int ex=eyeX(part.x(),pw);BoosterHudOverlay.renderEyePill(g,ex,part.y()-3,part.visible(),hitEye(mx,my,ex,part.y()-3));
            }
        }
        int dockX=layoutDockX(),dockY=layoutDockY(),pillY=dockY+3;
        int resetX=dockX+LAYOUT_DOCK_PAD,doneX=resetX+LAYOUT_PILL_W+LAYOUT_PILL_GAP;
        var p=ToolkitTheme.palette();
        ToolkitTheme.shadow(g,dockX,dockY,LAYOUT_DOCK_W,LAYOUT_DOCK_H,5);
        ToolkitTheme.fillRound(g,dockX,dockY,LAYOUT_DOCK_W,LAYOUT_DOCK_H,5,p.panel());
        ToolkitTheme.outlineRound(g,dockX,dockY,LAYOUT_DOCK_W,LAYOUT_DOCK_H,5,p.border());
        boolean confirmingReset=System.currentTimeMillis()<layoutResetConfirmUntil;
        renderLayoutPill(g,confirmingReset?"Confirm":"Reset",resetX,pillY,hitBox(mx,my,resetX,pillY,LAYOUT_PILL_W,LAYOUT_PILL_H),confirmingReset);
        renderLayoutPill(g,"Done",doneX,pillY,hitBox(mx,my,doneX,pillY,LAYOUT_PILL_W,LAYOUT_PILL_H),!confirmingReset);
        String status=dragging!=0?"Moving: "+hudPartName(dragging)+" · Hold Shift to snap"
            :hoveredId!=0?hudPartName(hoveredId)+" · "+(isHudPartVisible(hoveredId)?"Visible":"Hidden")+" · Drag, arrows to nudge, click eye"
            :selectedHudId!=0?hudPartName(selectedHudId)+" · Arrows to nudge (Shift 5px) · Esc to return"
            :hud.editorHint();
        int statusColor=dragging!=0||hoveredId!=0||selectedHudId!=0?ToolkitPalette.DARK.text():ToolkitPalette.DARK.muted();
        g.centeredText(font,Component.literal(font.plainSubstrByWidth(status,Math.max(0,width-16))),width/2,height-12,statusColor);
        super.extractRenderState(g,mx,my,tick);
    }
    private void renderLayoutPill(GuiGraphicsExtractor g,String label,int x,int y,boolean hovered,boolean primary){
        var p=ToolkitTheme.palette();
        int fill=primary?(hovered?p.hover():p.accentSurface()):(hovered?p.hover():p.surface());
        int border=primary?p.accentTrack():(hovered?p.accent():p.border());
        int text=primary?p.accent():p.text();
        ToolkitTheme.fillRound(g,x,y,LAYOUT_PILL_W,LAYOUT_PILL_H,3,fill);
        ToolkitTheme.outlineRound(g,x,y,LAYOUT_PILL_W,LAYOUT_PILL_H,3,border);
        ToolkitTheme.text(g,font,label,x+(LAYOUT_PILL_W-ToolkitTheme.textWidth(font,label))/2,y+(LAYOUT_PILL_H-8)/2,text);
    }

    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(dropdown!=null){
            if(vertical!=0)highlightOption(highlighted+(vertical<0?1:-1));
            return true;
        }
        if(bindingTarget==0&&page!=5&&mx>=layout.bodyX()&&mx<=layout.bodyX()+layout.bodyWidth()&&my>=layout.bodyY()&&my<layout.footerY()){scroll+=(int)(-vertical*26);updateControls();return true;}
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }

    private boolean navigateBack(){
        if(page==5){go(layoutReturnPage);return true;}
        if(!query.isEmpty()){searchBox.setValue("");return true;}
        if(page==1&&"Booster history".equals(selectedTopics.get(1))&&boosterHistorySelectedId>=0){
            exitBoosterHistoryDetail();return true;
        }
        if(page==13&&"Item statistics".equals(selectedTopics.get(13))&&statsProfileId!=null){
            if(statsSessionId!=null){statsBackFromSession();return true;}
            statsProfileId=null;scroll=0;statsRefresh();return true;
        }
        if(selectedTopics.containsKey(page)){backToTopics();return true;}
        return false;
    }

    @Override public boolean keyPressed(KeyEvent event){
        if(dropdown!=null){
            switch(event.key()){
                case GLFW.GLFW_KEY_UP -> highlightOption(highlighted-1);
                case GLFW.GLFW_KEY_DOWN -> highlightOption(highlighted+1);
                case GLFW.GLFW_KEY_HOME -> highlightOption(0);
                case GLFW.GLFW_KEY_END -> highlightOption(dropdown.labels().size()-1);
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> chooseOption(highlighted);
                case GLFW.GLFW_KEY_ESCAPE -> dropdown=null;
                case GLFW.GLFW_KEY_TAB -> {dropdown=null;return super.keyPressed(event);}
                default -> {}
            }
            return true;
        }
        if(bindingTarget>0){
            if(event.key()!=GLFW.GLFW_KEY_ESCAPE){
                int key=event.key()==GLFW.GLFW_KEY_DELETE||event.key()==GLFW.GLFW_KEY_BACKSPACE?GLFW.GLFW_KEY_UNKNOWN:event.key();
                KeyMapping target=switch(bindingTarget){
                    case 1 -> ToolkitMod.menuKey;
                    case 2 -> ToolkitMod.blackoutKey;
                    case 4 -> ToolkitMod.fullBrightKey;
                    case 5 -> ToolkitMod.earningsDetailsKey;
                    default -> ToolkitMod.sellAllKey;
                };
                target.setKey(InputConstants.Type.KEYSYM.getOrCreate(key));
                KeyMapping.resetMapping();
                Minecraft.getInstance().options.save();
            }
            bindingTarget=0;
            return true;
        }
        if(page!=5&&event.key()==GLFW.GLFW_KEY_F&&(event.modifiers()&(GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_SUPER))!=0){setFocused(searchBox);return true;}
        if(event.key()==GLFW.GLFW_KEY_ESCAPE&&navigateBack())return true;
        if(page==5&&selectedHudId!=0){
            int step=shiftDown()||(event.modifiers()&GLFW.GLFW_MOD_SHIFT)!=0?5:1;
            int dx=switch(event.key()){case GLFW.GLFW_KEY_LEFT->-step;case GLFW.GLFW_KEY_RIGHT->step;default->0;};
            int dy=switch(event.key()){case GLFW.GLFW_KEY_UP->-step;case GLFW.GLFW_KEY_DOWN->step;default->0;};
            if(dx!=0||dy!=0){nudgeHudPart(selectedHudId,dx,dy);persist();return true;}
        }
        if(page!=5&&!(getFocused() instanceof EditBox)){
            if(event.key()==GLFW.GLFW_KEY_PAGE_DOWN||event.key()==GLFW.GLFW_KEY_PAGE_UP){scroll+=(event.key()==GLFW.GLFW_KEY_PAGE_DOWN?1:-1)*Math.max(24,layout.viewport()-24);updateControls();return true;}
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean handled){
        if(dropdown!=null){
            int index=optionAt(event.x(),event.y());
            if(index>=0&&event.button()==0)chooseOption(index);
            else dropdown=null;
            return true;
        }
        if(bindingTarget>0)return true;
        if((event.button()==3||event.button()==4)&&navigateBack())return true;
        if(page==5&&event.button()==0){
            int dockX=layoutDockX(),dockY=layoutDockY(),pillY=dockY+3;
            int resetX=dockX+LAYOUT_DOCK_PAD,doneX=resetX+LAYOUT_PILL_W+LAYOUT_PILL_GAP;
            if(hitBox(event.x(),event.y(),resetX,pillY,LAYOUT_PILL_W,LAYOUT_PILL_H)){
                long now=System.currentTimeMillis();
                if(now<layoutResetConfirmUntil){
                    resetHudPositions();
                    layoutResetConfirmUntil=0;
                }else{
                    layoutResetConfirmUntil=now+3000L;
                }
                return true;
            }
            layoutResetConfirmUntil=0;
            if(hitBox(event.x(),event.y(),doneX,pillY,LAYOUT_PILL_W,LAYOUT_PILL_H)){go(layoutReturnPage);return true;}
            if(hitBox(event.x(),event.y(),dockX,dockY,LAYOUT_DOCK_W,LAYOUT_DOCK_H))return true;
            var mc=Minecraft.getInstance();var cfg=ToolkitConfig.get();
            var hud=ToolkitAppearance.hud();
            int bx=BoosterHudOverlay.getBarX(width),by=BoosterHudOverlay.getBarY(mc),tx=eyeX(bx,hud.timerWidth());
            for(var part:hudParts()){
                int pw=partWidth(part,mc),ex=eyeX(part.x(),pw),ey=part.y()-(part.id()>=6?2:3);
                if(hitEye(event.x(),event.y(),ex,ey)){
                    selectedHudId=part.id();
                    if(part.id()==2)cfg.cropEarningsHud=!cfg.cropEarningsHud;
                    else if(part.id()==3)cfg.fishEarningsHud=!cfg.fishEarningsHud;
                    else if(part.id()==4)cfg.xpEarningsHud=!cfg.xpEarningsHud;
                    else if(part.id()==5)cfg.cropHarvestHud=!cfg.cropHarvestHud;
                    else if(part.id()==6)cfg.boneLeggingsHud=!cfg.boneLeggingsHud;
                    else if(part.id()==7)cfg.treasureChestHud=!cfg.treasureChestHud;
                    else if(part.id()==8)cfg.voiceMusicHud=!cfg.voiceMusicHud;
                    persist();return true;
                }
            }
            for(var type:BoosterTimers.Type.values()){
                int rowY=by+type.ordinal()*hud.timerSpacing();
                if(hitEye(event.x(),event.y(),tx,rowY-10)){
                    selectedHudId=1;
                    if(type==BoosterTimers.Type.MONEY)cfg.boosterHud=!cfg.boosterHud;else cfg.xpBoosterHud=!cfg.xpBoosterHud;
                    persist();return true;
                }
            }
            for(var part:hudParts()){
                int pw=partWidth(part,mc),ph=partHeight(part),pad=part.id()>=6?2:3;
                if(hitBox(event.x(),event.y(),part.x()-pad,part.y()-pad,pw+pad*2,ph+pad*2)){
                    dragging=part.id();selectedHudId=part.id();grabX=event.x()-part.x();grabY=event.y()-part.y();return true;
                }
            }
            if(hitBox(event.x(),event.y(),bx-4,by-12,hud.timerWidth()+8,hud.timerSpacing()+hud.timerHeight()+17)){var c=ModConfig.getInstance();c.setOffset(bx-10,by-16);c.setPosition(ModConfig.Position.TOP_LEFT);dragging=1;selectedHudId=1;grabX=event.x()-bx;grabY=event.y()-by;return true;}
            selectedHudId=0;
        }
        if(page!=5&&event.button()==0){
            int maxScroll=layout.maxScroll(contentHeight);
            if(maxScroll>0){
                int barX=scrollbarX(),trackTop=layout.bodyY(),track=layout.viewport();
                if(event.x()>=barX-4&&event.x()<=barX+6&&event.y()>=trackTop&&event.y()<=trackTop+track){
                    int thumb=scrollbarThumb(track),ty=scrollbarThumbY(track,thumb,maxScroll);
                    draggingScrollbar=true;
                    if(event.y()>=ty&&event.y()<=ty+thumb){
                        scrollbarGrabOffset=(int)(event.y()-ty);
                    }else{
                        scrollbarGrabOffset=thumb/2;
                        setScrollFromThumbY(event.y()-scrollbarGrabOffset,track,thumb,maxScroll);
                    }
                    setDragging(true);
                    return true;
                }
            }
        }
        return super.mouseClicked(event,handled);
    }

    private boolean shiftDown(){
        long h=Minecraft.getInstance().getWindow().handle();
        return GLFW.glfwGetKey(h,GLFW.GLFW_KEY_LEFT_SHIFT)==GLFW.GLFW_PRESS||GLFW.glfwGetKey(h,GLFW.GLFW_KEY_RIGHT_SHIFT)==GLFW.GLFW_PRESS;
    }
    private int snapX(int x,int w,int minX,int maxX){
        int centerX=(width-w)/2;
        if(Math.abs(x-centerX)<=3)return Math.clamp(centerX,minX,maxX);
        if(shiftDown()){
            if(Math.abs(x-12)<=6)return Math.clamp(12,minX,maxX);
            if(Math.abs(x+w-(width-12))<=6)return Math.clamp(width-12-w,minX,maxX);
        }
        return Math.clamp(x,minX,maxX);
    }
    private int snapY(int y,int h,int minY,int maxY){
        if(shiftDown()){
            int centerY=(height-h)/2;
            if(Math.abs(y-centerY)<=6)return Math.clamp(centerY,minY,maxY);
            if(Math.abs(y-12)<=6)return Math.clamp(12,minY,maxY);
            if(Math.abs(y+h-(height-12))<=6)return Math.clamp(height-12-h,minY,maxY);
        }
        return Math.clamp(y,minY,maxY);
    }
    private int clampOrSnapX(int x,int w,int minX,int maxX,boolean snap){
        return snap?snapX(x,w,minX,maxX):Math.clamp(x,minX,maxX);
    }
    private int clampOrSnapY(int y,int h,int minY,int maxY,boolean snap){
        return snap?snapY(y,h,minY,maxY):Math.clamp(y,minY,maxY);
    }
    private void nudgeHudPart(int id,int dx,int dy){
        var mc=Minecraft.getInstance();
        int curX,curY;
        if(id==1){
            curX=BoosterHudOverlay.getBarX(width);
            curY=BoosterHudOverlay.getBarY(mc);
        }else{
            var match=hudParts().stream().filter(p->p.id()==id).findFirst().orElse(null);
            if(match==null)return;
            curX=match.x();curY=match.y();
        }
        moveHudPart(id,curX+dx,curY+dy,false);
    }
    private boolean moveHudPart(int id,int rawX,int rawY,boolean snap){
        var cfg=ModConfig.getInstance();
        var mc=Minecraft.getInstance();
        if(id==8){var c=ToolkitConfig.get();
            int pw=VoiceMusicHud.width(mc,true),ph=VoiceMusicHud.height();
            c.voiceHudX=clampOrSnapX(rawX,pw,4,Math.max(4,width-pw-4),snap);
            c.voiceHudY=clampOrSnapY(rawY,ph,4,Math.max(4,height-ph-4),snap);return true;
        }
        if(id==7){var c=ToolkitConfig.get();
            int pw=TreasureChestTracker.width(mc,true),ph=TreasureChestTracker.height(true);
            c.treasureHudX=clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap);
            c.treasureHudY=clampOrSnapY(rawY,ph,2,Math.max(2,height-ph-2),snap);return true;
        }
        if(id==6){var c=ToolkitConfig.get();
            int pw=BoneLeggingsTracker.getWidth(mc),ph=BoneLeggingsTracker.getHeight();
            c.boneLeggingsHudX=clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap);
            c.boneLeggingsHudY=clampOrSnapY(rawY,ph,2,Math.max(2,height-ph-2),snap);return true;
        }
        if(id==5){var c=ToolkitConfig.get();int pw=font.width(CropHarvestTracker.averageLabel());
            c.cropHarvestHudX=clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap);
            c.cropHarvestHudY=clampOrSnapY(rawY,11,2,Math.max(2,height-11),snap);return true;
        }
        if(id==4){var c=ToolkitConfig.get();int pw=font.width(XpTracker.averageLabel());
            c.xpHudX=clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap);
            c.xpHudY=clampOrSnapY(rawY,11,2,Math.max(2,height-11),snap);return true;
        }
        if(id==3){var c=ToolkitConfig.get();String fish=ToolkitMod.fishingLabel();if(fish.isEmpty())fish="Fishing est. ("+(ToolkitMod.FISHING.settings().earningsWindow==300?"5m":"60s")+"): $0/h";
            int pw=font.width(fish);
            c.fishHudX=clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap);
            c.fishHudY=clampOrSnapY(rawY,11,2,Math.max(2,height-11),snap);return true;
        }
        if(id==2){int pw=BoosterHudOverlay.averageWidth(mc,BoosterStatsManager.averageLabel());
            cfg.setAveragePosition(clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap),clampOrSnapY(rawY,11,2,Math.max(2,height-11),snap));return true;
        }
        if(id==1){
            var hud=ToolkitAppearance.hud();
            int pw=hud.timerWidth(),ph=hud.timerSpacing()+hud.timerHeight();
            int maxY=Math.max(14,height-19-hud.timerHeight()-hud.timerSpacing());
            if(!snap)cfg.setPosition(ModConfig.Position.TOP_LEFT);
            cfg.setOffset(clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap)-10,clampOrSnapY(rawY,ph,14,maxY,snap)-16);return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy){
        if(page!=5&&draggingScrollbar){
            int maxScroll=layout.maxScroll(contentHeight);
            if(maxScroll>0){
                int track=layout.viewport(),thumb=scrollbarThumb(track);
                setScrollFromThumbY(event.y()-scrollbarGrabOffset,track,thumb,maxScroll);
            }
            return true;
        }
        if(dragging!=0&&moveHudPart(dragging,(int)(event.x()-grabX),(int)(event.y()-grabY),true))return true;
        return super.mouseDragged(event,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event){
        if(draggingScrollbar){draggingScrollbar=false;setDragging(false);return true;}
        if(dragging!=0){dragging=0;persist();return true;}
        persist();return super.mouseReleased(event);
    }
    private void persist(){ToolkitConfig.get().save();ModConfig.getInstance().save();ToolkitMod.FISHING.settings().save();Minecraft.getInstance().options.save();}
    @Override public void removed(){rememberMenu();persist();}
    @Override public void onClose(){persist();Minecraft.getInstance().setScreenAndShow(parent);}
    @Override public boolean isPauseScreen(){return parent!=null&&parent.isPauseScreen();}
}
