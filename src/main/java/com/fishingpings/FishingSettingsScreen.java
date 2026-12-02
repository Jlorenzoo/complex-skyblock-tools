package com.fishingpings;

import com.skyblocktoolkit.ToolkitTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class FishingSettingsScreen extends Screen {
    private final FishingPingsMod mod;
    private final Screen parent;
    private int x,y,w,h,footer,scroll;
    private FlatButton depth,warning,snap;
    private Button minus,plus,testDepth,testWarning,testSnap;
    private AbstractSliderButton volume;
    public FishingSettingsScreen(FishingPingsMod mod,Screen parent){super(Component.literal("Fishing Pings"));this.mod=mod;this.parent=parent;}
    @Override protected void init(){
        w=Math.min(340,width-12);h=Math.min(244,height-12);x=(width-w)/2;y=(height-h)/2;footer=y+h-28;
        int half=(w-28)/2;
        depth=addRenderableWidget(FlatButton.flat(Component.literal("Depth ping"),b->{mod.settings().depthEnabled=!mod.settings().depthEnabled;mod.settings().save();refresh();}).bounds(x+12,y+38,half,20).selected(mod.settings().depthEnabled).build());
        warning=addRenderableWidget(FlatButton.flat(Component.literal("Area warning"),b->{mod.settings().warningEnabled=!mod.settings().warningEnabled;mod.warningChanged();mod.settings().save();refresh();}).bounds(x+16+half,y+38,half,20).selected(mod.settings().warningEnabled).build());
        snap=addRenderableWidget(FlatButton.flat(Component.literal("Line snapped: on"),b->{mod.settings().snapEnabled=!mod.settings().snapEnabled;mod.settings().save();refresh();}).bounds(x+12,y+64,w-24,20).selected(mod.settings().snapEnabled).build());
        volume=addRenderableWidget(new AbstractSliderButton(x+12,y+90,w-24,20,Component.literal("Volume"),mod.settings().volume){
            @Override protected void updateMessage(){setMessage(Component.literal("Volume: "+Math.round(value*100)+"%"));}
            @Override protected void applyValue(){mod.settings().volume=(float)value;updateMessage();}
            private void moveKnob(double mouseX){
                int start=getX()+56,end=getRight()-40;
                value=Math.clamp((mouseX-start)/Math.max(1,end-start),0,1);applyValue();updateMessage();
            }
            @Override public void onClick(MouseButtonEvent e,boolean doubleClick){moveKnob(e.x());}
            @Override protected void onDrag(MouseButtonEvent e,double dx,double dy){moveKnob(e.x());}
            @Override public void onRelease(MouseButtonEvent e){super.onRelease(e);mod.settings().save();}
            @Override public void extractWidgetRenderState(GuiGraphicsExtractor g,int mx,int my,float tick){
                var palette=ToolkitTheme.palette();
                ToolkitTheme.fillRound(g,getX(),getY(),getWidth(),getHeight(),4,isHoveredOrFocused()?palette.hover():palette.surface());
                ToolkitTheme.outlineRound(g,getX(),getY(),getWidth(),getHeight(),4,isFocused()?palette.accent():palette.border());
                ToolkitTheme.text(g,font,"Volume",getX()+8,getY()+6,palette.text());
                String percent=Math.round(value*100)+"%";
                ToolkitTheme.text(g,font,percent,getRight()-8-ToolkitTheme.textWidth(font,percent),getY()+6,palette.muted());
                int start=getX()+56,end=getRight()-40,knob=start+(int)((end-start)*value),cy=getY()+10;
                g.fill(start,cy-1,end,cy+1,palette.track());
                g.fill(start,cy-1,knob,cy+1,palette.accentTrack());
                ToolkitTheme.rounded(g,knob-2,cy-3,4,6,2,palette.accent());
            }
        });
        volume.setMessage(Component.literal("Volume: "+Math.round(mod.settings().volume*100)+"%"));
        minus=addRenderableWidget(FlatButton.flat(Component.literal("-"),b->{mod.settings().target=Math.max(1,mod.settings().target-1);mod.settings().save();}).bounds(x+w-72,y+116,28,20).build());
        plus=addRenderableWidget(FlatButton.flat(Component.literal("+"),b->{mod.settings().target=Math.min(1000,mod.settings().target+1);mod.settings().save();}).bounds(x+w-40,y+116,28,20).build());
        testDepth=addRenderableWidget(FlatButton.flat(Component.literal("Preview depth ping"),b->mod.previewDepth()).bounds(x+12,y+142,half,20).build());
        testWarning=addRenderableWidget(FlatButton.flat(Component.literal("Preview area warning"),b->mod.previewWarning()).bounds(x+16+half,y+142,half,20).build());
        testSnap=addRenderableWidget(FlatButton.flat(Component.literal("Preview snapped line"),b->mod.previewSnap()).bounds(x+12,y+168,w-24,20).build());
        addRenderableWidget(FlatButton.flat(Component.literal("Done"),b->onClose()).bounds(x+(w-90)/2,footer,90,20).build());refresh();
    }
    private boolean fits(int yy){return yy>=y+36&&yy+20<=footer-8;}
    private void refresh(){
        scroll=Math.clamp(scroll,0,Math.max(0,y+190-(footer-8)));
        depth.setSelected(mod.settings().depthEnabled);
        warning.setSelected(mod.settings().warningEnabled);
        snap.setSelected(mod.settings().snapEnabled);
        depth.setMessage(Component.literal("Depth ping: "+(mod.settings().depthEnabled?"on":"off")));
        warning.setMessage(Component.literal("Area warning: "+(mod.settings().warningEnabled?"on":"off")));
        depth.setY(y+38-scroll);warning.setY(y+38-scroll);depth.visible=warning.visible=fits(depth.getY());
        snap.setY(y+64-scroll);snap.visible=fits(snap.getY());snap.setMessage(Component.literal("Line snapped: "+(mod.settings().snapEnabled?"on":"off")));
        volume.setY(y+90-scroll);volume.visible=fits(volume.getY());
        minus.setY(y+116-scroll);plus.setY(y+116-scroll);minus.visible=plus.visible=fits(minus.getY());
        testDepth.setY(y+142-scroll);testWarning.setY(y+142-scroll);testDepth.visible=testWarning.visible=fits(testDepth.getY());
        testSnap.setY(y+168-scroll);testSnap.visible=fits(testSnap.getY());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick){
        refresh();
        var palette=ToolkitTheme.palette();
        g.fill(0,0,width,height,palette.scrim());
        ToolkitTheme.shadow(g,x,y,w,h,6);
        ToolkitTheme.fillRound(g,x,y,w,h,6,palette.panel());
        ToolkitTheme.outlineRound(g,x,y,w,h,6,palette.border());
        g.text(font,"Fishing Pings",x+12,y+10,palette.text(),false);
        ToolkitTheme.text(g,font,"Quiet cues for depth, area and snapped lines",x+12,y+23,palette.muted());
        g.fill(x+12,y+33,x+w-12,y+34,palette.border());
        g.fill(x+12,footer-5,x+w-12,footer-4,palette.divider());
        g.enableScissor(x+8,y+36,x+w-8,footer-8);
        String targetText=ToolkitTheme.clipText(font,Component.literal("Target depth: "+String.format(java.util.Locale.ROOT,"%.0f",mod.settings().target)+" blocks"),Math.max(0,w-92));
        ToolkitTheme.text(g,font,targetText,x+12,y+122-scroll,palette.text());
        g.disableScissor();
        int maxScroll=Math.max(0,y+190-(footer-8));
        if(maxScroll>0){
            int trackTop=y+36,trackH=footer-8-trackTop;
            int thumb=Math.max(12,trackH*trackH/(trackH+maxScroll));
            int top=trackTop+scroll*(trackH-thumb)/maxScroll;
            ToolkitTheme.fillRound(g,x+w-6,trackTop,3,trackH,1,palette.track());
            ToolkitTheme.fillRound(g,x+w-6,top,3,thumb,1,palette.muted());
        }
        super.extractRenderState(g,mx,my,tick);
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){if(mx>=x&&mx<=x+w&&my>=y+36&&my<footer){scroll+=(int)(-vertical*8);refresh();return true;}return super.mouseScrolled(mx,my,horizontal,vertical);}
    @Override public void onClose(){mod.settings().save();Minecraft.getInstance().setScreenAndShow(parent);}
    @Override public boolean isPauseScreen(){return parent!=null&&parent.isPauseScreen();}
}
