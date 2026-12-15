package com.skyblocktoolkit;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import java.util.List;
import org.lwjgl.glfw.GLFW;
public final class ToolkitMod implements ClientModInitializer {
    public static final com.fishingpings.FishingPingsMod FISHING=new com.fishingpings.FishingPingsMod();
    public static final com.fishingpings.FishingEarnings FISHING_EARNINGS=new com.fishingpings.FishingEarnings();
    private static Object previousLevel;
    public static KeyMapping.Category CATEGORY;
    public static KeyMapping menuKey;
    public static KeyMapping blackoutKey;
    public static KeyMapping sellAllKey;
    public static KeyMapping fullBrightKey;
    public static KeyMapping earningsDetailsKey;
    public static String fishingLabel(){
        var cfg=FISHING.settings();long now=System.currentTimeMillis();String window=cfg.earningsWindow==300?"5m":"60s";
        if(!cfg.hasPrices())return "";
        return "Fishing est. ("+window+"): "+com.moneybooster.BoosterStatsManager.formatMoney(FISHING_EARNINGS.hourly(now,cfg.earningsWindow,cfg.averageFishPrice()))+"/h"+(FISHING_EARNINGS.warming(now,cfg.earningsWindow)?" *":"");
    }
    private static boolean requested;
    private static int requestedPage;
    private static String requestedTopic;
    private static boolean optionsOptimized;

    public static void optimizeOptions(net.minecraft.client.Minecraft mc) {
        if (optionsOptimized || mc == null || mc.options == null) return;
        optionsOptimized = true;
        try {
            if (mc.options.chunkSectionFadeInTime().get() > 0.0) {
                mc.options.chunkSectionFadeInTime().set(0.0);
            }
            if (mc.options.inactivityFpsLimit().get() == net.minecraft.client.InactivityFpsLimit.AFK) {
                mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
            }
        } catch (Throwable ignored) {}
    }
    public static boolean earningsDetailsHeld(Minecraft mc) {
        return mc.gui.screen() == null && !BlackoutManager.isActive()
                && earningsDetailsKey != null && !earningsDetailsKey.isUnbound() && earningsDetailsKey.isDown();
    }

