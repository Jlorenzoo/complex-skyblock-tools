package com.moneybooster;
import com.skyblocktoolkit.ToolkitTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
/** Native button input/narration with rounded ToolkitTheme surfaces, 1px borders and selection state. */
public final class FlatButton extends Button {
    private boolean selected;
    private FlatButton(int x,int y,int w,int h,Component label,OnPress press,boolean selected) {
        super(x,y,w,h,label,press,DEFAULT_NARRATION);
        this.selected=selected;
    }
    public static Builder flat(Component label,OnPress press) { return new Builder(label,press); }
    public void setSelected(boolean selected) { this.selected=selected; }
    public boolean isSelected() { return selected; }
    public static final class Builder {
        private final Component label; private final OnPress press; private int x,y,w,h; private boolean selected;
        Builder(Component label,OnPress press) { this.label=label;this.press=press; }
        public Builder bounds(int x,int y,int w,int h) { this.x=x;this.y=y;this.w=w;this.h=h;return this; }
        public Builder selected(boolean selected) { this.selected=selected;return this; }
        public FlatButton build() { return new FlatButton(x,y,w,h,label,press,selected); }
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick) {
        var palette=ToolkitTheme.palette();
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        boolean hover=isHoveredOrFocused()&&active;
        int fill=selected?(hover?palette.hover():palette.accentSurface()):(hover?palette.hover():palette.surface());
        int outline=selected?palette.accentTrack():(isFocused()?palette.accent():palette.border());
        ToolkitTheme.fillRound(g,x,y,w,h,3,fill);
        ToolkitTheme.outlineRound(g,x,y,w,h,3,outline);
        if (getMessage().getString().isEmpty()) return;
        var font=Minecraft.getInstance().font;
        String clipped=ToolkitTheme.clipText(font,getMessage(),Math.max(0,w-12));
        int textColor=selected?palette.accent():(active?palette.text():palette.muted());
        ToolkitTheme.text(g,font,clipped,x+(w-ToolkitTheme.textWidth(font,clipped))/2,y+(h-8)/2,textColor);
    }
}
