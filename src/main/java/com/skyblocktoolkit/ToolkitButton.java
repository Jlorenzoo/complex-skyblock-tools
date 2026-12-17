package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Native keyboard/narration behavior, with themed actions, switches and navigation. */
public final class ToolkitButton extends Button {
    private enum Kind {
        ACTION, PRIMARY, NAV, SUB_TAB, PILL, TOGGLE, THEME, SETTING, SEASONAL, BREADCRUMB,
        STAT, SESSION, TRASH, CLOSE, CUSTOM_CARD
    }

    @FunctionalInterface
    interface CardRenderer {
        void draw(GuiGraphicsExtractor graphics, boolean highlighted);
    }

    private CardRenderer cardRenderer;
    private final Kind kind;
    private final boolean selected;
    private final BooleanSupplier state;
    private final String label, description, iconId;
    private ItemStack icon;
    private Supplier<String> value;
    private String detailValue, lastSettingValue;
    private Boolean lastToggleState;
    private boolean dropdown, warning, inlineDescription, ghost;

    void warning() { warning = true; }
    boolean hasInlineDescription() { return inlineDescription; }
    public ToolkitButton ghost() { ghost = true; return this; }
    private BooleanSupplier dropdownOpen;

    private ToolkitButton(int x, int y, int w, int h, String label, OnPress press, Kind kind,
                          boolean selected, BooleanSupplier state, ItemStack icon, String description, String iconId) {
        super(x, y, w, h, Component.literal(label), press, DEFAULT_NARRATION);
        this.kind = kind;
        this.selected = selected;
        this.state = state;
        this.icon = icon;
        this.description = description;
        this.label = label;
        this.iconId = iconId;
    }

    public static ToolkitButton action(String label, OnPress press, int x, int y, int w, int h) {
        return action(label, null, press, x, y, w, h);
    }

    public static ToolkitButton action(String label, String iconId, OnPress press, int x, int y, int w, int h) {
        return new ToolkitButton(x, y, w, h, label, press, Kind.ACTION, false, null, null, null, iconId);
    }

    static ToolkitButton launcher(int x, int y, int w, int h, OnPress press, CardRenderer renderer) {
        var button = new ToolkitButton(x, y, w, h, "Complexify", press, Kind.CUSTOM_CARD, false, null, null, null, null);
        button.cardRenderer = renderer;
        return button;
    }

    static ToolkitButton overview(String label, int x, int w, OnPress press, CardRenderer renderer) {
        var button = new ToolkitButton(x, 0, w, 1, label, press, Kind.CUSTOM_CARD, false, null, null, null, null);
        button.cardRenderer = renderer;
        return button;
    }

    public static ToolkitButton primaryAction(String label, OnPress press, int x, int y, int w, int h) {
        return new ToolkitButton(x, y, w, h, label, press, Kind.PRIMARY, true, null, null, null, null);
    }

    public static ToolkitButton pill(String label, OnPress press, int x, int y, int w, int h, boolean selected) {
        return new ToolkitButton(x, y, w, h, label, press, Kind.PILL, selected, null, null, null, null);
    }

    public static ToolkitButton subTab(String label, OnPress press, int x, int y, int w, int h, boolean selected) {
        return new ToolkitButton(x, y, w, h, label, press, Kind.SUB_TAB, selected, null, null, null, null);
    }

    public static ToolkitButton trashAction(String label, OnPress press, int x, int y, int w) {
        return new ToolkitButton(x, y, w, 20, label, press, Kind.TRASH, false, null, null, null, null);
    }

    public static ToolkitButton closeAction(String label, OnPress press, int x, int y, int size) {
        return new ToolkitButton(x, y, size, size, label, press, Kind.CLOSE, false, null, null, null, null);
    }

    public static ToolkitButton nav(String label, OnPress press, int x, int y, int w, int h, boolean selected) {
        return nav(label, null, press, x, y, w, h, selected);
    }

    public static ToolkitButton nav(String label, String iconId, OnPress press, int x, int y, int w, int h, boolean selected) {
        return new ToolkitButton(x, y, w, h, label, press, Kind.NAV, selected, null, null, null, iconId);
    }

