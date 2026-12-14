package com.moneybooster;

import com.skyblocktoolkit.*;
import com.skyblocktoolkit.PriceSettings.Item;
import com.skyblocktoolkit.mixin.BossHealthOverlayAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.world.item.*;
import java.util.ArrayList;

public class BoosterHudOverlay implements HudElement {
    public static final int HUD_GLASS_BG = 0x980B0D12, HUD_GLASS_CARD = 0xB80B0D12, HUD_GLASS_BORDER = 0x26FFFFFF, HUD_CARD_BORDER = 0x28FFFFFF, HUD_CRIMSON = 0xFFE5254A;
    private record PendingDetails(BoosterStatsManager.CropIncome income, int x, int y, ScreenRectangle bounds) {}
    private static PendingDetails pendingDetails;

    public static void drawGlassPill(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        if (w < 3 || h < 3) { if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, bg); return; }
        g.fill(x + 1, y, x + w - 1, y + 1, border);
        g.fill(x, y + 1, x + 1, y + h - 1, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
    }

    public static void drawGlassCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        if (w < 6 || h < 6) { drawGlassPill(g, x, y, w, h, bg, border); return; }
        g.fill(x + 2, y, x + w - 2, y + 1, border);
        g.fill(x + 1, y + 1, x + 2, y + 2, border); g.fill(x + 2, y + 1, x + w - 2, y + 2, bg); g.fill(x + w - 2, y + 1, x + w - 1, y + 2, border);
        g.fill(x, y + 2, x + 1, y + h - 2, border); g.fill(x + 1, y + 2, x + w - 1, y + h - 2, bg); g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, border); g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, bg); g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, border);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
    }

    public static void renderReadout(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        drawGlassPill(g, x - 3, y - 2, font.width(text) + 6, 13, HUD_GLASS_BG, HUD_GLASS_BORDER);
        g.text(font, text, x, y, color, true);
    }

    public static void renderEditFrame(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean visible, boolean active, String label) {
        if (active && w > 2 && h > 2) g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x18E5254A);
        g.outline(x, y, w, h, active ? HUD_CRIMSON : visible ? 0x42FFFFFF : 0x308A93A2);
        if (active && label != null && !label.isEmpty() && font != null) {
            int bw = (int) Math.ceil(font.width(label) * 0.75f) + 8;
            int bx = Math.clamp(x, 2, Math.max(2, g.guiWidth() - bw - 2));
            int by = y >= 13 ? y - 12 : Math.min(g.guiHeight() - 12, y + h + 2);
            drawGlassPill(g, bx, by, bw, 10, 0xE60B0D12, HUD_CRIMSON);
            ToolkitTheme.drawText(g, font, label, bx + 4, by + 2, 0xFFF4F5F7, 0.75f, false);
        }
    }

    public static void renderEyePill(GuiGraphicsExtractor g, int x, int y, boolean visible, boolean hovered) {
        drawGlassPill(g, x, y, 10, 10, 0xCC0B0D12, hovered ? HUD_CRIMSON : visible ? 0x45FFFFFF : 0x26FFFFFF);
        int icon = visible ? (hovered ? 0xFFFF7089 : 0xFFF4F5F7) : 0xFF7B8391;
        g.fill(x + 3, y + 3, x + 7, y + 4, icon); g.fill(x + 2, y + 4, x + 3, y + 6, icon);
        g.fill(x + 7, y + 4, x + 8, y + 6, icon); g.fill(x + 3, y + 6, x + 7, y + 7, icon);
        if (visible) g.fill(x + 4, y + 4, x + 6, y + 6, HUD_CRIMSON);
        else for (int i = 0; i < 6; i++) g.fill(x + 2 + i, y + 7 - i, x + 3 + i, y + 8 - i, icon);
    }

    public static void renderArrowPill(GuiGraphicsExtractor g, int x, int y, boolean up, boolean enabled, boolean hovered) {
        drawGlassPill(g, x, y, 10, 10, enabled ? 0xCC0B0D12 : 0x800B0D12, enabled && hovered ? HUD_CRIMSON : enabled ? 0x45FFFFFF : 0x1EFFFFFF);
        int icon = !enabled ? 0x607B8391 : hovered ? 0xFFFF7089 : 0xFFF4F5F7;
        int top = up ? 3 : 6, mid = up ? 4 : 5, bot = up ? 5 : 4;
        g.fill(x + 4, y + top, x + 6, y + top + 1, icon);
        g.fill(x + 3, y + mid, x + 4, y + mid + 1, icon); g.fill(x + 6, y + mid, x + 7, y + mid + 1, icon);
        g.fill(x + 2, y + bot, x + 3, y + bot + 1, icon); g.fill(x + 7, y + bot, x + 8, y + bot + 1, icon);
    }

    public static int getBossBarCount(Minecraft mc) {
        if (mc.gui != null && mc.gui.hud != null && mc.gui.hud.getBossOverlay() != null)
            return ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).toolkit$getEvents().size();
        return 0;
    }

    public static int getBarX(int screenWidth) {
        var c = ModConfig.getInstance(); int w = ToolkitAppearance.hud().timerWidth();
        if (c.getPosition() == ModConfig.Position.TOP_LEFT) {
            return HudAnchor.resolveX(ToolkitConfig.get().hudAnchor("booster"), c.getOffsetX(), c.getOffsetY(), 10 + c.getOffsetX(), w, w, screenWidth, 2, 12);
        }
        return Math.clamp((screenWidth - w) / 2 + c.getOffsetX(), 2, Math.max(2, screenWidth - w - 2));
    }

    public static int getBarY(Minecraft mc) { return getBarY(mc, 2); }
    public static int getBarY(Minecraft mc, int rows) {
        var c = ModConfig.getInstance();
        var a = ToolkitAppearance.hud();
        int actualH = Math.max(0, rows - 1) * a.timerSpacing() + a.timerHeight();
        int previewH = a.timerSpacing() + a.timerHeight();
        int sh = mc.getWindow().getGuiScaledHeight();
        if (c.getPosition() == ModConfig.Position.TOP_LEFT) {
            return HudAnchor.resolveY(ToolkitConfig.get().hudAnchor("booster"), c.getOffsetX(), c.getOffsetY(), 16 + c.getOffsetY(), actualH, previewH, sh, 14, 19);
        }
        int raw = (getBossBarCount(mc) == 0 ? 20 : 12 + (getBossBarCount(mc) - 1) * 19 + 22) + c.getOffsetY();
        return Math.max(14, Math.min(sh - 19 - actualH, raw));
    }

    public static void renderTimerBar(GuiGraphicsExtractor g, Minecraft mc, int barX, int barY, String label, float progress, BoosterTimers.Type type, boolean reminder) {
        BoosterTimerHud.render(g, mc, barX, barY, label, progress, type, reminder);
    }

    public static void renderClassicTimerBar(GuiGraphicsExtractor g, Minecraft mc, int barX, int barY, String label, float progress, BoosterTimers.Type type, boolean reminder) {
        var a = ToolkitAppearance.hud(); int w = a.timerWidth(), h = a.timerHeight(); float s = a.timerTextScale();
        boolean m = type == BoosterTimers.Type.MONEY; int col = m ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        float tw = mc.font.width(label) * s;
        ToolkitTheme.drawText(g, mc.font, label, Math.max(0, Math.min(g.guiWidth() - tw, barX + (w - tw) / 2f)), barY - Math.max(8, (int) Math.ceil(9 * s)), col, s, true);
        g.fill(barX - 1, barY - 1, barX + w + 1, barY + h + 1, 0xFF000000);
        g.fill(barX, barY, barX + w, barY + h, m ? ToolkitTheme.MONEY_TRACK : ToolkitTheme.XP_TRACK);
        int fw = Math.clamp((int) (w * progress), 0, w);
        if (fw > 0) {
            g.fill(barX, barY, barX + fw, barY + h, col);
            g.fill(barX, barY, barX + fw, barY + 1, m ? ToolkitTheme.MONEY_HIGHLIGHT : ToolkitTheme.XP_HIGHLIGHT);
            g.fill(barX, barY + h - 1, barX + fw, barY + h, m ? ToolkitTheme.MONEY_SHADOW : ToolkitTheme.XP_SHADOW);
        }
        for (int i = 1; i <= 3; i++) g.fill(barX + w * i / 4, barY, barX + w * i / 4 + 1, barY + h, 0x80000000);
        if (reminder) { int alpha = 28 + (int) (16 * (1 + Math.sin(System.currentTimeMillis() / 500.0))); g.outline(barX - 2, barY - 2, w + 4, h + 4, (alpha << 24) | (col & 0xFFFFFF)); }
    }

    public static void renderRateTestHud(GuiGraphicsExtractor g, Minecraft mc, int anchorX, int y) {
        String label;
        if (RateTracker.isPreparing()) label = "§eStarting in §c§l" + RateTracker.getPrepCountdownSeconds() + "s...";
        else if (RateTracker.isRunning()) {
            String rate = " §7(" + RateTracker.formatDisplayedRate() + "/h)";
            long sec = RateTracker.getSelectedDuration().seconds > 0 ? RateTracker.getRemainingSeconds() : RateTracker.getElapsedSeconds();
            String ts = RateTracker.getSelectedDuration().seconds > 0 && sec < 60 ? sec + "s" : String.format("%02d:%02d", sec / 60, sec % 60);
            label = (RateTracker.isXpSelected() ? "§eXP Test: §f" : "§eRate Test: §f") + ts + rate;
        } else if (RateTracker.isCompleted()) label = (RateTracker.isSettling() && !RateTracker.isXpSelected() ? "§eSettling: " : "§aTest Done: §a§l") + RateTracker.formatDisplayedRate() + "/h";
        else return;
        int pw = (int) (mc.font.width(label) * 0.75f) + 8, px = anchorX + (ToolkitAppearance.hud().timerWidth() - pw) / 2;
        drawGlassPill(g, px, y, pw, 10, 0xB00B0D12, HUD_GLASS_BORDER);
        ToolkitTheme.drawText(g, mc.font, label, px + 4, y + 1.5f, 0xFFFFFFFF, 0.75f, true);
    }

    public static boolean isCropMoneyRegistered() {
        return BoosterStatsManager.isCashReady() || (ToolkitConfig.get().realmCropIncome && CropHarvestTracker.realmCropHourlyValue() > 0);
    }

    public static int averageWidth(Minecraft mc, String label) {
        var c = ToolkitConfig.get();
        return mc.font.width(label) + (!isCropMoneyRegistered() ? 10 : 0) + (c.includeGoldShards ? 10 : 0)
            + (BoosterStatsManager.voteKeyHourlyValue(System.currentTimeMillis()) > 0 ? 10 : 0) + (c.realmCropIncome ? 10 : 0);
    }

    public static int boneLeggingsX(Minecraft mc, String label) {
        var c = ToolkitConfig.get(); int pw = BoneLeggingsTracker.getWidth(mc);
        return HudAnchor.resolveX(c.hudAnchor("boneLeggings"), c.boneLeggingsHudX, c.boneLeggingsHudY, c.boneLeggingsHudX, pw, pw, mc.getWindow().getGuiScaledWidth(), 2, 8);
    }
    public static int boneLeggingsY(Minecraft mc) {
        var c = ToolkitConfig.get(); int ph = BoneLeggingsTracker.getHeight();
        return HudAnchor.resolveY(c.hudAnchor("boneLeggings"), c.boneLeggingsHudX, c.boneLeggingsHudY, c.boneLeggingsHudY, ph, ph, mc.getWindow().getGuiScaledHeight(), 2, 2);
    }

    public static void renderPendingDetails(GuiGraphicsExtractor g, Minecraft mc) {
        PendingDetails p = pendingDetails; pendingDetails = null;
        if (p == null || mc.player == null || mc.level == null || (mc.gui != null && mc.gui.hud != null && mc.gui.hud.isHidden())) return;
        renderIncomeDetails(g, mc.font, p.income(), p.x(), p.y(), p.bounds());
    }

    public static void renderCropHud(GuiGraphicsExtractor g, Minecraft mc, boolean showEarnings, boolean expanded) {
        renderEarningsStack(g, mc, System.currentTimeMillis(), showEarnings, "", false, CropHarvestTracker.shouldShowHud(), expanded, false);
    }
    public static void renderEarningsStack(GuiGraphicsExtractor g, Minecraft mc, long now, boolean showCropMoney, String fishLabel, boolean showXp, boolean showHarvest, boolean expanded) {
        renderEarningsStack(g, mc, now, showCropMoney, fishLabel, showXp, showHarvest, expanded, false);
    }

    private static void renderEarningsStack(GuiGraphicsExtractor g, Minecraft mc, long now, boolean showCropMoney, String fishLabel, boolean showXp, boolean showHarvest, boolean expanded, boolean defer) {
        boolean showMoney = showCropMoney || (fishLabel != null && !fishLabel.isEmpty());
        if (!showMoney && !showXp && !showHarvest) return;
        var order = ToolkitConfig.get().earningsHudOrder();
        BoosterStatsManager.CropIncome cropIncome = null;
        var rows = new ArrayList<EarningsHud.StatRow>(order.size());
        for (var row : order) {
            if (!EarningsHudStack.visible(row, showMoney, showXp, showHarvest)) continue;
            switch (row) {
                case MONEY -> {
                    if (showCropMoney) { cropIncome = BoosterStatsManager.cropIncome(now); rows.add(EarningsHud.cropMoneyRow(cropIncome.label(), cropIncome.cashReady() || cropIncome.realmCrops() > 0, cropIncome.keys() > 0)); }
                    else rows.add(EarningsHud.fishMoneyRow(fishLabel));
                }
                case XP -> rows.add(EarningsHud.xpRow(XpTracker.averageLabel()));
                case HARVEST -> rows.add(EarningsHud.harvestRow(CropHarvestTracker.averageLabel()));
            }
        }
        ScreenRectangle bounds = EarningsHud.renderStack(g, mc, rows);
        if (expanded && cropIncome != null && bounds != null) {
            if (defer) pendingDetails = new PendingDetails(cropIncome, bounds.left(), bounds.top(), bounds);
            else renderIncomeDetails(g, mc.font, cropIncome, bounds.left(), bounds.top(), bounds);
        }
    }

    private static void renderIncomeDetails(GuiGraphicsExtractor g, Font font, BoosterStatsManager.CropIncome in, int x, int y, ScreenRectangle bounds) {
        var c = ToolkitConfig.get(); var lines = new ArrayList<EarningsHud.IncomeDetail>(5);
        if (in.cashReady()) {
            lines.add(new EarningsHud.IncomeDetail(EarningsHud.emerald(), EarningsHud.moneyAccent(), "Base cash", BoosterStatsManager.formatMoney(in.baseCash()) + "/h", "", in.baseCash()));
            double bonus = in.cash() - in.baseCash();
            if (bonus > 0) lines.add(new EarningsHud.IncomeDetail(EarningsHud.blaze(), EarningsHud.boosterAccent(), "Booster estimate", BoosterStatsManager.formatMoney(bonus) + "/h", "", bonus));
        }
        if (in.shards() > 0 && c.goldShardIgm() > 0) lines.add(detail(EarningsHud.shard(), EarningsHud.shardAccent(), "Gold shards", in.shards(), c.goldShardIgm(), c.prices.batchSize(Item.GOLD_SHARD)));
        if (in.keys() > 0) lines.add(detail(EarningsHud.key(), EarningsHud.keyAccent(), "Vote Keys", in.keys(), c.voteKeyIgm(), c.prices.batchSize(Item.VOTE_KEY)));
        if (in.realmCrops() > 0) lines.add(detail(EarningsHud.hoe(), EarningsHud.realmAccent(), "Realm payment", in.realmCrops(), c.realmIgmPerMillion() / 1_000_000, c.prices.realmBatch()));
        EarningsHud.renderDetails(g, font, lines, x, y, bounds);
    }

    private static EarningsHud.IncomeDetail detail(ItemStack icon, int accent, String label, double rate, double unit, int per) {
        String f = CropHarvestTracker.format(rate / unit) + "/h × " + BoosterStatsManager.formatMoney(unit * per) + (per == 1 ? "" : " / " + CompactMoney.price(per));
        return new EarningsHud.IncomeDetail(icon, accent, label, BoosterStatsManager.formatMoney(rate) + "/h", f, rate);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker dt) {
        var tk = ToolkitConfig.get(); var app = ToolkitAppearance.hud(); long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance(); pendingDetails = null;
        if (mc.player == null || mc.level == null || (mc.gui != null && mc.gui.hud != null && mc.gui.hud.isHidden())) return;
        var timers = BoosterManager.timers.visible(now, tk.boosterHud, tk.xpBoosterHud);
        boolean rateActive = tk.rateTestHud && RateTracker.shouldShowHud();
        var fishing = ToolkitMod.FISHING; boolean oni = fishing.holdingOniRod(mc); var fs = fishing.settings();
        boolean fishActive = tk.fishEarningsHud && (oni ? fs.hasOniPrices() : fs.hasPrices());
        boolean boneActive = tk.boneLeggingsHud && BoneLeggingsTracker.shouldShow(mc);
        if (timers.isEmpty() && !rateActive && !tk.cropEarningsHud && !fishActive && !tk.xpEarningsHud && !tk.cropHarvestHud && !boneActive) return;
        if (boneActive) BoneLeggingsTracker.render(g, mc);

        boolean holdingRod = mc.player.getMainHandItem().is(Items.FISHING_ROD) || mc.player.getOffhandItem().is(Items.FISHING_ROD);
        var earnings = BoosterStatsManager.earningsActivity.select(now, tk.cropEarningsHud, fishActive, mc.player.fishing != null, holdingRod,
            oni ? fishing.recentOniActivity(now) : ToolkitMod.FISHING_EARNINGS.recent(now, 5));
        boolean showCrop = earnings == EarningsActivity.Tracker.CROPS;
        String fishLbl = earnings == EarningsActivity.Tracker.FISHING && fishActive ? (oni ? fishing.oniLabel(now) : ToolkitMod.fishingLabel()) : "";
        renderEarningsStack(g, mc, now, showCrop, fishLbl, tk.xpEarningsHud && XpTracker.shouldShowHud(), tk.cropHarvestHud && CropHarvestTracker.shouldShowHud(), showCrop && ToolkitMod.earningsDetailsHeld(mc), true);

        int bx = getBarX(g.guiWidth()), by = getBarY(mc, timers.size());
        for (int i = 0; i < timers.size(); i++) {
            var t = timers.get(i); var cl = BoosterManager.timers.clock(t); boolean rem = BoosterManager.timers.reminding(t, now, tk.boosterReminder);
            String lbl = (t == BoosterTimers.Type.MONEY ? app.moneyLabel() : app.xpLabel()) + " +" + BoosterManager.timers.percentage(t) + "%: §f" + BoosterTimers.formatTime(cl.remaining(now), cl.hasTimer(now)) + (rem ? " §7· ending" : "");
            renderTimerBar(g, mc, bx, by + i * app.timerSpacing(), lbl, cl.progress(now), t, rem);
        }
        if (rateActive) {
            renderRateTestHud(g, mc, bx, timers.isEmpty() ? by : by + (timers.size() - 1) * app.timerSpacing() + app.timerHeight() + 4);
            if (RateTracker.isPreparing() && RateTracker.getPrepCountdownSeconds() > 0) {
                String msg = "§eStarting in §c§l" + RateTracker.getPrepCountdownSeconds() + "...";
                ToolkitTheme.drawText(g, mc.font, msg, (g.guiWidth() - mc.font.width(msg) * 1.6f) / 2f, g.guiHeight() / 2f - 30f, 0xFFFFFFFF, 1.6f, true);
            }
        }
    }
}
