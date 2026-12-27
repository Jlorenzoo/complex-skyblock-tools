package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Optional reflection bridge: no mandatory dependency or copies of voice-chat classes. */
public final class VoiceMusicHud {
    private static final VoiceMusicState.Display EDITOR = new VoiceMusicState.Display("MUSIC + MIC", "Proximity · Spotify active", false);
    static VoiceMusicState.Display preview;
    private static VoiceMusicState.Display display=new VoiceMusicState.Display("Checking voice","Reading voice and music settings",false);
    private static boolean reflectionInit,reflectionAvailable;
    private static Method getPlayerStateManager,getClient,getPttKeyHandler,getConnection,getMicThread,
            isConnected,isDisabled,isMuted,isAnyDown,getGroup,isClosed,configGet;
    private static Field clientConfigField,micActivationField,microphoneField;

    public static void tick(){
        if(!ToolkitConfig.get().voiceMusicHud)return;
        SonarStatus.start();
        display=VoiceMusicState.display(readVoice(),SonarStatus.latest,System.currentTimeMillis());
    }
    private static void initReflection()throws ReflectiveOperationException{
        if(reflectionInit)return;
        reflectionInit=true;
        if(!FabricLoader.getInstance().isModLoaded("voicechat"))return;
        Class<?> manager=Class.forName("de.maxhenkel.voicechat.voice.client.ClientManager");
        Class<?> clientClass=Class.forName("de.maxhenkel.voicechat.voice.client.ClientVoicechat");
        Class<?> connClass=Class.forName("de.maxhenkel.voicechat.voice.client.ClientVoicechatConnection");
        Class<?> stateClass=Class.forName("de.maxhenkel.voicechat.voice.client.ClientPlayerStateManager");
        Class<?> pttClass=Class.forName("de.maxhenkel.voicechat.voice.client.PTTKeyHandler");
        Class<?> micThreadClass=Class.forName("de.maxhenkel.voicechat.voice.client.MicThread");
        Class<?> vcClient=Class.forName("de.maxhenkel.voicechat.VoicechatClient");
        Class<?> cfgEntry=Class.forName("de.maxhenkel.voicechat.configbuilder.entry.ConfigEntry");
        getPlayerStateManager=manager.getMethod("getPlayerStateManager");
        getClient=manager.getMethod("getClient");
        getPttKeyHandler=manager.getMethod("getPttKeyHandler");
        getConnection=clientClass.getMethod("getConnection");
        getMicThread=clientClass.getMethod("getMicThread");
        isConnected=connClass.getMethod("isConnected");
        isDisabled=stateClass.getMethod("isDisabled");
        isMuted=stateClass.getMethod("isMuted");
        getGroup=stateClass.getMethod("getGroup");
        isAnyDown=pttClass.getMethod("isAnyDown");
        isClosed=micThreadClass.getMethod("isClosed");
        clientConfigField=vcClient.getField("CLIENT_CONFIG");
        Object cfg=clientConfigField.get(null);
        if(cfg!=null){
            micActivationField=cfg.getClass().getField("microphoneActivationType");
            microphoneField=cfg.getClass().getField("microphone");
        }
        configGet=cfgEntry.getMethod("get");
        reflectionAvailable=true;
    }
    static VoiceMusicState.Voice readVoice(){
        try{
            initReflection();
            if(!reflectionAvailable)return new VoiceMusicState.Voice(false,false,false,false,false,false,false,false,"");
            Object state=getPlayerStateManager.invoke(null);
            Object client=getClient.invoke(null);
            Object cfg=clientConfigField.get(null);
            Object connection=client==null?null:getConnection.invoke(client);
            Object mic=client==null?null:getMicThread.invoke(client);
            Object ptt=getPttKeyHandler.invoke(null);
            if(micActivationField==null&&cfg!=null){
                micActivationField=cfg.getClass().getField("microphoneActivationType");
                microphoneField=cfg.getClass().getField("microphone");
            }
            Object activation=cfg!=null&&micActivationField!=null?configGet.invoke(micActivationField.get(cfg)):null;
            Object micName=cfg!=null&&microphoneField!=null?configGet.invoke(microphoneField.get(cfg)):"";
            return new VoiceMusicState.Voice(true,connection!=null&&(boolean)isConnected.invoke(connection),
                    (boolean)isDisabled.invoke(state),(boolean)isMuted.invoke(state),
                    activation!=null&&activation.toString().equals("PTT"),(boolean)isAnyDown.invoke(ptt),
                    getGroup.invoke(state)!=null,mic!=null&&!(boolean)isClosed.invoke(mic),(String)micName);
        }catch(ReflectiveOperationException|LinkageError|RuntimeException e){
            return new VoiceMusicState.Voice(false,false,false,false,false,false,false,false,"");
        }
    }
    static VoiceMusicState.Display current(boolean editor){
        return editor ? EDITOR : preview != null ? preview : display;
    }
    public static int width(Minecraft mc,boolean editor){var d=current(editor);return Math.min(mc.getWindow().getGuiScaledWidth()-12,Math.max(mc.font.width(d.title()),ToolkitConfig.get().voiceStatusOnly ? 0 : mc.font.width(d.detail()))+12);}
    public static int height(){return ToolkitConfig.get().voiceStatusOnly ? 14 : 30;}
    public static int x(Minecraft mc,boolean editor){
        return left(mc, editor, width(mc, editor));
    }
    private static int left(Minecraft mc, boolean editor, int w) {
        var c=ToolkitConfig.get();
        int sw=mc.getWindow().getGuiScaledWidth();
        int pw = !editor && HudAnchor.needsPreview(c.hudAnchor("voice"), c.voiceHudX, c.voiceHudY) ? width(mc, true) : w;
        return HudAnchor.resolveX(c.hudAnchor("voice"),c.voiceHudX,c.voiceHudY,c.voiceHudX,w,pw,sw,4,4);
    }
    public static int y(Minecraft mc){
        var c=ToolkitConfig.get();int h=height();
        return HudAnchor.resolveY(c.hudAnchor("voice"),c.voiceHudX,c.voiceHudY,c.voiceHudY,h,h,mc.getWindow().getGuiScaledHeight(),4,4);
    }
    public static void render(GuiGraphicsExtractor g,Minecraft mc,boolean editor){
        int w = width(mc, editor);
        draw(g, mc, current(editor), left(mc, editor, w), y(mc), w);
    }
    static void previewStyle(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int h) {
        int base = width(mc, true);
        ToolkitTheme.previewStage(g, x, y, w, h, base, height(), .5f, 1f,
                () -> draw(g, mc, EDITOR, 0, 0, base));
    }
    private static void draw(GuiGraphicsExtractor g, Minecraft mc, VoiceMusicState.Display d, int x, int y, int w) {
        if (ToolkitConfig.get().voiceStatusOnly) {
            int color = d.warning() ? ToolkitTheme.palette().error() : ToolkitTheme.MONEY_HIGHLIGHT;
            ToolkitTheme.fillRound(g, x + 1, y + 4, 6, 6, 3, color);
            g.text(mc.font, mc.font.plainSubstrByWidth(d.title(), w - 10), x + 10, y + 3, ToolkitTheme.ALERT_TEXT, true);
            return;
        }
        com.moneybooster.BoosterHudOverlay.drawGlassCard(g,x,y,w,height(),com.moneybooster.BoosterHudOverlay.HUD_GLASS_CARD,com.moneybooster.BoosterHudOverlay.HUD_CARD_BORDER);
        g.text(mc.font,mc.font.plainSubstrByWidth(d.title(),w-12),x+6,y+5,d.warning()?0xFFFF7089:0xFFF4F5F7,true);
        g.text(mc.font,mc.font.plainSubstrByWidth(d.detail(),w-12),x+6,y+17,0xFFADB4BF,true);
    }
    private VoiceMusicHud(){}
}