    public static ToolkitButton toggle(String label, String description, OnPress press, int x, int y, int w, int h, BooleanSupplier state) {
        return new ToolkitButton(x, y, w, h, label, press, Kind.TOGGLE, false, state, null, description, null);
    }

    public static ToolkitButton themeSwitch(OnPress press, int x, int y, boolean lightMode) {
        return new ToolkitButton(x, y, 56, 20, lightMode ? "Light mode" : "Dark mode", press, Kind.THEME, lightMode, null, null, null, null);
    }

    public static ToolkitButton sessionCard(String date, String duration, String rate, OnPress press, int x, int y, int w) {
        var button = new ToolkitButton(x, y, w, 26, date, press, Kind.SESSION, false, null, null, duration, null);
        button.detailValue = rate;
        button.setMessage(Component.literal(date + " · " + duration + " · " + rate));
        return button;
    }

    public static ToolkitButton statCard(String label, String value, String details, ItemStack icon, boolean summary, int x, int y, int w) {
        var button = new ToolkitButton(x, y, w, summary ? 40 : 32, label, b -> {}, Kind.STAT, summary, null, icon, details, null);
        button.detailValue = value;
        button.active = false;
        button.setMessage(Component.literal(label + " · " + value + " · " + details));
        return button;
    }

    public static ToolkitButton seasonalCard(String name, String subtitle, ItemStack icon, boolean expanded, OnPress press, int x, int y, int w) {
        return new ToolkitButton(x, y, w, 32, name, press, Kind.SEASONAL, expanded, null, icon, subtitle, null);
    }

    public static ToolkitButton breadcrumb(String back, String current, OnPress press, int x, int y, int w) {
        var button = new ToolkitButton(x, y, w, 20, back, press, Kind.BREADCRUMB, false, null, null, current, null);
        button.setMessage(Component.literal(back + " / " + current));
        return button;
    }

    public static ToolkitButton setting(String label, Supplier<String> value, OnPress press, int x, int y, int w) {
        String current = value.get();
        var button = new ToolkitButton(x, y, w, 24, label + ": " + current, press, Kind.SETTING, false, null, null, label, null);
        button.value = value;
        button.lastSettingValue = current;
        return button;
    }

    public static ToolkitButton dropdown(String label, Supplier<String> value, OnPress press, int x, int y, int w) {
        var button = setting(label, value, press, x, y, w);
        button.dropdown = true;
        return button;
    }

    public ToolkitButton expanded(BooleanSupplier expanded) {
        this.dropdownOpen = expanded;
        return this;
    }

