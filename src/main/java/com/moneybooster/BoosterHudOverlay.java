package com.moneybooster;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import com.skyblocktoolkit.CropHarvestTracker;
import com.skyblocktoolkit.CompactMoney;
import com.skyblocktoolkit.PriceSettings.Item;
import com.skyblocktoolkit.ToolkitMod;
import com.skyblocktoolkit.ToolkitConfig;
import com.skyblocktoolkit.ToolkitAppearance;
import com.skyblocktoolkit.ToolkitTheme;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import com.skyblocktoolkit.mixin.BossHealthOverlayAccessor;

public class BoosterHudOverlay implements HudElement {
    private static final float RATE_TEST_TEXT_SCALE = 0.75f;
    public static final int HUD_GLASS_BG = 0x980B0D12;
    public static final int HUD_GLASS_CARD = 0xB80B0D12;
    public static final int HUD_GLASS_BORDER = 0x26FFFFFF;
    public static final int HUD_CARD_BORDER = 0x28FFFFFF;
    public static final int HUD_CRIMSON = 0xFFE5254A;

    /** Non-overlapping 1px-chamfered translucent glass pill so interior alpha never double-blends. */
    public static void drawGlassPill(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        if (w < 3 || h < 3) {
            if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, bg);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + 1, border);
        g.fill(x, y + 1, x + 1, y + h - 1, border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
    }