    @Override public void onInitializeClient(){
        var config=ToolkitConfig.get();
        boolean sharedPricesEnabled=!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("toolkitmenusmoke");
        if(sharedPricesEnabled)PricingSync.start(config);
        var appearanceFile=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(ToolkitAppearance.FILE_NAME);
        ToolkitAppearance.reload(appearanceFile);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc->{
            ItemStatsTracker.shutdown();
            UpdateManager.finishOnExit();
        });
        StartupConnection.init();
        ClearHarvest.init();
        UpdateManager.cleanOldBackups();
        UpdateManager.setAutoStage(config.autoStageUpdates);
        UpdateManager.checkForUpdatesAsync();
        new com.moneybooster.MoneyBoosterMod().onInitializeClient();FISHING.onInitializeClient();
        CATEGORY=KeyMapping.Category.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","main"));
        menuKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.menu",GLFW.GLFW_KEY_RIGHT_SHIFT,CATEGORY));
        blackoutKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.blackout",GLFW.GLFW_KEY_F6,CATEGORY));
        sellAllKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.sellall",GLFW.GLFW_KEY_UNKNOWN,CATEGORY));
        fullBrightKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.fullbright",GLFW.GLFW_KEY_B,CATEGORY));
        earningsDetailsKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.earnings_details",GLFW.GLFW_KEY_GRAVE_ACCENT,CATEGORY));
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.COMMAND.register(command -> {
            if (command.strip().equalsIgnoreCase("events"))
                BackgroundEventsMenu.beforeManualOpen(net.minecraft.client.Minecraft.getInstance().getConnection());
            if (ToolkitConfig.get().automaticPwarpOffers) PlayerWarpShopTracker.outgoingCommand(command);
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message,overlay)->{
            var mc=net.minecraft.client.Minecraft.getInstance();if(mc.level!=null&&mc.player!=null){
                String text=message.getString();
                ChefTimerTracker.chat(mc,text);
                if(!overlay){
                    if (ToolkitConfig.get().automaticPwarpOffers) PlayerWarpShopTracker.systemMessage(mc,text);
                    if(mc.level!=previousLevel){FISHING_EARNINGS.reset();previousLevel=mc.level;}
                    if (!FISHING.holdingOniRod(mc)) {
                        long now = System.currentTimeMillis();
                        int count = FISHING_EARNINGS.recordCatch(text, now);
                        if (count > 0) ItemStatsTracker.fish(count, count * FISHING.settings().averageFishPrice(), now);
                    }
                    AhSaleNotifier.onChatMessage(text);
                    BoneLeggingsTracker.chat(mc,text);
                    SeasonalCooldownAlerts.chat(mc,text);
                    TreasureChestTracker.session(mc);TreasureChestTracker.chat(message, text);
                    CatchPopupHud.chat(mc,text);
                }
            }
        });
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.CHAT.register((message,signed,sender,type,time)->{
            // Fabric also reports server messages delivered as profileless chat here.
            if(signed==null&&sender==null){
                var mc=Minecraft.getInstance();
                String text=message.getString();
                SeasonalCooldownAlerts.chat(mc,text);
                CatchPopupHud.chat(mc,text);
                ChefTimerTracker.chat(mc,text);
            }
        });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(
            net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CHAT,
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","blackout_chat"),
            (extractor,deltaTracker)->{
                if(BlackoutManager.isActive()&&ToolkitConfig.get().blackoutChatOverlay&&net.minecraft.client.Minecraft.getInstance().gui.screen()==null)
                    BlackoutManager.render(extractor,extractor.guiWidth(),extractor.guiHeight());
            }
        );
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","blackout"),
            (extractor,deltaTracker)->{
                // Non-intrusive HUD overlay: renders over gameplay while maintaining full player interaction
                if(BlackoutManager.isActive()&&!ToolkitConfig.get().blackoutChatOverlay&&net.minecraft.client.Minecraft.getInstance().gui.screen()==null)
                    BlackoutManager.render(extractor,extractor.guiWidth(),extractor.guiHeight());
            }
        );
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","visual_alert"),
            (extractor,deltaTracker)->{
                if(!BlackoutManager.isActive()&&net.minecraft.client.Minecraft.getInstance().gui.screen()==null)
                    VisualAlertOverlay.render(extractor,extractor.guiWidth(),extractor.guiHeight());
            }
        );
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","treasure_chests"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();
                var cfg=ToolkitConfig.get();
                if(cfg.treasureChestHud&&!cfg.treasureInEvents()&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())TreasureChestTracker.render(g,mc,false);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","events_hud"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();
                if(ToolkitConfig.get().eventHud&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())EventsHud.render(g,mc,false);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","chef_timer"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();var cfg=ToolkitConfig.get();
                if(cfg.chefTimerEnabled&&cfg.chefTimerHud&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())ChefTimerTracker.render(g,mc,false);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","voice_music"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();
                if(ToolkitConfig.get().voiceMusicHud&&net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat")&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())VoiceMusicHud.render(g,mc,false);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","rune_cooldowns"),
            (g,delta)->RuneCooldownHud.render(g,net.minecraft.client.Minecraft.getInstance()));
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","catch_popup"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();
                if(ToolkitConfig.get().catchPopupHud&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())CatchPopupHud.render(g,mc,false);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","bank_groups"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();
                if(ToolkitConfig.get().bankHudEnabled&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())BankTracker.render(g,mc);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","earnings_details"),
            (g,delta)->{
                if(!BlackoutManager.isActive())
                    com.moneybooster.BoosterHudOverlay.renderPendingDetails(g,net.minecraft.client.Minecraft.getInstance());
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","inventory_haul"),
            (g,delta)->ChestHaul.renderInventoryHud(g,net.minecraft.client.Minecraft.getInstance()));
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            ToolkitAppearance.tick(appearanceFile);
            optimizeOptions(mc);
            VoiceMusicHud.tick();
            TreasureChestTracker.tick(mc);
            CatchPopupHud.tick(mc);
            ChefTimerTracker.tick(mc);
            SeasonalCooldownAlerts.tick(mc);
            BoneLeggingsTracker.connection(mc.getConnection());
            UpdateManager.tick();
            ShopFishTracker.tick(mc);
            if (sharedPricesEnabled && config.automaticPwarpOffers) {
                var offers = PwarpObservations.get();
                PlayerWarpShopTracker.tick(mc, offers::collect);
                offers.tick();
            }
            BackgroundTreasureMenu.tick(mc);
            EventsHud.tick(mc, sharedPricesEnabled);
            if(sharedPricesEnabled)
                PricingSync.tick(config,mc.gui.screen() instanceof ToolkitScreen menu&&menu.editingSetting());
            if(ToolkitConfig.get().liveFishPrices&&(mc.player!=null||mc.gui.screen() instanceof ToolkitScreen)){
                FishMarketPrices.INSTANCE.refresh(false);
            }
            if(mc.level!=previousLevel){FISHING_EARNINGS.reset();previousLevel=mc.level;}
            if(mc!=null&&mc.player!=null){
                UpdateManager.checkAndNotifyChat(mc.player);
                if(mc.player.fishing!=null)FISHING_EARNINGS.observe(System.currentTimeMillis());
                BoneLeggingsTracker.tick(mc);
            }
            boolean clicked=false;while(menuKey.consumeClick())clicked=true;
            boolean blackoutClicked=false;while(blackoutKey.consumeClick())blackoutClicked=true;
            boolean sellClicked=false;while(sellAllKey.consumeClick())sellClicked=true;
            boolean fbClicked=false;while(fullBrightKey.consumeClick())fbClicked=true;
            while(earningsDetailsKey.consumeClick()) {} // This binding reads only its held state.
            if(fbClicked&&mc.player!=null&&mc.gui.screen()==null){
                var cfg=ToolkitConfig.get();
                cfg.fullBright=!cfg.fullBright;
                cfg.save();
                mc.player.sendOverlayMessage(Component.literal("§7Fullbright: "+(cfg.fullBright?"§aEnabled":"§cDisabled")));
            }
            if(sellClicked&&mc.player!=null&&mc.getConnection()!=null&&mc.gui.screen()==null)
                mc.getConnection().sendCommand("sellall");
            BlackoutManager.updateKey(blackoutKey.isDown(),blackoutClicked,mc.gui.screen()==null);
            if(requested||clicked){
                if(clicked&&!requested){requestedPage=0;requestedTopic=null;}
                requested=false;
                String topic=requestedTopic;
                requestedTopic=null;
                if(mc.gui.screen() instanceof ToolkitScreen)mc.gui.screen().onClose();
                else mc.setScreenAndShow(requestedPage==0?ToolkitScreen.reopen(mc.gui.screen())
                        :new ToolkitScreen(mc.gui.screen(),requestedPage,topic));
            }
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->{
            for(String rootName:new String[]{"complexify","toolkit"}){
                var command=ClientCommands.literal(rootName).executes(ctx->{requestedPage=0;requestedTopic=null;requested=true;return 1;});
                command.then(ClientCommands.literal("update").executes(ctx->{UpdateManager.triggerUpdateFromCommand();return 1;}));
                command.then(ClientCommands.literal("checkupdate").executes(ctx->{UpdateManager.checkForUpdatesAsync();return 1;}));
                record CommandRoute(String name,int page,String topic){}
                CommandRoute[] routes={
                    new CommandRoute("overview",ToolkitScreen.OVERVIEW_PAGE,null),
                    new CommandRoute("fishhistory",ToolkitScreen.PRICES_PAGE,ToolkitScreen.FISH_HISTORY),
                    new CommandRoute("boosters",1,null),
                    new CommandRoute("coconut",1,"Coconuts"),
                    new CommandRoute("history",1,"History"),
                    new CommandRoute("farming",2,null),
                    new CommandRoute("farm",2,null),
                    new CommandRoute("skills",2,null),
                    new CommandRoute("bank",2,"Bank tracker"),
                    new CommandRoute("banks",2,"Bank tracker"),
                    new CommandRoute("fishing",3,null),
                    new CommandRoute("fish",3,null),
                    new CommandRoute("voidrod",3,"Void Rod"),
                    new CommandRoute("seasonal",3,"Void Rod"),
                    new CommandRoute("seasonals",3,"Void Rod"),
                    new CommandRoute("onirod",3,"Oni Rod"),
                    new CommandRoute("haul",ToolkitScreen.HAUL_PAGE,null),
                    new CommandRoute("stats",13,null),
                    new CommandRoute("ratetest",13,"Rate tests"),
                    new CommandRoute("rates",13,"Rate tests"),
                    new CommandRoute("mining",13,"XP & Mining"),
                    new CommandRoute("xp",13,"XP & Mining"),
                    new CommandRoute("prices",ToolkitScreen.PRICES_PAGE,null),
                    new CommandRoute("market",ToolkitScreen.PRICES_PAGE,null),
                    new CommandRoute("hud",4,null),
                    new CommandRoute("events",4,"Events"),
                    new CommandRoute("overlays",4,null),
                    new CommandRoute("boneleggings",4,"Bone Leggings"),
                    new CommandRoute("cooldowns",4,"Cooldowns"),
                    new CommandRoute("treasure",4,"Treasure"),
                    new CommandRoute("chef",4,"Chef"),
                    new CommandRoute("voice",4,"Voice"),
                    new CommandRoute("layout",5,null),
                    new CommandRoute("utilities",6,null),
                    new CommandRoute("utils",6,null),
                    new CommandRoute("keybinds",6,"Keybinds"),
                    new CommandRoute("blackout",6,"Display & AFK"),
                    new CommandRoute("chat",6,"Chat & tooltips"),
                    new CommandRoute("auction",6,"Sounds"),
                    new CommandRoute("sounds",6,"Sounds"),
                    new CommandRoute("startup",6,"Updates"),
                    new CommandRoute("updates",6,"Updates")
                };
                for(var route:routes){
                    command.then(ClientCommands.literal(route.name()).executes(ctx->{
                        requestedPage=route.page();
                        requestedTopic=route.topic();
                        requested=true;
                        return 1;
                    }));
                }
                dispatcher.register(command);
            }
        });
        ScreenEvents.AFTER_INIT.register((mc,screen,width,height)->{
            if(screen instanceof AbstractContainerScreen<?> container){
                ((ChestHaul.ContainerAccess) container).toolkit$registerHaul(mc);
                ItemTooltipSelection.register(mc,container);
            }
            if(!(screen instanceof TitleScreen)&&!(screen instanceof OptionsScreen)&&!(screen instanceof PauseScreen p&&p.showsPauseMenu()))return;
            var widgets=Screens.getWidgets(screen);int bw=Math.min(112,width-16),bh=20;
            int[] pos=findComplexifyButtonPos(screen,widgets,width,height,bw,bh);
            var complexify=obsidianButton(Component.literal("Complexify"),b->mc.setScreenAndShow(ToolkitScreen.reopen(screen)),pos[0],pos[1],bw,bh,()->0xFFE5254A);
            complexify.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Open Complexify ("+menuKey.getTranslatedKeyMessage().getString()+")")));
            widgets.add(complexify);
        });
        ExtendedItemTooltip.init();
    }

    private static int[] findComplexifyButtonPos(Screen screen,List<AbstractWidget> widgets,int width,int height,int bw,int bh){
        int rightX=Math.max(8,width-bw-8);
        int[][] candidates=screen instanceof TitleScreen
            ? new int[][]{{rightX,8},{8,8},{8,Math.max(8,height-bh-26)},{rightX,Math.max(8,height-bh-18)}}
            : new int[][]{{rightX,8},{8,8}};
        for(int[] candidate:candidates){
            if(!overlapsWidget(widgets,candidate[0],candidate[1],bw,bh))return candidate;
        }
        return candidates[candidates.length-1];
    }

    private static boolean overlapsWidget(List<AbstractWidget> widgets,int x,int y,int w,int h){
        for(var widget:widgets){
            if(widget.visible&&x-2<widget.getRight()&&x+w+2>widget.getX()&&y-2<widget.getBottom()&&y+h+2>widget.getY()){
                return true;
            }
        }
        return false;
    }

    /** Renders a brief obsidian "Copied" pill with a sage status dot that fades out over 1.2s. */
    public static void renderCopiedCue(GuiGraphicsExtractor g,Font font,int anchorX,int anchorY,long copiedAtMs,boolean alignRight){
        long elapsed=Util.getMillis()-copiedAtMs;
        if(copiedAtMs<=0L||elapsed<0L||elapsed>=1200L)return;
        float alpha=elapsed<800L?1.0f:1.0f-(elapsed-800L)/400.0f;
        int aBg=Math.round(0xE4*alpha);
        int aBorder=Math.round(0x40*alpha);
        int aDot=Math.round(0xFF*alpha);
        int aText=Math.round(0xF4*alpha);
        if(aText<8)return;
        String label="Copied";
        int textW=ToolkitTheme.textWidth(font,label);
        int pillW=12+textW+6;
        int pillH=14;
        int px=Math.clamp(alignRight?anchorX-pillW:anchorX,4,Math.max(4,g.guiWidth()-pillW-4));
        int py=Math.clamp(anchorY,4,Math.max(4,g.guiHeight()-pillH-4));
        com.moneybooster.BoosterHudOverlay.drawGlassPill(g,px,py,pillW,pillH,(aBg<<24)|0x0B0D12,(aBorder<<24)|0xFFFFFF);
        g.fill(px+5,py+5,px+8,py+8,(aDot<<24)|(ToolkitTheme.MONEY_TIMER&0xFFFFFF));
        ToolkitTheme.text(g,font,label,px+11,py+4,(aText<<24)|0xF4F5F7);
    }

    static net.minecraft.client.gui.components.Button obsidianButton(Component label,net.minecraft.client.gui.components.Button.OnPress press,int x,int y,int w,int h,java.util.function.IntSupplier accent){
        return new ObsidianButton(x,y,w,h,label,press,accent);
    }

    private static final class ObsidianButton extends net.minecraft.client.gui.components.Button {
        private final java.util.function.IntSupplier accent;

        private ObsidianButton(int x,int y,int w,int h,Component label,OnPress press,java.util.function.IntSupplier accent){
            super(x,y,w,h,label,press,DEFAULT_NARRATION);
            this.accent=accent;
        }

        @Override protected void extractContents(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float tick){
            boolean hover=isHoveredOrFocused()&&active;
            int accentColor=accent!=null?accent.getAsInt():0xFFE5254A;
            com.moneybooster.BoosterHudOverlay.drawGlassPill(g,getX(),getY(),getWidth(),getHeight(),hover?0xEA181B22:0xD80B0D12,hover?accentColor:0x38FFFFFF);
            boolean stripe=getHeight()>=12&&getWidth()>=16;
            if(stripe){
                g.fill(getX()+4,getY()+4,getX()+6,getY()+getHeight()-4,accentColor);
            }
            var font=Minecraft.getInstance().font;
            int leftPad=stripe?9:4;
            int rightPad=4;
            int availW=Math.max(0,getWidth()-leftPad-rightPad);
            if(availW<=0)return;
            Component msg=getMessage();
            int fullW=font.width(msg);
            float scale=fullW<=availW-4?1.0f:0.85f;
            int maxUnscaled=Math.max(1,(int)Math.floor(availW/scale));
            String text=fullW*scale<=availW?msg.getString():font.substrByWidth(msg,maxUnscaled).getString();
            int scaledW=(int)Math.ceil(font.width(text)*scale);
            int textX=getX()+leftPad+Math.max(0,(availW-scaledW)/2);
            int textColor=active?0xFFF4F5F7:0xFF8A93A2;
            if(scale==1.0f){
                g.text(font,text,textX,getY()+(getHeight()-8)/2,textColor,true);
            }else{
                float textY=getY()+(getHeight()-7.5f*scale)/2f;
                g.pose().pushMatrix();
                g.pose().translate(textX,textY);
                g.pose().scale(scale,scale);
                g.text(font,text,0,0,textColor,true);
                g.pose().popMatrix();
            }
        }
    }
}
