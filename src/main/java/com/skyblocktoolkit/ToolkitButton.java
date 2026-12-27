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
        ACTION, PRIMARY, CHEVRON, NAV, SUB_TAB, PILL, TOGGLE, THEME, SETTING, SEASONAL, BREADCRUMB,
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
    private boolean dropdown, warning, ghost;

    void warning() { warning = true; }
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
        return new ToolkitButton(x, y, 20, 20, lightMode ? "Light mode" : "Dark mode", press, Kind.THEME, lightMode, null, null, null, null);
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
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(back)));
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

    static ToolkitButton chevron(boolean right, OnPress press, int x, int y, int w, int h) {
        return new ToolkitButton(x, y, w, h, right ? ">" : "<", press, Kind.CHEVRON, right, null, null, null, null);
    }

    static void drawChevron(GuiGraphicsExtractor g, int x, int y, boolean right, int color) {
        int d = right ? 1 : -1;
        ToolkitTheme.line(g, x - d, y - 3, x + 2 * d, y, color);
        ToolkitTheme.line(g, x - d, y + 3, x + 2 * d, y, color);
    }

    public ToolkitButton sprite(ItemStack stack) {
        this.icon = stack;
        return this;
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
            if (hover) ToolkitTheme.fillRound(g, x, y, 20, h, 5, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            drawChevron(g, x + 10, y + h / 2, false, hover ? palette.accent() : palette.muted());
            ToolkitTheme.boldLabel(g, font, description, x + 24, y + 5, w - 24, palette.text(), 1f);
            return;
        }
        if (kind == Kind.CHEVRON) {
            if (hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
            drawChevron(g, x + w / 2, y + h / 2, selected, hover ? palette.accent() : palette.muted());
            return;
        }
        if (kind == Kind.SUB_TAB) {
            if (!selected && hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
            var styled = selected ? ToolkitTheme.uiBoldText(label) : ToolkitTheme.uiText(label);
            String clipped = ToolkitTheme.ellipsize(font, styled, w - 8, ToolkitTheme.MENU_TEXT_SCALE);
            int ty = y + (h - 7) / 2;
            if (selected) {
                int tw = ToolkitTheme.boldWidth(font, clipped, ToolkitTheme.MENU_TEXT_SCALE);
                ToolkitTheme.drawBoldText(g, font, clipped, x + (w - tw) / 2, ty, palette.text(), ToolkitTheme.MENU_TEXT_SCALE, false);
                int barW = Math.max(18, Math.min(w - 12, tw + 10));
                ToolkitTheme.fillRound(g, x + (w - barW) / 2, y + h - 2, barW, 2, 1, palette.accentTrack());
            } else {
                ToolkitTheme.text(g, font, clipped, x + (w - ToolkitTheme.textWidth(font, clipped)) / 2, ty,
                    hover ? palette.text() : palette.muted());
            }
            return;
        }
        if (kind == Kind.PRIMARY) {
            int fill = active ? (hover ? palette.accent() : (palette.accentTrack() & 0xFFFFFF) | 0xD8000000) : palette.hubSurface();
            ToolkitTheme.fillRound(g, x, y, w, h, 5, fill);
            if (active) ToolkitTheme.outlineRound(g, x, y, w, h, 5, isFocused() ? palette.text() : 0x28FFFFFF);
            else ToolkitTheme.outlineRound(g, x, y, w, h, 5, isFocused() ? palette.accent() : palette.glassBorder());
            String text = ToolkitTheme.ellipsize(font, ToolkitTheme.uiBoldText(getMessage().getString()), Math.max(0, w - 16), ToolkitTheme.MENU_TEXT_SCALE);
            int tw = ToolkitTheme.boldWidth(font, text, ToolkitTheme.MENU_TEXT_SCALE);
            ToolkitTheme.drawBoldText(g, font, text, x + (w - tw) / 2, y + (h - 7) / 2, active ? palette.onAccent() : palette.muted(), ToolkitTheme.MENU_TEXT_SCALE, false);
            return;
        }
        if (kind == Kind.SETTING) {
            String current = value.get();
            if (!current.equals(lastSettingValue)) {
                lastSettingValue = current;
                setMessage(Component.literal(description + ": " + current));
            }
            boolean open = dropdown && dropdownOpen != null && dropdownOpen.getAsBoolean();
            if (hover || open) ToolkitTheme.fillRound(g, x, y, w, h, 5, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            int textX = x + 6;
            int arrowSpace = dropdown ? 14 : 0;
            int maxValW = Math.max(40, w / 2);
            String display = warning && current.endsWith(" · Shared") ? current.substring(0, current.length() - 9) : current;
            String clipped = ToolkitTheme.clipText(font, Component.literal(display), Math.max(0, maxValW - arrowSpace - 8));
            int valW = ToolkitTheme.textWidth(font, clipped);
            int valX = x + w - 8 - arrowSpace - valW;
            int ty = y + (h - 7) / 2;
            int fieldW = Math.min(maxValW, Math.max(Math.min(64, w / 3), valW + arrowSpace + 14));
            int fieldX = x + w - fieldW;
            ToolkitTheme.fillRound(g, fieldX, y + 2, fieldW, h - 4, 5, palette.surface());
            ToolkitTheme.outlineRound(g, fieldX, y + 2, fieldW, h - 4, 5, open ? palette.accent() : palette.border());
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(description), Math.max(0, fieldX - textX - 6)), textX, ty, palette.text());
            ToolkitTheme.text(g, font, clipped, valX, ty, warning ? palette.gold() : (hover || open) ? palette.text() : palette.muted());
            if (dropdown) {
                int ax = x + w - 8, cy = y + h / 2;
                int cc = (hover || open) ? palette.accent() : palette.muted();
                if (open) {
                    g.fill(ax - 6, cy - 1, ax - 3, cy, cc);
                    g.fill(ax - 7, cy, ax - 2, cy + 1, cc);
                    g.fill(ax - 8, cy + 1, ax - 1, cy + 2, cc);
                } else {
                    g.fill(ax - 8, cy - 1, ax - 1, cy, cc);
                    g.fill(ax - 7, cy, ax - 2, cy + 1, cc);
                    g.fill(ax - 6, cy + 1, ax - 3, cy + 2, cc);
                }
            }
            return;
        }
        if (kind == Kind.PILL) {
            int fill = selected ? (palette.lightMode() ? 0x1614171F : 0x1CFFFFFF) : (hover ? palette.hubHover() : palette.hubSurface());
            ToolkitTheme.fillRound(g, x, y, w, h, 5, fill);
            ToolkitTheme.outlineRound(g, x, y, w, h, 5, isFocused() ? palette.accent() : selected ? palette.accentTrack() : palette.glassBorder());
            String text = ToolkitTheme.clipText(font, Component.literal(label), Math.max(0, w - 12));
            int textColor = selected ? palette.text() : active ? palette.text() : palette.muted();
            ToolkitTheme.text(g, font, text, x + (w - ToolkitTheme.textWidth(font, text)) / 2, y + (h - 7) / 2, textColor);
            return;
        }
        if (kind == Kind.THEME) {
            if (hover) ToolkitTheme.fillRound(g, x, y, w, h, 5, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            ToolkitTheme.navIcon(g, selected ? "moon" : "sun", x + 5, y + 5, 10, hover ? palette.accent() : palette.muted());
            return;
        }
        if (kind == Kind.NAV) {
            boolean compact = w < 72;
            if (selected) {
                ToolkitTheme.fillRound(g, x, y, w, h, 5, palette.lightMode() ? 0x1214171F : 0x14FFFFFF);
                if (compact) ToolkitTheme.fillRound(g, x + 6, y + h - 2, w - 12, 2, 1, palette.accentTrack());
                else ToolkitTheme.fillRound(g, x + 1, y + 4, 2, h - 8, 1, palette.accentTrack());
            } else if (hover) {
                ToolkitTheme.fillRound(g, x, y, w, h, 5, palette.hubHover());
            }
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            int iconColor = selected ? palette.accent() : hover ? palette.text() : palette.muted();
            int textColor = selected || hover ? palette.text() : palette.muted();
            if (iconId != null) {
                ToolkitTheme.navIcon(g, iconId, compact ? x + (w - 11) / 2 : x + 9, y + (h - 11) / 2, 11, iconColor);
                if (compact) return;
            }
            int pad = iconId != null ? 27 : 6;
            int ty = y + (h - 7) / 2;
            float navScale = .82f;
            if (selected) ToolkitTheme.boldLabel(g, font, label, x + pad, ty, w - pad - 4, textColor, navScale);
            else ToolkitTheme.text(g, font, ToolkitTheme.ellipsize(font, ToolkitTheme.uiText(label), w - pad - 4, navScale),
                x + pad, ty, textColor, navScale);
            return;
        }
        if (kind == Kind.CLOSE) {
            if (hover) ToolkitTheme.fillRound(g, x, y, w, h, 4, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 4, palette.accent());
            int cx = x + w / 2, cy = y + h / 2, color = hover ? palette.text() : palette.muted();
            ToolkitTheme.line(g, cx - 3, cy - 3, cx + 3, cy + 3, color);
            ToolkitTheme.line(g, cx - 3, cy + 3, cx + 3, cy - 3, color);
            return;
        }
        if (kind == Kind.ACTION || kind == Kind.TRASH) {
            if (!ghost || hover) {
                ToolkitTheme.fillRound(g, x, y, w, h, 5, hover ? palette.hubHover() : palette.hubSurface());
                ToolkitTheme.outlineRound(g, x, y, w, h, 5, isFocused() ? palette.accent() : palette.glassBorder());
            } else if (isFocused()) {
                ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            }
        }
        if (kind == Kind.TRASH) {
            int cx = x + w / 2, cy = y + h / 2, color = hover ? palette.error() : palette.muted();
            g.fill(cx - 1, cy - 5, cx + 2, cy - 4, color);
            g.fill(cx - 5, cy - 4, cx + 6, cy - 3, color);
            g.fill(cx - 4, cy - 2, cx - 3, cy + 4, color);
            g.fill(cx + 4, cy - 2, cx + 5, cy + 4, color);
            g.fill(cx - 4, cy + 4, cx + 5, cy + 5, color);
            g.fill(cx - 1, cy - 1, cx, cy + 3, color);
            g.fill(cx + 1, cy - 1, cx + 2, cy + 3, color);
            return;
        }
        if (kind == Kind.TOGGLE) {
            if (hover) ToolkitTheme.fillRound(g, x, y, w, h, 5, palette.hubHover());
            if (isFocused()) ToolkitTheme.outlineRound(g, x, y, w, h, 5, palette.accent());
            boolean enabled = state.getAsBoolean();
            if (lastToggleState == null || lastToggleState != enabled) {
                lastToggleState = enabled;
                setMessage(Component.literal(label + ": " + (enabled ? "on" : "off")));
            }
            int cy = y + h / 2;
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), Math.max(12, w - 42)),
                    x + 6, y + (h - 7) / 2, palette.text());
            int pillX = x + w - 30, pillY = cy - 6;
            if (enabled) {
                ToolkitTheme.fillRound(g, pillX, pillY, 24, 12, 6, (palette.accentTrack() & 0xFFFFFF) | 0xDE000000);
                ToolkitTheme.circle(g, x + w - 16, cy - 4, 8, palette.onAccent());
            } else {
                ToolkitTheme.fillRound(g, pillX, pillY, 24, 12, 6, palette.lightMode() ? 0x1C14171F : 0x1AFFFFFF);
                ToolkitTheme.outlineRound(g, pillX, pillY, 24, 12, 6, palette.glassBorder());
                ToolkitTheme.circle(g, x + w - 28, cy - 4, 8, palette.lightMode() ? 0xFFFFFFFF : 0xD8FFFFFF);
            }
            return;
        }
        if (kind == Kind.SEASONAL) {
            ToolkitTheme.fillRound(g, x, y, w, h, 6, hover ? palette.hubHover() : palette.hubSurface());
            ToolkitTheme.outlineRound(g, x, y, w, h, 6, isFocused() ? palette.accent() : palette.glassBorder());
            boolean hasIcon = icon != null && !icon.isEmpty();
            if (hasIcon) {
                ToolkitTheme.itemBadge(g, x + 10, y + 4, 24, selected || hover || isFocused());
                g.item(icon, x + 14, y + (h - 16) / 2);
            }
            int textX = x + (hasIcon ? 42 : 12);
            int maxTextW = w - (hasIcon ? 62 : 30);
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), maxTextW),
                textX, y + 6, palette.text());
            ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(description), maxTextW),
                textX, y + 18, palette.muted(), ToolkitTheme.MENU_HELP_SCALE);
            ToolkitTheme.text(g, font, selected ? "v" : ">", x + w - 14, y + (h - 7) / 2,
                hover ? palette.accent() : palette.muted());
            return;
        }
        if (kind == Kind.STAT || kind == Kind.SESSION) {
            int fill = selected ? (palette.lightMode() ? 0x1614171F : 0x18FFFFFF) : hover ? palette.hubHover() : palette.hubSurface();
            ToolkitTheme.fillRound(g, x, y, w, h, 6, fill);
            ToolkitTheme.outlineRound(g, x, y, w, h, 6, isFocused() ? palette.accent() : palette.glassBorder());
            if (kind == Kind.STAT && selected) {
                ToolkitTheme.fillRound(g, x + 4, y + 5, 2, h - 10, 1, palette.brand());
            }
            if (kind == Kind.SESSION) {
                int textY = y + (h - 7) / 2;
                int rateWidth = ToolkitTheme.textWidth(font, detailValue);
                int rateX = x + w - rateWidth - 24;
                String date = ToolkitTheme.clipText(font, Component.literal(label), w / 3);
                int durationX = Math.max(x + w / 3 + 8, x + 20 + ToolkitTheme.textWidth(font, date));
                ToolkitTheme.text(g, font, date, x + 12, textY, palette.text());
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(description), rateX - durationX - 8), durationX, textY, palette.muted());
                ToolkitTheme.text(g, font, detailValue, rateX, textY, palette.accent());
                ToolkitTheme.text(g, font, ">", x + w - 14, textY, hover ? palette.accent() : palette.muted());
            } else {
                g.item(icon, x + 12, y + (h - 16) / 2);
                int textX = x + 35;
                int valueX = x + w - 12 - ToolkitTheme.textWidth(font, detailValue);
                ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(label), valueX - textX - 8), textX, y + (selected ? 9 : 6), palette.text());
                ToolkitTheme.text(g, font, detailValue, valueX, y + (selected ? 9 : 6), selected ? palette.accent() : palette.text());
                ToolkitTheme.hint(g, font, description, textX, y + (selected ? 24 : 18), w - 47);
            }
            return;
        }
        String text = ToolkitTheme.clipText(font, getMessage(), w - (iconId != null ? 26 : w <= 24 ? 4 : 16));
        int tw = ToolkitTheme.textWidth(font, text);
        if (iconId != null) {
            int totalW = 14 + tw;
            int sx = x + (w - totalW) / 2;
            ToolkitTheme.navIcon(g, iconId, sx, y + (h - 10) / 2, 10, active ? (hover ? palette.accent() : palette.text()) : palette.muted());
            ToolkitTheme.text(g, font, text, sx + 14, y + (h - 7) / 2, active ? palette.text() : palette.muted());
            return;
        }
        ToolkitTheme.text(g, font, text, x + (w - tw) / 2, y + (h - 7) / 2, active ? palette.text() : palette.muted());
    }
}
