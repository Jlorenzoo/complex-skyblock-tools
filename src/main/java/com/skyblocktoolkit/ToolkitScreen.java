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
    static final int PRICES_PAGE=14, HAUL_PAGE=15;
    private static final int OPTION_HEIGHT=16, RUNE_HUD_ID=9;
    private record Dropdown(Button anchor,List<String> labels,int selected,IntConsumer choose){}
    private Dropdown dropdown;
    private int highlighted,firstOption;
    private int page,scroll,contentHeight,dragging,selectedHudId,hudReturnPage=2;
    private boolean draggingScrollbar;
    private int scrollbarGrabOffset;
    private double grabX,grabY;
    private int bindingTarget; // 0=none, 1=menu, 2=blackout, 3=sellall, 4=fullbright, 5=earnings details
    private boolean confirmingHaulReset;
    private long hudResetConfirmUntil,layoutResetConfirmUntil,boosterResetConfirmUntil;
    private boolean openingPrices;
    private int pricingRevision=PricingSync.revision();
    private long lastItemStatsRev=-1,lastBoosterRev=-1;
    private ToolkitAppearance.Menu appearance;
    private String statsProfileId,statsSessionId;
    private int statsSessionScroll;
    private long boosterHistorySelectedId=-1;
    private int boosterHistorySavedScroll;
    private final Map<Long,ItemStack> boosterHistoryIcons=new HashMap<>();
    private final Map<ToolkitButton,ItemStack> statsItemTooltips=new LinkedHashMap<>();
    private long statsUpdated;
    private boolean rateTestWasActive;
    private ItemStatsLocation statsArea;
    private final Set<String> expandedDetails=new HashSet<>();
    private int topicOffset;
    private Button topicBack,haulResetButton;
    private final List<Button> subTabButtons=new ArrayList<>();
    private boolean hasSubTabBar;
    private String cachedHeaderTitle="",cachedHeaderDesc="";
    private final Map<Integer,String> selectedTopics=new HashMap<>();
    private record SearchTopic(int page,String category,String section){}
    private SearchTopic searchTopic;
    private Set<String> searchSettings;
    private int searchTop;
    private record SubTab(String id,String label,String compactLabel,String summary){}
    private record SidebarLabel(String text,int y){}
    private final List<SidebarLabel> sidebarLabels=new ArrayList<>();

    private List<SubTab> subTabs(){return subTabs(page);}

    private static final Map<Integer,List<SubTab>> SECTIONS=Map.of(
        2,List.of(
            new SubTab("Crops & HUDs","Crops & HUDs","Crops","Clear Harvest, crop earnings & harvest rate"),
            new SubTab("Shards & Realm","Shards & Realm","Shards","Gold shards, Vote Keys & Realm crop payments")),
        3,List.of(
            new SubTab("Regular","Regular","Regular","Bite sound, depleted area & fishing earnings"),
            new SubTab("Void Rod","Void Rod","Void",seasonalSubtitle("void_rod","Seasonal Fishing Rod · Reel depth alert & line-snap cues")),
            new SubTab("Oni Rod","Oni Rod","Oni",seasonalSubtitle("oni_rod","Seasonal Fishing Rod · Cursed Energy chime & earnings"))),
        1,List.of(
            new SubTab("Timers & alerts","Timers & alerts","Timers","Money & XP timers, activation and ending alerts"),
            new SubTab("Coconuts","Coconuts","Coconuts","Sound, banners and minimum boost"),
            new SubTab("History","History","History","Bonus earnings, coconut procs & item log")),
        13,List.of(
            new SubTab("Item stats","Item stats","Items","Individual items, sessions & area breakdown"),
            new SubTab("Rate tests","Rate tests","Rates","Measure hourly money or Minecraft XP rate"),
            new SubTab("XP & Mining","XP & Mining","XP","XP per hour HUD & booster accounting")),
        PRICES_PAGE,List.of(
            new SubTab("Farming & GC","Farming & GC","General","GC exchange rate, Realm crops, shards & Vote Keys"),
            new SubTab("Fish (/pw)","Fish (/pw)","/pw","Fish estimate source, Fish Market sync & /pw rates"),
            new SubTab("Fish (/sell)","Fish (/sell)","/sell","Base prices, current prices & fish shop"),
            new SubTab("Shared","Shared","Sync","Automatic updates for everyone using the mod")),
        4,List.of(
            new SubTab("All HUDs","All HUDs","All","Toggle displays, edit positions & reset layout"),
            new SubTab("Earnings","Earnings","Stats","Top-left earnings, XP & harvest HUD style, icons and size"),
            new SubTab("Bone Leggings","Bone Pants","Bone",seasonalSubtitle("bone_pants","Seasonal Armor Piece · Burning Rush Rune (all tiers)")),
            new SubTab("Cooldowns","Cooldowns","Runes","Rune HUD appearance and ready sounds"),
            new SubTab("Treasure","Treasure","Chest","Discovery details, estimates and appearance"),
            new SubTab("Voice","Voice","Voice","See your microphone and music broadcast state")),
        6,List.of(
            new SubTab("Keybinds","Keybinds","Keys","Global keybinds & tooltip copy"),
            new SubTab("Display & AFK","Display & AFK","AFK","Fullbright, potion icons & AFK blackout screen"),
            new SubTab("Chat & tooltips","Chat & tooltips","Chat","Drag select, copy, chat look & tooltip notes"),
            new SubTab("Sounds","Sounds","Audio","Sale alerts, volume & Sound Library"),
            new SubTab("Updates","Updates","Update","Auto-join, resource packs & mod updates")));

    private static List<SubTab> subTabs(int page){return SECTIONS.getOrDefault(page,List.of());}

    private static String seasonalSubtitle(String id,String fallback){
        var item=SeasonalRegistry.find(id);
        return item!=null?item.subtitle():fallback;
    }

    private static String resolveTopic(int page,String raw){
        if(raw==null||raw.isBlank())return null;
        String mapped=switch(raw){
            case "Booster timers & alerts","Booster timers"->"Timers & alerts";
            case "Coconut alerts"->"Coconuts";
            case "Booster history"->"History";
            case "Crop visibility & HUDs"->"Crops & HUDs";
            case "Income sources & shards"->"Shards & Realm";
            case "Regular fishing"->"Regular";
            case "Item statistics"->"Item stats";
            case "Currency & farming"->"Farming & GC";
            case "Player Warp fish (/pw)"->"Fish (/pw)";
            case "Server Shop fish (/sell)"->"Fish (/sell)";
            case "Shared prices"->"Shared";
            case "All HUD elements"->"All HUDs";
            case "Seasonal cooldowns"->"Cooldowns";
            case "Treasure chests"->"Treasure";
            case "Voice & music"->"Voice";
            case "Display & Blackout (AFK)"->"Display & AFK";
            case "Auction & sounds"->"Sounds";
            case "Startup & updates"->"Updates";
            default->raw;
        };
        return subTabs(page).stream().anyMatch(t->t.id().equals(mapped))?mapped:null;
    }

    private String activeTopic(){
        if(page==HAUL_PAGE)return "Current Haul";
        var tabs=subTabs();
        if(tabs.isEmpty())return null;
        String chosen=selectedTopics.get(page);
        if(chosen!=null){
            for(var tab:tabs)if(tab.id().equals(chosen))return chosen;
        }
        String first=tabs.getFirst().id();
        selectedTopics.put(page,first);
        return first;
    }

    private boolean topic(String title,int top){
        if(searchTopic!=null)return title.equals(searchTopic.section());
        if(page==HAUL_PAGE){
            topicOffset=top;
            return true;
        }
        if(!title.equals(activeTopic()))return false;
        // Topic content starts at top relative to the body area.
        topicOffset=top+16;
        return true;
    }

    private void openTopic(String title){
        String resolved=resolveTopic(page,title);
        if(resolved==null&&subTabs().isEmpty())return;
        String target=resolved!=null?resolved:title;
        confirmingHaulReset=false;
        hudResetConfirmUntil=0;
        boosterResetConfirmUntil=0;
        if(page==1&&"History".equals(target))boosterHistorySelectedId=-1;
        if(page==13&&"Item stats".equals(target)){statsProfileId=null;statsSessionId=null;}
        if((page==HAUL_PAGE||(page==PRICES_PAGE&&"Fish (/pw)".equals(target)))&&ToolkitConfig.get().liveFishPrices){
            FishMarketPrices.INSTANCE.refresh(true);
        }
        selectedTopics.put(page,target);scroll=0;bindingTarget=0;clearBody();buildBody();
    }

    private void exitBoosterHistoryDetail(){
        boosterHistorySelectedId=-1;
        scroll=boosterHistorySavedScroll;
        clearBody();buildBody();
    }

    private void buildSubHeader(){
        for(var btn:subTabButtons)removeWidget(btn);
        subTabButtons.clear();
        hasSubTabBar=false;
        boolean showHaulReset=page==HAUL_PAGE&&!CurrentHaul.get().entries().isEmpty();
        if(showHaulReset){
            int rx=layout.x()+layout.width()-92;
            int ry=layout.y()+(layout.compact()?6:10);
            haulResetButton=addRenderableWidget(ToolkitButton.trashAction("Reset haul",b->{
                confirmingHaulReset=true;
                scroll=0;
                refreshHaul();
            },rx,ry,22));
            haulResetButton.setTooltip(Tooltip.create(Component.literal("Reset haul")));
        }
        var tabs=subTabs();
        String topic=activeTopic();
        boolean inBoosterDetail=page==1&&"History".equals(topic)&&boosterHistorySelectedId>=0&&BoosterStatsManager.history().find(boosterHistorySelectedId)!=null;
        boolean inItemDetail=page==13&&"Item stats".equals(topic)&&statsProfileId!=null&&ItemStatsTracker.history().profile(statsProfileId)!=null;
        int barY=layout.y()+(layout.compact()?79:44);
        if(inBoosterDetail){
            topicBack=addRenderableWidget(fixedBreadcrumb("< History","Activation details",this::exitBoosterHistoryDetail,layout.bodyX(),barY+1,layout.bodyWidth()));
            return;
        }
        if(inItemDetail){
            var profile=ItemStatsTracker.history().profile(statsProfileId);
            if(statsSessionId!=null&&ItemStatsTracker.history().sessions(profile.id).stream().anyMatch(s->s.id.equals(statsSessionId))){
                topicBack=addRenderableWidget(fixedBreadcrumb("< "+profile.title(),"Session",this::statsBackFromSession,layout.bodyX(),barY+1,layout.bodyWidth()));
            }else{
                topicBack=addRenderableWidget(fixedBreadcrumb("< All items",profile.title(),()->{statsProfileId=null;scroll=0;statsRefresh();},layout.bodyX(),barY+1,layout.bodyWidth()));
            }
            return;
        }
        if(tabs.isEmpty()){
            // No sub-tab bar on Current Haul: reclaim vertical space for body content.
            int bodyY=layout.y()+(layout.compact()?82:52);
            layout=new ToolkitLayout(layout.x(),layout.y(),layout.width(),layout.height(),layout.bodyX(),bodyY,layout.bodyWidth(),layout.footerY(),layout.compact());
            return;
        }
        hasSubTabBar=true;
        int count=tabs.size();
        int innerW=layout.bodyWidth()-4;
        int gap=2;
        int totalGap=(count-1)*gap;
        int curX=layout.bodyX()+2;
        int baseW=(innerW-totalGap)/count;
        int rem=(innerW-totalGap)%count;
        for(int i=0;i<count;i++){
            var tab=tabs.get(i);
            int tw=baseW+(i<rem?1:0);
            String label=layout.compact()?tab.compactLabel():tab.label();
            var btn=addRenderableWidget(ToolkitButton.subTab(label,b->openTopic(tab.id()),curX,barY+2,tw,18,tab.id().equals(topic)));
            if(!label.equals(tab.label())){
                var name=Component.literal(tab.label());
                btn.setMessage(name);
                btn.setTooltip(Tooltip.create(name));
            }
            subTabButtons.add(btn);
            curX+=tw+gap;
        }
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

    private final class RuneStylePreviewButton extends Button{
        private final RuneCooldownHud.Style style;
        private final boolean wide;
        RuneStylePreviewButton(RuneCooldownHud.Style style,int x,int y,int w,int h,boolean wide){
            super(x,y,w,h,Component.literal(style.label),b->{
                var cfg=ToolkitConfig.get();
                cfg.runeCooldownHudStyle=style;
                cfg.save();
            },DEFAULT_NARRATION);
            this.style=style;
            this.wide=wide;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
            var palette=ToolkitTheme.palette();
            var cfg=ToolkitConfig.get();
            boolean selected=cfg.runeCooldownHudStyle==style;
            boolean hover=isHoveredOrFocused()&&active;
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            int fill=hover&&!selected?palette.hover():palette.surface();
            int border=selected?palette.accent():(isFocused()?palette.accent():(hover?palette.accentTrack():palette.border()));
            ToolkitTheme.card(g,x,y,w,h,4,fill,border);
            if(selected)g.fill(x+1,y+4,x+3,y+h-4,palette.accent());
            String badge="Active";
            int badgeW=selected?ToolkitTheme.textWidth(font,badge)+8:0;
            if(wide&&w>=220){
                int stageW=Math.min(176,Math.max(108,w/2-6));
                int leftW=w-stageW-18;
                int titleMaxW=Math.max(20,leftW-(selected?badgeW+4:0));
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(style.label),titleMaxW),
                    x+8,y+11,selected?palette.accent():palette.text());
                if(selected){
                    int bx=x+8+ToolkitTheme.textWidth(font,ToolkitTheme.clipText(font,Component.literal(style.label),titleMaxW))+6;
                    if(bx+badgeW<=x+8+leftW){
                        ToolkitTheme.fillRound(g,bx,y+9,badgeW,11,3,palette.accent());
                        ToolkitTheme.text(g,font,badge,bx+4,y+11,0xFFFFFFFF);
                    }
                }
                ToolkitTheme.hint(g,font,style.description,x+8,y+24,leftW);
                int stageX=x+w-stageW-6,stageY=y+5,stageH=h-10;
                ToolkitTheme.fillRound(g,stageX,stageY,stageW,stageH,3,palette.recessed());
                ToolkitTheme.outlineRound(g,stageX,stageY,stageW,stageH,3,palette.border());
                g.enableScissor(stageX+1,stageY+1,stageX+stageW-1,stageY+stageH-1);
                RuneCooldownHud.renderStylePreview(g,Minecraft.getInstance(),style,stageX+1,stageY+1,stageW-2,stageH-2,cfg.runeCooldownShowIcons);
                g.disableScissor();
                return;
            }
            int maxTitleW=Math.max(20,w-14-(selected?badgeW+4:0));
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(style.label),maxTitleW),
                x+7,y+5,selected?palette.accent():palette.text());
            if(selected){
                int bx=x+w-badgeW-5;
                ToolkitTheme.fillRound(g,bx,y+3,badgeW,11,3,palette.accent());
                ToolkitTheme.text(g,font,badge,bx+4,y+5,0xFFFFFFFF);
            }
            int stageX=x+6,stageY=y+17,stageW=w-12,stageH=h-22;
            ToolkitTheme.fillRound(g,stageX,stageY,stageW,stageH,3,palette.recessed());
            ToolkitTheme.outlineRound(g,stageX,stageY,stageW,stageH,3,palette.border());
            g.enableScissor(stageX+1,stageY+1,stageX+stageW-1,stageY+stageH-1);
            RuneCooldownHud.renderStylePreview(g,Minecraft.getInstance(),style,stageX+1,stageY+1,stageW-2,stageH-2,cfg.runeCooldownShowIcons);
            g.disableScissor();
        }
    }

    private final class EarningsStylePreviewButton extends Button{
        private final EarningsHud.Style style;
        private final boolean wide;
        EarningsStylePreviewButton(EarningsHud.Style style,int x,int y,int w,int h,boolean wide){
            super(x,y,w,h,Component.literal(style.label),b->{
                var cfg=ToolkitConfig.get();
                cfg.earningsHudStyle=style;
                cfg.save();
            },DEFAULT_NARRATION);
            this.style=style;
            this.wide=wide;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
            var palette=ToolkitTheme.palette();
            var cfg=ToolkitConfig.get();
            boolean selected=cfg.earningsHudStyle==style;
            boolean hover=isHoveredOrFocused()&&active;
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            int fill=hover&&!selected?palette.hover():palette.surface();
            int border=selected?palette.accent():(isFocused()?palette.accent():(hover?palette.accentTrack():palette.border()));
            ToolkitTheme.card(g,x,y,w,h,4,fill,border);
            if(selected)g.fill(x+1,y+4,x+3,y+h-4,palette.accent());
            String badge="Active";
            int badgeW=selected?ToolkitTheme.textWidth(font,badge)+8:0;
            int stageBg=0xFF131720;
            if(wide&&w>=220){
                int stageW=Math.min(182,Math.max(114,w/2-4));
                int leftW=w-stageW-18;
                int titleMaxW=Math.max(20,leftW-(selected?badgeW+4:0));
                String clippedTitle=ToolkitTheme.clipText(font,Component.literal(style.label),titleMaxW);
                ToolkitTheme.text(g,font,clippedTitle,x+8,y+11,selected?palette.accent():palette.text());
                if(selected){
                    int bx=x+8+ToolkitTheme.textWidth(font,clippedTitle)+6;
                    if(bx+badgeW<=x+8+leftW){
                        ToolkitTheme.fillRound(g,bx,y+9,badgeW,11,3,palette.accent());
                        ToolkitTheme.text(g,font,badge,bx+4,y+11,0xFFFFFFFF);
                    }
                }
                ToolkitTheme.hint(g,font,style.description,x+8,y+24,leftW);
                int stageX=x+w-stageW-6,stageY=y+5,stageH=h-10;
                ToolkitTheme.fillRound(g,stageX,stageY,stageW,stageH,3,stageBg);
                ToolkitTheme.outlineRound(g,stageX,stageY,stageW,stageH,3,palette.border());
                g.enableScissor(stageX+1,stageY+1,stageX+stageW-1,stageY+stageH-1);
                EarningsHud.renderStylePreview(g,Minecraft.getInstance(),style,stageX+1,stageY+1,stageW-2,stageH-2,cfg.earningsShowIcons);
                g.disableScissor();
                return;
            }
            int maxTitleW=Math.max(20,w-14-(selected?badgeW+4:0));
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(style.label),maxTitleW),
                x+7,y+5,selected?palette.accent():palette.text());
            if(selected){
                int bx=x+w-badgeW-5;
                ToolkitTheme.fillRound(g,bx,y+3,badgeW,11,3,palette.accent());
                ToolkitTheme.text(g,font,badge,bx+4,y+5,0xFFFFFFFF);
            }
            int stageX=x+6,stageY=y+17,stageW=w-12,stageH=h-22;
            ToolkitTheme.fillRound(g,stageX,stageY,stageW,stageH,3,stageBg);
            ToolkitTheme.outlineRound(g,stageX,stageY,stageW,stageH,3,palette.border());
            g.enableScissor(stageX+1,stageY+1,stageX+stageW-1,stageY+stageH-1);
            EarningsHud.renderStylePreview(g,Minecraft.getInstance(),style,stageX+1,stageY+1,stageW-2,stageH-2,cfg.earningsShowIcons);
            g.disableScissor();
        }
    }

    @FunctionalInterface
    private interface PreviewStageRenderer{
        void render(GuiGraphicsExtractor g,Minecraft mc,int x,int y,int w,int h);
    }

    private final class StylePreviewButton extends Button{
        private final String label,description;
        private final BooleanSupplier selectedSupplier;
        private final PreviewStageRenderer stageRenderer;
        private final boolean wide;
        StylePreviewButton(String label,String description,BooleanSupplier selectedSupplier,Runnable onSelect,
                           PreviewStageRenderer stageRenderer,int x,int y,int w,int h,boolean wide){
            super(x,y,w,h,Component.literal(label),b->onSelect.run(),DEFAULT_NARRATION);
            this.label=label;
            this.description=description;
            this.selectedSupplier=selectedSupplier;
            this.stageRenderer=stageRenderer;
            this.wide=wide;
        }
        @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
            var palette=ToolkitTheme.palette();
            boolean selected=selectedSupplier.getAsBoolean();
            boolean hover=isHoveredOrFocused()&&active;
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            int fill=hover&&!selected?palette.hover():palette.surface();
            int border=selected?palette.accent():(isFocused()?palette.accent():(hover?palette.accentTrack():palette.border()));
            ToolkitTheme.card(g,x,y,w,h,4,fill,border);
            if(selected)g.fill(x+1,y+4,x+3,y+h-4,palette.accent());
            String badge="Active";
            int badgeW=selected?ToolkitTheme.textWidth(font,badge)+8:0;
            int stageBg=0xFF131720;
            if(wide&&w>=220){
                int stageW=Math.min(182,Math.max(114,w/2-4));
                int leftW=w-stageW-18;
                int titleMaxW=Math.max(20,leftW-(selected?badgeW+4:0));
                String clippedTitle=ToolkitTheme.clipText(font,Component.literal(label),titleMaxW);
                ToolkitTheme.text(g,font,clippedTitle,x+8,y+11,selected?palette.accent():palette.text());
                if(selected){
                    int bx=x+8+ToolkitTheme.textWidth(font,clippedTitle)+6;
                    if(bx+badgeW<=x+8+leftW){
                        ToolkitTheme.fillRound(g,bx,y+9,badgeW,11,3,palette.accent());
                        ToolkitTheme.text(g,font,badge,bx+4,y+11,0xFFFFFFFF);
                    }
                }
                ToolkitTheme.hint(g,font,description,x+8,y+24,leftW);
                int stageX=x+w-stageW-6,stageY=y+5,stageH=h-10;
                ToolkitTheme.fillRound(g,stageX,stageY,stageW,stageH,3,stageBg);
                ToolkitTheme.outlineRound(g,stageX,stageY,stageW,stageH,3,palette.border());
                g.enableScissor(stageX+1,stageY+1,stageX+stageW-1,stageY+stageH-1);
                stageRenderer.render(g,Minecraft.getInstance(),stageX+1,stageY+1,stageW-2,stageH-2);
                g.disableScissor();
                return;
            }
            int maxTitleW=Math.max(20,w-14-(selected?badgeW+4:0));
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),maxTitleW),
                x+7,y+5,selected?palette.accent():palette.text());
            if(selected){
                int bx=x+w-badgeW-5;
                ToolkitTheme.fillRound(g,bx,y+3,badgeW,11,3,palette.accent());
                ToolkitTheme.text(g,font,badge,bx+4,y+5,0xFFFFFFFF);
            }
            int stageX=x+6,stageY=y+17,stageW=w-12,stageH=h-22;
            ToolkitTheme.fillRound(g,stageX,stageY,stageW,stageH,3,stageBg);
            ToolkitTheme.outlineRound(g,stageX,stageY,stageW,stageH,3,palette.border());
            g.enableScissor(stageX+1,stageY+1,stageX+stageW-1,stageY+stageH-1);
            stageRenderer.render(g,Minecraft.getInstance(),stageX+1,stageY+1,stageW-2,stageH-2);
            g.disableScissor();
        }
    }

    private int addPreviewCard(String label,String description,BooleanSupplier selected,Runnable onSelect,
                               PreviewStageRenderer renderer,int x,int top,int w,int h,boolean wide){
        var btn=addRenderableWidget(new StylePreviewButton(label,description,selected,onSelect,renderer,x,layout.bodyY(),w,h,wide));
        int rel=top-topicOffset;
        controls.add(new Control(btn,rel,h));
        contentHeight=Math.max(contentHeight,rel+h);
        return top+h;
    }

    private boolean details(String title,int top){
        return details(title,top,layout.bodyWidth());
    }
    private boolean details(String title,int top,int width){
        if(searchTopic!=null)return true;
        String key=page+"/"+activeTopic()+"/"+title;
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
        button(title,top,()->{
            String resolved=resolveTopic(target,topic);
            if(target==page&&resolved!=null)openTopic(resolved);
            else{
                if(resolved!=null)selectedTopics.put(target,resolved);
                go(target);
            }
        });
    }
    private String query="";
    private EditBox searchBox;
    private Button clearSearch;
    private int savedScroll,layoutReturnPage=2;
    private final List<EditBox> settingFields=new ArrayList<>();
    private final List<ToolkitButton> navButtons=new ArrayList<>();
    private final List<Integer> dividers=new ArrayList<>();
    private ToolkitLayout layout;
    private final List<Control> controls=new ArrayList<>();
    private final List<Label> labels=new ArrayList<>();
    private final List<HaulAmount> haulAmounts=new ArrayList<>();
    private final List<HaulPanel> haulPanels=new ArrayList<>();
    private final List<HaulPanel> sliderPanels=new ArrayList<>();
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
    private static final String[] PAGES={
        "Farming","Boosters","Farming","Fishing","HUD & Overlays","HUD layout","Utilities",
        "","","","","","","Stats","Prices","Current Haul"
    };
    private static final String[] DESCRIPTIONS={
        "",
        "Timers, coconut alerts & booster history",
        "Crops, Clear Harvest, shards & Realm income",
        "Bite sounds, Void Rod & Oni Rod cues",
        "On-screen HUDs, Bone Leggings, runes & chests",
        "Interactive HUD placement canvas",
        "Keybinds, blackout, chat, sounds & updates","","","","","","",
        "Automatic item stats, rate tests & XP",
        "Exchange rate, farming & fish market values",
        "Chest scanner, /sell bonuses & booster profit"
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
        int targetPage=view.page();
        String legacyFishing=view.topics()!=null?view.topics().get(3):null;
        if(targetPage==3&&"Current Haul".equals(legacyFishing))targetPage=HAUL_PAGE;
        var screen=new ToolkitScreen(parent,targetPage);
        if(view.topics()!=null)view.topics().forEach((pg,title)->{
            if(pg!=null){
                String resolved=resolveTopic(pg,title);
                if(resolved!=null)screen.selectedTopics.put(pg,resolved);
            }
        });
        if(view.expandedDetails()!=null){
            for(String key:view.expandedDetails()){
                if(key==null)continue;
                int first=key.indexOf('/'),last=key.lastIndexOf('/');
                if(first==last){screen.expandedDetails.add(key);continue;}
                try{
                    int oldPage=Integer.parseInt(key.substring(0,first));
                    String oldTopic=key.substring(first+1,last);
                    if(oldPage==3&&"Current Haul".equals(oldTopic)){
                        screen.expandedDetails.add(HAUL_PAGE+"/Current Haul"+key.substring(last));
                    }else{
                        String topic=resolveTopic(oldPage,oldTopic);
                        screen.expandedDetails.add(topic==null?key:oldPage+"/"+topic+key.substring(last));
                    }
                }catch(NumberFormatException ignored){screen.expandedDetails.add(key);}
            }
        }
        screen.query=view.query()==null?"":view.query().substring(0,Math.min(80,view.query().length()));
        screen.scroll=Math.max(0,view.scroll());
        screen.savedScroll=Math.max(0,view.savedScroll());
        screen.layoutReturnPage=view.layoutReturnPage()==5?2:routePage(view.layoutReturnPage());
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
        if(page==3&&"Current Haul".equals(topic)){
            this.page=HAUL_PAGE;
            topic=null;
        }else{
            this.page=routePage(page);
        }
        this.openingPrices=this.page==PRICES_PAGE||this.page==HAUL_PAGE;
        String resolved=resolveTopic(this.page,topic);
        if(resolved!=null){
            this.selectedTopics.put(this.page,resolved);
            if(this.page==PRICES_PAGE&&"Fish (/pw)".equals(resolved)&&ToolkitConfig.get().liveFishPrices){
                FishMarketPrices.INSTANCE.refresh(true);
            }
        }
    }

    private static int routePage(int p){
        return switch(p){
            case 1->1;
            case 0,2,9,11->2;
            case 3,12->3;
            case 4,8->4;
            case 5->5;
            case 6,7,10->6;
            case 13,PRICES_PAGE,HAUL_PAGE->p;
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
        layout=ToolkitLayout.hub(width,height,appearance);topicBack=null;haulResetButton=null;subTabButtons.clear();navButtons.clear();sidebarLabels.clear();controls.clear();statsItemTooltips.clear();labels.clear();dividers.clear();haulAmounts.clear();haulPanels.clear();sliderPanels.clear();settingFields.clear();contentHeight=0;
        if(page==5){initLayout();return;}
        int x=layout.x(),y=layout.y(),w=layout.width();
        addThemeButton(x,y,w);
        rebuildNavButtons();
        int editW=layout.compact()?Math.min(88,Math.max(58,w/3-8)):118;
        int closeW=Math.min(62,Math.max(46,w/4));
        int editX=layout.compact()?x+12:x+10;
        int closeX=x+w-(layout.compact()?12:18)-closeW;
        addRenderableWidget(ToolkitButton.action(appearance.editHudLabel(),layout.compact()?null:"edit_hud",b->go(5),editX,layout.footerY(),editW,20));
        addRenderableWidget(ToolkitButton.action(appearance.closeLabel(),b->onClose(),closeX,layout.footerY(),closeW,20));
        if(UpdateManager.isUpdateAvailable()){
            int ux=layout.compact()?editX+editW+6:layout.bodyX();
            int availW=closeX-6-ux;
            if(availW>=52){
                String updateText=UpdateManager.getState()==UpdateManager.State.DOWNLOADING?(availW<84?"Updating...":"Downloading..."):
                                  UpdateManager.getState()==UpdateManager.State.READY_RESTART?(availW<84?"Restart":"Restart Game"):
                                  (availW<84?"Update":"Update v"+UpdateManager.getLatestVersion());
                addRenderableWidget(ToolkitButton.primaryAction(updateText,b->{
                    UpdateManager.triggerUpdateFromCommand();
                    if(UpdateManager.getState()==UpdateManager.State.READY_RESTART)onClose();
                },ux,layout.footerY(),Math.min(availW,114),20));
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
        int[] targets={2,3,1,HAUL_PAGE,13,PRICES_PAGE,4,6};
        String[] names={"Farming","Fishing","Boosters","Current Haul","Stats","Prices","HUD & Overlays","Utilities"};
        String[] compactNames={"Farm","Fish","Boost","Haul","Stats","Price","HUD","Utils"};
        String[] icons={"farm","fish","boost","haul","stats","prices","hud","utils"};
        boolean highlightCategory=query.isBlank();
        if(layout.compact()){
            int totalW=w-16;
            int step=totalW/targets.length;
            for(int i=0;i<targets.length;i++){
                final int target=targets[i];
                int bx=x+8+i*step;
                int bw=(i==targets.length-1?totalW-i*step:step-2);
                var nav=addRenderableWidget(ToolkitButton.nav(compactNames[i],button->go(target),bx,y+36,bw,18,highlightCategory&&page==target));
                nav.setTooltip(Tooltip.create(Component.literal(names[i])));
                navButtons.add(nav);
            }
            return;
        }
        boolean spacious=h>=350;
        int labelGap=spacious?10:8;
        int rowPitch=spacious?22:20;
        int curY=y+(spacious?72:68);
        int[] groupStarts={0,3,6};
        String[] groupTitles={"GAMEPLAY","ECONOMY","INTERFACE"};
        int groupIdx=0;
        for(int i=0;i<targets.length;i++){
            if(groupIdx<groupStarts.length&&i==groupStarts[groupIdx]){
                if(i>0)curY+=spacious?6:3;
                sidebarLabels.add(new SidebarLabel(groupTitles[groupIdx],curY));
                curY+=labelGap;
                groupIdx++;
            }
            final int target=targets[i];
            var nav=addRenderableWidget(ToolkitButton.nav(names[i],icons[i],button->go(target),x+10,curY,118,19,highlightCategory&&page==target));
            nav.setTooltip(Tooltip.create(Component.literal(names[i])));
            navButtons.add(nav);
            curY+=rowPitch;
        }
    }

    private void go(int next){
        if(next==page){
            statsProfileId=null;statsSessionId=null;boosterHistorySelectedId=-1;
        }
        if(next==5){
            layoutReturnPage=page==5?2:page;
            layoutResetConfirmUntil=0;
            selectedHudId=0;
        }
        page=next==0?2:next;
        openingPrices=page==PRICES_PAGE||page==HAUL_PAGE;
        scroll=0;dragging=0;draggingScrollbar=false;bindingTarget=0;confirmingHaulReset=false;
        hudResetConfirmUntil=0;boosterResetConfirmUntil=0;query="";
        rebuildWidgets();
    }

    private void initSearch(){
        int sx,sy,sw,editW,clearX,clearY,clearW,clearH;
        if(!layout.compact()){
            sx=layout.x()+10;sy=layout.y()+46;sw=118;
            editW=sw-40;clearW=16;clearH=15;
            clearX=sx+sw-18;clearY=sy+2;
        }else{
            sx=layout.bodyX();sy=layout.y()+58;sw=layout.bodyWidth();
            editW=sw-42;clearW=20;clearH=18;
            clearX=sx+sw-20;clearY=sy;
        }
        searchBox=addRenderableWidget(new EditBox(font,sx+18,sy+3,editW,13,Component.literal("Search all settings")));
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
        for(var btn:subTabButtons)removeWidget(btn);
        subTabButtons.clear();
        hasSubTabBar=false;
        for(var control:controls){
            if(getFocused()==control.widget())setFocused(null);
            removeWidget(control.widget());
        }
        controls.clear();statsItemTooltips.clear();labels.clear();dividers.clear();haulAmounts.clear();haulPanels.clear();sliderPanels.clear();settingFields.clear();contentHeight=0;
    }

    private void buildBody(){
        layout=ToolkitLayout.hub(width,height,appearance);
        topicOffset=0;
        if(!query.isBlank()){
            int bodyY=layout.y()+(layout.compact()?82:52);
            layout=new ToolkitLayout(layout.x(),layout.y(),layout.width(),layout.height(),layout.bodyX(),bodyY,layout.bodyWidth(),layout.footerY(),layout.compact());
            cachedHeaderTitle="Search settings";
            cachedHeaderDesc="Across all categories";
            buildSearchResults();
        }else{
            buildSubHeader();
            String topic=activeTopic();
            cachedHeaderTitle=page<PAGES.length?PAGES[page]:"";
            if(page==1&&"History".equals(topic)&&boosterHistorySelectedId>=0&&BoosterStatsManager.history().find(boosterHistorySelectedId)!=null){
                cachedHeaderDesc="Extra booster earnings · shop trades excluded";
            }else{
                cachedHeaderDesc=subTabs().stream().filter(t->t.id().equals(topic)).map(SubTab::summary).findFirst().orElse(page<DESCRIPTIONS.length?DESCRIPTIONS[page]:"");
            }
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
            case HAUL_PAGE->haul();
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
        openingPrices=page==PRICES_PAGE||page==HAUL_PAGE;
        if(page==1&&"History".equals(topic.section()))boosterHistorySelectedId=-1;
        if(page==13&&"Item stats".equals(topic.section())){statsProfileId=null;statsSessionId=null;}
        if((page==HAUL_PAGE||(page==PRICES_PAGE&&"Fish (/pw)".equals(topic.section())))&&ToolkitConfig.get().liveFishPrices){
            FishMarketPrices.INSTANCE.refresh(true);
        }
        if(page!=HAUL_PAGE)selectedTopics.put(page,topic.section());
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
            cfg.lightMode=!cfg.lightMode;cfg.save();rebuildWidgets();
        },x+w-66,y+(layout.compact()?6:10),cfg.lightMode));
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
        return addAction(text,top,offset,w,action,false);
    }
    private Button addAction(Supplier<String> text,int top,int offset,int w,Runnable action,boolean primary){
        String initial=text.get();
        Button b=addRenderableWidget(primary
            ?ToolkitButton.primaryAction(initial,unused->{action.run();persist();updateControls();},layout.bodyX()+offset,layout.bodyY()+top-scroll,w,20)
            :ToolkitButton.action(initial,unused->{action.run();persist();updateControls();},layout.bodyX()+offset,layout.bodyY()+top-scroll,w,20));
        controls.add(new Control(b,top,20));contentHeight=Math.max(contentHeight,top+20);
        final String[] last={initial};
        labels.add(new Label(()->{
            String next=text.get();
            if(!next.equals(last[0])){last[0]=next;b.setMessage(Component.literal(next));}
            return "";
        },top,0,1));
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
        top=settingTop(name,top,22);
        if(top<0)return;
        double normalized=setting/maximum;
        int cardOffset=searchTopic==null?offset:0;
        int cardWidth=searchTopic==null?fieldWidth:layout.bodyWidth();
        sliderPanels.add(new HaulPanel(ToolkitLayout.settingY(top),ToolkitLayout.settingY(top+20)-ToolkitLayout.settingY(top)));
        labels.add(new Label(()->name,top+6,ToolkitTheme.palette().text(),1,cardOffset+8));
        AbstractSliderButton slider=addRenderableWidget(new AbstractSliderButton(layout.bodyX()+cardOffset+cardWidth-148,layout.bodyY()+top-scroll,148,20,Component.literal(name),normalized){
            private int lastPct=-1;
            private String lastPctStr="";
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
                ToolkitTheme.fillRound(g,getX(),getY()+1,getWidth()-2,getHeight()-2,4,isHoveredOrFocused()?palette.hover():palette.recessed());
                ToolkitTheme.outlineRound(g,getX(),getY()+1,getWidth()-2,getHeight()-2,4,borderColor);
                int pct=(int)Math.round(value*maximum*100);
                if(pct!=lastPct){lastPct=pct;lastPctStr=pct+"%";}
                ToolkitTheme.text(g,font,lastPctStr,getRight()-8-ToolkitTheme.textWidth(font,lastPctStr),getY()+6,palette.accent());
                int end=getRight()-44,start=getX()+4,knob=start+(int)((end-start)*value),cy=getY()+10;
                ToolkitTheme.fillRound(g,start,cy-2,end-start,4,2,palette.track());
                if(knob>start)ToolkitTheme.fillRound(g,start,cy-2,knob-start,4,2,palette.accentTrack());
                ToolkitTheme.fillRound(g,knob-3,cy-4,6,8,3,palette.onAccent());
                ToolkitTheme.outlineRound(g,knob-3,cy-4,6,8,3,palette.accentTrack());
            }
        });slider.setMessage(Component.literal(name+": "+Math.round(setting*100)+"%"));controls.add(new Control(slider,top,20));contentHeight=Math.max(contentHeight,top+22);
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
        if(topic("Timers & alerts",0)){
            toggleCell("Money timer",16,0,()->toolkit.boosterHud,()->toolkit.boosterHud=!toolkit.boosterHud);
            toggleCell("XP timer",16,1,()->toolkit.xpBoosterHud,()->toolkit.xpBoosterHud=!toolkit.xpBoosterHud);
            if(searchTopic==null){
                addHaulPanel(40,34);
                addCardText(()->timerStatus(BoosterTimers.Type.MONEY),46,ToolkitTheme.palette().moneyText(),1,8);
                addCardText(()->timerStatus(BoosterTimers.Type.XP),59,ToolkitTheme.palette().xpText(),1,8);
            }
            toggle("5-second reminder","Soft highlight when a visible timer is ending.",80,()->toolkit.boosterReminder,()->toolkit.boosterReminder=!toolkit.boosterReminder);
            toggle("Show timer icons",112,()->toolkit.boosterShowIcons,()->toolkit.boosterShowIcons=!toolkit.boosterShowIcons);
            dropdown("Booster timer style",136,()->toolkit.boosterHudStyle.label,
                anchor->openDropdown(anchor,List.of(BoosterTimerHud.Style.values()),toolkit.boosterHudStyle,style->style.label,
                    style->toolkit.boosterHudStyle=style));
            int nextTop=164;
            if(searchTopic==null){
                int gap=6,half=(layout.bodyWidth()-gap)/2,rightW=layout.bodyWidth()-gap-half;
                BoosterTimerHud.Style[] modern={BoosterTimerHud.Style.CARD,BoosterTimerHud.Style.CLEAN,BoosterTimerHud.Style.COMPACT,BoosterTimerHud.Style.PILL};
                for(int i=0;i<modern.length;i++){
                    var st=modern[i];
                    int col=i%2,row=i/2;
                    addPreviewCard(st.label,st.description,()->toolkit.boosterHudStyle==st,()->{toolkit.boosterHudStyle=st;toolkit.save();},
                        (g,mc,sx,sy,sw,sh)->BoosterTimerHud.renderStylePreview(g,mc,st,sx,sy,sw,sh,toolkit.boosterShowIcons),
                        layout.bodyX()+(col==0?0:half+gap),nextTop+row*64,col==0?half:rightW,60,false);
                }
                var classic=BoosterTimerHud.Style.CLASSIC;
                addPreviewCard(classic.label,classic.description,()->toolkit.boosterHudStyle==classic,()->{toolkit.boosterHudStyle=classic;toolkit.save();},
                    (g,mc,sx,sy,sw,sh)->BoosterTimerHud.renderStylePreview(g,mc,classic,sx,sy,sw,sh,toolkit.boosterShowIcons),
                    layout.bodyX(),nextTop+128,layout.bodyWidth(),50,true);
                nextTop+=186;
            }
            if(details("Banners, flashes & previews",nextTop)){
                toggle("Money alert",nextTop+28,()->toolkit.moneyVisualAlert,()->toolkit.moneyVisualAlert=!toolkit.moneyVisualAlert);
                toggle("XP alert",nextTop+52,()->toolkit.xpVisualAlert,()->toolkit.xpVisualAlert=!toolkit.xpVisualAlert);
                toggle("Ending banner",nextTop+76,()->toolkit.boosterExpiringAlert,()->toolkit.boosterExpiringAlert=!toolkit.boosterExpiringAlert);
                toggle("Ending screen flash",nextTop+100,()->toolkit.expiringFlash,()->toolkit.expiringFlash=!toolkit.expiringFlash);
                pair(()->"Preview money",VisualAlertOverlay::previewMoneyAlert,()->"Preview XP",VisualAlertOverlay::previewXpAlert,nextTop+124);
                button("Preview ending",nextTop+148,VisualAlertOverlay::previewExpiringAlert);
            }
        }
        if(topic("Coconuts",0)){
            toggleCell("Coconut sound",16,0,()->toolkit.coconutSoundEnabled,()->toolkit.coconutSoundEnabled=!toolkit.coconutSoundEnabled);
            toggleCell("Coconut banner",16,1,()->toolkit.coconutVisualAlert,()->toolkit.coconutVisualAlert=!toolkit.coconutVisualAlert);
            toggle("Coconut screen flash",40,()->toolkit.coconutFlash,()->toolkit.coconutFlash=!toolkit.coconutFlash);
            dropdown("Coconut alert sound",64,()->toolkit.audioChoice(ToolkitAudio.Cue.COCONUT).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.COCONUT));
            thresholdField(88);
            hintFor("Minimum boost (%)",()->"0 = every money boost",108);
            pair(()->"Preview sound",CoconutNotifier::preview,()->"Preview coconut",VisualAlertOverlay::previewCoconutAlert,124);
        }
        if(topic("History",0)){
            boosterHistory();
        }
    }

    private void addCardText(Supplier<String> text,int top,int color,float scale,int offset){
        top-=topicOffset;
        labels.add(new Label(text,top,color,scale,offset));
        contentHeight=Math.max(contentHeight,top+(int)(10*scale));
    }

    private void boosterHistory(){
        var history=BoosterStatsManager.history();
        lastBoosterRev=history.revision();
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
            addHaulPanel(14,34);
            addCardText(()->"Latest bonus: "+(last==null?"--":"+"+BoosterStatsManager.formatMoney(last.bonus)+(last.percentage>0?" ("+last.source+" · +"+last.percentage+"%)":"")),20,palette.accent(),1,8);
            addCardText(()->"Session bonus: +"+BoosterStatsManager.formatMoney(BoosterStatsManager.getSessionBonusEarned())+" · Coconut boosts: "+procs+"/"+total,33,palette.text(),1,8);
        }
        var money=ModConfig.getInstance();
        setting("Filter",54,()->money.isHistoryMoneyOnly()?"Money boosts only":"All consumables",()->{
            money.toggleHistoryFilter();
            boosterHistorySelectedId=-1;
            statsRefresh();
        });
        int half=(layout.bodyWidth()-8)/2;
        int resetTop=settingTop("Reset totals",78,20);
        if(resetTop>=0){
            addAction(()->System.currentTimeMillis()<boosterResetConfirmUntil?"Confirm reset":"Reset totals",resetTop,0,searchTopic==null?half:layout.bodyWidth(),()->{
                long now=System.currentTimeMillis();
                if(now<boosterResetConfirmUntil){
                    BoosterStatsManager.resetStats();
                    boosterResetConfirmUntil=0;
                    boosterHistorySelectedId=-1;
                    statsRefresh();
                }else{
                    boosterResetConfirmUntil=now+3000L;
                }
            });
        }
        int rateTop=settingTop("Rate tests",78,20);
        if(rateTop>=0){
            addAction(()->"Rate tests",rateTop,searchTopic==null?half+8:0,searchTopic==null?layout.bodyWidth()-8-half:layout.bodyWidth(),()->{selectedTopics.put(13,"Rate tests");go(13);});
        }
        if(searchTopic!=null)return;
        var list=history.newestFirst(money.isHistoryMoneyOnly());
        int top=104;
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
        if(topic("Crops & HUDs",0)){
            toggle("Clear Harvest textures","Dim immature crops to spot ready plants.",16,ClearHarvest::isEnabled,()->ClearHarvest.toggle(Minecraft.getInstance()));
            toggle("Crop earnings HUD",48,()->toolkit.cropEarningsHud,()->toolkit.cropEarningsHud=!toolkit.cropEarningsHud);
            toggle("Harvest per hour HUD",72,()->toolkit.cropHarvestHud,()->toolkit.cropHarvestHud=!toolkit.cropHarvestHud);
            toggle("Include boosters in crop average",96,money::includesBoostersInAverage,money::toggleAverageBoosters);
            if(searchTopic==null){
                addHaulPanel(120,22);
                addCardText(CropHarvestTracker::averageLabel,127,ToolkitTheme.palette().accent(),1,8);
            }
            link("Edit prices",148,PRICES_PAGE,"Farming & GC");
            button("Compare income: Rate tests",174,()->{toolkit.rateTestXp=false;selectedTopics.put(13,"Rate tests");go(13);});
        }
        if(topic("Shards & Realm",0)){
            toggle("Include gold shards in income","Silent farming drops need a held hoe.",16,()->toolkit.includeGoldShards,()->toolkit.includeGoldShards=!toolkit.includeGoldShards);
            toggle("Include Vote Keys in earnings HUD",48,()->toolkit.includeVoteKeys,()->toolkit.includeVoteKeys=!toolkit.includeVoteKeys);
            toggle("Include Realm crop payments","Add harvest rate to earnings only in Realm.",72,()->toolkit.realmCropIncome,()->toolkit.realmCropIncome=!toolkit.realmCropIncome);
            if(searchTopic==null){
                addHaulPanel(98,34);
                addCardText(GoldShardTracker::label,104,ToolkitTheme.palette().accent(),1,8);
                addCardText(CropHarvestTracker::realmIncomeLabel,117,ToolkitTheme.palette().text(),1,8);
            }
            link("Edit farming prices",138,PRICES_PAGE,"Farming & GC");
        }
    }

    private void fishing(){
        var fishing=ToolkitMod.FISHING;var fishCfg=fishing.settings();var toolkit=ToolkitConfig.get();
        if(topic("Regular",0)){
            toggle("Fishing earnings HUD",16,()->toolkit.fishEarningsHud,()->toolkit.fishEarningsHud=!toolkit.fishEarningsHud);
            setting("Earnings window",40,()->fishCfg.earningsWindow==60?"60 seconds":"5 minutes",()->fishCfg.earningsWindow=fishCfg.earningsWindow==60?300:60);
            if(searchTopic==null){
                addHaulPanel(64,22);
                addCardText(()->fishCfg.hasPrices()?ToolkitMod.fishingLabel():"Set fish prices to estimate earnings.",71,ToolkitTheme.palette().text(),1,8);
            }
            biteSoundDropdown("Bite sound",92);
            slider("Bite sound volume",116,fishCfg.biteSoundVolume,FishingConfig.MAX_BITE_SOUND_VOLUME,v->fishCfg.biteSoundVolume=(float)v);
            button("Preview bite sound",142,fishing::previewBite);
            toggle("Depleted area",168,()->fishCfg.warningEnabled,()->{fishCfg.warningEnabled=!fishCfg.warningEnabled;fishing.warningChanged();});
            dropdown("Depleted alert sound",192,()->toolkit.audioChoice(ToolkitAudio.Cue.DEPLETED).label,anchor->openAudioSamples(anchor,ToolkitAudio.Cue.DEPLETED));
            slider("Fishing alert volume",216,fishCfg.volume,3,v->fishCfg.volume=(float)v);
            button("Preview depleted warning",242,fishing::previewWarning);
            link("Edit fish prices",268,PRICES_PAGE,"Fish (/pw)");
        }
        if(topic("Void Rod",0)){
            buildVoidRodSettings(16);
        }
        if(topic("Oni Rod",0)){
            buildOniRodSettings(16);
        }
    }

    private void stats(){
        if(topic("Item stats",0)){
            statsItems();
        }
        if(topic("Rate tests",0)){
            rateTests();
        }
        if(topic("XP & Mining",0)){
            var toolkit=ToolkitConfig.get();
            toggle("XP per hour HUD","Appears while you collect XP.",16,()->toolkit.xpEarningsHud,()->toolkit.xpEarningsHud=!toolkit.xpEarningsHud);
            toggle("Include XP boosters",48,()->toolkit.xpIncludesBoosters,()->toolkit.xpIncludesBoosters=!toolkit.xpIncludesBoosters);
            if(searchTopic==null){
                addHaulPanel(74,22);
                addCardText(XpTracker::averageLabel,81,ToolkitTheme.palette().xpText(),1,8);
            }
            button("Measure XP: Rate tests",104,()->{toolkit.rateTestXp=true;openTopic("Rate tests");});
        }
    }

    private void rateTests(){
        var cfg=ToolkitConfig.get();
        boolean xp=RateTracker.isXpSelected();
        boolean busy=RateTracker.isPreparing()||RateTracker.isRunning();
        rateTestWasActive=busy||RateTracker.isSettling();
        int half=(layout.bodyWidth()-8)/2;
        int moneyTop=settingTop("Money",16,20);
        if(moneyTop>=0){
            var b=addRenderableWidget(ToolkitButton.pill("Money",unused->{cfg.rateTestXp=false;cfg.save();statsRefresh();},layout.bodyX(),layout.bodyY(),searchTopic==null?half:layout.bodyWidth(),20,!xp));
            controls.add(new Control(b,moneyTop,20));contentHeight=Math.max(contentHeight,moneyTop+20);
        }
        int xpTop=settingTop("Minecraft XP",16,20);
        if(xpTop>=0){
            var b=addRenderableWidget(ToolkitButton.pill("Minecraft XP",unused->{cfg.rateTestXp=true;cfg.save();statsRefresh();},layout.bodyX()+(searchTopic==null?half+8:0),layout.bodyY(),searchTopic==null?layout.bodyWidth()-8-half:layout.bodyWidth(),20,xp));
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
            boolean boosted=cfg.xpIncludesBoosters;
            String rateLabel=xp?(boosted?"XP rate / hour":"Base XP / hour"):(cfg.includeGoldShards?"Base + shards / hour":"Base rate / hour");
            String gainedLabel=xp?(boosted?"XP gained":"Base XP gained"):(cfg.includeGoldShards?"Base + shard value":"Base earned");
            String gainedVal=xp?XpTracker.format(RateTracker.getXpEarned(boosted)):BoosterStatsManager.formatMoney(RateTracker.getBaseEarned());
            String thirdLabel=xp?"XP booster bonus":"Shop trades excluded";
            String thirdVal=xp?XpTracker.format(RateTracker.getXpEarned(true)-RateTracker.getXpEarned(false)):String.valueOf(RateTracker.getExcludedTransactions());
            addHaulPanel(nextTop,68);
            addCardText(()->status,nextTop+6,palette.muted(),1,8);
            addCardText(()->rateLabel+": "+RateTracker.formatDisplayedRate(),nextTop+19,palette.accent(),1,8);
            addCardText(()->gainedLabel+": "+gainedVal,nextTop+32,palette.text(),1,8);
            addCardText(()->thirdLabel+": "+thirdVal,nextTop+45,palette.muted(),1,8);
            hint(xp?"XP bar points; losses are ignored.":(RateTracker.isMoneyEstimated()?"~ Rounded balance; ":"Base rate; ")+RateTracker.getShardsEarned()+" shards ("+(cfg.includeGoldShards?"included":"excluded")+").",nextTop+72);
            nextTop+=86;
        }
        int startTop=settingTop("Start test",nextTop,20);
        if(startTop>=0){
            var startBtn=addAction(()->RateTracker.isPreparing()?"Cancel countdown":busy?"Stop test":"Start test",startTop,0,layout.bodyWidth(),()->{
                if(RateTracker.isRunning()||RateTracker.isPreparing()){
                    RateTracker.stop();
                    statsRefresh();
                }else{
                    RateTracker.startCountdown();
                    cfg.save();
                    Minecraft.getInstance().setScreenAndShow(null);
                }
            },true);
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
            String active=activeTopic();
            boolean showingRate=page==13&&"Rate tests".equals(active);
            boolean activeRate=showingRate&&(RateTracker.isPreparing()||RateTracker.isRunning()||RateTracker.isSettling());
            boolean rateEnded=showingRate&&rateTestWasActive&&!activeRate;
            long itemRev=ItemStatsTracker.history().revision();
            boolean activeItem=page==13&&"Item stats".equals(active)&&(itemRev!=lastItemStatsRev||!ItemStatsTracker.history().activeSessions().isEmpty());
            long boostRev=BoosterStatsManager.history().revision();
            boolean activeBoost=page==1&&"History".equals(active)&&(boostRev!=lastBoosterRev||BoosterStatsManager.history().activeId()>=0);
            long interval=activeRate?500:1000;
            if(rateEnded||((activeRate||activeItem||activeBoost)&&now-statsUpdated>=interval)){
                statsUpdated=now;
                lastItemStatsRev=itemRev;
                lastBoosterRev=boostRev;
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
                selectedTopics.put(13,"Item stats");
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
        lastItemStatsRev=ItemStatsTracker.history().revision();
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
        if(!topic("Current Haul",0))return;
        if(searchTopic!=null){
            var config=ToolkitConfig.get();
            button("Open Current Haul",16,()->go(HAUL_PAGE));
            if(searchSettings.contains("Sell bonuses")){
                button("Sell bonuses",40,()->{
                    expandedDetails.add(HAUL_PAGE+"/Current Haul/Sell bonuses");
                    go(HAUL_PAGE);
                });
            }
            toggle("Show overlay icons",64,()->config.haulOverlayShowIcons,()->config.haulOverlayShowIcons=!config.haulOverlayShowIcons);
            dropdown("Chest overlay style",88,()->config.haulOverlayStyle.label,
                anchor->openDropdown(anchor,List.of(ChestHaul.Style.values()),config.haulOverlayStyle,style->style.label,
                    style->config.haulOverlayStyle=style));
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
        button(()->"Edit fish prices",top,pricesX,pricesWidth,()->{selectedTopics.put(PRICES_PAGE,"Fish (/sell)");go(PRICES_PAGE);});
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
        if(details("Overlay style",top)){
            top+=26;
            toggle("Show overlay icons",top,()->config.haulOverlayShowIcons,()->config.haulOverlayShowIcons=!config.haulOverlayShowIcons);
            top+=24;
            dropdown("Chest overlay style",top,()->config.haulOverlayStyle.label,
                anchor->openDropdown(anchor,List.of(ChestHaul.Style.values()),config.haulOverlayStyle,style->style.label,
                    style->config.haulOverlayStyle=style));
            top+=28;
            if(searchTopic==null){
                int gap=6,half=(layout.bodyWidth()-gap)/2,rightW=layout.bodyWidth()-gap-half;
                ChestHaul.Style[] modern={ChestHaul.Style.CARD,ChestHaul.Style.CLEAN,ChestHaul.Style.STRIPS,ChestHaul.Style.THEMED};
                for(int i=0;i<modern.length;i++){
                    var st=modern[i];
                    int col=i%2,row=i/2;
                    addPreviewCard(st.label,st.description,()->config.haulOverlayStyle==st,()->{config.haulOverlayStyle=st;config.save();},
                        (g,mc,sx,sy,sw,sh)->ChestHaul.renderStylePreview(g,mc,st,sx,sy,sw,sh,config.haulOverlayShowIcons),
                        layout.bodyX()+(col==0?0:half+gap),top+row*72,col==0?half:rightW,68,false);
                }
                var classic=ChestHaul.Style.CLASSIC;
                addPreviewCard(classic.label,classic.description,()->config.haulOverlayStyle==classic,()->{config.haulOverlayStyle=classic;config.save();},
                    (g,mc,sx,sy,sw,sh)->ChestHaul.renderStylePreview(g,mc,classic,sx,sy,sw,sh,config.haulOverlayShowIcons),
                    layout.bodyX(),top+144,layout.bodyWidth(),56,true);
                top+=206;
            }
        }else top+=26;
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
            ToolkitTheme.card(g,left,y,width,card.height(),6,colors.surface(),colors.border());
        }
        for(var card:sliderPanels){
            int offset=card.top()-scroll;
            if(offset>=layout.viewport()||offset+card.height()<=0)continue;
            int y=layout.bodyY()+offset;
            ToolkitTheme.card(g,left,y,width,card.height(),6,colors.surface(),colors.border());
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
        link("Edit fish prices",next+48,PRICES_PAGE,"Fish (/pw)");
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
        if(topic("All HUDs",0)){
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
        if(topic("Earnings",0)){
            toggle("Show stat icons",16,()->cfg.earningsShowIcons,()->cfg.earningsShowIcons=!cfg.earningsShowIcons);
            dropdown("Earnings HUD style",40,()->cfg.earningsHudStyle.label,
                anchor->openDropdown(anchor,List.of(EarningsHud.Style.values()),cfg.earningsHudStyle,style->style.label,
                    style->cfg.earningsHudStyle=style));
            int nextTop=68;
            if(searchTopic==null){
                int gap=6;
                int half=(layout.bodyWidth()-gap)/2;
                int rightW=layout.bodyWidth()-gap-half;
                EarningsHud.Style[] modernStyles={
                    EarningsHud.Style.CLEAN,EarningsHud.Style.PANEL,
                    EarningsHud.Style.COMPACT,EarningsHud.Style.HORIZONTAL
                };
                for(int i=0;i<modernStyles.length;i++){
                    int col=i%2,row=i/2;
                    int cardTop=nextTop+row*64;
                    int cardX=layout.bodyX()+(col==0?0:half+gap);
                    int cardW=col==0?half:rightW;
                    var previewBtn=addRenderableWidget(new EarningsStylePreviewButton(modernStyles[i],cardX,layout.bodyY(),cardW,60,false));
                    int rel=cardTop-topicOffset;
                    controls.add(new Control(previewBtn,rel,60));
                    contentHeight=Math.max(contentHeight,rel+60);
                }
                int classicTop=nextTop+128;
                var classicBtn=addRenderableWidget(new EarningsStylePreviewButton(EarningsHud.Style.CLASSIC,layout.bodyX(),layout.bodyY(),layout.bodyWidth(),50,true));
                int classicRel=classicTop-topicOffset;
                controls.add(new Control(classicBtn,classicRel,50));
                contentHeight=Math.max(contentHeight,classicRel+50);
                nextTop=classicTop+58;
            }
            dropdown("Earnings HUD size",nextTop,()->cfg.earningsHudSize+"%",
                anchor->openDropdown(anchor,EarningsHud.SIZES,cfg.earningsHudSize,size->size+"%",size->cfg.earningsHudSize=size));
            button("Move earnings HUD",nextTop+24,()->{go(5);selectedHudId=2;});
            toggleCell("Crop earnings",nextTop+56,0,()->cfg.cropEarningsHud,()->cfg.cropEarningsHud=!cfg.cropEarningsHud);
            toggleCell("Fishing earnings",nextTop+56,1,()->cfg.fishEarningsHud,()->cfg.fishEarningsHud=!cfg.fishEarningsHud);
            toggleCell("XP per hour",nextTop+80,0,()->cfg.xpEarningsHud,()->cfg.xpEarningsHud=!cfg.xpEarningsHud);
            toggleCell("Harvest / hour",nextTop+80,1,()->cfg.cropHarvestHud,()->cfg.cropHarvestHud=!cfg.cropHarvestHud);
        }
        if(topic("Bone Leggings",0)){
            buildBoneLeggingsSettings(16);
        }
        if(topic("Cooldowns",0)){
            toggle("Show rune cooldowns",16,()->cfg.runeCooldownHudVisible,()->cfg.runeCooldownHudVisible=!cfg.runeCooldownHudVisible);
            toggle("Show tool icons",40,()->cfg.runeCooldownShowIcons,()->cfg.runeCooldownShowIcons=!cfg.runeCooldownShowIcons);
            dropdown("Rune cooldown display",64,()->cfg.runeCooldownHudStyle.label,
                anchor->openDropdown(anchor,List.of(RuneCooldownHud.Style.values()),cfg.runeCooldownHudStyle,style->style.label,
                    style->cfg.runeCooldownHudStyle=style));
            int nextTop=92;
            if(searchTopic==null){
                int gap=6;
                int half=(layout.bodyWidth()-gap)/2;
                int rightW=layout.bodyWidth()-gap-half;
                RuneCooldownHud.Style[] customStyles={
                    RuneCooldownHud.Style.PANEL,RuneCooldownHud.Style.INLINE,
                    RuneCooldownHud.Style.COMPACT,RuneCooldownHud.Style.DETAILED,
                    RuneCooldownHud.Style.BADGES,RuneCooldownHud.Style.MINIMAL
                };
                for(int i=0;i<customStyles.length;i++){
                    int col=i%2,row=i/2;
                    int cardTop=nextTop+row*56;
                    int cardX=layout.bodyX()+(col==0?0:half+gap);
                    int cardW=col==0?half:rightW;
                    var previewBtn=addRenderableWidget(new RuneStylePreviewButton(customStyles[i],cardX,layout.bodyY(),cardW,64,false));
                    int rel=cardTop-topicOffset;
                    controls.add(new Control(previewBtn,rel,64));
                    contentHeight=Math.max(contentHeight,rel+52);
                }
                int serverTop=nextTop+168;
                var serverBtn=addRenderableWidget(new RuneStylePreviewButton(RuneCooldownHud.Style.SERVER,layout.bodyX(),layout.bodyY(),layout.bodyWidth(),50,true));
                int serverRel=serverTop-topicOffset;
                controls.add(new Control(serverBtn,serverRel,50));
                contentHeight=Math.max(contentHeight,serverRel+42);
                nextTop=serverTop+46;
            }
            dropdown("Rune cooldown size",nextTop,()->cfg.runeCooldownHudSize+"%",
                anchor->openDropdown(anchor,RuneCooldownHud.SIZES,cfg.runeCooldownHudSize,size->size+"%",size->{
                    cfg.runeCooldownHudSize=size;
                    if(!cfg.runeCooldownHudStyle.isCustom())cfg.runeCooldownHudStyle=RuneCooldownHud.Style.COMPACT;
                }));
            button("Move rune cooldowns",nextTop+24,()->{go(5);selectedHudId=RUNE_HUD_ID;});
            toggle("Soulmate","Play a sound when the ability is ready again.",nextTop+56,
                ()->cfg.soulmateCooldownSound,()->cfg.soulmateCooldownSound=!cfg.soulmateCooldownSound);
            toggle("Shuffle Deck",nextTop+88,()->cfg.shuffleDeckCooldownSound,()->cfg.shuffleDeckCooldownSound=!cfg.shuffleDeckCooldownSound);
            toggle("Other seasonal abilities",nextTop+112,()->cfg.otherSeasonalCooldownSounds,()->cfg.otherSeasonalCooldownSounds=!cfg.otherSeasonalCooldownSounds);
            var cue=ToolkitAudio.Cue.SEASONAL_COOLDOWN;
            dropdown("Cooldown sound",nextTop+144,()->cfg.audioChoice(cue).label,anchor->openAudioSamples(anchor,cue));
            button("Preview cooldown sound",nextTop+168,()->ToolkitAudio.preview(cue));
        }
        if(topic("Treasure",0)){
            toggle("Treasure chest timer","Open the treasure menu to sync the countdown.",16,()->cfg.treasureChestHud,()->cfg.treasureChestHud=!cfg.treasureChestHud);
            toggle("Only show last 30 seconds",48,()->cfg.treasureLastThirtySeconds,()->cfg.treasureLastThirtySeconds=!cfg.treasureLastThirtySeconds);
            toggle("Show discovered chests",72,()->cfg.treasureShowChests,()->cfg.treasureShowChests=!cfg.treasureShowChests);
            toggle("Reward pool estimates",96,()->cfg.treasureInferOpens,()->cfg.treasureInferOpens=!cfg.treasureInferOpens);
            toggle("Show treasure icons",124,()->cfg.treasureShowIcons,()->cfg.treasureShowIcons=!cfg.treasureShowIcons);
            dropdown("Treasure HUD style",148,()->cfg.treasureHudStyle.label,
                anchor->openDropdown(anchor,List.of(TreasureChestTracker.Style.values()),cfg.treasureHudStyle,style->style.label,
                    style->cfg.treasureHudStyle=style));
            int next=176;
            if(searchTopic==null){
                int gap=6,half=(layout.bodyWidth()-gap)/2,rightW=layout.bodyWidth()-gap-half;
                TreasureChestTracker.Style[] modern={TreasureChestTracker.Style.CARD,TreasureChestTracker.Style.CLEAN,TreasureChestTracker.Style.COMPACT,TreasureChestTracker.Style.MINIMAL};
                for(int i=0;i<modern.length;i++){
                    var st=modern[i];
                    int col=i%2,row=i/2;
                    addPreviewCard(st.label,st.description,()->cfg.treasureHudStyle==st,()->{cfg.treasureHudStyle=st;cfg.save();},
                        (g,mc,sx,sy,sw,sh)->TreasureChestTracker.renderStylePreview(g,mc,st,sx,sy,sw,sh,cfg.treasureShowIcons),
                        layout.bodyX()+(col==0?0:half+gap),next+row*64,col==0?half:rightW,60,false);
                }
                var classic=TreasureChestTracker.Style.CLASSIC;
                addPreviewCard(classic.label,classic.description,()->cfg.treasureHudStyle==classic,()->{cfg.treasureHudStyle=classic;cfg.save();},
                    (g,mc,sx,sy,sw,sh)->TreasureChestTracker.renderStylePreview(g,mc,classic,sx,sy,sw,sh,cfg.treasureShowIcons),
                    layout.bodyX(),next+128,layout.bodyWidth(),50,true);
                next+=186;
            }
            if(details("Appearance & timing",next)){
                toggle("Treasure background",next+28,()->cfg.treasureBackground,()->cfg.treasureBackground=!cfg.treasureBackground);
                setting("Chest details duration",next+52,()->cfg.treasureDetailsSeconds+"s",()->cfg.treasureDetailsSeconds=cfg.treasureDetailsSeconds>=300?30:cfg.treasureDetailsSeconds+30);
                setting("Treasure HUD scale",next+76,()->Math.round(cfg.treasureScale*100)+"%",()->cfg.treasureScale=cfg.treasureScale>=1.5?.6:Math.min(1.5,Math.round((cfg.treasureScale+.1)*10)/10.0));
                next+=104;
            }else next+=28;
            if(details("How tracking works",next)){
                label("Later two-hour cycles are marked as estimates.",next+28);
                label("0–1 opens: zero confirmed, one possible.",next+44);
                label("Unassigned rewards may belong to unseen chests.",next+60);
                label("Discoveries and rewards are tracked while online.",next+76);
            }
        }
        if(topic("Voice",0)){
            toggle("Voice & music status","Shows source switches, mute state and input warnings.",16,()->cfg.voiceMusicHud,()->cfg.voiceMusicHud=!cfg.voiceMusicHud);
            if(searchTopic==null){
                addHaulPanel(52,66);
                addCardText(()->"Use Sonar Stream as the voice microphone for music.",58,ToolkitTheme.palette().text(),1,8);
                addCardText(()->"Voice-chat mute stops every source in the mix.",72,ToolkitTheme.palette().muted(),1,8);
                addCardText(()->"Sonar source switches select music, mic or both.",86,ToolkitTheme.palette().muted(),1,8);
                addCardText(()->"Status shows routing; it does not confirm delivery.",100,ToolkitTheme.palette().muted(),1,8);
            }
            button("Edit HUD positions",126,()->go(5));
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
            if(searchTopic==null){
                addHaulPanel(140,34);
                addCardText(()->"Hold Tab over an item to pin its tooltip · Ctrl+C copies.",146,ToolkitTheme.palette().text(),1,8);
                addCardText(()->"Hold Shift with Ctrl+C to copy plain text.",159,ToolkitTheme.palette().muted(),1,8);
            }
        }
        if(topic("Display & AFK",0)){
            toggle("Fullbright","Full brightness across caves and dimensions.",16,()->cfg.fullBright,()->cfg.fullBright=!cfg.fullBright);
            toggle("Potion icons",48,()->cfg.showStatusEffects,()->cfg.showStatusEffects=!cfg.showStatusEffects);
            button("Turn blackout on",74,()->{persist();BlackoutManager.setActive(true);onClose();});
            slider("Opacity",100,cfg.blackoutOpacity,1,v->cfg.blackoutOpacity=v);
            toggle("Wake hint",126,()->cfg.blackoutHint,()->cfg.blackoutHint=!cfg.blackoutHint);
            toggle("Overlay chat",150,()->cfg.blackoutChatOverlay,()->cfg.blackoutChatOverlay=!cfg.blackoutChatOverlay);
            link("Keyboard shortcuts",178,6,"Keybinds");
            label("Dim the game while keeping audio active.",206);
            if(searchTopic!=null){
                toggle("Light mode",228,()->cfg.lightMode,()->{cfg.lightMode=!cfg.lightMode;cfg.save();rebuildWidgets();});
            }
        }
        if(topic("Chat & tooltips",0)){
            toggle("Chat selection","Drag to select · Ctrl+C / Cmd+C to copy",16,()->cfg.chatEnabled,()->cfg.chatEnabled=!cfg.chatEnabled);
            toggle("Select word","Double-click selects a word; triple-click selects a line.",48,()->cfg.wordSelect,()->cfg.wordSelect=!cfg.wordSelect);
            int next=112;
            if(details("Chat appearance",84)){
                setting("Highlight color",112,cfg::highlightName,cfg::cycleHighlight);
                slider("Highlight strength",136,(cfg.highlightOpacity-.1)/.7,1,v->cfg.highlightOpacity=.1+v*.7);
                slider("Chat size",162,options.chatScale().get(),1,v->{options.chatScale().set(Math.max(.1,v));options.save();});
                slider("Chat width",188,options.chatWidth().get(),1,v->{options.chatWidth().set(v);options.save();});
                slider("Chat opacity",214,options.chatOpacity().get(),1,v->{options.chatOpacity().set(v);options.save();});
                next=244;
            }
            label("Hold Tab over an item to pin its tooltip and copy with Ctrl+C.",next);
        }
        if(topic("Sounds",0)){
            toggle("Sale alert",16,()->cfg.ahSoundEnabled,()->cfg.ahSoundEnabled=!cfg.ahSoundEnabled);
            var cue=ToolkitAudio.Cue.AUCTION;
            dropdown("Auction sound",40,()->cfg.audioChoice(cue).label,anchor->openAudioSamples(anchor,cue));
            slider("Volume",64,cfg.ahSoundVolume,1,v->cfg.ahSoundVolume=v);
            button("Preview sale sound",90,AhSaleNotifier::playPreviewSound);
            int next=150;
            if(details("Extra volume boost",122)){
                slider("Sound amplification",150,cfg.ahSoundGain,3,v->cfg.ahSoundGain=v);
                next=182;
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
        if(topic("Updates",0)){
            dropdown("Auto-join",16,()->{
                var current=StartupJoin.Destination.fromAddress(cfg.startupServer);
                return current==null?"Custom server":current.label;
            },anchor->openDropdown(anchor,List.of(StartupJoin.Destination.values()),
                StartupJoin.Destination.fromAddress(cfg.startupServer),
                choice->choice.label,choice->cfg.startupServer=choice.address));
            toggle("Auto-download resource pack","Accept packs when auto-joining Complex.",44,
                ()->cfg.startupServerPacks,()->cfg.startupServerPacks=!cfg.startupServerPacks);
            hintFor("Auto-download resource pack",()->"Applies the next time Minecraft starts.",78);
            if(searchTopic==null){
                addHaulPanel(94,34);
                addCardText(()->"Mod version: v"+UpdateManager.getCurrentVersion(),100,ToolkitTheme.palette().text(),1,8);
                addCardText(ToolkitScreen::updateStatusText,113,ToolkitTheme.palette().muted(),1,8);
            }
            int checkTop=settingTop("Check for updates",134,20);
            if(checkTop>=0){
                boolean accentBtn=UpdateManager.isUpdateAvailable();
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
                },accentBtn);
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
        if(topic("Farming & GC",0)){
            int gcTop=settingTop("1 GC in IGM",16,24);
            if(gcTop>=0)priceField("1 GC in IGM",gcTop,()->CompactMoney.price(prices.cashPerGc()),prices::setCashPerGc,true);
            label("Amounts accept K, M and B. Enter 0 to clear an item price.",40);
            priceRow("Realm crops",PriceSettings.Item.REALM_CROPS,58,()->config.realmMoneyPerMillionCrops,v->config.realmMoneyPerMillionCrops=v);
            priceRow("Gold shard",PriceSettings.Item.GOLD_SHARD,84,()->config.goldShardPrice,v->config.goldShardPrice=v);
            priceRow("Vote Key",PriceSettings.Item.VOTE_KEY,110,()->config.voteKeyPrice,v->config.voteKeyPrice=v);
        }
        if(topic("Fish (/pw)",0)){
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
        if(topic("Fish (/sell)",0)){
            toggle("Use current shop prices",16,()->config.useLiveShopPrices,()->{
                config.useLiveShopPrices=!config.useLiveShopPrices;
                clearBody();buildBody();
            });
            toggle("Daily fish price refresh","Updates while idle with the shop hidden.",42,
                ()->config.dailyFishShopRefresh,()->config.dailyFishShopRefresh=!config.dailyFishShopRefresh);
            int shopTop=settingTop("Open Fish Shop",74,20);
            if(shopTop>=0){
                var shop=addAction(()->"Open Fish Shop",shopTop,0,layout.bodyWidth()/2,
                    ()->ShopFishTracker.openList(Minecraft.getInstance()));
                shop.active=ShopFishTracker.available(Minecraft.getInstance());
                shop.setTooltip(Tooltip.create(Component.literal(shop.active
                    ? "Open /shop 5 and read all fish prices"
                    : "Join Complex Skyblock to open /shop 5")));
            }
            shopFishPriceRow("Raw cod /sell",ShopFishPrices.COD,102);
            shopFishPriceRow("Raw salmon /sell",ShopFishPrices.SALMON,132);
            shopFishPriceRow("Pufferfish /sell",ShopFishPrices.PUFFERFISH,162);
            shopFishPriceRow("Tropical fish /sell",ShopFishPrices.TROPICAL_FISH,192);
            shopFishPriceRow("Cooked cod /sell",ShopFishPrices.COOKED_COD,222);
            shopFishPriceRow("Cooked salmon /sell",ShopFishPrices.COOKED_SALMON,252);
        }
        if(topic("Shared",0))sharedPriceControls();
    }

    private void shopFishPriceRow(String name,ShopFishPrices fish,int top){
        top=settingTop(name,top,30);
        if(top<0)return;
        var config=ToolkitConfig.get();
        var field=priceField(name,top,()->CompactMoney.plain(config.shopFishPrice(fish.item)),
            amount->config.setShopFishPrice(fish.item,amount),false,()->config.clearShopFishPrice(fish));
        field.setTooltip(Tooltip.create(Component.literal("IGM per fish. Edits are shared. Clear the field to use the automatic price.")));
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
        return priceField(name,top,read,write,gcRate,null);
    }

    private EditBox priceField(String name,int top,Supplier<String> read,DoubleConsumer write,boolean gcRate,Runnable clear){
        labels.add(new Label(()->name,top+5,ToolkitTheme.palette().text(),1,6));
        int maxLength=32;
        EditBox field=addRenderableWidget(new EditBox(font,layout.bodyX()+layout.bodyWidth()-71,layout.bodyY(),65,14,Component.literal(name)){
            @Override public void setFocused(boolean focused){
                boolean lostFocus=isFocused()&&!focused;
                super.setFocused(focused);
                if(lostFocus&&(Double.isFinite(FishingEarnings.price(getValue()))||clear!=null&&getValue().isBlank())){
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
            if(clear!=null&&input.isBlank()){
                clear.run();
                field.setTextColor(ToolkitTheme.palette().text());
                return;
            }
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
        cfg.setEarningsHudOrder(EarningsHudStack.DEFAULT_ORDER);
        cfg.fishHudX=12;cfg.fishHudY=58;cfg.xpHudX=12;cfg.xpHudY=74;cfg.cropHarvestHudX=12;cfg.cropHarvestHudY=90;
        cfg.boneLeggingsHudX=-1;cfg.boneLeggingsHudY=12;cfg.treasureHudX=-1;cfg.treasureHudY=48;cfg.voiceHudX=12;cfg.voiceHudY=110;
        RuneCooldownHud.resetPosition(cfg);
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
        int x=layout.x(),y=layout.y(),w=layout.width(),h=layout.height();
        int radius=appearance.radius();
        var p=ToolkitTheme.palette();
        g.fill(0,0,width,height,p.scrim());
        ToolkitTheme.shadow(g,x,y,w,h,radius);
        ToolkitTheme.rounded(g,x-1,y-1,w+2,h+2,radius+1,p.border());
        ToolkitTheme.rounded(g,x,y,w,h,radius,p.panel());
        ToolkitTheme.brandHeader(g,x,y,w,layout.compact());
        if(!layout.compact()){
            ToolkitTheme.rounded(g,x,y,138,h,radius,p.sidebar());g.fill(x+128,y,x+138,y+h,p.sidebar());
            ToolkitTheme.brandFrame(g,x,y,w,h,false);
            g.blit(LOGO,x+10,y+8,x+40,y+38,0f,1f,0f,1f);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(appearance.title()),84),x+45,y+12,p.text());
            ToolkitTheme.text(g,font,"v"+UpdateManager.getCurrentVersion(),x+45,y+24,p.muted());
            for(var sl:sidebarLabels){
                ToolkitTheme.text(g,font,sl.text(),x+14,sl.y(),p.muted(),ToolkitTheme.MENU_HELP_SCALE);
            }
            g.text(font,cachedHeaderTitle,layout.bodyX(),y+14,p.text(),false);
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(cachedHeaderDesc),layout.bodyWidth()-104),layout.bodyX(),y+30,p.muted());
            if(!hasSubTabBar&&topicBack==null){
                g.fill(layout.bodyX(),y+44,layout.bodyX()+layout.bodyWidth(),y+45,p.divider());
            }
            g.fill(layout.bodyX(),layout.footerY()-6,layout.bodyX()+layout.bodyWidth(),layout.footerY()-5,p.divider());
            int sx=x+10,sy=y+46,sw=118;
            ToolkitTheme.fillRound(g,sx,sy,sw,19,5,p.recessed());
            ToolkitTheme.outlineRound(g,sx,sy,sw,19,5,searchBox.isFocused()?p.accent():p.border());
            ToolkitTheme.navIcon(g,"search",sx+6,sy+5,searchBox.isFocused()?p.accent():p.muted());
            if(query.isEmpty()&&!searchBox.isFocused()){
                g.text(font,font.plainSubstrByWidth(appearance.searchPlaceholder(),searchBox.getWidth()),searchBox.getX(),searchBox.getY()+3,p.muted(),false);
                ToolkitTheme.text(g,font,"^F",sx+sw-16,sy+6,p.muted(),ToolkitTheme.MENU_HELP_SCALE);
            }
        }else{
            ToolkitTheme.brandFrame(g,x,y,w,h,true);
            g.blit(LOGO,x+8,y+7,x+26,y+25,0f,1f,0f,1f);
            g.text(font,font.plainSubstrByWidth(appearance.compactTitle(),Math.max(0,w-112)),x+30,y+12,p.text(),false);
            int sx=layout.bodyX(),sy=y+58,sw=layout.bodyWidth();
            int sboxW=sw-(clearSearch!=null&&clearSearch.visible?24:0);
            ToolkitTheme.fillRound(g,sx,sy,sboxW,18,5,p.recessed());
            ToolkitTheme.outlineRound(g,sx,sy,sboxW,18,5,searchBox.isFocused()?p.accent():p.border());
            ToolkitTheme.navIcon(g,"search",sx+6,sy+4,searchBox.isFocused()?p.accent():p.muted());
            if(query.isEmpty()&&!searchBox.isFocused())g.text(font,font.plainSubstrByWidth(appearance.compactSearchPlaceholder(),searchBox.getWidth()),searchBox.getX(),searchBox.getY()+2,p.muted(),false);
        }
        if(hasSubTabBar){
            int barY=y+(layout.compact()?79:44);
            ToolkitTheme.fillRound(g,layout.bodyX(),barY,layout.bodyWidth(),22,5,p.recessed());
            ToolkitTheme.outlineRound(g,layout.bodyX(),barY,layout.bodyWidth(),22,5,p.border());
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
            ToolkitTheme.fillRound(g,fx,fy,fw,20,4,field.isFocused()?p.panel():p.recessed());
            ToolkitTheme.outlineRound(g,fx,fy,fw,20,4,field.isFocused()?p.accent():p.border());
        }
        g.disableScissor();
        int maxScroll=layout.maxScroll(contentHeight);
        if(maxScroll>0){
            int track=layout.viewport(),thumb=scrollbarThumb(track),ty=scrollbarThumbY(track,thumb,maxScroll),barX=scrollbarX();
            boolean hoverBar=mx>=barX-4&&mx<=barX+6&&my>=layout.bodyY()&&my<=layout.bodyY()+track;
            ToolkitTheme.fillRound(g,barX,layout.bodyY(),3,track,1,p.recessed());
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
    private int earningsStackWidth(Minecraft mc){return EarningsHud.editorWidth(mc);}
    private int earningsStackHeight(){return EarningsHud.editorHeight();}
    private int earningsStackX(Minecraft mc){return EarningsHud.editorX(mc,width);}
    private int earningsStackY(){return EarningsHud.editorY(height);}
    private int earningsControlsX(int x,int w){return x+w+39<=width?x+w+5:Math.max(1,x-39);}
    private static boolean earningsRowVisible(EarningsHudStack.Row row){
        var cfg=ToolkitConfig.get();
        return switch(row){
            case MONEY->cfg.cropEarningsHud||cfg.fishEarningsHud;
            case XP->cfg.xpEarningsHud;
            case HARVEST->cfg.cropHarvestHud;
        };
    }
    private List<HudPart> hudParts(){
        var mc=Minecraft.getInstance();var cfg=ToolkitConfig.get();
        String crops=BoosterStatsManager.averageLabel();
        String bone=BoneLeggingsTracker.previewLabel();
        boolean earningsVisible=cfg.cropEarningsHud||cfg.fishEarningsHud||cfg.xpEarningsHud||cfg.cropHarvestHud;
        return List.of(new HudPart(2,crops,earningsStackX(mc),earningsStackY(),earningsVisible),
            new HudPart(6,bone,BoosterHudOverlay.boneLeggingsX(mc,bone),BoosterHudOverlay.boneLeggingsY(mc),cfg.boneLeggingsHud),
            new HudPart(7,"Treasure chests",TreasureChestTracker.x(mc,true),TreasureChestTracker.y(mc,true),cfg.treasureChestHud),
            new HudPart(8,"Voice & music",VoiceMusicHud.x(mc,true),VoiceMusicHud.y(mc),cfg.voiceMusicHud),
            new HudPart(RUNE_HUD_ID,"Rune cooldowns",RuneCooldownHud.x(width),RuneCooldownHud.previewY(height),isHudPartVisible(RUNE_HUD_ID)));
    }
    private int partWidth(HudPart part,Minecraft mc){
        return switch(part.id()){
            case RUNE_HUD_ID->RuneCooldownHud.width();
            case 8->VoiceMusicHud.width(mc,true);
            case 7->TreasureChestTracker.width(mc,true);
            case 6->BoneLeggingsTracker.getWidth(mc);
            case 2->earningsStackWidth(mc);
            default->font.width(part.text());
        };
    }
    private int partHeight(HudPart part){
        return switch(part.id()){
            case RUNE_HUD_ID->RuneCooldownHud.previewHeight();
            case 8->VoiceMusicHud.height();
            case 7->TreasureChestTracker.height(true);
            case 6->BoneLeggingsTracker.getHeight();
            case 2->earningsStackHeight();
            default->11;
        };
    }
    private static String hudPartName(int id){
        return switch(id){
            case 1->"Booster timers";
            case 2->"Earnings";
            case 6->"Bone Leggings";
            case 7->"Treasure chests";
            case RUNE_HUD_ID->"Rune cooldowns";
            case 8->"Voice & music";
            default->"HUD element";
        };
    }
    private static boolean isHudPartVisible(int id){
        var cfg=ToolkitConfig.get();
        return switch(id){
            case 1->cfg.boosterHud||cfg.xpBoosterHud;
            case 2->cfg.cropEarningsHud||cfg.fishEarningsHud||cfg.xpEarningsHud||cfg.cropHarvestHud;
            case 6->cfg.boneLeggingsHud;
            case 7->cfg.treasureChestHud;
            case RUNE_HUD_ID->cfg.runeCooldownHudVisible;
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
            if(part.id()==2){
                int ctrlX=earningsControlsX(part.x(),pw);
                int ctrlBottom=EarningsHud.editorControlY(part.y(),EarningsHudStack.Row.values().length-1)+10;
                if(hitBox(mx,my,ctrlX,part.y()-2,34,Math.max(ph+2,ctrlBottom-part.y()+2))||hitBox(mx,my,part.x()-pad,part.y()-pad,pw+pad*2,ph+pad*2))return 2;
            }else if(hitEye(mx,my,eyeX(part.x(),pw),part.y()-pad)||hitBox(mx,my,part.x()-pad,part.y()-pad,pw+pad*2,ph+pad*2))return part.id();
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
            if(part.id()>=6){
                switch(part.id()){
                    case RUNE_HUD_ID->RuneCooldownHud.preview(g,mc);
                    case 8->VoiceMusicHud.render(g,mc,true);
                    case 7->TreasureChestTracker.render(g,mc,true);
                    case 6->BoneLeggingsTracker.renderWidget(g,mc,part.x(),part.y(),true);
                }
                BoosterHudOverlay.renderEditFrame(g,font,part.x()-2,part.y()-2,pw+4,ph+4,part.visible(),partActive,badge);
                int ex=eyeX(part.x(),pw);BoosterHudOverlay.renderEyePill(g,ex,part.y()-2,part.visible(),hitEye(mx,my,ex,part.y()-2));
            }else if(part.id()==2){
                var order=cfg.earningsHudOrder();
                EarningsHud.renderEditorPreview(g,mc,part.x(),part.y());
                BoosterHudOverlay.renderEditFrame(g,font,part.x()-2,part.y()-2,pw+4,ph+4,part.visible(),partActive,badge);
                int ctrlX=earningsControlsX(part.x(),pw);
                for(int i=0;i<order.size();i++){
                    var row=order.get(i);
                    int py=EarningsHud.editorControlY(part.y(),i);
                    boolean rowVis=earningsRowVisible(row);
                    boolean canUp=i>0,canDown=i<order.size()-1;
                    BoosterHudOverlay.renderEyePill(g,ctrlX,py,rowVis,hitEye(mx,my,ctrlX,py));
                    BoosterHudOverlay.renderArrowPill(g,ctrlX+12,py,true,canUp,canUp&&hitEye(mx,my,ctrlX+12,py));
                    BoosterHudOverlay.renderArrowPill(g,ctrlX+24,py,false,canDown,canDown&&hitEye(mx,my,ctrlX+24,py));
                }
            }else{
                BoosterHudOverlay.renderReadout(g,font,part.text(),part.x(),part.y(),hud.readoutColorOr(ToolkitPalette.DARK.text()));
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
            :activeId==RUNE_HUD_ID?(cfg.runeCooldownHudStyle.matchesEarningsSize()
                ?"Matches earnings size ("+cfg.earningsHudSize+"%) · Drag to move"
                :cfg.runeCooldownHudSize+"% · Drag to move · Scroll to resize")
            :activeId==2?"Earnings ("+cfg.earningsHudSize+"%) · Drag · Scroll to resize · Eye / ^v"
            :hoveredId!=0?hudPartName(hoveredId)+" · "+(isHudPartVisible(hoveredId)?"Visible":"Hidden")+" · Drag, arrows to nudge, click eye"
            :selectedHudId!=0?hudPartName(selectedHudId)+" · Arrows to nudge (Shift 5px) · Esc to return"
            :hud.editorHint();
        int statusColor=dragging!=0||hoveredId!=0||selectedHudId!=0?ToolkitPalette.DARK.text():ToolkitPalette.DARK.muted();
        String statusText=font.plainSubstrByWidth(status,Math.max(0,width-16));
        if(activeId==RUNE_HUD_ID){
            int statusWidth=font.width(statusText)+12;
            ToolkitTheme.fillRound(g,(width-statusWidth)/2,height-15,statusWidth,14,4,p.panel());
            statusColor=p.text();
        }
        g.centeredText(font,Component.literal(statusText),width/2,height-12,statusColor);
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
        if(page==5&&vertical!=0&&dragging==0){
            var mc=Minecraft.getInstance();
            int hovered=hoveredHudId(mx,my,mc,BoosterHudOverlay.getBarX(width),BoosterHudOverlay.getBarY(mc),hudParts());
            if(hovered==RUNE_HUD_ID){
                RuneCooldownHud.changeSize(vertical>0?1:-1);
                persist();
                return true;
            }
            if(hovered==2){
                EarningsHud.changeSize(vertical>0?1:-1);
                persist();
                return true;
            }
        }
        if(bindingTarget==0&&page!=5&&mx>=layout.bodyX()&&mx<=layout.bodyX()+layout.bodyWidth()&&my>=layout.bodyY()&&my<layout.footerY()){scroll+=(int)(-vertical*26);updateControls();return true;}
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }

    private boolean navigateBack(){
        if(page==5){go(layoutReturnPage);return true;}
        if(!query.isEmpty()){searchBox.setValue("");return true;}
        if(page==1&&"History".equals(activeTopic())&&boosterHistorySelectedId>=0){
            exitBoosterHistoryDetail();return true;
        }
        if(page==13&&"Item stats".equals(activeTopic())&&statsProfileId!=null){
            if(statsSessionId!=null){statsBackFromSession();return true;}
            statsProfileId=null;scroll=0;statsRefresh();return true;
        }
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
            if(selectedHudId==RUNE_HUD_ID){
                int resize=switch(event.key()){
                    case GLFW.GLFW_KEY_MINUS,GLFW.GLFW_KEY_KP_SUBTRACT->-1;
                    case GLFW.GLFW_KEY_EQUAL,GLFW.GLFW_KEY_KP_ADD->1;
                    default->0;
                };
                if(resize!=0){RuneCooldownHud.changeSize(resize);persist();return true;}
            }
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
                int pw=partWidth(part,mc);
                if(part.id()==2){
                    int ctrlX=earningsControlsX(part.x(),pw);
                    var order=cfg.earningsHudOrder();
                    for(int i=0;i<order.size();i++){
                        var row=order.get(i);
                        int py=EarningsHud.editorControlY(part.y(),i);
                        if(hitEye(event.x(),event.y(),ctrlX,py)){
                            selectedHudId=2;
                            switch(row){
                                case MONEY->{boolean next=!(cfg.cropEarningsHud||cfg.fishEarningsHud);cfg.cropEarningsHud=next;cfg.fishEarningsHud=next;}
                                case XP->cfg.xpEarningsHud=!cfg.xpEarningsHud;
                                case HARVEST->cfg.cropHarvestHud=!cfg.cropHarvestHud;
                            }
                            persist();return true;
                        }
                        if(i>0&&hitEye(event.x(),event.y(),ctrlX+12,py)){
                            selectedHudId=2;cfg.moveEarningsHudRow(row,-1);persist();return true;
                        }
                        if(i<order.size()-1&&hitEye(event.x(),event.y(),ctrlX+24,py)){
                            selectedHudId=2;cfg.moveEarningsHudRow(row,1);persist();return true;
                        }
                    }
                    continue;
                }
                int ex=eyeX(part.x(),pw),ey=part.y()-(part.id()>=6?2:3);
                if(hitEye(event.x(),event.y(),ex,ey)){
                    selectedHudId=part.id();
                    if(part.id()==6)cfg.boneLeggingsHud=!cfg.boneLeggingsHud;
                    else if(part.id()==7)cfg.treasureChestHud=!cfg.treasureChestHud;
                    else if(part.id()==8)cfg.voiceMusicHud=!cfg.voiceMusicHud;
                    else if(part.id()==RUNE_HUD_ID)cfg.runeCooldownHudVisible=!cfg.runeCooldownHudVisible;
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
        if(id==RUNE_HUD_ID){
            var config=ToolkitConfig.get();
            int pw=RuneCooldownHud.width(),ph=RuneCooldownHud.previewHeight();
            config.runeCooldownHudX=clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap);
            config.runeCooldownHudY=clampOrSnapY(rawY,ph,2,Math.max(2,height-ph-2),snap);
            if(!config.runeCooldownHudStyle.isCustom())config.runeCooldownHudStyle=RuneCooldownHud.Style.COMPACT;
            return true;
        }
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
        if(id==2){int pw=earningsStackWidth(mc),ph=earningsStackHeight();
            cfg.setAveragePosition(clampOrSnapX(rawX,pw,2,Math.max(2,width-pw-2),snap),clampOrSnapY(rawY,ph,2,Math.max(2,height-ph-2),snap));return true;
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
        return super.mouseReleased(event);
    }
    private void persist(){ToolkitConfig.get().save();ModConfig.getInstance().save();ToolkitMod.FISHING.settings().save();}
    @Override public void removed(){rememberMenu();persist();Minecraft.getInstance().options.save();}
    @Override public void onClose(){persist();Minecraft.getInstance().setScreenAndShow(parent);}
    @Override public boolean isPauseScreen(){return parent!=null&&parent.isPauseScreen();}
}
