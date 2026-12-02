package com.moneybooster;

import com.skyblocktoolkit.ToolkitTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class BoosterHistoryScreen extends Screen {
    private final Screen parent;
    private int x, y, w, page, panelH, footerY, perPage, detailScroll;
    private long selected = -1;
    private final Button[] rows = new Button[4];
    private final Map<Long, ItemStack> icons = new HashMap<>();
    private Button previous, next, back, filter;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM HH:mm:ss");
    public BoosterHistoryScreen(Screen parent) { super(Component.literal("Booster item history")); this.parent = parent; }
    @Override protected void init() {
        var layout=MenuLayout.of(width,height,240);w=layout.width();x=layout.x();y=layout.y();panelH=layout.height();footerY=layout.footerY();
        perPage=Math.max(1,Math.min(4,(footerY-y-76)/27));
        filter=addRenderableWidget(FlatButton.flat(Component.literal("Money boosts only"),b->{
            ModConfig.getInstance().toggleHistoryFilter();page=0;selected=-1;detailScroll=0;
        }).bounds(x+12,y+25,w-24,20).build());
        for (int i = 0; i < rows.length; i++) {
            final int row = i;
            rows[i] = addRenderableWidget(FlatButton.flat(Component.empty(), b -> {
                var list = BoosterStatsManager.history().newestFirst(ModConfig.getInstance().isHistoryMoneyOnly()); int index = page * perPage + row;
                if (index < list.size()) selected = list.get(index).id; detailScroll=0;
            }).bounds(x + 10, y + 58 + i * 27, w - 20, 25).build());
        }
        previous = addRenderableWidget(FlatButton.flat(Component.literal("Previous"), b -> { if (page > 0) page--; }).bounds(x + 12, footerY, 78, 20).build());
        next = addRenderableWidget(FlatButton.flat(Component.literal("Next"), b -> page++).bounds(x + w - 90, footerY, 78, 20).build());
        back = addRenderableWidget(FlatButton.flat(Component.literal("Back"), b -> {
            if (selected >= 0) selected = -1; else onClose();
        }).bounds(x + (w - 90) / 2, footerY, 90, 20).build());
    }
    private ItemStack icon(BoosterHistory.Entry e) {
        // Item components are bound after joining a world; history is also accessible from menus.
        if (Minecraft.getInstance().level == null) return ItemStack.EMPTY;
        return icons.computeIfAbsent(e.id, key -> BoosterSources.icon(e));
    }
    private void text(GuiGraphicsExtractor g, String value, int tx, int ty, int maxWidth, int color) {
        ToolkitTheme.text(g, font, ToolkitTheme.clipText(font, Component.literal(value), Math.max(0, maxWidth)), tx, ty, color);
    }
    private void row(GuiGraphicsExtractor g, int yy, String label, String value) {
        var palette = ToolkitTheme.palette();
        ToolkitTheme.text(g, font, label, x + 12, yy, palette.muted());
        int vw = ToolkitTheme.textWidth(font, value);
        text(g, value, x + w - 12 - vw, yy, w - 24, palette.text());
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        var list = BoosterStatsManager.history().newestFirst(ModConfig.getInstance().isHistoryMoneyOnly());
        int pages = Math.max(1, (list.size() + perPage - 1) / perPage); page = Math.min(page, pages - 1);
        BoosterHistory.Entry detail = BoosterStatsManager.history().find(selected);
        boolean details = detail != null;
        filter.visible=!details;
        filter.setMessage(Component.literal(ModConfig.getInstance().isHistoryMoneyOnly()?"Show: Money boosts only":"Show: All consumables"));
        previous.visible = next.visible = !details; previous.active = page > 0; next.active = page + 1 < pages;
        for (int i = 0; i < rows.length; i++) rows[i].visible = !details && i<perPage && page * perPage + i < list.size();
        var palette = ToolkitTheme.palette();
        g.fill(0, 0, width, height, palette.scrim());
        ToolkitTheme.shadow(g, x, y, w, panelH, 6);
        ToolkitTheme.fillRound(g, x, y, w, panelH, 6, palette.panel());
        ToolkitTheme.outlineRound(g, x, y, w, panelH, 6, palette.border());

        g.text(font, details ? "Activation details" : "Booster item history", x + 12, y + 10, palette.text(), false);
        if (details) {
            ToolkitTheme.text(g, font, "Extra booster earnings · shop trades excluded", x + 12, y + 23, palette.muted());
            g.fill(x + 12, y + 35, x + w - 12, y + 36, palette.border());
        } else {
            g.fill(x + 12, y + 21, x + w - 12, y + 22, palette.border());
        }
        g.fill(x + 12, footerY - 4, x + w - 12, footerY - 3, palette.divider());
        super.extractRenderState(g, mx, my, tick);
        if (details) {
            int maxScroll = Math.max(0, y + 182 - (footerY - 18));
            detailScroll = Math.max(0, Math.min(detailScroll, maxScroll));
            g.enableScissor(x+8,y+45,x+w-8,footerY-18);g.pose().pushMatrix();g.pose().translate(0,-detailScroll);
            ItemStack item = icon(detail);
            boolean hasIcon = !item.isEmpty();
            if (hasIcon) g.item(item, x + 14, y + 49);
            int detailX = x + (hasIcon ? 38 : 12);
            int detailW = w - (hasIcon ? 50 : 24);
            text(g, detail.source, detailX, y + 49, detailW, palette.text());
            text(g, detail.itemName, detailX, y + 61, detailW, palette.muted());
            row(g, y + 84, "Boost", detail.percentage > 0 ? "+" + detail.percentage + "%" : "No money boost");
            row(g, y + 101, "Announced duration", detail.durationSeconds < 0 ? "Unknown" : time(detail.durationSeconds));
            row(g, y + 118, "Time tracked", time(detail.elapsedSeconds(System.currentTimeMillis())));
            row(g, y + 135, "Booster bonus (est.)", detail.excluded?"Unavailable":"+" + BoosterStatsManager.formatMoney(detail.bonus));
            text(g, detail.status + " · " + DATE.format(Instant.ofEpochMilli(detail.started).atZone(ZoneId.systemDefault())), x + 12, y + 154, w - 24, palette.muted());
            text(g, detail.excluded?detail.exclusionReason:detail.percentage == 0 ? "Effect: " + detail.effect : detail.inferredSource ? "Source matched to an item used within 5s." : "Source: " + detail.source, x + 12, y + 170, w - 24, palette.muted());
            g.pose().popMatrix();g.disableScissor();
            if (maxScroll > 0) {
                int trackTop = y + 45, trackH = footerY - 18 - trackTop;
                int thumb = Math.max(12, trackH * trackH / (trackH + maxScroll));
                int top = trackTop + detailScroll * (trackH - thumb) / maxScroll;
                ToolkitTheme.fillRound(g, x + w - 6, trackTop, 3, trackH, 1, palette.track());
                ToolkitTheme.fillRound(g, x + w - 6, top, 3, thumb, 1, palette.muted());
            }
            if(panelH<230)ToolkitTheme.hint(g,font,"Scroll for details",x+12,footerY-12,w-24);
        } else {
            if (list.isEmpty()) {
                int cardTop = y + 54;
                int cardH = Math.max(36, Math.min(46, footerY - 16 - cardTop));
                if (cardTop + 22 <= footerY - 14) {
                    ToolkitTheme.fillRound(g, x + 12, cardTop, w - 24, cardH, 4, palette.surface());
                    ToolkitTheme.outlineRound(g, x + 12, cardTop, w - 24, cardH, 4, palette.border());
                    text(g, ModConfig.getInstance().isHistoryMoneyOnly() ? "No money boosts recorded yet." : "New item uses will appear here.", x + 22, cardTop + 11, w - 44, palette.text());
                    if (cardH >= 44) text(g, "Older totals have no per-item records.", x + 22, cardTop + 26, w - 44, palette.muted());
                }
            } else {
                ToolkitTheme.text(g, font, "Item / boost / time", x + 12, y + 48, palette.muted());
                ToolkitTheme.text(g, font, "Bonus", x + w - 12 - ToolkitTheme.textWidth(font, "Bonus"), y + 48, palette.muted());
                for (int i = 0; i < perPage; i++) {
                    int index = page * perPage + i; if (index >= list.size()) break;
                    var e = list.get(index); int ry = y + 58 + i * 27;
                    ItemStack item = icon(e);
                    boolean hasIcon = !item.isEmpty();
                    if (hasIcon) g.item(item, x + 15, ry + 5);
                    int textX = x + (hasIcon ? 38 : 16);
                    int maxW = w - (hasIcon ? 156 : 134);
                    text(g, e.source, textX, ry + 4, maxW, palette.text());
                    String subtitle = e.percentage > 0 ? "+" + e.percentage + "% · " + (e.durationSeconds < 0 ? "?" : time(e.durationSeconds)) : e.effect;
                    text(g, subtitle, textX, ry + 15, maxW, palette.muted());
                    String bonus = e.excluded?"Unavailable":"+" + BoosterStatsManager.formatMoney(e.bonus);
                    ToolkitTheme.text(g, font, bonus, x + w - 17 - ToolkitTheme.textWidth(font, bonus), ry + 9, palette.accent());
                }
            }
            if(panelH>=132)ToolkitTheme.hint(g, font, "Page " + (page + 1) + "/" + pages + " · click a row for details", x + 12, footerY-12, w-24);
        }
    }
    @Override public boolean mouseScrolled(double mx,double my,double horizontal,double vertical){
        if(selected>=0&&mx>=x&&mx<=x+w&&my>=y+45&&my<footerY){
            int maxScroll=Math.max(0,y+182-(footerY-18));
            detailScroll=Math.max(0,Math.min(maxScroll,detailScroll+(int)(-vertical*8)));
            return true;
        }
        return super.mouseScrolled(mx,my,horizontal,vertical);
    }
    static String time(long seconds) { return seconds < 60 ? seconds + "s" : seconds / 60 + "m " + seconds % 60 + "s"; }
    @Override public void onClose() { Minecraft.getInstance().setScreenAndShow(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
