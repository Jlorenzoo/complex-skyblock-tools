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
    private boolean dropdown, warning, inlineDescription;

    void warning() { warning = true; }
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

    static ToolkitButton launcher(int x, int y, int w, OnPress press, CardRenderer renderer) {
        var button = new ToolkitButton(x, y, w, 20, "Complexify", press, Kind.CUSTOM_CARD, false, null, null, null, null);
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
        var button = new ToolkitButton(x, y, w, 20, label + ": " + current, press, Kind.SETTING, false, null, null, label, null);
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
        int available = getWidth() - (icon != null && !icon.isEmpty() ? 58 : 44);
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
        int borderColor=focused?palette.accent():hot?palette.accentTrack():palette.border();
        ToolkitTheme.card(g,x,y,w,h,5,hot?palette.hover():palette.surface(),borderColor);
        String back=ToolkitTheme.clipText(font,Component.literal(backLabel),w/2);
        ToolkitTheme.text(g,font,back,x+7,y+6,hot?palette.accent():palette.muted());
        int backW=ToolkitTheme.textWidth(font,back);
        int slashW=ToolkitTheme.textWidth(font,"/");
        ToolkitTheme.text(g,font,"/",x+7+backW+(12-slashW)/2,y+6,palette.muted());
        int offset=backW+19;
        ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(currentLabel),Math.max(0,w-offset-8)),x+offset,y+6,palette.text());
    }
    @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float tick){
        var font=Minecraft.getInstance().font;boolean hover=isHoveredOrFocused()&&active;
        var palette=ToolkitTheme.palette();
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();
        int borderColor=isFocused()?palette.accent():hover?palette.accentTrack():palette.border();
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
            if (selected || hover) ToolkitTheme.fillRound(g, x, y, w, h, 5, selected ? palette.surface() : palette.hover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            var styled = selected ? ToolkitTheme.uiBoldText(label) : ToolkitTheme.uiText(label);
            String clipped = ToolkitTheme.ellipsize(font, styled, w - 6, ToolkitTheme.MENU_TEXT_SCALE);
            if (selected) {
                int tw = ToolkitTheme.boldWidth(font, clipped, ToolkitTheme.MENU_TEXT_SCALE);
                ToolkitTheme.drawBoldText(g, font, clipped, x + (w - tw) / 2, y + 5, palette.accent(), ToolkitTheme.MENU_TEXT_SCALE, false);
            } else {
                ToolkitTheme.text(g, font, clipped, x + (w - ToolkitTheme.textWidth(font, clipped)) / 2, y + 5,
                    hover ? palette.text() : palette.muted());
            }
            return;
        }
        if (kind == Kind.PRIMARY) {
            int fill=active?(hover?palette.accent():palette.accentTrack()):palette.surface();
            int outline=isFocused()?palette.text():active?palette.accent():palette.border();
            ToolkitTheme.card(g,x,y,w,h,5,fill,outline);
            String text=ToolkitTheme.clipText(font,getMessage(),Math.max(0,w-12));
            ToolkitTheme.text(g,font,text,x+(w-ToolkitTheme.textWidth(font,text))/2,y+(h-8)/2,active?palette.onAccent():palette.muted());
            return;
        }
        if (kind == Kind.SETTING) {
            String current=value.get();
            if(!current.equals(lastSettingValue)){
                lastSettingValue=current;
                setMessage(Component.literal(description+": "+current));
            }
            boolean open=dropdown&&dropdownOpen!=null&&dropdownOpen.getAsBoolean();
            int cardBorder=open||isFocused()?palette.accent():warning?palette.gold():hover?palette.accentTrack():palette.border();
            ToolkitTheme.fillRound(g, x, y, w, h, 5, hover ? palette.hover() : palette.surface());
            if (hover || open || warning || isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, cardBorder);
            boolean hasSprite=icon!=null&&!icon.isEmpty();
            int textX=x+(hasSprite?22:8);
            if(hasSprite)ToolkitTheme.drawItem(g,icon,x+5,y+(h-12)/2,12);
            int arrowSpace=dropdown?13:0;
            int valueWidth=Math.min(w/2,Math.max(60,ToolkitTheme.textWidth(font,current)+16+arrowSpace));
            ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),Math.max(0,w-valueWidth-(hasSprite?28:14))),textX,y+6,palette.text());
            ToolkitTheme.fillRound(g,x+w-valueWidth-2,y+2,valueWidth,16,4,open?palette.accentSurface():palette.recessed());

            String clipped=ToolkitTheme.clipText(font,Component.literal(current),valueWidth-12-arrowSpace);
            ToolkitTheme.text(g,font,clipped,x+w-2-(valueWidth+arrowSpace+ToolkitTheme.textWidth(font,clipped))/2,y+6,warning?palette.gold():palette.accent());
            if(dropdown){
                int ax=x+w-2;
                if(open){
                    g.fill(ax-10,y+8,ax-7,y+9,palette.accent());
                    g.fill(ax-11,y+9,ax-6,y+10,palette.accent());
                    g.fill(ax-12,y+10,ax-5,y+11,palette.accent());
                }else{
                    g.fill(ax-12,y+8,ax-5,y+9,palette.accent());
                    g.fill(ax-11,y+9,ax-6,y+10,palette.accent());
                    g.fill(ax-10,y+10,ax-7,y+11,palette.accent());
                }
            }
            return;
        }
        if (kind == Kind.PILL) {
            int fill=selected?(hover?palette.hover():palette.accentSurface()):(hover?palette.hover():palette.surface());
            int pillBorder=isFocused()?palette.accent():selected?(hover?palette.accent():palette.accentTrack()):(hover?palette.accentTrack():palette.border());
            ToolkitTheme.card(g,x,y,w,h,5,fill,pillBorder);
            String text=ToolkitTheme.clipText(font,Component.literal(label),Math.max(0,w-10));
            int textColor=selected?palette.accent():active?palette.text():palette.muted();
            ToolkitTheme.text(g,font,text,x+(w-ToolkitTheme.textWidth(font,text))/2,y+(h-8)/2,textColor);
            return;
        }
        if (kind == Kind.THEME) {
            ToolkitTheme.fillRound(g,x,y,w,h,h/2,palette.recessed());
            ToolkitTheme.outlineRound(g,x,y,w,h,h/2,isFocused()?palette.accent():hover?palette.accentTrack():palette.border());
            int segment=(w-4)/2;
            ToolkitTheme.fillRound(g,x+2+(selected?0:segment),y+2,segment,h-4,(h-4)/2,palette.accentTrack());
            ToolkitTheme.navIcon(g,"sun",x+2+(segment-10)/2,y+(h-10)/2,10,selected?palette.onAccent():palette.muted());
            ToolkitTheme.navIcon(g,"moon",x+2+segment+(segment-10)/2,y+(h-10)/2,10,selected?palette.muted():palette.onAccent());
            return;
        }
        if (kind == Kind.NAV) {
            boolean compact = w < 72;
            if (selected || hover) ToolkitTheme.fillRound(g, x, y, w, h, 5, selected ? palette.accentTrack() : palette.hover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.text());
            int color = selected ? palette.onAccent() : hover ? palette.text() : palette.muted();
            if (iconId != null) {
                ToolkitTheme.navIcon(g, iconId, compact ? x + (w - 12) / 2 : x + 7, y + (h - 12) / 2, 12, color);
                if (compact) return;
            }
            int pad = iconId != null ? 25 : 4;
            if (selected) ToolkitTheme.boldLabel(g, font, label, x + pad, y + 5, w - pad - 3, color, .93f);
            else ToolkitTheme.text(g, font, ToolkitTheme.ellipsize(font, ToolkitTheme.uiText(label), w - pad - 3, .93f),
                x + pad, y + 5, color, .93f);
            return;
        }
        if (kind == Kind.CLOSE) {
            if(hover)ToolkitTheme.fillRound(g,x,y,w,h,4,palette.hover());
            if(isFocused()||hover)ToolkitTheme.outlineRound(g,x,y,w,h,4,isFocused()?palette.accent():palette.border());
            int cx=x+w/2,cy=y+h/2,color=hover?palette.text():palette.muted();
            ToolkitTheme.line(g,cx-3,cy-3,cx+3,cy+3,color);
            ToolkitTheme.line(g,cx-3,cy+3,cx+3,cy-3,color);
            return;
        }
        if (kind != Kind.SEASONAL && kind != Kind.STAT && kind != Kind.SESSION) {
            ToolkitTheme.fillRound(g, x, y, w, h, 5, hover ? palette.hover() : palette.surface());
            if (hover || isFocused() || kind != Kind.TOGGLE) ToolkitTheme.outlineRound(g, x, y, w, h, 5, borderColor);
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
            boolean enabled=state.getAsBoolean();
            if(lastToggleState==null||lastToggleState!=enabled){
                lastToggleState=enabled;
                setMessage(Component.literal(label+": "+(enabled?"on":"off")));
            }
            boolean hasSprite=icon!=null&&!icon.isEmpty();
            int textX=x+(hasSprite?22:8);
            if(hasSprite)ToolkitTheme.drawItem(g,icon,x+5,y+(h-12)/2,12);
            int cy=y+h/2;
            int maxLabelW=Math.max(12,w-(hasSprite?58:44));
            boolean explain = inlineDescription;
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), maxLabelW),
                textX, y + (explain ? 2 : (h - 8) / 2), palette.text());
            if (explain) ToolkitTheme.text(g, font, description, textX, y + 11, palette.muted(), .72f);
            ToolkitTheme.fillRound(g,x+w-30,cy-6,24,12,6,enabled?palette.accentTrack():palette.track());

            ToolkitTheme.circle(g,x+w-(enabled?16:28),cy-4,8,palette.onAccent());return;
        }
        if (kind == Kind.SEASONAL) {
            ToolkitTheme.card(g, x, y, w, h, 6, hover ? palette.hover() : palette.surface(),
                selected && !hover && !isFocused() ? palette.elevatedBorder() : borderColor);
            boolean hasIcon = icon != null && !icon.isEmpty();
            if (hasIcon) {
                ToolkitTheme.itemBadge(g, x + 6, y + 4, 24, selected || hover || isFocused());
                g.item(icon, x + 10, y + (h - 16) / 2);
            }
            int textX = x + (hasIcon ? 36 : 8);
            int maxTextW = w - (hasIcon ? 54 : 26);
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
            int outline=isFocused()?palette.accent():selected||hover?palette.accentTrack():palette.border();
            ToolkitTheme.card(g,x,y,w,h,6,fill,outline);
            if (kind == Kind.STAT && selected) {
                ToolkitTheme.fillRound(g,x+3,y+5,2,h-10,1,palette.brand());
            }
            if (kind == Kind.SESSION) {
                int textY=y+(h-8)/2;
                int rateWidth=ToolkitTheme.textWidth(font,detailValue);
                int rateX=x+w-rateWidth-24;
                String date=ToolkitTheme.clipText(font,Component.literal(label),w/3);
                int durationX=Math.max(x+w/3+8,x+16+ToolkitTheme.textWidth(font,date));
                ToolkitTheme.text(g,font,date,x+8,textY,palette.text());
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(description),rateX-durationX-8),durationX,textY,palette.muted());
                ToolkitTheme.text(g,font,detailValue,rateX,textY,palette.accent());
                ToolkitTheme.text(g,font,">",x+w-14,textY,hover?palette.accent():palette.muted());
            }else{
                g.item(icon,x+9,y+(h-16)/2);
                int textX=x+32;
                int valueX=x+w-10-ToolkitTheme.textWidth(font,detailValue);
                ToolkitTheme.text(g,font,ToolkitTheme.clipText(font,Component.literal(label),valueX-textX-8),textX,y+(selected?9:6),palette.text());
                ToolkitTheme.text(g,font,detailValue,valueX,y+(selected?9:6),selected?palette.accent():palette.text());
                ToolkitTheme.hint(g,font,description,textX,y+(selected?24:18),w-42);
            }
            return;
        }
        String text=ToolkitTheme.clipText(font,getMessage(),w-(iconId!=null?24:12));
        int tw=ToolkitTheme.textWidth(font,text);
        if(iconId!=null){
            int totalW=13+tw;
            int sx=x+(w-totalW)/2;
            ToolkitTheme.navIcon(g,iconId,sx,y+(h-9)/2,active?(hover?palette.accent():palette.text()):palette.muted());
            ToolkitTheme.text(g,font,text,sx+13,y+(h-8)/2,active?palette.text():palette.muted());
            return;
        }
        ToolkitTheme.text(g,font,text,x+(w-tw)/2,y+(h-8)/2,active?palette.text():palette.muted());
    }
}