    /** Non-overlapping 2px-rounded translucent glass card for multi-line HUD widgets and toasts. */
    public static void drawGlassCard(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        if (w < 6 || h < 6) {
            drawGlassPill(g, x, y, w, h, bg, border);
            return;
        }
        g.fill(x + 2, y, x + w - 2, y + 1, border);
        g.fill(x + 1, y + 1, x + 2, y + 2, border);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, bg);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, border);
        g.fill(x, y + 2, x + 1, y + h - 2, border);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, bg);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, border);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, bg);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, border);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
    }

    /** Renders a compact HUD text readout inside a consistent obsidian glass pill. */
    public static void renderReadout(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        drawGlassPill(g, x - 3, y - 2, font.width(text) + 6, 13, HUD_GLASS_BG, HUD_GLASS_BORDER);
        g.text(font, text, x, y, color, true);
    }

    /** Sleek obsidian/crimson edit frame for HUD layout positioning, with optional hover/drag label badge. */
    public static void renderEditFrame(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                                       boolean visible, boolean active, String label) {
        int outline = active ? HUD_CRIMSON : visible ? 0x42FFFFFF : 0x308A93A2;
        if (active && w > 2 && h > 2) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x18E5254A);
        }
        g.outline(x, y, w, h, outline);
        if (active && label != null && !label.isEmpty() && font != null) {
            float scale = 0.75f;
            int badgeW = (int) Math.ceil(font.width(label) * scale) + 8;
            int badgeH = 10;
            int bx = Math.clamp(x, 2, Math.max(2, g.guiWidth() - badgeW - 2));
            int by = y >= 13 ? y - 12 : Math.min(g.guiHeight() - badgeH - 2, y + h + 2);
            drawGlassPill(g, bx, by, badgeW, badgeH, 0xE60B0D12, HUD_CRIMSON);
            g.pose().pushMatrix();
            g.pose().translate(bx + 4, by + 2);
            g.pose().scale(scale, scale);
            g.text(font, label, 0, 0, 0xFFF4F5F7, false);
            g.pose().popMatrix();
        }
    }

    /** Single-eye show/hide pill matching the 10x10 HUD editor hit box. */
    public static void renderEyePill(GuiGraphicsExtractor g, int x, int y, boolean visible, boolean hovered) {
        int border = hovered ? HUD_CRIMSON : visible ? 0x45FFFFFF : 0x26FFFFFF;
        drawGlassPill(g, x, y, 10, 10, 0xCC0B0D12, border);
        int icon = visible ? (hovered ? 0xFFFF7089 : 0xFFF4F5F7) : 0xFF7B8391;
        g.fill(x + 3, y + 3, x + 7, y + 4, icon);
        g.fill(x + 2, y + 4, x + 3, y + 6, icon);
        g.fill(x + 7, y + 4, x + 8, y + 6, icon);
        g.fill(x + 3, y + 6, x + 7, y + 7, icon);
        if (visible) {
            g.fill(x + 4, y + 4, x + 6, y + 6, HUD_CRIMSON);
        } else {
            for (int i = 0; i < 6; i++) {
                g.fill(x + 2 + i, y + 7 - i, x + 3 + i, y + 8 - i, icon);
            }
        }
    }

    /** 10x10 obsidian glass pill with crisp up/down chevron for reordering stacked HUD rows. */
    public static void renderArrowPill(GuiGraphicsExtractor g, int x, int y, boolean up, boolean enabled, boolean hovered) {
        int border = enabled && hovered ? HUD_CRIMSON : enabled ? 0x45FFFFFF : 0x1EFFFFFF;
        drawGlassPill(g, x, y, 10, 10, enabled ? 0xCC0B0D12 : 0x800B0D12, border);
        int icon = !enabled ? 0x607B8391 : hovered ? 0xFFFF7089 : 0xFFF4F5F7;
        if (up) {
            g.fill(x + 4, y + 3, x + 6, y + 4, icon);
            g.fill(x + 3, y + 4, x + 4, y + 5, icon);
            g.fill(x + 6, y + 4, x + 7, y + 5, icon);
            g.fill(x + 2, y + 5, x + 3, y + 6, icon);
            g.fill(x + 7, y + 5, x + 8, y + 6, icon);
        } else {
            g.fill(x + 2, y + 4, x + 3, y + 5, icon);
            g.fill(x + 7, y + 4, x + 8, y + 5, icon);
            g.fill(x + 3, y + 5, x + 4, y + 6, icon);
            g.fill(x + 6, y + 5, x + 7, y + 6, icon);
            g.fill(x + 4, y + 6, x + 6, y + 7, icon);
        }
    }

    public static int getBossBarCount(Minecraft mc) {
        if (mc.gui != null && mc.gui.hud != null) {
            BossHealthOverlay overlay = mc.gui.hud.getBossOverlay();
            if (overlay != null) return ((BossHealthOverlayAccessor) overlay).toolkit$getEvents().size();
        }
        return 0;
    }

    public static int getBarX(int screenWidth) {
        ModConfig config = ModConfig.getInstance();
        int width = ToolkitAppearance.hud().timerWidth();
        if (config.getPosition() == ModConfig.Position.TOP_LEFT) {
            return Math.max(2, Math.min(screenWidth - width - 2, 10 + config.getOffsetX()));
        } else {
            return Math.max(2, Math.min(screenWidth - width - 2, (screenWidth - width) / 2 + config.getOffsetX()));
        }
    }

    public static int getBarY(Minecraft mc) {
        return getBarY(mc, 2);
    }
    public static int getBarY(Minecraft mc, int rows) {
        ModConfig config = ModConfig.getInstance();
        if (config.getPosition() == ModConfig.Position.TOP_LEFT) {
            return clampY(mc, 16 + config.getOffsetY(), rows);
        } else {
            int bossCount = getBossBarCount(mc);
            if (bossCount == 0) {
                return clampY(mc, 20 + config.getOffsetY(), rows);
            } else {
                int baseTextY = 12 + (bossCount - 1) * 19 + 15;
                return clampY(mc, baseTextY + 7 + config.getOffsetY(), rows);
            }
        }
    }

    private static int clampY(Minecraft mc, int y, int rows) {
        var appearance = ToolkitAppearance.hud();
        int bottom = mc.getWindow().getGuiScaledHeight() - 19 - appearance.timerHeight()
                - Math.max(0, rows - 1) * appearance.timerSpacing();
        return Math.max(14, Math.min(bottom, y));
    }

    public static void renderBar(GuiGraphicsExtractor extractor, Minecraft mc, int barX, int barY, String label, float progress, boolean isLowTime, boolean flash) {
        renderTimerBar(extractor, mc, barX, barY, label, progress, BoosterTimers.Type.MONEY, isLowTime);
    }
    public static void renderTimerBar(GuiGraphicsExtractor extractor, Minecraft mc, int barX, int barY, String label, float progress, BoosterTimers.Type type, boolean reminder) {
        Font font = mc.font;
        var appearance = ToolkitAppearance.hud();
        int width = appearance.timerWidth(), height = appearance.timerHeight();
        float scale = appearance.timerTextScale();
        boolean money = type == BoosterTimers.Type.MONEY;
        int color = money ? ToolkitTheme.MONEY_TIMER : ToolkitTheme.XP_TIMER;
        float scaledTextWidth = font.width(label) * scale;
        float textX = Math.max(0, Math.min(extractor.guiWidth() - scaledTextWidth,
                barX + (width - scaledTextWidth) / 2.0f));
        float textY = barY - Math.max(8, (int)Math.ceil(9 * scale));

        // 1. Text with MC font
        extractor.pose().pushMatrix();
        extractor.pose().translate(textX, textY);
        extractor.pose().scale(scale, scale);
        extractor.text(font, label, 0, 0, color, true);
        extractor.pose().popMatrix();

        // 2. Boss-bar styled progress bar
        // Outer dark border (1px black outline)
        extractor.fill(barX - 1, barY - 1, barX + width + 1, barY + height + 1, 0xFF000000);

        // Empty track (deep dark green background)
        int emptyTrackColor = money ? ToolkitTheme.MONEY_TRACK : ToolkitTheme.XP_TRACK;
        extractor.fill(barX, barY, barX + width, barY + height, emptyTrackColor);

        // Filled portion
        int fillWidth = Math.clamp((int)(width * progress), 0, width);
        if (fillWidth > 0) {
            int mainColor = color;
            int highlightColor = money ? ToolkitTheme.MONEY_HIGHLIGHT : ToolkitTheme.XP_HIGHLIGHT;
            int shadowColor = money ? ToolkitTheme.MONEY_SHADOW : ToolkitTheme.XP_SHADOW;

            // Core fill
            extractor.fill(barX, barY, barX + fillWidth, barY + height, mainColor);
            // Top highlight line
            extractor.fill(barX, barY, barX + fillWidth, barY + 1, highlightColor);
            // Bottom shadow line
            extractor.fill(barX, barY + height - 1, barX + fillWidth, barY + height, shadowColor);
        }

        // Segment notches (dividers at 1/4, 2/4, 3/4)
        for (int i = 1; i <= 3; i++) {
            int notchX = barX + (width * i) / 4;
            extractor.fill(notchX, barY, notchX + 1, barY + height, 0x80000000);
        }
        if (reminder) {
            // A slow, low-opacity outline; no sound, full-screen flash or chat spam.
            int alpha = 28 + (int)(16 * (1 + Math.sin(System.currentTimeMillis() / 500.0)));
            extractor.outline(barX - 2, barY - 2, width + 4, height + 4, (alpha << 24) | (color & 0xFFFFFF));
        }
    }

    public static void renderRateTestHud(GuiGraphicsExtractor extractor, Minecraft mc, int anchorX, int y) {
        String label;
        if (RateTracker.isPreparing()) {
            int count = RateTracker.getPrepCountdownSeconds();
            label = "§eStarting in §c§l" + count + "s...";
        } else if (RateTracker.isRunning()) {
            String rateStr = " §7(" + RateTracker.formatDisplayedRate() + "/h)";

            if (RateTracker.getSelectedDuration().seconds > 0) {
                long rem = RateTracker.getRemainingSeconds();
                String timeStr = rem >= 60 ? String.format("%02d:%02d", rem / 60, rem % 60) : (rem + "s");
                label = (RateTracker.isXpSelected() ? "§eXP Test: §f" : "§eRate Test: §f") + timeStr + rateStr;
            } else {
                long el = RateTracker.getElapsedSeconds();
                String timeStr = String.format("%02d:%02d", el / 60, el % 60);
                label = (RateTracker.isXpSelected() ? "§eXP Test: §f" : "§eRate Test: §f") + timeStr + rateStr;
            }
        } else if (RateTracker.isCompleted()) {
            label = (RateTracker.isSettling() && !RateTracker.isXpSelected() ? "§eSettling: " : "§aTest Done: §a§l") + RateTracker.formatDisplayedRate() + "/h";
        } else {
            return;
        }

        Font font = mc.font;
        float scaledTextW = font.width(label) * RATE_TEST_TEXT_SCALE;
        int pillW = (int) scaledTextW + 8;
        int pillH = 10;
        int pillX = anchorX + (ToolkitAppearance.hud().timerWidth() - pillW) / 2;

        // Subtle obsidian glass pill background
        drawGlassPill(extractor, pillX, y, pillW, pillH, 0xB00B0D12, HUD_GLASS_BORDER);

        // Scaled text inside pill
        extractor.pose().pushMatrix();
        extractor.pose().translate(pillX + 4, y + 1.5f);
        extractor.pose().scale(RATE_TEST_TEXT_SCALE, RATE_TEST_TEXT_SCALE);
        extractor.text(font, label, 0, 0, 0xFFFFFFFF, true);
        extractor.pose().popMatrix();
    }

    private static final Identifier SHARD_ICON = Identifier.withDefaultNamespace("textures/item/gold_nugget.png");
    private static final Identifier KEY_ICON = Identifier.withDefaultNamespace("textures/block/tripwire_hook.png");
    private static final Identifier HOE_ICON = Identifier.withDefaultNamespace("textures/item/golden_hoe.png");
    private static final Identifier CASH_ICON = Identifier.withDefaultNamespace("textures/item/emerald.png");
    private static final Identifier BOOSTER_ICON = Identifier.withDefaultNamespace("textures/item/blaze_powder.png");
    private static final Identifier WHEAT_ICON = Identifier.withDefaultNamespace("textures/item/wheat.png");
    private static final int EARNINGS_ICON_STEP = 10;

    public static boolean isCropMoneyRegistered() {
        return BoosterStatsManager.isCashReady()
                || (ToolkitConfig.get().realmCropIncome && com.skyblocktoolkit.CropHarvestTracker.realmCropHourlyValue() > 0);
    }

    private static boolean showVoteKeyIcon() {
        return BoosterStatsManager.voteKeyHourlyValue(System.currentTimeMillis()) > 0;
    }

    public static int averageWidth(Minecraft mc, String label) {
        return averageWidth(mc, label, isCropMoneyRegistered(), showVoteKeyIcon());
    }

    private static int averageWidth(Minecraft mc, String label, boolean cropRegistered, boolean keyVisible) {
        var config = ToolkitConfig.get();
        return mc.font.width(label)
                + (!cropRegistered ? EARNINGS_ICON_STEP : 0)
                + (config.includeGoldShards ? EARNINGS_ICON_STEP : 0)
                + (keyVisible ? EARNINGS_ICON_STEP : 0)
                + (config.realmCropIncome ? EARNINGS_ICON_STEP : 0);
    }

    public static int averageX(Minecraft mc,String label) { return Math.max(2,Math.min(mc.getWindow().getGuiScaledWidth()-averageWidth(mc,label)-2,ModConfig.getInstance().averageX())); }
    public static int averageY(Minecraft mc) { return Math.max(2,Math.min(mc.getWindow().getGuiScaledHeight()-11,ModConfig.getInstance().averageY())); }
    public static int fishX(Minecraft mc,String label){return Math.max(2,Math.min(mc.getWindow().getGuiScaledWidth()-mc.font.width(label)-2,com.skyblocktoolkit.ToolkitConfig.get().fishHudX));}
    public static int fishY(Minecraft mc){return Math.max(2,Math.min(mc.getWindow().getGuiScaledHeight()-11,com.skyblocktoolkit.ToolkitConfig.get().fishHudY));}
    public static int xpX(Minecraft mc,String label){return Math.max(2,Math.min(mc.getWindow().getGuiScaledWidth()-mc.font.width(label)-2,com.skyblocktoolkit.ToolkitConfig.get().xpHudX));}
    public static int xpY(Minecraft mc){return Math.max(2,Math.min(mc.getWindow().getGuiScaledHeight()-11,com.skyblocktoolkit.ToolkitConfig.get().xpHudY));}
    public static int cropHarvestX(Minecraft mc,String label){return Math.max(2,Math.min(mc.getWindow().getGuiScaledWidth()-mc.font.width(label)-2,com.skyblocktoolkit.ToolkitConfig.get().cropHarvestHudX));}
    public static int cropHarvestY(Minecraft mc){return Math.max(2,Math.min(mc.getWindow().getGuiScaledHeight()-11,com.skyblocktoolkit.ToolkitConfig.get().cropHarvestHudY));}
    public static int boneLeggingsX(Minecraft mc,String label){
        int w=mc.getWindow().getGuiScaledWidth();int configured=com.skyblocktoolkit.ToolkitConfig.get().boneLeggingsHudX;
        int pillW=com.skyblocktoolkit.BoneLeggingsTracker.getWidth(mc);
        if(configured<0)return Math.max(2,w-pillW-8);
        return Math.max(2,Math.min(w-pillW-2,configured));
    }
    public static int boneLeggingsY(Minecraft mc){return Math.max(2,Math.min(mc.getWindow().getGuiScaledHeight()-com.skyblocktoolkit.BoneLeggingsTracker.getHeight()-2,com.skyblocktoolkit.ToolkitConfig.get().boneLeggingsHudY));}
    public static void renderAverage(GuiGraphicsExtractor g, Minecraft mc) {
        renderAverage(g, mc, false, null);
    }

    public static void renderCropHud(GuiGraphicsExtractor g, Minecraft mc, boolean showEarnings, boolean expanded) {
        renderEarningsStack(g, mc, System.currentTimeMillis(), showEarnings, "", false, CropHarvestTracker.shouldShowHud(), expanded);
    }

    public static void renderEarningsStack(GuiGraphicsExtractor g, Minecraft mc, long now,
                                           boolean showCropMoney, String fishLabel,
                                           boolean showXp, boolean showHarvest, boolean expanded) {
        boolean showFishMoney = fishLabel != null && !fishLabel.isEmpty();
        boolean showMoney = showCropMoney || showFishMoney;
        var toolkit = ToolkitConfig.get();
        var active = EarningsHudStack.activeRows(toolkit.earningsHudOrder(), showMoney, showXp, showHarvest);
        if (active.isEmpty()) return;

        int readoutColor = ToolkitAppearance.hud().readoutColorOr(0xFFFFFFFF);
        int anchorX = ModConfig.getInstance().averageX();
        int topY = EarningsHudStack.anchorY(ModConfig.getInstance().averageY(), g.guiHeight(), active.size());

        BoosterStatsManager.CropIncome cropIncome = null;
        int cropX = 0, cropY = 0;
        int stackLeft = Integer.MAX_VALUE, stackTop = Integer.MAX_VALUE;
        int stackRight = Integer.MIN_VALUE, stackBottom = Integer.MIN_VALUE;

        for (int i = 0; i < active.size(); i++) {
            var row = active.get(i);
            int y = EarningsHudStack.rowY(topY, i);
            int x;
            int pillW;
            switch (row) {
                case MONEY -> {
                    if (showCropMoney) {
                        var income = BoosterStatsManager.cropIncome(now);
                        String label = income.label();
                        boolean cropRegistered = income.cashReady() || income.realmCrops() > 0;
                        boolean keyVisible = income.keys() > 0;
                        pillW = averageWidth(mc, label, cropRegistered, keyVisible);
                        x = EarningsHudStack.rowX(anchorX, g.guiWidth(), pillW);
                        renderAverage(g, mc, label, x, y, cropRegistered, keyVisible);
                        cropIncome = income;
                        cropX = x;
                        cropY = y;
                    } else {
                        pillW = mc.font.width(fishLabel);
                        x = EarningsHudStack.rowX(anchorX, g.guiWidth(), pillW);
                        renderReadout(g, mc.font, fishLabel, x, y, readoutColor);
                    }
                }
                case XP -> {
                    String label = XpTracker.averageLabel();
                    pillW = mc.font.width(label);
                    x = EarningsHudStack.rowX(anchorX, g.guiWidth(), pillW);
                    renderReadout(g, mc.font, label, x, y, readoutColor);
                }
                case HARVEST -> {
                    String label = CropHarvestTracker.averageLabel();
                    pillW = mc.font.width(label);
                    x = EarningsHudStack.rowX(anchorX, g.guiWidth(), pillW);
                    renderReadout(g, mc.font, label, x, y, readoutColor);
                }
                default -> { continue; }
            }
            stackLeft = Math.min(stackLeft, x - 3);
            stackTop = Math.min(stackTop, y - 2);
            stackRight = Math.max(stackRight, x + pillW + 3);
            stackBottom = Math.max(stackBottom, y + 11);
        }

        if (expanded && cropIncome != null) {
            ScreenRectangle stackBounds = stackLeft < stackRight
                    ? new ScreenRectangle(stackLeft, stackTop, stackRight - stackLeft, stackBottom - stackTop)
                    : null;
            renderIncomeDetails(g, mc.font, cropIncome, cropX, cropY, stackBounds);
        }
    }

    private static void renderAverage(GuiGraphicsExtractor g, Minecraft mc, boolean expanded, ScreenRectangle harvestBounds) {
        var income = BoosterStatsManager.cropIncome(System.currentTimeMillis());
        String label = income.label();
        boolean cropRegistered = income.cashReady() || income.realmCrops() > 0;
        boolean keyVisible = income.keys() > 0;
        int width = averageWidth(mc, label, cropRegistered, keyVisible);
        int x = Math.clamp(ModConfig.getInstance().averageX(), 2, Math.max(2, g.guiWidth() - width - 2));
        int y = averageY(mc);
        renderAverage(g, mc, label, x, y, cropRegistered, keyVisible);
        if (expanded) renderIncomeDetails(g, mc.font, income, x, y, harvestBounds);
    }

    public static void renderAverage(GuiGraphicsExtractor g, Minecraft mc, String label, int x, int y) {
        renderAverage(g, mc, label, x, y, isCropMoneyRegistered(), showVoteKeyIcon());
    }

    private static void renderAverage(GuiGraphicsExtractor g, Minecraft mc, String label, int x, int y,
                                      boolean cropRegistered, boolean keyVisible) {
        int pillW = averageWidth(mc, label, cropRegistered, keyVisible);
        drawGlassPill(g, x - 3, y - 2, pillW + 6, 13, HUD_GLASS_BG, HUD_GLASS_BORDER);
        g.text(mc.font, label, x, y, ToolkitAppearance.hud().readoutColorOr(0xFFFFFFFF), true);
        var config = ToolkitConfig.get();
        int iconX = x + mc.font.width(label) + 2;
        if (!cropRegistered) {
            renderUnregisteredCropIcon(g, iconX, y);
            iconX += EARNINGS_ICON_STEP;
        }
        if (config.includeGoldShards) {
            renderEarningsIcon(g, SHARD_ICON, iconX, y);
            iconX += EARNINGS_ICON_STEP;
        }
        if (keyVisible) {
            renderEarningsIcon(g, KEY_ICON, iconX, y);
            iconX += EARNINGS_ICON_STEP;
        }
        if (config.realmCropIncome) renderEarningsIcon(g, HOE_ICON, iconX, y);
    }

    private static final float INCOME_LABEL_SCALE = .85f;
    private static final float INCOME_FORMULA_SCALE = 2f / 3f;

    private record IncomeLine(Identifier icon, String label, String value, String formula) {
        private IncomeLine(Identifier icon, String label, double rate, String formula) {
            this(icon, label, BoosterStatsManager.formatMoney(rate) + "/h", formula);
        }
        private int height() { return formula.isEmpty() ? 19 : 27; }
    }

    private static void renderIncomeDetails(GuiGraphicsExtractor g, Font font, BoosterStatsManager.CropIncome income,
                                            int x, int y, ScreenRectangle harvestBounds) {
        var config = ToolkitConfig.get();
        var lines = new ArrayList<IncomeLine>(5);
        if (income.cashReady()) {
            lines.add(new IncomeLine(CASH_ICON, "Base cash", income.baseCash(), ""));
            double bonus = income.cash() - income.baseCash();
            if (bonus > 0) lines.add(new IncomeLine(BOOSTER_ICON, "Booster estimate", bonus, ""));
        }
        if (income.shards() > 0 && config.goldShardIgm() > 0) {
            lines.add(itemIncomeLine(SHARD_ICON, "Gold shards", income.shards(),
                    config.goldShardIgm(), config.prices.batchSize(Item.GOLD_SHARD)));
        }
        if (income.keys() > 0) {
            lines.add(itemIncomeLine(KEY_ICON, "Vote Keys", income.keys(),
                    config.voteKeyIgm(), config.prices.batchSize(Item.VOTE_KEY)));
        }
        if (income.realmCrops() > 0) {
            lines.add(itemIncomeLine(HOE_ICON, "Realm payment", income.realmCrops(),
                    config.realmIgmPerMillion() / 1_000_000, config.prices.realmBatch()));
        }

        int preferredWidth = 164;
        int height = lines.isEmpty() ? 22 : 10;
        for (var line : lines) {
            int labelWidth = (int) Math.ceil(font.width(line.label()) * INCOME_LABEL_SCALE);
            int formulaWidth = (int) Math.ceil(font.width(line.formula()) * INCOME_FORMULA_SCALE);
            preferredWidth = Math.max(preferredWidth, labelWidth + font.width(line.value()) + 43);
            preferredWidth = Math.max(preferredWidth, formulaWidth + 32);
            height += line.height();
        }
        int width = Math.min(preferredWidth, g.guiWidth() - 4);
        int left = Math.clamp(x, 2, Math.max(2, g.guiWidth() - width - 2));
        int below = y + 13;
        int above = y - height - 4;
        if (harvestBounds != null) {
            if (new ScreenRectangle(left, below, width, height).overlaps(harvestBounds)) {
                below = harvestBounds.bottom() + 4;
            }
            if (new ScreenRectangle(left, above, width, height).overlaps(harvestBounds)) {
                above = harvestBounds.top() - height - 4;
            }
        }
        int lastTop = Math.max(2, g.guiHeight() - height - 2);
        int top = below <= lastTop ? below : above >= 2 ? above : lastTop;
        drawGlassCard(g, left, top, width, height, 0xCC0B0D12, HUD_CARD_BORDER);
        if (lines.isEmpty()) {
            g.text(font, "Waiting for income data", left + 8, top + 7, ToolkitTheme.ALERT_MUTED, true);
            return;
        }
        int row = top + 8;
        for (var line : lines) {
            renderEarningsIcon(g, line.icon(), left + 8, row);
            int valueX = left + width - 8 - font.width(line.value());
            drawIncomeCaption(g, font, line.label(), left + 20, row + 1, valueX - left - 28, INCOME_LABEL_SCALE);
            g.text(font, line.value(), valueX, row, ToolkitTheme.ALERT_TEXT, true);
            if (!line.formula().isEmpty()) {
                drawIncomeCaption(g, font, line.formula(), left + 24, row + 12, width - 32, INCOME_FORMULA_SCALE);
            }
            row += line.height();
        }
    }

    private static void drawIncomeCaption(GuiGraphicsExtractor g, Font font, String text,
                                          int x, int y, int width, float scale) {
        String clipped = font.substrByWidth(Component.literal(text), Math.max(0, (int) (width / scale))).getString();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, clipped, 0, 0, ToolkitTheme.ALERT_MUTED, true);
        g.pose().popMatrix();
    }

    private static IncomeLine itemIncomeLine(Identifier icon, String label, double rate, double unitPrice, int per) {
        double quantity = rate / unitPrice;
        String formula = CropHarvestTracker.format(quantity) + "/h × " + BoosterStatsManager.formatMoney(unitPrice * per)
                + (per == 1 ? "" : " / " + CompactMoney.price(per));
        return new IncomeLine(icon, label, rate, formula);
    }

    private static void renderUnregisteredCropIcon(GuiGraphicsExtractor g, int x, int y) {
        renderEarningsIcon(g, WHEAT_ICON, x, y);
        int red = 0xFFE5254A;
        for (int i = 1; i <= 6; i++) {
            g.fill(x + i, y + i, x + i + 1, y + i + 1, red);
            g.fill(x + 7 - i, y + i, x + 8 - i, y + i + 1, red);
        }
    }

    private static void renderEarningsIcon(GuiGraphicsExtractor g, Identifier texture, int x, int y) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f, 0.5f);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0f, 0f, 16, 16, 16, 16, 16, 16, 0xA0D6DAE2);
        g.pose().popMatrix();
    }
    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, DeltaTracker deltaTracker) {
        var toolkit=com.skyblocktoolkit.ToolkitConfig.get();
        var appearance = ToolkitAppearance.hud();
        int readoutColor = appearance.readoutColorOr(0xFFFFFFFF);
        long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (mc.gui != null && mc.gui.hud != null && mc.gui.hud.isHidden()) {
            return;
        }

        var timerRows = BoosterManager.timers.visible(now, toolkit.boosterHud, toolkit.xpBoosterHud);
        boolean rateActive = toolkit.rateTestHud && RateTracker.shouldShowHud();

        var fishing = com.skyblocktoolkit.ToolkitMod.FISHING;
        boolean oni = fishing.holdingOniRod(mc);
        var fishSettings = fishing.settings();
        boolean fishActive = toolkit.fishEarningsHud && (oni ? fishSettings.hasOniPrices() : fishSettings.hasPrices());
        boolean boneActive = toolkit.boneLeggingsHud && com.skyblocktoolkit.BoneLeggingsTracker.shouldShow(mc);
        if (timerRows.isEmpty() && !rateActive && !toolkit.cropEarningsHud && !fishActive && !toolkit.xpEarningsHud && !toolkit.cropHarvestHud && !boneActive) {
            return;
        }
        if (boneActive) com.skyblocktoolkit.BoneLeggingsTracker.render(extractor, mc);

        boolean holdingRod = mc.player.getMainHandItem().is(Items.FISHING_ROD)
                || mc.player.getOffhandItem().is(Items.FISHING_ROD);
        var earnings = BoosterStatsManager.earningsActivity.select(now,
                toolkit.cropEarningsHud, fishActive,
                mc.player.fishing != null, holdingRod,
                oni ? fishing.recentOniActivity(now) : com.skyblocktoolkit.ToolkitMod.FISHING_EARNINGS.recent(now, 5));
        boolean showCropEarnings = earnings == EarningsActivity.Tracker.CROPS;
        String fishLabel = earnings == EarningsActivity.Tracker.FISHING && fishActive
                ? (oni ? fishing.oniLabel(now) : com.skyblocktoolkit.ToolkitMod.fishingLabel())
                : "";
        boolean showXp = toolkit.xpEarningsHud && XpTracker.shouldShowHud();
        boolean showHarvest = toolkit.cropHarvestHud && CropHarvestTracker.shouldShowHud();
        renderEarningsStack(extractor, mc, now, showCropEarnings, fishLabel, showXp, showHarvest,
                showCropEarnings && ToolkitMod.earningsDetailsHeld(mc));
        int barX = getBarX(extractor.guiWidth());
        int barY = getBarY(mc, timerRows.size());

        // Pack active, enabled timers into consecutive rows: money first, then XP.
        for (int row = 0; row < timerRows.size(); row++) {
            var type = timerRows.get(row);
            var clock = BoosterManager.timers.clock(type);
            boolean reminder = BoosterManager.timers.reminding(type, now, toolkit.boosterReminder);
            String name = type == BoosterTimers.Type.MONEY ? appearance.moneyLabel() : appearance.xpLabel();
            String label = name + " +" + BoosterManager.timers.percentage(type) + "%: §f"
                + BoosterTimers.formatTime(clock.remaining(now), clock.hasTimer(now)) + (reminder ? " §7· ending" : "");
            renderTimerBar(extractor, mc, barX, barY + row * appearance.timerSpacing(), label, clock.progress(now), type, reminder);
        }

        // 2. Render Rate Test countdown indicator if running, preparing, or recently finished
        if (rateActive) {
            int rateY = timerRows.isEmpty() ? barY : barY + (timerRows.size() - 1) * appearance.timerSpacing() + appearance.timerHeight() + 4;
            renderRateTestHud(extractor, mc, barX, rateY);

            // Center-screen 3-2-1 Countdown Banner during prep
            if (RateTracker.isPreparing()) {
                int count = RateTracker.getPrepCountdownSeconds();
                if (count > 0) {
                    String centerMsg = "§eStarting in §c§l" + count + "...";
                    float scale = 1.6f;
                    float textW = mc.font.width(centerMsg) * scale;
                    float cx = (extractor.guiWidth() - textW) / 2.0f;
                    float cy = extractor.guiHeight() / 2.0f - 30.0f;

                    extractor.pose().pushMatrix();
                    extractor.pose().translate(cx, cy);
                    extractor.pose().scale(scale, scale);
                    extractor.text(mc.font, centerMsg, 0, 0, 0xFFFFFFFF, true);
                    extractor.pose().popMatrix();
                }
            }
        }
    }
}
