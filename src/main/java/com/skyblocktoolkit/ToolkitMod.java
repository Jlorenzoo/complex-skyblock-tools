package com.skyblocktoolkit;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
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
        ToolkitConfig.get();
        var appearanceFile=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(ToolkitAppearance.FILE_NAME);
        ToolkitAppearance.reload(appearanceFile);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc->ItemStatsTracker.shutdown());
        StartupConnection.init();
        ClearHarvest.init();
        UpdateManager.cleanOldBackups();
        UpdateManager.checkForUpdatesAsync();
        new com.moneybooster.MoneyBoosterMod().onInitializeClient();FISHING.onInitializeClient();
        CATEGORY=KeyMapping.Category.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","main"));
        menuKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.menu",GLFW.GLFW_KEY_RIGHT_SHIFT,CATEGORY));
        blackoutKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.blackout",GLFW.GLFW_KEY_F6,CATEGORY));
        sellAllKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.sellall",GLFW.GLFW_KEY_UNKNOWN,CATEGORY));
        fullBrightKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.fullbright",GLFW.GLFW_KEY_B,CATEGORY));
        earningsDetailsKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.skyblocktoolkit.earnings_details",GLFW.GLFW_KEY_GRAVE_ACCENT,CATEGORY));
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message,overlay)->{
            var mc=net.minecraft.client.Minecraft.getInstance();if(!overlay&&mc.level!=null&&mc.player!=null){
                if(mc.level!=previousLevel){FISHING_EARNINGS.reset();previousLevel=mc.level;}
                String text=message.getString();
                if(!FISHING.holdingOniRod(mc)&&FISHING_EARNINGS.accept(text,System.currentTimeMillis())){
                    long count=com.fishingpings.FishingEarnings.caught(text);
                    ItemStatsTracker.fish(count,count*FISHING.settings().averageFishPrice(),System.currentTimeMillis());
                }
                AhSaleNotifier.onChatMessage(text);
                BoneLeggingsTracker.chat(mc,text);
                TreasureChestTracker.connection(mc.getConnection());TreasureChestTracker.chat(text);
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
                if(ToolkitConfig.get().treasureChestHud&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())TreasureChestTracker.render(g,mc,false);
            });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit","voice_music"),
            (g,delta)->{var mc=net.minecraft.client.Minecraft.getInstance();
                if(ToolkitConfig.get().voiceMusicHud&&net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("voicechat")&&mc.player!=null&&mc.gui.screen()==null&&!mc.gui.hud.isHidden()&&!BlackoutManager.isActive())VoiceMusicHud.render(g,mc,false);
            });
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            ToolkitAppearance.tick(appearanceFile);
            optimizeOptions(mc);
            VoiceMusicHud.tick();
            TreasureChestTracker.tick(mc);
            BoneLeggingsTracker.connection(mc.getConnection());
            UpdateManager.tick();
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
                if(clicked&&!requested)requestedPage=0;
                requested=false;
                if(mc.gui.screen() instanceof ToolkitScreen)mc.gui.screen().onClose();
                else mc.setScreenAndShow(new ToolkitScreen(mc.gui.screen(),requestedPage));
            }
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher,access)->{
            for(String rootName:new String[]{"complexify","toolkit"}){
                var command=ClientCommands.literal(rootName).executes(ctx->{requestedPage=0;requested=true;return 1;});
                command.then(ClientCommands.literal("update").executes(ctx->{UpdateManager.triggerUpdateFromCommand();return 1;}));
                command.then(ClientCommands.literal("checkupdate").executes(ctx->{UpdateManager.triggerUpdateFromCommand();return 1;}));
                String[] modules={"boosters","skills","farming","farm","fishing","mining","seasonal","seasonals","voidrod","hud","overlays","layout","utilities","chat","auction","blackout","stats"};
                int[] pages={1,2,2,2,2,2,3,3,3,4,4,5,6,6,6,6,13};
                for(int i=0;i<modules.length;i++){
                    final int target=pages[i];
                    command.then(ClientCommands.literal(modules[i]).executes(ctx->{requestedPage=target;requested=true;return 1;}));
                }
                dispatcher.register(command);
            }
        });
        ScreenEvents.AFTER_INIT.register((mc,screen,width,height)->{
            if(screen instanceof AbstractContainerScreen<?> container){
                ((ChestHaul.ContainerAccess) container).toolkit$registerHaul(mc);
                ItemTooltipSelection.register(mc,container);
            }
            if(!(screen instanceof OptionsScreen)&&!(screen instanceof PauseScreen p&&p.showsPauseMenu()))return;
            var widgets=Screens.getWidgets(screen);int bw=Math.min(112,width-16),bx=width-bw-8,by=8;
            for(var widget:widgets)if(widget.visible&&bx<widget.getRight()&&bx+bw>widget.getX()&&by<widget.getBottom()&&by+20>widget.getY()){bx=8;break;}
            var complexify=obsidianButton(Component.literal("Complexify"),b->mc.setScreenAndShow(new ToolkitScreen(screen,0)),bx,by,bw,20,()->0xFFE5254A);
            complexify.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Open Complexify ("+menuKey.getTranslatedKeyMessage().getString()+")")));
            widgets.add(complexify);
        });
        ExtendedItemTooltip.init();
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
            if(getHeight()>=12&&getWidth()>=16){
                g.fill(getX()+4,getY()+4,getX()+6,getY()+getHeight()-4,accentColor);
            }
            var font=Minecraft.getInstance().font;
            int textW=font.width(getMessage());
            int textShift=getWidth()>=textW+20?2:0;
            g.text(font,getMessage(),getX()+textShift+(getWidth()-textShift-textW)/2,getY()+(getHeight()-8)/2,active?0xFFF4F5F7:0xFF8A93A2,true);
        }
    }
}