    void prepareDescription(net.minecraft.client.gui.Font font) {
        if (description == null || description.isBlank()) return;
        int available = getWidth() - (icon != null && !icon.isEmpty() ? 64 : 42);
        inlineDescription = ToolkitTheme.uiWidth(font, description, .72f) <= available;
        if (!inlineDescription) setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(description)));
    }

    public ToolkitButton sprite(ItemStack stack) {
        this.icon = stack;
        return this;
    }

    private static void renderBreadcrumb(GuiGraphicsExtractor g,net.minecraft.client.gui.Font font,int x,int y,int w,int h,boolean hover,boolean focused,boolean active,String backLabel,String currentLabel){
        var palette=ToolkitTheme.palette();
        boolean hot=hover&&active;
        if(hot)ToolkitTheme.fillRound(g,x,y,w,h,4,palette.hover());
        if(focused)ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.accent());
        int ty=y+(h-8)/2;
        String back=ToolkitTheme.clipText(font,Component.literal(backLabel),w/2);
        ToolkitTheme.text(g,font,back,x+6,ty,hot?palette.accent():palette.muted());
        int backW=ToolkitTheme.textWidth(font,back);
        int slashW=ToolkitTheme.textWidth(font,"/");
        ToolkitTheme.text(g,font,"/",x+6+backW+(12-slashW)/2,ty,palette.muted());
        int offset=backW+18;
        ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(currentLabel),Math.max(0,w-offset-6)),x+offset,ty,palette.text());
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
        var font=Minecraft.getInstance().font;boolean hover=isHoveredOrFocused()&&active;
        var palette=ToolkitTheme.palette();
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        if (kind == Kind.CUSTOM_CARD) {
            g.enableScissor(x, y, x + w, y + h);
            cardRenderer.draw(g, hover);
            g.disableScissor();
            return;
        }
        if (kind == Kind.BREADCRUMB) {
            renderBreadcrumb(g,font,x,y,w,h,isHoveredOrFocused(),isFocused(),active,label,description);
            return;
        }
        if (kind == Kind.SUB_TAB) {
            if (!selected && hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, palette.hover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
            var styled = selected ? ToolkitTheme.uiBoldText(label) : ToolkitTheme.uiText(label);
            String clipped = ToolkitTheme.ellipsize(font, styled, w - 8, ToolkitTheme.MENU_TEXT_SCALE);
            int ty = y + (h - 8) / 2;
            if (selected) {
                int tw = ToolkitTheme.boldWidth(font, clipped, ToolkitTheme.MENU_TEXT_SCALE);
                ToolkitTheme.drawBoldText(g, font, clipped, x + (w - tw) / 2, ty, palette.accent(), ToolkitTheme.MENU_TEXT_SCALE, false);
                g.fill(x + 6, y + h - 2, x + w - 6, y + h, palette.accentTrack());
            } else {
                ToolkitTheme.text(g, font, clipped, x + (w - ToolkitTheme.textWidth(font, clipped)) / 2, ty,
                    hover ? palette.text() : palette.muted());
            }
            return;
        }
        if (kind == Kind.PRIMARY) {
            int fill=active?(hover?palette.accent():palette.accentTrack()):palette.surface();
            ToolkitTheme.fillRound(g,x,y,w,h,4,fill);
            if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.text());
            String text=ToolkitTheme.ellipsize(font,ToolkitTheme.uiBoldText(getMessage().getString()),Math.max(0,w-16),ToolkitTheme.MENU_TEXT_SCALE);
            int tw=ToolkitTheme.boldWidth(font,text,ToolkitTheme.MENU_TEXT_SCALE);
            ToolkitTheme.drawBoldText(g,font,text,x+(w-tw)/2,y+(h-8)/2,active?palette.onAccent():palette.muted(),ToolkitTheme.MENU_TEXT_SCALE,false);
            return;
        }
        if (kind == Kind.SETTING) {
            String current=value.get();
            if(!current.equals(lastSettingValue)){
                lastSettingValue=current;
                setMessage(Component.literal(description+": "+current));
            }
            boolean open=dropdown&&dropdownOpen!=null&&dropdownOpen.getAsBoolean();
            if (hover || open) {
                ToolkitTheme.fillRound(g, x, y, w, h, 4, open ? palette.accentSurface() : palette.hover());
            }
            if (isFocused() || warning) {
                ToolkitTheme.outlineRound(g, x, y, w, h, 4, isFocused() ? palette.accent() : palette.gold());
            }
            boolean hasSprite=icon!=null&&!icon.isEmpty();
            int textX=x+(hasSprite?28:6);
            if(hasSprite)ToolkitTheme.drawItem(g,icon,x+6,y+(h-14)/2,14);
            int arrowSpace=dropdown?14:0;
            int maxValW=Math.max(40,w/2);
            String clipped=ToolkitTheme.clipText(font,Component.literal(current),Math.max(0,maxValW-arrowSpace-6));
            int valW=ToolkitTheme.textWidth(font,clipped);
            int valX=x+w-6-arrowSpace-valW;
            int ty=y+(h-8)/2;
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),Math.max(0,valX-textX-8)),textX,ty,palette.text());
            ToolkitTheme.text(g,font,clipped,valX,ty,warning?palette.gold():(hover||open)?palette.accent():palette.muted());
            if(dropdown){
                int ax=x+w-6,cy=y+h/2;
                int cc=(hover||open)?palette.accent():palette.muted();
                if(open){
                    g.fill(ax-6,cy-1,ax-3,cy,cc);
                    g.fill(ax-7,cy,ax-2,cy+1,cc);
                    g.fill(ax-8,cy+1,ax-1,cy+2,cc);
                }else{
                    g.fill(ax-8,cy-1,ax-1,cy,cc);
                    g.fill(ax-7,cy,ax-2,cy+1,cc);
                    g.fill(ax-6,cy+1,ax-3,cy+2,cc);
                }
            }
            return;
        }
        if (kind == Kind.PILL) {
            int fill=selected?(hover?palette.hover():palette.accentSurface()):(hover?palette.hover():palette.surface());
            ToolkitTheme.fillRound(g,x,y,w,h,4,fill);
            if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.accent());
            String text=ToolkitTheme.clipText(font,Component.literal(label),Math.max(0,w-12));
            int textColor=selected?palette.accent():active?palette.text():palette.muted();
            ToolkitTheme.text(g,font,text,x+(w-ToolkitTheme.textWidth(font,text))/2,y+(h-8)/2,textColor);
            return;
        }
        if (kind == Kind.THEME) {
            ToolkitTheme.fillRound(g,x,y,w,h,4,palette.recessed());
            if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.accent());
            int segment=w/2;
            int segW=selected?segment:w-segment;
            ToolkitTheme.fillRound(g,x+(selected?0:segment),y,segW,h,4,palette.accentTrack());
            ToolkitTheme.navIcon(g,"sun",x+(segment-10)/2,y+(h-10)/2,10,selected?palette.onAccent():palette.muted());
            ToolkitTheme.navIcon(g,"moon",x+segment+(w-segment-10)/2,y+(h-10)/2,10,selected?palette.muted():palette.onAccent());
            return;
        }
        if (kind == Kind.NAV) {
            boolean compact = w < 72;
            if (selected || hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, selected ? palette.accentSurface() : palette.hover());
            if (selected) {
                if (compact) g.fill(x + 4, y + h - 2, x + w - 4, y + h, palette.accentTrack());
                else g.fill(x, y + 4, x + 2, y + h - 4, palette.accentTrack());
            }
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
            int color = selected ? palette.accent() : hover ? palette.text() : palette.muted();
            if (iconId != null) {
                ToolkitTheme.navIcon(g, iconId, compact ? x + (w - 12) / 2 : x + 9, y + (h - 12) / 2, 12, color);
                if (compact) return;
            }
            int pad = iconId != null ? 28 : 6;
            int ty = y + (h - 8) / 2;
            if (selected) ToolkitTheme.boldLabel(g, font, label, x + pad, ty, w - pad - 4, color, .93f);
            else ToolkitTheme.text(g, font, ToolkitTheme.ellipsize(font, ToolkitTheme.uiText(label), w - pad - 4, .93f),
                x + pad, ty, color, .93f);
            return;
        }
        if (kind == Kind.CLOSE) {
            if(hover)ToolkitTheme.fillRound(g,x,y,w,h,4,palette.hover());
            if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,4,palette.accent());
            int cx=x+w/2,cy=y+h/2,color=hover?palette.text():palette.muted();
            ToolkitTheme.line(g,cx-3,cy-3,cx+3,cy+3,color);
            ToolkitTheme.line(g,cx-3,cy+3,cx+3,cy-3,color);
            return;
        }
        if (kind == Kind.ACTION || kind == Kind.TRASH) {
            if (!ghost || hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, hover ? palette.hover() : palette.surface());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
        }
        if (kind == Kind.TRASH) {
            int cx=x+w/2,cy=y+h/2,color=hover?palette.error():palette.muted();
            g.fill(cx-1,cy-5,cx+2,cy-4,color);
            g.fill(cx-5,cy-4,cx+6,cy-3,color);
            g.fill(cx-4,cy-2,cx-3,cy+4,color);
            g.fill(cx+4,cy-2,cx+5,cy+4,color);
            g.fill(cx-4,cy+4,cx+5,cy+5,color);
            g.fill(cx-1,cy-1,cx,cy+3,color);
            g.fill(cx+1,cy-1,cx+2,cy+3,color);
            return;
        }
        if (kind == Kind.TOGGLE) {
            if (hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, palette.hover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
            boolean enabled=state.getAsBoolean();
            if(lastToggleState==null||lastToggleState!=enabled){
                lastToggleState=enabled;
                setMessage(Component.literal(label+": "+(enabled?"on":"off")));
            }
            boolean hasSprite=icon!=null&&!icon.isEmpty();
            int textX=x+(hasSprite?28:6);
            if(hasSprite)ToolkitTheme.drawItem(g,icon,x+6,y+(h-14)/2,14);
            int cy=y+h/2;
            int maxLabelW=Math.max(12,w-(hasSprite?64:42));
            boolean explain = inlineDescription;
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), maxLabelW),
                textX, y + (explain ? 3 : (h - 8) / 2), palette.text());
            if (explain) ToolkitTheme.text(g, font, description, textX, y + 15, palette.muted(), .72f);
            ToolkitTheme.fillRound(g,x+w-30,cy-6,24,12,6,enabled?palette.accentTrack():palette.track());
            ToolkitTheme.circle(g,x+w-(enabled?16:28),cy-4,8,palette.onAccent());return;
        }
        if (kind == Kind.SEASONAL) {
            ToolkitTheme.fillRound(g, x, y, w, h, 6, hover ? palette.hover() : palette.surface());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 6, palette.accent());
            boolean hasIcon = icon != null && !icon.isEmpty();
            if (hasIcon) {
                ToolkitTheme.itemBadge(g, x + 10, y + 4, 24, selected || hover || isFocused());
                g.item(icon, x + 14, y + (h - 16) / 2);
            }
            int textX = x + (hasIcon ? 42 : 12);
            int maxTextW = w - (hasIcon ? 62 : 30);
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), maxTextW),
                textX, y + 6, selected ? palette.accent() : palette.text());
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(description), maxTextW),
                textX, y + 18, palette.muted());
            ToolkitTheme.text(g, font, selected ? "v" : ">", x + w - 14, y + (h - 8) / 2,
                hover ? palette.accent() : palette.muted());
            return;
        }
        if (kind == Kind.STAT || kind == Kind.SESSION) {
            int fill=selected?palette.accentSurface():hover?palette.hover():palette.surface();
            ToolkitTheme.fillRound(g,x,y,w,h,6,fill);
            if(isFocused())ToolkitTheme.outlineRound(g,x,y,w,h,6,palette.accent());
            if (kind == Kind.STAT && selected) {
                ToolkitTheme.fillRound(g,x+4,y+5,2,h-10,1,palette.brand());
            }
            if (kind == Kind.SESSION) {
                int textY=y+(h-8)/2;
                int rateWidth=ToolkitTheme.textWidth(font,detailValue);
                int rateX=x+w-rateWidth-24;
                String date=ToolkitTheme.clipText(font,Component.literal(label),w/3);
                int durationX=Math.max(x+w/3+8,x+20+ToolkitTheme.textWidth(font,date));
                ToolkitTheme.text(g,font,date,x+12,textY,palette.text());
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),rateX-durationX-8),durationX,textY,palette.muted());
                ToolkitTheme.text(g,font,detailValue,rateX,textY,palette.accent());
                ToolkitTheme.text(g,font,">",x+w-14,textY,hover?palette.accent():palette.muted());
            }else{
                g.item(icon,x+12,y+(h-16)/2);
                int textX=x+35;
                int valueX=x+w-12-ToolkitTheme.textWidth(font,detailValue);
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),valueX-textX-8),textX,y+(selected?9:6),palette.text());
                ToolkitTheme.text(g,font,detailValue,valueX,y+(selected?9:6),selected?palette.accent():palette.text());
                ToolkitTheme.hint(g,font,description,textX,y+(selected?24:18),w-47);
            }
            return;
        }
        String text=ToolkitTheme.clipText(font,getMessage(),w-(iconId!=null?26:w<=24?4:16));
        int tw=ToolkitTheme.textWidth(font,text);
        if(iconId!=null){
            int totalW=14+tw;
            int sx=x+(w-totalW)/2;
            ToolkitTheme.navIcon(g,iconId,sx,y+(h-10)/2,10,active?(hover?palette.accent():palette.text()):palette.muted());
            ToolkitTheme.text(g,font,text,sx+14,y+(h-8)/2,active?palette.text():palette.muted());
            return;
        }
        ToolkitTheme.text(g,font,text,x+(w-tw)/2,y+(h-8)/2,active?palette.text():palette.muted());
    }
}
