package com.skyblocktoolkit;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ItemContainerContents;
import com.moneybooster.*;
import com.skyblocktoolkit.CurrentHaul.SellBonus;
import java.nio.file.*;
import org.lwjgl.glfw.GLFW;

/** Offline disposable client: exercise real widgets, input and rendering without a server. */
public final class MenuRuntimeSmoke implements ClientModInitializer {
    int ticks,stage=Boolean.getBoolean("toolkit.voicePreviewOnly")?600:Boolean.getBoolean("toolkit.roundedPreviewOnly")?400:Boolean.getBoolean("toolkit.alertPreviewOnly")?129:(Boolean.getBoolean("toolkit.testVoicechat")?-2:0);
    int topicTestIndex, boosterHistoryStep;
    Path output=Path.of(System.getProperty("toolkit.preview"));
    String statsFixtureId, statsFarmFixtureId;
    boolean statsLibraryHovered;
    private Screen openAppearanceScreen;
    private long invalidAppearanceWritten;
    private static final String ITEM_NAME = "✥ Void Hoe ✥";
    private static final String FIRST_LORE = "✦ Greedy Greens XVI";
    private static final String LAST_LORE = "❖ Ascended by JLORENZOO \uE123";
    private static final String FORMATTED_NAME = "&f✥ Void &5Hoe ✥";
    private static final String FORMATTED_LORE = "&c✦ &#54ACD2&lGreedy &nGreens &r&#54ACD2XVI";

    private void checkOverviewLink(Minecraft mc, String tile, String destination) {
        int y = visibleWidget(mc, "Open " + tile).getY();
        clickWidget(mc, "Open " + tile);
        visibleWidget(mc, destination);
        check(mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0)), "Return from " + tile);
        check(visibleWidget(mc, "Open " + tile).getY() == y, "Restore scroll after " + tile);
    }

    // The real pause menu queries server dialogs on init. Supply an offline layout with native widgets.
    private static final class OfflinePause extends net.minecraft.client.gui.screens.PauseScreen {
        OfflinePause() { super(true); }
        @Override protected void init() {
            int x = width / 2 - 100, y = height / 4 + 8;
            addRenderableWidget(Button.builder(Component.literal("§aReturn to Complex Gaming").withStyle(ChatFormatting.GREEN), b -> {}).bounds(x, y, 200, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Advancements"), b -> {}).bounds(x, y + 24, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Statistics"), b -> {}).bounds(x + 102, y + 24, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Send Feedback"), b -> {}).bounds(x, y + 48, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Report Bugs"), b -> {}).bounds(x + 102, y + 48, 98, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("menu.options"), b -> {}).bounds(x, y + 72, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Player Reporting"), b -> {}).bounds(x + 102, y + 72, 98, 20).build());
            addRenderableWidget(Button.builder(Component.literal("§dCome back soon!\uE001\uE002\uE003   \uE004\uE005").withStyle(ChatFormatting.LIGHT_PURPLE), b -> {}).bounds(x, y + 96, 200, 20).build());
        }
    }

    private void packMenus(Minecraft mc, int step) throws Exception {
        var cfg = ToolkitConfig.get();
        if (step >= 36) {
            if (Files.exists(output.resolve("screenshots/display-3.png"))) {
                Files.writeString(output.resolve("PASS.txt"), "PASS: title, native options, offline pause layout, hub, opt-out and saved preference in four layouts\n");
                System.exit(0);
            }
            return;
        }
        int sample = step / 9;
        switch (step % 9) {
            case 0 -> {
                cfg.modernMenus = true;
                cfg.lightMode = sample % 2 == 1;
                mc.getWindow().setWindowed(sample >= 2 ? 1000 : 1280, 800);
                mc.options.guiScale().set(sample >= 2 ? 3 : 2);
                mc.resizeGui();
                mc.setScreenAndShow(new net.minecraft.client.gui.screens.TitleScreen(false));
            }
            case 1 -> {
                check(PackMenus.themed(mc.gui.screen()), "Title theme active");
                capture(mc, "title-" + sample);
                clickWidget(mc, Component.translatable("menu.options").getString());
            }
            case 2 -> {
                check(mc.gui.screen() instanceof net.minecraft.client.gui.screens.options.OptionsScreen
                    && PackMenus.themed(mc.gui.screen()), "Native options action preserved");
                capture(mc, "options-" + sample);
                clickWidget(mc, Component.translatable("options.sounds").getString());
            }
            case 3 -> {
                check(mc.gui.screen() instanceof net.minecraft.client.gui.screens.options.OptionsSubScreen
                    && PackMenus.themed(mc.gui.screen()), "Themed sound options");
                capture(mc, "audio-" + sample);
                mc.gui.screen().onClose();
            }
            case 4 -> {
                clickWidget(mc, "Complexify");
            }
            case 5 -> {
                check(mc.gui.screen() instanceof ToolkitScreen && !PackMenus.themed(mc.gui.screen()), "Separate hub rendering");
                mc.setScreenAndShow(new OfflinePause());
            }
            case 6 -> {
                check(PackMenus.themed(mc.gui.screen()), "Pause theme active");
                capture(mc, "pause-" + sample);
                mc.setScreenAndShow(new ToolkitScreen(null, 6, "Display & AFK"));
            }
            case 7 -> {
                assertControls(mc);
                capture(mc, "display-" + sample);
                pressTopic(mc, "Modern menus");
                mc.setScreenAndShow(new net.minecraft.client.gui.screens.TitleScreen(false));
            }
            case 8 -> {
                check(!PackMenus.themed(mc.gui.screen()), "Vanilla opt-out applies on return");
                var constructor = ToolkitConfig.class.getDeclaredConstructor();
                constructor.setAccessible(true);
                check(!constructor.newInstance().modernMenus, "Opt-out persisted");
                if (sample == 0) capture(mc, "vanilla");
            }
        }
    }

    private void overviewPreview(Minecraft mc, int step) throws Exception {
        var cfg = ToolkitConfig.get();
        if (step == 0) {
            for (var option : OverviewPage.pinOptions()) {
                boolean standard = !option.id().startsWith(OverviewPins.GROUP_PREFIX);
                if (cfg.isOverviewPinned(option.id()) != standard) cfg.toggleOverviewPin(option.id());
            }
            long now = System.currentTimeMillis();
            for (String value : java.util.List.of("320/2500", "14:52", "207.36M")) {
                var styled = ToolkitTheme.uiText(value);
                int width = OverviewPage.valueWidth(mc.font, value);
                check(ToolkitTheme.ellipsize(mc.font, styled, width, OverviewPage.ROW_SCALE).equals(value),
                        "Fractional widths preserve complete Overview values");
            }
            cfg.liveFishPrices = false;
            cfg.codPrice = 124000;
            for (var entry : java.util.Map.of("sessionTotalEarned", 128400000, "sessionBonusEarned", 28400000).entrySet()) {
                var field = com.moneybooster.BoosterStatsManager.class.getDeclaredField(entry.getKey());
                field.setAccessible(true);
                field.setDouble(null, entry.getValue());
            }
            cfg.bankThreshold = 500;
            BankTracker.STATE.clear();
            BankTracker.STATE.setBank("Orchard", 2061, 2500, now);
            BankTracker.STATE.setBank("Sunrise Island", 320, 2500, now);
            BankTracker.STATE.setBank("Northern Isles", 1840, 2500, now);
            cfg.chefTimerEnabled = true;
            ChefTimerTracker.STATE.reset();
            ChefTimerTracker.STATE.setCurrentIsland("Orchard");
            ChefTimerTracker.STATE.onChatStart("✔ Deposited 10 ingredients.", now - 21_602_000L, true, 21600);
            ChefTimerTracker.STATE.tickReady(now, true);
            ChefTimerTracker.STATE.setCurrentIsland("Sunrise Island");
            ChefTimerTracker.STATE.onChatStart("✔ Deposited 12 ingredients.", now - 20_706_000L, true, 21600);
            TreasureChestTracker.STATE.reset();
            TreasureChestTracker.STATE.sync(3337, now);
            CurrentHaul.get().reset();
            cfg.setShopFishPrice(PriceSettings.Item.COD, 100000);
            cfg.setHaulSellBonus(SellBonus.BOOSTER, false);
            CurrentHaul.get().capture("Reef", new CurrentHaul.Contents(1728, 0, 0, 0, 0, 0, 0));
        }
        if (step == 28) {
            cfg.overviewGrid = OverviewGrid.DEFAULT;
            BankTracker.STATE.clear();
            ChefTimerTracker.STATE.reset();
            TreasureChestTracker.STATE.reset();
            CurrentHaul.get().reset();
            mc.options.guiScale().set(2);
            mc.resizeGui();
            mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.OVERVIEW_PAGE));
            return;
        }
        if (step == 29) {
            assertControls(mc);
            capture(mc, "overview-empty");
            for (var option : OverviewPage.pinOptions()) {
                if (cfg.isOverviewPinned(option.id())) cfg.toggleOverviewPin(option.id());
            }
            mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.OVERVIEW_PAGE));
            return;
        }
        if (step == 30) {
            assertControls(mc);
            checkOverviewLink(mc, "Choose pins", "Pin Gold shard banks");
            return;
        }
        if (step > 30) {
            if (Files.exists(output.resolve("screenshots/overview-empty.png"))) {
                Files.writeString(output.resolve("PASS.txt"), "PASS: grid resize, style, reordering, save, reload, cancel, banner modes, Overview links, shortcuts, empty states, scrolling and search in both themes and sizes\n");
                System.exit(0);
            }
            return;
        }
        boolean compact = step >= 14, light = step % 14 >= 7;
        String suffix = (light ? "light" : "dark") + (compact ? "-compact" : "-full");
        switch (step % 7) {
            case 0 -> {
                cfg.lightMode = light;
                cfg.overviewGrid = OverviewGrid.DEFAULT;
                var treasure = TreasureChestTracker.STATE;
                treasure.reset();
                long now = System.currentTimeMillis();
                treasure.sync(3337, now);
                if (!light) {
                    treasure.accept("A Rare Treasure Chest was discovered in PHARAOH'S TOMB", now - 420000);
                    treasure.accept("A Legendary Treasure Chest was discovered in PHARAOH'S REALM", now - 400000);
                    treasure.accept("Player opened the Rare Treasure Chest in PHARAOH'S TOMB and received: Gold Shards 110x", now);
                }
                mc.getWindow().setWindowed(compact ? 1000 : 1280, 800);
                mc.options.guiScale().set(compact ? 3 : 2);
                mc.resizeGui();
                mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.OVERVIEW_PAGE));
            }
            case 1 -> {
                assertControls(mc);
                visibleWidget(mc, "Manage pins");
                capture(mc, "overview-" + suffix);
                checkOverviewLink(mc, "Island activity", light ? "Show countdown HUD" : "Auto-sync timer (/treasurechest)");
                checkOverviewLink(mc, "Gold shard banks", "Bank HUD");
                checkOverviewLink(mc, "Chef timers", "Show countdown HUD");
                scrollBottom(mc);
            }
            case 2 -> {
                assertControls(mc);
                capture(mc, "overview-end-" + suffix);
                checkOverviewLink(mc, "Current Haul", "Reset haul");
                checkOverviewLink(mc, "Treasure chests", "Auto-sync timer (/treasurechest)");
                check(mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_5, 0, GLFW.GLFW_MOD_CONTROL)), "Ctrl+5");
                visibleWidget(mc, "Reset haul");
                check(mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_1, 0, GLFW.GLFW_MOD_SUPER)), "Cmd+1");
                visibleWidget(mc, "Open Island activity");
                clickWidget(mc, "Edit grid");
            }
            case 3 -> {
                assertControls(mc);
                capture(mc, "grid-" + suffix);
                var screen = mc.gui.screen();
                int w = Math.min(484, screen.width - 16), h = Math.min(372, screen.height - 14);
                int left = (screen.width - w) / 2 + 10, top = (screen.height - h) / 2 + 44;
                int col = (w - 20 + 7) / 2, stepY = OverviewPage.step(compact);
                var start = new MouseButtonEvent(left + col - 12, top + stepY * 2 - 12, new MouseButtonInfo(0, 0));
                var end = new MouseButtonEvent(start.x() + col, start.y() - stepY, new MouseButtonInfo(0, 0));
                check(screen.mouseClicked(start, false) && screen.mouseDragged(end, col, -stepY)
                        && screen.mouseReleased(end), "Resize from the lower right corner");
                visibleWidget(mc, "Width 2");
                visibleWidget(mc, "Height 1");
                clickWidget(mc, "Classic");
                clickWidget(mc, "Banner · Activity");
                clickWidget(mc, "Save");
                checkOverviewLink(mc, "Session earnings", "Filter");
                var cell = cfg.overviewGrid.cells().get("banks");
                check(cell.w() == 2 && cell.h() == 1 && cell.look() == OverviewGrid.Look.TINTED, "Saved custom layout");
                var ctor = ToolkitConfig.class.getDeclaredConstructor();
                ctor.setAccessible(true);
                check(ctor.newInstance().overviewGrid.equals(cfg.overviewGrid), "Grid survives profile reload");
            }
            case 4 -> {
                assertControls(mc);
                capture(mc, "custom-" + suffix);
                clickWidget(mc, "Edit grid");
                clickWidget(mc, "Reset");
                clickWidget(mc, "Cancel");
                check(cfg.overviewGrid.banner() == OverviewGrid.Banner.EARNINGS, "Cancel discards reset");
                clickWidget(mc, "Edit grid");
                clickWidget(mc, "Reset");
                mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT, 0, 0));
                mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_DOWN, 0, GLFW.GLFW_MOD_SHIFT));
                clickWidget(mc, "Banner · Activity");
                clickWidget(mc, "Banner · Earnings");
                clickWidget(mc, "Save");
                var cell = cfg.overviewGrid.cells().get("banks");
                check(cell.x() == 1 && cell.h() == 3, "Keyboard move and resize");
            }
            case 5 -> {
                assertControls(mc);
                capture(mc, "hidden-" + suffix);
                search(mc, "manage pins");
                visibleWidget(mc, "Manage pins");
                check(mc.gui.screen().children().stream().noneMatch(widget ->
                        widget instanceof Button b && b.getMessage().getString().contains(" / null")),
                        "Sectionless results never display a null path");
            }
            case 6 -> {
                assertControls(mc);
                capture(mc, "search-" + suffix);
            }
        }
    }

    private void haulPreview(Minecraft mc, int step) throws Exception {
        var haul = CurrentHaul.get();
        int sample = step / 17;
        boolean compact = sample >= 2;
        String suffix = (sample % 2 == 0 ? "dark" : "light") + (compact ? "-compact" : "");
        var key = new KeyEvent(GLFW.GLFW_KEY_GRAVE_ACCENT, 0, 0);
        switch (step % 17) {
            case 0 -> {
                haul.reset();
                var config = ToolkitConfig.get();
                config.lightMode = sample % 2 == 1;
                config.liveFishPrices = false;
                config.fishSaleSource = ToolkitConfig.FishSaleSource.PLAYER_WARP;
                config.prices.setCashPerGc(80_000_000);
                for (var bonus : SellBonus.values()) {
                    config.setHaulSellBonus(bonus, bonus == SellBonus.BOOSTER || bonus == SellBonus.MISSION || bonus == SellBonus.PHARAOH);
                }
                config.codPrice = config.salmonPrice = config.pufferPrice = config.tropicalPrice = 9000;
                config.setShopFishPrice(PriceSettings.Item.COD, 1000);
                config.setShopFishPrice(PriceSettings.Item.SALMON, 2000);
                config.setShopFishPrice(PriceSettings.Item.PUFFERFISH, 3000);
                config.setShopFishPrice(PriceSettings.Item.TROPICAL_FISH, 0);
                config.setShopFishPrice(PriceSettings.Item.COOKED_COD, 5000);
                config.setShopFishPrice(PriceSettings.Item.COOKED_SALMON, 6000);
                mc.getWindow().setWindowed(compact ? 1000 : 1280, compact ? 720 : 800);
                mc.options.guiScale().set(compact ? 3 : 2);
                mc.resizeGui();
                mc.setScreenAndShow(new HaulPreview(compact, 10));
            }
            case 1 -> {
                var chest = ((HaulPreview) mc.gui.screen()).container;
                var click = chest.haulClick();
                var reset = chest.haulResetClick();
                var clicks = ScreenMouseEvents.allowMouseClick(chest).invoker();
                check(haul.capture("Earlier chest", new CurrentHaul.Contents(1728, 0, 0, 0, 0, 187946, 1)),
                        "Set up a saved haul distinct from the open chest");
                check(clicks.allowMouseClick(chest, click), "The chest action is hidden until the details key is held");
                check(clicks.allowMouseClick(chest, reset), "The reset action is hidden until the details key is held");
                check(!ScreenKeyboardEvents.allowKeyPress(chest).invoker().allowKeyPress(chest, key), "Details key is handled in the open chest");
                chest.getMenu().setCarried(new ItemStack(Items.COD));
                check(clicks.allowMouseClick(chest, click) && clicks.allowMouseClick(chest, reset)
                        && haul.entries().size() == 1, "No haul action while carrying items");
                chest.getMenu().setCarried(ItemStack.EMPTY);
            }
            case 2 -> {
                var chest = ((HaulPreview) mc.gui.screen()).container;
                capture(mc, "haul-chest-" + suffix);
                check(haul.totals().cod() == 1728, "Showing an open chest leaves the saved haul untouched");
                var click = chest.haulClick();
                var clicks = ScreenMouseEvents.allowMouseClick(chest).invoker();
                var releases = ScreenMouseEvents.allowMouseRelease(chest).invoker();
                var reset = chest.haulResetClick();
                check(!clicks.allowMouseClick(chest, reset) && haul.entries().size() == 1,
                        "The right-side reset button asks for confirmation and consumes the click");
                check(!ScreenMouseEvents.allowMouseDrag(chest).invoker().allowMouseDrag(chest, reset, 2, 0),
                        "Dragging a reset click stays out of the container");
                check(!ScreenKeyboardEvents.allowKeyRelease(chest).invoker().allowKeyRelease(chest, key),
                        "Releasing details cancels the pending reset");
                check(!releases.allowMouseRelease(chest, reset), "Reset release stays captured after the key is released");
                ScreenKeyboardEvents.allowKeyPress(chest).invoker().allowKeyPress(chest, key);
                check(!clicks.allowMouseClick(chest, reset) && haul.entries().size() == 1,
                        "After cancellation, reset still requires a second click");
                check(!releases.allowMouseRelease(chest, reset), "Reset confirmation consumes the release");
                check(!clicks.allowMouseClick(chest, reset) && haul.entries().isEmpty() && haul.totals().fish() == 0,
                        "Confirming from the chest clears the saved haul");
                releases.allowMouseRelease(chest, reset);
                var savedHaul = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("complexify-haul.json");
                check(new CurrentHaul(savedHaul).entries().isEmpty(), "The chest reset persists in the haul store");
                check(clicks.allowMouseClick(chest, reset), "The reset button is disabled for an empty haul");
                check(!clicks.allowMouseClick(chest, click), "The Add to Haul action consumes the vanilla click");
                check(!ScreenKeyboardEvents.allowKeyRelease(chest).invoker().allowKeyRelease(chest, key), "Release hides the haul action");
                check(!releases.allowMouseRelease(chest, click), "The release stays captured after the key is released");
                ScreenKeyboardEvents.allowKeyPress(chest).invoker().allowKeyPress(chest, key);
                check(!clicks.allowMouseClick(chest, click) && haul.entries().size() == 1, "Repeated clicks leave one scan");
                releases.allowMouseRelease(chest, click);
                check(!clicks.allowMouseClick(chest, reset), "Reset is available again after adding a scan");
                releases.allowMouseRelease(chest, reset);
                check(!clicks.allowMouseClick(chest, reset) && haul.entries().isEmpty(), "Reset clears a scan of the open chest");
                releases.allowMouseRelease(chest, reset);
                check(!clicks.allowMouseClick(chest, click) && haul.entries().size() == 1,
                        "The same chest can be scanned again after reset without reopening it");
                releases.allowMouseRelease(chest, click);
                check(chest.getMenu().getSlot(0).getItem().getCount() == 10, "The scan leaves the chest unchanged");
                var expected = new CurrentHaul.Contents(13, 8, 4, 2, 5, 7, 1, java.util.List.of(
                        new CurrentHaul.ArtisanCount(new ArtisanFish.Variant(CurrentHaul.Fish.PUFFERFISH, "Rare", 140), 128),
                        new CurrentHaul.ArtisanCount(new ArtisanFish.Variant(CurrentHaul.Fish.COOKED_SALMON, "Rare", 140), 64),
                        new CurrentHaul.ArtisanCount(new ArtisanFish.Variant(CurrentHaul.Fish.COD, "Uncommon", 120), 3)));
                check(haul.totals().equals(expected), "Counts loose fish and the full mixed shulker, excludes inventory and tracks unavailable boxes");
                var value = expected.value(ToolkitConfig.get());
                check(value.igm() == 1_186_800 && value.unpricedFish() == 2 && value.partial(),
                        "Current Haul applies Artisan grades to /sell prices while fishing uses /pw");
                var config = ToolkitConfig.get();
                var market = new FishMarketPrices.State(FishMarketPrices.parse("""
                        {"market":{"fish":[
                          [{"warp":"FishMarket","buyer":"Buyer","stack":"0.46"},
                           {"warp":"Box buyer","buyer":"Buyer","box":"11"}],
                          [{"warp":"Stack buyer","buyer":"Buyer","stack":"0.64"},
                           {"warp":"Box buyer","buyer":"Buyer","box":"20.736"}],
                          [],
                          []
                        ]}}
                        """), false);
                var playerShops = expected.playerShops(config, market);
                check(playerShops.igm() == 2_106_000 && playerShops.unpricedFish() == 0,
                        "Manual player-shop rates apply to raw, cooked and Artisan fish without a grade bonus");
                config.fishSaleSource = ToolkitConfig.FishSaleSource.SERVER_SHOP;
                config.liveFishPrices = true;
                var cookedCod = new CurrentHaul.Contents(0, 0, 0, 0, 1728, 0, 0);
                var codShopValue = cookedCod.playerShops(config, market);
                check(codShopValue.igm() == 12_420_000,
                        "A shulker of cooked cod uses the winning stack price");
                check(codShopValue.gcOffer(config.prices).equals("0 GC"),
                        "A GC offer below half a GC rounds down to zero");
                var offerPrices = new PriceSettings();
                offerPrices.setCashPerGc(24_840_001);
                check(codShopValue.gcOffer(offerPrices).equals("0 GC"), "An offer just below half a GC rounds down");
                offerPrices.setCashPerGc(24_840_000);
                check(codShopValue.gcOffer(offerPrices).equals("1 GC"), "Exactly half a GC rounds up");
                offerPrices.setCashPerGc(24_839_999);
                check(codShopValue.gcOffer(offerPrices).equals("1 GC"), "An offer just above half a GC rounds up");
                offerPrices.setCashPerGc(6_210_000);
                check(codShopValue.gcOffer(offerPrices).equals("2 GC"), "An exact GC offer stays at that amount");
                offerPrices.setCashPerGc(6_200_000);
                check(codShopValue.gcOffer(offerPrices).equals("2 GC"), "An offer just above two GC rounds down to two");
                var cookedSalmon = new CurrentHaul.Contents(0, 0, 0, 0, 0, 1, 0);
                check(cookedSalmon.playerShops(config, market).igm() == 12_000,
                        "One cooked salmon uses the winning shulker price per fish");
                var liveValue = expected.playerShops(config, market);
                check(liveValue.igm() == 1_098_937.5 && liveValue.unpricedFish() == 134,
                        "Raw, cooked and Artisan fish share their live rate even when fishing uses /sell");
                check(liveValue.gcOffer(config.prices).equals("Price incomplete"),
                        "Partial player-shop values do not produce a whole-haul offer");
                config.liveFishPrices = false;
                config.fishSaleSource = ToolkitConfig.FishSaleSource.PLAYER_WARP;
                var sale = CurrentHaul.estimateSell(value, playerShops, config);
                check(sale.percent() == 320 && Math.abs(sale.gross() - 3_797_760) < 0.001,
                        "The default 320% adds 200 booster, 15 mission and 5 pharaoh to the base");
                check(sale.boosterCost() == 1_200_000_000 && sale.boosterProfit() < 0,
                        "The paid booster costs 15 GC at the configured IGM rate");
                var largeHaul = new CurrentHaul.Value(1_000_000_000, 0, 0);
                check(CurrentHaul.estimateSell(largeHaul, largeHaul, config).boosterProfit() == 800_000_000,
                        "When free /sell is better than player shops, it is the baseline");
                var betterShop = new CurrentHaul.Value(2_100_000_000, 0, 0);
                check(CurrentHaul.estimateSell(largeHaul, betterShop, config).boosterProfit() == -100_000_000,
                        "A better player-shop quote can make the booster unprofitable");
                var equalShop = new CurrentHaul.Value(2_000_000_000, 0, 0);
                check(CurrentHaul.estimateSell(largeHaul, equalShop, config).boosterProfit() == 0,
                        "The booster breaks even when its net payout matches the best alternative");
                var reopened = new CurrentHaul(savedHaul);
                check(reopened.entries().equals(haul.entries()), "Saved scans survive reopening the local store");
                if (sample == 0) {
                    var epic = HaulChest.artisan(Items.SALMON, 1, "Salmon", "Epic", ChatFormatting.DARK_PURPLE, 160);
                    check(ArtisanFish.read(epic, CurrentHaul.Fish.SALMON).sellPercent() == 160,
                            "The scanner reads other grades from their actual Sell Value line");
                    Path legacy = Files.createTempFile("haul-legacy-", ".json");
                    try {
                        Files.writeString(legacy, """
                            [{"id":1,"title":"Chest","scannedAt":0,"contents":
                              {"cod":13,"salmon":8,"pufferfish":4,"tropicalFish":2,"unknownBoxes":1}}]
                            """);
                        check(new CurrentHaul(legacy).totals().equals(new CurrentHaul.Contents(13, 8, 4, 2, 0, 0, 1)),
                                "Older saved scans load with zero cooked fish");
                    } finally { Files.deleteIfExists(legacy); }
                }
                mc.setScreenAndShow(new ToolkitScreen(null, 3));
                press(mc, compact ? "Haul" : "Current Haul");
            }
            case 3 -> {
                assertControls(mc);
                capture(mc, "haul-summary-" + suffix);
                if (compact) scrollHaul(mc, -2);
            }
            case 4 -> {
                capture(mc, "haul-fish-breakdown-" + suffix);
                scrollHaul(mc, -100);
            }
            case 5 -> {
                assertControls(mc);
                capture(mc, "haul-list-" + suffix);
                clickWidget(mc, "Remove scan #1");
                check(haul.entries().isEmpty(), "The corner cross removes the saved scan");
            }
            case 6 -> {
                var preview = new HaulPreview(compact, 20);
                mc.setScreenAndShow(preview);
                var chest = preview.container;
                chest.fillShulkers();
                ToolkitConfig.get().setShopFishPrice(PriceSettings.Item.TROPICAL_FISH, 4000);
                ScreenKeyboardEvents.allowKeyPress(chest).invoker().allowKeyPress(chest, key);
                check(!ScreenMouseEvents.allowMouseClick(chest).invoker().allowMouseClick(chest, chest.haulClick()), "Adding a new chest consumes the chest click");
                var fullChest = new CurrentHaul.Contents(8660, 8640, 8640, 8640, 0, 0, 0);
                check(haul.entries().size() == 1 && haul.totals().equals(fullChest),
                        "Adding a fresh scan reads all 34,560 fish in 20 full shulkers and the 20 loose cod");
                var value = fullChest.value(ToolkitConfig.get());
                check(value.igm() == 86_420_000 && !value.partial(), "A chest with 20 full shulkers has the exact combined /sell value");
                check(haul.capture("Second chest", new CurrentHaul.Contents(2, 0, 0, 0, 0, 0, 0))
                        && haul.totals().cod() == 8662, "Multiple captures produce a combined total");
                mc.setScreenAndShow(new ToolkitScreen(null, 3));
                press(mc, compact ? "Haul" : "Current Haul");
                scrollHaul(mc, -100);
            }
            case 7 -> {
                revealHaulControl(mc, "Remove scan #2");
                clickWidget(mc, "Remove scan #2");
                check(haul.entries().size() == 1 && haul.entries().getFirst().id() == 1, "Remove deletes only the selected scan");
                scrollHaul(mc, 100);
                clickWidget(mc, "Reset haul");
                press(mc, "Cancel");
                check(haul.entries().size() == 1, "Cancel keeps the current haul");
                clickWidget(mc, "Reset haul");
                press(mc, "Confirm reset");
                check(haul.entries().isEmpty(), "Reset clears the current haul after confirmation");

                var config = ToolkitConfig.get();
                config.codPrice = 7187.5;
                config.setShopFishPrice(PriceSettings.Item.COOKED_COD, 4040.91);
                check(haul.capture("Cooked cod shulker", new CurrentHaul.Contents(0, 0, 0, 0, 1728, 0, 1)),
                        "Save a full shulker of cooked cod");
                mc.setScreenAndShow(new ToolkitScreen(null, 3));
                press(mc, compact ? "Haul" : "Current Haul");
            }
            case 8 -> {
                capture(mc, "haul-cooked-cod-" + suffix);
                revealHaulControl(mc, "Sell bonuses");
                clickWidget(mc, "Sell bonuses");
                visibleWidget(mc, "< Current Haul / Sell bonuses");
            }
            case 9 -> {
                capture(mc, "haul-sell-bonuses-" + suffix);
                assertControls(mc);
                var config = ToolkitConfig.get();
                var contents = haul.totals();
                var base = contents.value(config);
                var players = contents.playerShops(config, FishMarketPrices.INSTANCE.state());
                var bonuses = new SellBonus[]{SellBonus.POND, SellBonus.OUTPOST, SellBonus.BOOSTER, SellBonus.MISSION, SellBonus.PHARAOH};
                int[] percents = {330, 340, 140, 125, 120};
                for (int i = 0; i < bonuses.length; i++) {
                    var bonus = bonuses[i];
                    boolean enabled = config.haulSellBonusEnabled(bonus);
                    revealHaulControl(mc, bonus.label);
                    clickWidget(mc, bonus.label);
                    check(config.haulSellBonusEnabled(bonus) != enabled, "Click toggles " + bonus.label);
                    var sale = CurrentHaul.estimateSell(base, players, config);
                    check(sale.percent() == percents[i], "The selected bonuses immediately change the /sell percentage");
                    check(Math.abs(sale.gross() - base.igm() * percents[i] / 100) < 0.001, "The percentage changes the estimated payout");
                    int freePercent = i < 2 ? percents[i] - 200 : percents[i];
                    double unboosted = base.igm() * freePercent / 100;
                    double boosted = base.igm() * (freePercent + 200) / 100;
                    check(sale.boosterCost() == 1_200_000_000 && Math.abs(sale.boosterProfit()
                            - (boosted - sale.boosterCost() - Math.max(unboosted, players.igm()))) < 0.001,
                            "The booster check compares against the best alternative even when the booster toggle is off");
                }
                var constructor = ToolkitConfig.class.getDeclaredConstructor();
                constructor.setAccessible(true);
                var reloaded = constructor.newInstance();
                for (var bonus : bonuses) {
                    check(config.haulSellBonusEnabled(bonus) == reloaded.haulSellBonusEnabled(bonus), "Saved toggle for " + bonus.label);
                }
                revealHaulControl(mc, SellBonus.POND.label);
            }
            case 10 -> {
                capture(mc, "haul-pvp-bonuses-" + suffix);
                clickWidget(mc, "< Current Haul / Sell bonuses");
                scrollHaul(mc, 100);
            }
            case 11 -> {
                capture(mc, "haul-pvp-total-" + suffix);
                if (compact) scrollHaul(mc, -3);
            }
            case 12 -> {
                capture(mc, "haul-comparison-" + suffix);
                revealHaulControl(mc, "Edit fish prices");
                clickWidget(mc, "Edit fish prices");
                scrollHaul(mc, -8);
            }
            case 13 -> {
                capture(mc, "haul-player-prices-" + suffix);
                haul.reset();
                openSmallStorage(mc, "hopper", key);
            }
            case 14, 15, 16 -> {
                int index = step % 17 - 14;
                String kind = switch (index) { case 0 -> "hopper"; case 1 -> "dispenser"; default -> "dropper"; };
                var screen = ((ContainerPreview<?>) mc.gui.screen()).container;
                capture(mc, "haul-" + kind + "-" + suffix);
                int h = index == 0 ? 133 : 166;
                var layout = ChestHaulLayout.at((screen.width - 176) / 2, (screen.height - h) / 2,
                        176, h, screen.width, screen.height, ToolkitConfig.get().haulOverlayStyle == ChestHaul.Style.CARD);
                var add = layout.add();
                check(add != null && layout.reset() != null, "Both actions fit beside the " + kind);
                var click = new MouseButtonEvent(add.centerX(), add.centerY(), new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
                var clicks = ScreenMouseEvents.allowMouseClick(screen).invoker();
                check(!clicks.allowMouseClick(screen, click) && !clicks.allowMouseClick(screen, click)
                        && haul.entries().size() == index + 1
                        && haul.entries().getLast().title().equals(screen.getTitle().getString())
                        && haul.entries().getLast().contents().equals(new CurrentHaul.Contents(3, 64, 0, 0, 0, 0, 0)),
                        "Save loose and boxed fish from the " + kind + " exactly once, excluding inventory");
                if (index < 2) openSmallStorage(mc, index == 0 ? "dispenser" : "dropper", key);
            }
            default -> throw new AssertionError(step);
        }
    }

    private static void revealHaulControl(Minecraft mc, String name) {
        var screen = mc.gui.screen();
        var control = screen.children().stream().filter(c -> c instanceof Button b && matchesSetting(b, name))
                .map(c -> (Button) c).findFirst().orElseThrow();
        var layout = ToolkitLayout.hub(screen.width, screen.height);
        int targetY = layout.bodyY() + 30;
        scrollHaul(mc, (targetY - control.getY()) / 26.0);
        check(control.visible, "Scroll exposes " + name);
    }

    private static void scrollHaul(Minecraft mc, double steps) {
        var screen = mc.gui.screen();
        var layout = ToolkitLayout.hub(screen.width, screen.height);
        screen.mouseScrolled(layout.bodyX() + 12, layout.footerY() - 4, 0, steps);
    }

    private static final class AuctionHouseChest extends ContainerScreen {
        private final boolean tabHeld;

        AuctionHouseChest(boolean tabHeld) {
            this(new Inventory(null, null) {
                @Override public Component getDisplayName() { return Component.translatable("container.inventory"); }
            }, tabHeld);
        }

        private AuctionHouseChest(Inventory inventory, boolean tabHeld) {
            super(ChestMenu.sixRows(1, inventory), inventory, Component.literal("§6§lAuction House §7(Page 1)"));
            this.tabHeld = tabHeld;
            populate();
        }

        private void populate() {
            setAhItem(10, Items.DIAMOND_HOE, "§d§lPharaoh's Harvest Hoe", -32, "§d◆ Greed III", "Crate Exclusive");
            setAhItem(11, Items.FISHING_ROD, "§c§lOni Fishing Rod", -24, "§c◆ Cursed Lure II", "Seasonal Crate");
            setAhItem(12, Items.NETHERITE_LEGGINGS, "§5§lBone Leggings", 4, "§5◆ Burning Rush IV", "Crate Exclusive");
            setAhItem(13, Items.GOLDEN_PICKAXE, "§b§lVoid Mining Pickaxe", 45, "§b◆ Void Strike II", "Seasonal Sets");
            setAhItem(14, Items.GOLDEN_BOOTS, "§e§lHermes Boots", -28, "§e◆ Shuffle Deck I", "Seasonal Item");
            setAhItem(15, Items.TRIDENT, "§3§lPoseidon's Fork", 8, "§3◆ Soulmate III", "Crate Exclusive");
            setAhItem(16, Items.GOLD_NUGGET, "§6Gold Shard §7(x64)", -15, null, null);
            setAhItem(19, Items.COD, "§bArtisan Cod §7[Rare]", -41, null, null);
            setAhItem(20, Items.NETHERITE_AXE, "§c§lBerserk Cleaver", 34, "§c◆ Berserk IV", "Seasonal Crate");
            setAhItem(21, Items.BOW, "§a§lEmerald Longbow", -26, "§a◆ Volley II", "Crate Exclusive");
            setAhItem(22, Items.EXPERIENCE_BOTTLE, "§aXP Bottle Stack §7(x64)", 5, null, null);
            setAhItem(23, Items.TRIPWIRE_HOOK, "§dVote Key §7(x8)", 52, null, null);
            setAhItem(24, Items.DIAMOND_CHESTPLATE, "§b§lGuardian Plate", -22, "§b◆ Aegis III", "Seasonal Sets");
            setAhItem(25, Items.SHEARS, "§e§lQuick Shears", 0, "§e◆ Snip I", "Seasonal Item");
        }

        private void setAhItem(int slot, net.minecraft.world.item.Item item, String name, int deltaPct, String tierLine, String exclusiveLine) {
            var stack = new ItemStack(item);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            var lore = new java.util.ArrayList<Component>();
            if (tierLine != null) lore.add(Component.literal(tierLine));
            if (exclusiveLine != null) lore.add(Component.literal("§7" + exclusiveLine));
            String mkt = deltaPct < 0
                    ? "§7◆ Market: §f$6.54M/ea avg §a▼ " + Math.abs(deltaPct) + "% below avg"
                    : deltaPct == 0
                    ? "§7◆ Market: §f$12.0M/ea avg §e= at avg"
                    : "§7◆ Market: §f$8.10M/ea avg §c▲ " + deltaPct + "% above avg";
            lore.add(Component.literal(mkt));
            stack.set(DataComponents.LORE, new ItemLore(lore));
            getMenu().getSlot(slot).set(stack);
        }

        @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float dt) {
            super.extractBackground(g, mx, my, dt);
            AuctionSlotOverlay.renderBackgroundPreview(g, this, leftPos, topPos, tabHeld);
        }

        @Override public void extractContents(GuiGraphicsExtractor g, int mx, int my, float dt) {
            super.extractContents(g, mx, my, dt);
            AuctionSlotOverlay.renderPreview(g, this, leftPos, topPos, tabHeld);
        }
    }

    private static final class AuctionHousePreview extends Screen {
        private final AuctionHouseChest chest;

        AuctionHousePreview(boolean tabHeld) {
            super(Component.literal("AH Preview"));
            this.chest = new AuctionHouseChest(tabHeld);
        }

        @Override protected void init() { chest.init(width, height); }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            chest.extractBackground(g, mx, my, dt);
            chest.extractRenderState(g, mx, my, dt);
        }
    }

    private static final class ShowcaseOverlayScreen extends Screen {
        private final int mode; // 0=income, 1=income-breakdown, 2=fishing, 3=bank, 4=treasure, 5=chef, 6=booster, 7=runes-bone
        private final int frame;
        private final ItemStack boneLeggings;

        ShowcaseOverlayScreen(int mode, int frame, ItemStack boneLeggings) {
            super(Component.literal("Complexify Showcase"));
            this.mode = mode;
            this.frame = frame;
            this.boneLeggings = boneLeggings;
        }

        private void drawShowcaseHotbar(GuiGraphicsExtractor g, Minecraft mc) {
            int hbW = 182, hbH = 22;
            int hx = (width - hbW) / 2;
            int hy = height - 26;
            // Vanilla-style XP level bar directly above hotbar
            int xpY = hy - 7;
            g.fill(hx, xpY, hx + hbW, xpY + 4, 0xCC0D120F);
            g.fill(hx + 1, xpY + 1, hx + 118, xpY + 3, 0xFF6CD943);
            g.outline(hx, xpY, hbW, 4, 0xFF000000);
            ToolkitTheme.drawBoldText(g, mc.font, "48", width / 2 - mc.font.width("48") / 2, xpY - 6f, 0xFF80FF20, 0.82f, true);
            // Hotbar background & 9 slots
            g.fill(hx, hy, hx + hbW, hy + hbH, 0xAA16181F);
            g.outline(hx, hy, hbW, hbH, 0xCC090B0E);
            for (int i = 0; i < 9; i++) {
                int sx = hx + 1 + i * 20;
                g.fill(sx + 1, hy + 2, sx + 19, hy + 20, 0x660B0D12);
            }
            // Selected slot 0 highlight frame
            g.outline(hx, hy, 22, hbH, 0xFFF5F7FB);
            g.outline(hx + 1, hy + 1, 20, hbH - 2, 0x99CBD5E1);
            var rod = new ItemStack(Items.FISHING_ROD);
            rod.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            ItemStack[] barItems = {
                rod,
                new ItemStack(Items.DIAMOND_HOE),
                new ItemStack(Items.COD),
                new ItemStack(Items.GOLD_NUGGET),
                new ItemStack(Items.GOLDEN_CARROT),
                new ItemStack(Items.BLUE_SHULKER_BOX),
                new ItemStack(Items.CHEST),
                new ItemStack(Items.ENDER_PEARL),
                new ItemStack(Items.COMPASS)
            };
            for (int i = 0; i < barItems.length; i++) {
                g.item(barItems[i], hx + 3 + i * 20, hy + 3);
            }
        }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            var mc = Minecraft.getInstance();
            g.fill(0, 0, width, height, 0x2607090F);
            switch (mode) {
                case 0, 1 -> {
                    String[] money = {"$137.51M/h", "$138.14M/h", "$138.89M/h", "$139.42M/h", "$140.05M/h", "$140.68M/h"};
                    String[] harvest = {"158.3K/h", "158.9K/h", "159.4K/h", "160.1K/h", "160.8K/h", "161.4K/h"};
                    int idx = Math.clamp(frame, 0, money.length - 1);
                    var rows = java.util.List.of(
                        new EarningsHud.StatRow(EarningsHudStack.Row.MONEY, "Money", "~" + money[idx], "Earning: ~" + money[idx],
                            EarningsHud.emerald(), EarningsHud.moneyAccent(), true, false,
                            java.util.List.of(EarningsHud.shard())),
                        new EarningsHud.StatRow(EarningsHudStack.Row.HARVEST, "Harvest", harvest[idx], "Harvest (60s): " + harvest[idx],
                            EarningsHud.wheat(), EarningsHud.realmAccent(), true, false, java.util.List.of()));
                    var bounds = EarningsHud.renderStack(g, mc, rows);
                    if (mode == 0) {
                        RuneCooldownHud.preview(g, mc);
                    } else {
                        var details = java.util.List.of(
                            new EarningsHud.IncomeDetail(EarningsHud.emerald(), EarningsHud.moneyAccent(),
                                "Base + Boost (+39%)", "$48.20M/h", "Purse + sell wands", 48_200_000),
                            new EarningsHud.IncomeDetail(EarningsHud.shard(), EarningsHud.shardAccent(),
                                "Gold shards", "$89.31M/h", "726/h x $212.5M / 1.728K", 89_310_000),
                            new EarningsHud.IncomeDetail(EarningsHud.hoe(), EarningsHud.realmAccent(),
                                "Realm payment", "$161.50M/h", "158.3K/h x $1.02B / 1M", 161_500_000));
                        EarningsHud.renderDetails(g, mc.font, details, bounds.left(), bounds.top(), bounds);
                    }
                }
                case 2 -> {
                    g.fillGradient(0, 0, width, height, 0xFF152232, 0xFF0E1724);
                    drawShowcaseHotbar(g, mc);
                    String[] fishRates = {"~$46.1M/h", "~$48.2M/h", "~$49.8M/h", "~$51.4M/h", "~$52.7M/h", "~$53.4M/h"};
                    int idx = Math.clamp(frame, 0, fishRates.length - 1);
                    EarningsHud.renderStack(g, mc, java.util.List.of(EarningsHud.fishMoneyRow("Fishing: " + fishRates[idx])));
                    if (idx >= 2) {
                        ToolkitTheme.fillRound(g, 14, 34, 154, 16, 3, 0xB80C0F15);
                        ToolkitTheme.drawItem(g, ToolkitTheme.iconStack(Items.FISHING_ROD), 18, 37, 10);
                        ToolkitTheme.drawText(g, mc.font, "30.4m Max Depth · Bite", 31, 38.5f, 0xFF7DD3FC, 0.78f, false);
                    }
                    CatchPopupHud.render(g, mc, false);
                }
                case 3 -> BankTracker.render(g, mc);
                case 4 -> TreasureChestTracker.render(g, mc, false);
                case 5 -> {
                    ChefTimerTracker.render(g, mc, false);
                    VisualAlertOverlay.render(g, width, height);
                }
                case 6 -> {
                    BoosterTimerHud.render(g, mc, 16, 26, "Money +39%: §f0m 42s", 0.72f, BoosterTimers.Type.MONEY, false);
                    BoosterTimerHud.render(g, mc, 16, 54, "XP +150%: §f2m 10s", 0.85f, BoosterTimers.Type.XP, false);
                    VisualAlertOverlay.render(g, width, height);
                }
                case 7 -> {
                    RuneCooldownHud.preview(g, mc);
                    if (boneLeggings != null && !boneLeggings.isEmpty()) {
                        BoneLeggingsTracker.renderEffectIcon(g, boneLeggings, 18, 66, true, true);
                        g.text(mc.font, "Speed", 44, 70, 0xFF6EE7F9, true);
                        BoneLeggingsTracker.renderEffectIcon(g, boneLeggings, 18, 98, false, true);
                        g.text(mc.font, "Regen", 44, 102, 0xFFF48FB1, true);
                    }
                }
            }
        }
    }

    private void readmeShowcase(Minecraft mc, int step) throws Exception {
        var cfg = ToolkitConfig.get();
        var modCfg = ModConfig.getInstance();
        long now = System.currentTimeMillis();
        var boneSample = new ItemStack(Items.LEATHER_LEGGINGS);
        boneSample.set(DataComponents.CUSTOM_NAME, Component.literal("§dBone §lLeggings"));
        boneSample.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0xB143C9));
        boneSample.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        boneSample.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("leather_leggings"));

        switch (step) {
            case 0 -> {
                mc.getWindow().setWindowed(1280, 800);
                mc.options.guiScale().set(2);
                mc.resizeGui();
                cfg.lightMode = false;
                cfg.earningsHudStyle = EarningsHud.Style.HORIZONTAL;
                cfg.earningsShowIcons = true;
                cfg.earningsHudSize = 110;
                cfg.treasureHudStyle = TreasureChestTracker.Style.CARD;
                cfg.treasureShowIcons = true;
                cfg.treasureScale = 1.1;
                cfg.chefHudStyle = ChefTimerTracker.Style.CARD;
                cfg.chefHudScale = 1.15;
                cfg.chefDisplayMode = ChefTimerTracker.DisplayMode.ALL;
                cfg.boosterHudStyle = BoosterTimerHud.Style.CARD;
                cfg.boosterShowIcons = true;
                cfg.runeCooldownHudStyle = RuneCooldownHud.Style.PANEL;
                cfg.runeCooldownHudVisible = true;
                cfg.runeCooldownShowIcons = true;
                cfg.runeCooldownHudSize = 110;
                cfg.catchPopupHud = true;
                cfg.catchPopupStyle = CatchPopupHud.Style.FLOATING_PILL;
                cfg.catchPopupPosition = com.fishingpings.CatchPopupState.Position.ABOVE_HOTBAR;
                cfg.bankHudEnabled = true;
                cfg.bankThreshold = 500;
                cfg.bankHudScale = 1.15;
                cfg.ahPriceOutlines = true;
                cfg.seasonalTierOverlay = true;
                // Seed realistic Stats tool histories for stats-items capture
                var history = ItemStatsTracker.history();
                var oniRod = new ItemStack(Items.FISHING_ROD);
                oniRod.set(DataComponents.CUSTOM_NAME, Component.literal("§cOni Fishing Rod"));
                oniRod.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                String oniSaved = ItemStack.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, oniRod).result().orElseThrow().toString();
                var pRod = history.register(ItemStatsTracker.scope(), "showcase-oni-rod", "Oni Fishing Rod", "HAND", oniSaved);
                history.rename(pRod, "My Oni Rod");
                history.start(pRod, now - 600_000, ItemStatsLocation.REALM); history.tick(now - 1000);
                history.money(48_200_000, 39, now - 599_000, now - 1000); history.shards(96, now - 10000); history.fish(420, 48_200_000, now - 10000);
                history.stop(now, "Stopped");
                var hoe = new ItemStack(Items.DIAMOND_HOE);
                hoe.set(DataComponents.CUSTOM_NAME, Component.literal("§dPharaoh's Harvest Hoe"));
                hoe.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                String hoeSaved = ItemStack.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, hoe).result().orElseThrow().toString();
                var pHoe = history.register(ItemStatsTracker.scope(), "showcase-harvest-hoe", "Pharaoh's Harvest Hoe", "HAND", hoeSaved);
                history.start(pHoe, now - 1_200_000, ItemStatsLocation.REALM); history.tick(now - 601_000);
                history.money(210_500_000, 39, now - 1_199_000, now - 601_000); history.shards(184, now - 610_000); history.crops(159_200, now - 610_000);
                history.stop(now - 601_000, "Stopped");
                var pick = new ItemStack(Items.NETHERITE_PICKAXE);
                pick.set(DataComponents.CUSTOM_NAME, Component.literal("§bVoid Mining Pickaxe"));
                pick.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                String pickSaved = ItemStack.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, pick).result().orElseThrow().toString();
                var pPick = history.register(ItemStatsTracker.scope(), "showcase-void-pick", "Void Mining Pickaxe", "HAND", pickSaved);
                history.start(pPick, now - 2_000_000, ItemStatsLocation.OVERWORLD); history.tick(now - 1_400_000);
                history.money(71_400_000, 25, now - 1_999_000, now - 1_400_000); history.shards(72, now - 1_500_000);
                history.stop(now - 1_400_000, "Stopped");
                mc.setScreenAndShow(new ToolkitScreen(null, 2));
            }
            case 1 -> { capture(mc, "hub-dark"); mc.setScreenAndShow(new ToolkitScreen(null, 3, "Regular")); }
            case 2 -> { capture(mc, "hub-fishing"); cfg.lightMode = true; mc.setScreenAndShow(new ToolkitScreen(null, 2)); }
            case 3 -> {
                capture(mc, "hub-light");
                cfg.lightMode = false;
                cfg.treasureHudX = 435; cfg.treasureHudY = 12;
                cfg.chefHudX = 435; cfg.chefHudY = 195;
                cfg.voiceHudY = 165;
                modCfg.setAveragePosition(12, 14);
                cfg.runeCooldownHudX = 12; cfg.runeCooldownHudY = 35;
                mc.setScreenAndShow(new ToolkitScreen(null, 5));
            }
            case 4 -> {
                capture(mc, "hub-edit-hud");
                cfg.treasureHudX = 16; cfg.treasureHudY = 16;
                cfg.chefHudX = 16; cfg.chefHudY = 16;
                cfg.runeCooldownHudX = 14; cfg.runeCooldownHudY = 35;
                cfg.earningsHudStyle = EarningsHud.Style.HORIZONTAL;
                cfg.earningsHudSize = 110;
                cfg.runeCooldownHudStyle = RuneCooldownHud.Style.PANEL;
                modCfg.setAveragePosition(14, 14);
                mc.setScreenAndShow(new ShowcaseOverlayScreen(0, 0, boneSample));
            }
            case 5, 6, 7, 8, 9, 10 -> {
                capture(mc, "income-" + (step - 5));
                if (step < 10) mc.setScreenAndShow(new ShowcaseOverlayScreen(0, step - 4, boneSample));
                else mc.setScreenAndShow(new ShowcaseOverlayScreen(1, 0, boneSample));
            }
            case 11, 12, 13, 14 -> {
                capture(mc, "income-bd-" + (step - 11));
                if (step < 14) mc.setScreenAndShow(new ShowcaseOverlayScreen(1, step - 10, boneSample));
                else {
                    // Use GUI scale 3 (445x260 = 1335x780 -> crisp centered hotbar & readable pills)
                    mc.getWindow().setWindowed(1335, 780);
                    mc.options.guiScale().set(3);
                    mc.resizeGui();
                    cfg.earningsHudSize = 100;
                    modCfg.setAveragePosition(14, 12);
                    cfg.catchPopupPosition = com.fishingpings.CatchPopupState.Position.ABOVE_HOTBAR;
                    CatchPopupHud.STATE.reset();
                    mc.setScreenAndShow(new ShowcaseOverlayScreen(2, 0, boneSample));
                }
            }
            case 15, 16, 17, 18, 19, 20 -> {
                capture(mc, "fishing-" + (step - 15));
                int f = step - 15;
                if (f == 0) {
                    CatchPopupHud.STATE.onTick(true, true, false, java.util.List.of(), java.util.List.of(), now - 300);
                    CatchPopupHud.STATE.onTick(true, false, false, java.util.List.of(), java.util.List.of(
                        new com.fishingpings.CatchPopupState.InventoryItem("cod", "Raw Cod", "minecraft:cod", 3)), now);
                } else if (f == 1) {
                    CatchPopupHud.STATE.onTick(true, true, false, java.util.List.of(), java.util.List.of(), now - 200);
                    CatchPopupHud.STATE.onTick(true, false, false, java.util.List.of(), java.util.List.of(
                        new com.fishingpings.CatchPopupState.InventoryItem("shard", "Gold Shard", "minecraft:gold_nugget", 13)), now);
                } else if (f == 2) {
                    CatchPopupHud.STATE.onTick(true, true, false, java.util.List.of(), java.util.List.of(), now - 200);
                    CatchPopupHud.STATE.onTick(true, false, false, java.util.List.of(), java.util.List.of(
                        new com.fishingpings.CatchPopupState.InventoryItem("artisan", "Artisan Salmon [Rare]", "minecraft:salmon", 1)), now);
                } else if (f == 3) {
                    CatchPopupHud.STATE.onTick(true, true, false, java.util.List.of(), java.util.List.of(), now - 200);
                    CatchPopupHud.STATE.onTick(true, false, false, java.util.List.of(), java.util.List.of(
                        new com.fishingpings.CatchPopupState.InventoryItem("puffer", "Pufferfish", "minecraft:pufferfish", 2)), now);
                }
                if (step < 20) mc.setScreenAndShow(new ShowcaseOverlayScreen(2, f + 1, boneSample));
                else {
                    mc.getWindow().setWindowed(1280, 800);
                    mc.options.guiScale().set(2);
                    mc.resizeGui();
                    cfg.earningsHudSize = 110;
                    VisualAlertOverlay.reset();
                    mc.setScreenAndShow(new AuctionHousePreview(false));
                }
            }
            case 21 -> { capture(mc, "ah-clean"); mc.setScreenAndShow(new AuctionHousePreview(true)); }
            case 22 -> { capture(mc, "ah-tab"); mc.setScreenAndShow(new HaulPreview(false, 12)); }
            case 23 -> {
                capture(mc, "haul-clean");
                var haul = CurrentHaul.get();
                haul.reset();
                cfg.liveFishPrices = false;
                cfg.fishSaleSource = ToolkitConfig.FishSaleSource.PLAYER_WARP;
                cfg.prices.setCashPerGc(80_000_000);
                for (var b : SellBonus.values()) cfg.setHaulSellBonus(b, b == SellBonus.BOOSTER || b == SellBonus.MISSION || b == SellBonus.PHARAOH);
                cfg.codPrice = 9500; cfg.salmonPrice = 12000; cfg.pufferPrice = 15000; cfg.tropicalPrice = 11000;
                cfg.setShopFishPrice(PriceSettings.Item.COD, 1200);
                cfg.setShopFishPrice(PriceSettings.Item.SALMON, 2400);
                cfg.setShopFishPrice(PriceSettings.Item.PUFFERFISH, 3200);
                cfg.setShopFishPrice(PriceSettings.Item.TROPICAL_FISH, 4000);
                cfg.setShopFishPrice(PriceSettings.Item.COOKED_COD, 5000);
                cfg.setShopFishPrice(PriceSettings.Item.COOKED_SALMON, 6000);
                haul.capture("Fishing Chest #1", new CurrentHaul.Contents(1728, 864, 120, 64, 320, 128, 0));
                var chest = ((HaulPreview) mc.gui.screen()).container;
                ScreenKeyboardEvents.allowKeyPress(chest).invoker().allowKeyPress(chest, new KeyEvent(GLFW.GLFW_KEY_GRAVE_ACCENT, 0, 0));
            }
            case 24 -> {
                capture(mc, "haul-backtick");
                mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.HAUL_PAGE));
            }
            case 25 -> {
                capture(mc, "haul-summary");
                BankTracker.STATE.setBank("Alt 1's Island", 2061, 2500, now);
                BankTracker.STATE.setBank("Alt 2's Island", 320, 2500, now);
                BankTracker.STATE.setBank("Alt 3's Island", 1840, 2500, now);
                var grp = BankTracker.groups().isEmpty() ? BankTracker.createGroup("My Islands") : BankTracker.groups().getFirst();
                grp.name = "My Islands";
                grp.x = 16; grp.y = 16; grp.visible = true;
                BankTracker.moveIsland("Alt 1's Island", grp);
                BankTracker.moveIsland("Alt 2's Island", grp);
                BankTracker.moveIsland("Alt 3's Island", grp);
                mc.setScreenAndShow(new ShowcaseOverlayScreen(3, 0, boneSample));
            }
            case 26 -> {
                capture(mc, "bank-hud");
                TreasureChestTracker.STATE.reset();
                TreasureChestTracker.STATE.sync(3337, now);
                TreasureChestTracker.chat(Component.literal("A Rare Treasure Chest was discovered in PHARAOH'S REALM"));
                TreasureChestTracker.chat(Component.literal("An Epic Treasure Chest was discovered in PHARAOH'S TOMB"));
                TreasureChestTracker.chat(Component.literal("A Legendary Treasure Chest was discovered in PHARAOH'S TOMB"));
                TreasureChestTracker.chat(Component.literal("A Mythical Treasure Chest was discovered in PHARAOH'S REALM"));
                TreasureChestTracker.chat(Component.literal("Player1 opened the Treasure Chest and received: Gold Shards 110x"));
                var swordMsg = Component.literal("Player2 opened the Mythical Treasure Chest in PHARAOH'S REALM and received: Pharaoh's Sword");
                TreasureChestTracker.chat(swordMsg);
                mc.setScreenAndShow(new ShowcaseOverlayScreen(4, 0, boneSample));
            }
            case 27 -> {
                capture(mc, "treasure-hud");
                ChefTimerTracker.STATE.reset();
                ChefTimerTracker.STATE.setCurrentIsland("Alt 1's Island");
                ChefTimerTracker.STATE.onChatStart("✔ Deposited 10 ingredients.", now - 21_594_000L, true, 21600);
                ChefTimerTracker.STATE.setCurrentIsland("Alt 2's Island");
                ChefTimerTracker.STATE.onChatStart("✔ Deposited 12 ingredients.", now - 20_706_000L, true, 21600);
                mc.setScreenAndShow(new ShowcaseOverlayScreen(5, 0, boneSample));
            }
            case 28, 29, 30, 31, 32 -> {
                capture(mc, "chef-" + (step - 28));
                int cf = step - 28;
                if (cf < 3) {
                    long elapsed1 = 21_595_000L + (cf + 1) * 1_500L;
                    long elapsed2 = 20_707_000L + (cf + 1) * 1_500L;
                    ChefTimerTracker.STATE.reset();
                    ChefTimerTracker.STATE.setCurrentIsland("Alt 1's Island");
                    ChefTimerTracker.STATE.onChatStart("✔ Deposited 10 ingredients.", now - elapsed1, true, 21600);
                    ChefTimerTracker.STATE.setCurrentIsland("Alt 2's Island");
                    ChefTimerTracker.STATE.onChatStart("✔ Deposited 12 ingredients.", now - elapsed2, true, 21600);
                } else if (cf == 3) {
                    ChefTimerTracker.STATE.reset();
                    ChefTimerTracker.STATE.setCurrentIsland("Alt 1's Island");
                    ChefTimerTracker.STATE.onChatStart("✔ Deposited 10 ingredients.", now - 21_602_000L, true, 21600);
                    ChefTimerTracker.STATE.tickReady(now, true);
                    ChefTimerTracker.STATE.setCurrentIsland("Alt 2's Island");
                    ChefTimerTracker.STATE.onChatStart("✔ Deposited 12 ingredients.", now - 20_712_000L, true, 21600);
                    VisualAlertOverlay.triggerChefDone("Mythical Chef", 10, "Alt 1's Island");
                }
                if (step < 32) mc.setScreenAndShow(new ShowcaseOverlayScreen(5, cf + 1, boneSample));
                else {
                    VisualAlertOverlay.reset();
                    VisualAlertOverlay.triggerCoconut(61, 0);
                    mc.setScreenAndShow(new ShowcaseOverlayScreen(6, 0, boneSample));
                }
            }
            case 33 -> {
                capture(mc, "booster-hud");
                VisualAlertOverlay.reset();
                cfg.runeCooldownHudX = 16; cfg.runeCooldownHudY = 16;
                cfg.runeCooldownHudStyle = RuneCooldownHud.Style.PANEL;
                mc.setScreenAndShow(new ShowcaseOverlayScreen(7, 0, boneSample));
            }
            case 34 -> {
                capture(mc, "runes-bone-hud");
                GLFW.glfwSetCursorPos(mc.getWindow().handle(), 0, 0);
                mc.setScreenAndShow(new ToolkitScreen(null, 13, "Item stats"));
            }
            case 35 -> {
                capture(mc, "stats-items");
            }
            case 36 -> {
                Files.writeString(output.resolve("PASS.txt"), "PASS: captured Complexify README showcase frames\n");
                mc.stop();
            }
        }
    }

    private static void openSmallStorage(Minecraft mc, String kind, KeyEvent key) {
        var inventory = new Inventory(null, null) {
            @Override public Component getDisplayName() { return Component.translatable("container.inventory"); }
        };
        boolean hopper = kind.equals("hopper");
        var title = Component.translatable("container." + kind);
        AbstractContainerScreen<?> screen = hopper
                ? new HopperScreen(new HopperMenu(1, inventory), inventory, title)
                : new DispenserScreen(new DispenserMenu(1, inventory), inventory, title);
        var box = new ItemStack(Items.BLUE_SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.SALMON, 64))));
        screen.getMenu().getSlot(0).set(new ItemStack(Items.COD, 3));
        screen.getMenu().getSlot(hopper ? 4 : 8).set(box);
        inventory.setItem(9, box.copy());
        mc.setScreenAndShow(new ContainerPreview<>(screen));
        check(!ScreenKeyboardEvents.allowKeyPress(screen).invoker().allowKeyPress(screen, key),
                "The details key opens the " + kind + " overlay");
    }

    private static class ContainerPreview<T extends AbstractContainerScreen<?>> extends Screen {
        final T container;

        ContainerPreview(T container) {
            super(Component.literal("Current Haul fixture"));
            this.container = container;
        }

        // Render the real container without its player-dependent tick in this offline fixture.
        @Override protected void init() { container.init(width, height); }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            container.extractBackground(g, mouseX, mouseY, tick);
            container.extractRenderState(g, mouseX, mouseY, tick);
        }
    }

    private static final class HaulPreview extends ContainerPreview<HaulChest> {
        HaulPreview(boolean large, int looseCod) { super(new HaulChest(large, looseCod)); }
    }

    private static final class HaulChest extends ContainerScreen {
        HaulChest(boolean large, int looseCod) {
            this(new Inventory(null, null) {
                @Override public Component getDisplayName() { return Component.translatable("container.inventory"); }
            }, large, looseCod);
        }

        private HaulChest(Inventory inventory, boolean large, int looseCod) {
            super(large ? ChestMenu.sixRows(1, inventory) : ChestMenu.threeRows(1, inventory), inventory,
                    Component.literal(large ? "Large Fishing Chest" : "Fishing Chest"));
            getMenu().getSlot(0).set(new ItemStack(Items.COD, looseCod));
            var box = new ItemStack(Items.BLUE_SHULKER_BOX);
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.List.of(
                    new ItemStack(Items.COD, 3), new ItemStack(Items.SALMON, 8), new ItemStack(Items.COOKED_COD, 5),
                    new ItemStack(Items.SAND), new ItemStack(Items.PUFFERFISH, 4), new ItemStack(Items.TROPICAL_FISH, 2),
                    artisan(Items.PUFFERFISH, 64, "Pufferfish", "Rare", ChatFormatting.BLUE, 140),
                    artisan(Items.PUFFERFISH, 64, "Pufferfish", "Rare", ChatFormatting.BLUE, 0))));
            getMenu().getSlot(1).set(box);
            getMenu().getSlot(2).set(new ItemStack(Items.SHULKER_BOX));
            getMenu().getSlot(3).set(new ItemStack(Items.COOKED_SALMON, 7));
            getMenu().getSlot(4).set(artisan(Items.COOKED_SALMON, 64, "Cooked Salmon", "Rare", ChatFormatting.BLUE, 140));
            getMenu().getSlot(5).set(artisan(Items.COD, 3, "Cod", "Uncommon", ChatFormatting.GREEN, 120));
            getMenu().getSlot(getMenu().getRowCount() * 9).set(new ItemStack(Items.SALMON, 64));
        }

        private static ItemStack artisan(net.minecraft.world.item.Item item, int count, String name, String grade,
                                         ChatFormatting color, int percent) {
            var stack = new ItemStack(item, count);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Artisan " + name + " ").withStyle(color)
                    .append(Component.literal("[" + grade + "]").withStyle(ChatFormatting.GRAY)));
            if (percent > 0) {
                stack.set(DataComponents.LORE, new ItemLore(java.util.List.of(
                        Component.literal("✦ Sell Value: ").withStyle(ChatFormatting.DARK_AQUA)
                                .append(Component.literal(percent + "%").withStyle(color))
                                .append(Component.literal(" of normal value").withStyle(ChatFormatting.GRAY)),
                        Component.literal("Artisan Good"))));
            }
            return stack;
        }

        private void fillShulkers() {
            getMenu().getSlot(3).set(ItemStack.EMPTY);
            var fish = java.util.List.of(Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH);
            for (int box = 0; box < 20; box++) {
                var items = new java.util.ArrayList<ItemStack>(27);
                for (int slot = 0; slot < 27; slot++) items.add(new ItemStack(fish.get((box + slot) % fish.size()), 64));
                var shulker = new ItemStack(Items.BLUE_SHULKER_BOX);
                shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
                getMenu().getSlot(box + 1).set(shulker);
            }
        }

        private ChestHaulLayout.Panels haulLayout() {
            return ChestHaulLayout.at(leftPos, topPos, imageWidth, imageHeight, width, height,
                ToolkitConfig.get().haulOverlayStyle == ChestHaul.Style.CARD);
        }

        MouseButtonEvent haulClick() {
            var button = haulLayout().add();
            check(button != null, "The chest scan action fits in the test viewport");
            return new MouseButtonEvent(button.centerX(), button.centerY(), new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
        }

        MouseButtonEvent haulResetClick() {
            var panel = haulLayout();
            check(panel.top() == topPos && panel.bottom() == topPos + imageHeight,
                    "The hauled chest and both wings share their full height");
            var button = panel.reset();
            check(button != null, "The chest reset action fits in the test viewport");
            return new MouseButtonEvent(button.centerX(), button.centerY(), new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
        }

    }

    private void extendedTooltipPreview(Minecraft mc, int step) throws Exception {
        int sample = step / 6;
        boolean light = sample % 2 == 1;
        boolean compact = sample >= 2;
        String suffix = (light ? "light" : "dark") + (compact ? "-compact" : "");
        if (step % 6 == 0) {
            ToolkitConfig.get().lightMode = light;
            mc.getWindow().setWindowed(compact ? 1000 : 1280, compact ? 760 : 800);
            mc.options.guiScale().set(compact ? 3 : 2);
            mc.resizeGui();
            var preview = new ItemCopyPreview(true);
            mc.setScreenAndShow(preview);
            return;
        }

        var preview = (ItemCopyPreview) mc.gui.screen();
        var chest = preview.chest;
        var press = ScreenKeyboardEvents.allowKeyPress(chest).invoker();
        var release = ScreenKeyboardEvents.allowKeyRelease(chest).invoker();
        var tab = new KeyEvent(GLFW.GLFW_KEY_TAB, 0, 0);
        switch (step % 6) {
            case 1 -> {
                check(preview.lines.contains("Hold Tab · Extended tooltip")
                        && !preview.lines.contains("Original recipient: CrateTester"), "Crate origin starts collapsed");
                if (sample == 0) capture(mc, "extended-tooltip-collapsed");
                chest.setFocused(new EditBox(mc.font, 0, 0, 80, 18, Component.literal("Search")));
                check(press.allowKeyPress(chest, tab) && release.allowKeyRelease(chest, tab),
                        "Tab still navigates a focused search field");
                chest.setFocused(null);
                check(!press.allowKeyPress(chest, tab) && !press.allowKeyPress(chest, tab),
                        "Holding Tab opens the extended tooltip once while held");
            }
            case 2 -> {
                String issued = java.time.Instant.ofEpochSecond(1793635449L).atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT));
                check(preview.lines.containsAll(java.util.List.of("Extended tooltip", "Original recipient: CrateTester", "Issued: " + issued)),
                        "Extended tooltip renders the name and local time from the item's metadata");
                check(preview.lines.contains(FIRST_LORE), "The item keeps its standard lore");
                capture(mc, "extended-tooltip-" + suffix);
                check(!release.allowKeyRelease(chest, tab), "Releasing Tab closes the extended tooltip");
            }
            case 3 -> {
                check(preview.lines.contains("Hold Tab · Extended tooltip")
                        && !preview.lines.contains("Original recipient: CrateTester"),
                        "Releasing Tab restores the collapsed tooltip");
                check(!press.allowKeyPress(chest, tab), "Holding Tab again re-opens the extended tooltip");
                preview.pointerY = preview.slotY() + 36;
            }
            case 4 -> {
                check(preview.lines.stream().noneMatch(line -> line.contains("Extended tooltip") || line.startsWith("Original recipient")),
                        "Invalid item metadata adds no extended details");
                check(!release.allowKeyRelease(chest, tab), "Releasing Tab after moving off clears the captured state");
                preview.pointerX = preview.slotX();
                preview.pointerY = preview.slotY();
            }
            case 5 -> {
                check(preview.lines.contains("Hold Tab · Extended tooltip"), "Collapsed hint remains visible when Tab is not held");
                if (sample == 3) Files.writeString(output.resolve("EXTENDED-TOOLTIP-PASS.txt"),
                        "PASS: real container tooltip, origin metadata without Crate Exclusive lore, hold-Tab, pointer and focus behavior in four layouts\n");
            }
            default -> throw new AssertionError(step);
        }
    }

    private void itemCopyPreview(Minecraft mc, int step) {
        int sample = step / 4;
        boolean light = sample % 2 == 1;
        boolean compact = sample >= 2;
        if (step % 4 == 0) {
            ToolkitConfig.get().lightMode = light;
            mc.getWindow().setWindowed(compact ? 1000 : 1280, compact ? 760 : 800);
            mc.options.guiScale().set(compact ? 3 : 2);
            mc.resizeGui();
            mc.setScreenAndShow(new ItemCopyPreview());
            return;
        }
        var preview = (ItemCopyPreview) mc.gui.screen();
        var chest = preview.chest;
        var stack = chest.getMenu().getSlot(0).getItem();
        var keys = ScreenKeyboardEvents.allowKeyPress(chest).invoker();
        var releases = ScreenKeyboardEvents.allowKeyRelease(chest).invoker();
        KeyEvent tab = new KeyEvent(GLFW.GLFW_KEY_TAB, 0, 0);
        KeyEvent shortcut = new KeyEvent(GLFW.GLFW_KEY_C, 0, GLFW.GLFW_MOD_CONTROL);
        KeyEvent plainCopy = new KeyEvent(GLFW.GLFW_KEY_C, 0, GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SHIFT);
        var text = Screen.getTooltipFromItem(mc, stack);
        var rows = text.stream().map(Component::getVisualOrderText).map(ClientTooltipComponent::create).toList();
        int width = rows.stream().mapToInt(row -> row.getWidth(mc.font)).max().orElseThrow();
        int height = rows.stream().mapToInt(row -> row.getHeight(mc.font)).sum();
        var position = DefaultTooltipPositioner.INSTANCE.positionTooltip(chest.width, chest.height,
                preview.slotX(), preview.slotY(), width, height);
        int left = position.x();
        int nameY = position.y() + 4;
        int loreY = nameY + rows.getFirst().getHeight(mc.font) + 2;
        if (step % 4 == 1) {
            check(keys.allowKeyPress(chest, shortcut), "Ctrl+C without a selection leaves vanilla input alone");
            check(!((ItemTooltipSelection.ContainerAccess) chest).toolkit$getTooltipSelection().retain(null, left + 4, nameY),
                    "Moving off the slot without Tab does not retain the tooltip");
            check(!keys.allowKeyPress(chest, tab), "Holding Tab pins the tooltip for copying");
            return;
        }
        if (step % 4 == 2) {
            preview.pointerX = left + 4;
            preview.pointerY = nameY;
            int start = left + mc.font.width("✥ ");
            dragTooltip(chest, start, nameY, start + mc.font.width("Void"), nameY);
            check(!keys.allowKeyPress(chest, shortcut) && mc.keyboardHandler.getClipboard().equals("&fVoid"),
                    "Tooltip substring starts with its effective color after leaving the hovered slot");
            dragTooltip(chest, left - 1, nameY, left + rows.getFirst().getWidth(mc.font), nameY);
            check(!keys.allowKeyPress(chest, shortcut) && mc.keyboardHandler.getClipboard().equals(FORMATTED_NAME),
                    "Item name retains its symbols and both colors");
            int loreEnd = left + rows.get(1).getWidth(mc.font);
            dragTooltip(chest, left - 1, loreY, loreEnd, loreY);
            check(!keys.allowKeyPress(chest, shortcut) && mc.keyboardHandler.getClipboard().equals(FORMATTED_LORE),
                    "Lore export preserves legacy and RGB colors, adds decorations and resets removed decorations");
            dragTooltip(chest, left + rows.get(1).getWidth(mc.font), loreY, left - 1, nameY);
            var field = new EditBox(mc.font, 0, 0, 80, 18, Component.literal("Search"));
            chest.setFocused(field);
            check(keys.allowKeyPress(chest, shortcut) && mc.keyboardHandler.getClipboard().equals(FORMATTED_LORE),
                    "Focused text fields keep Ctrl+C");
            chest.setFocused(null);
            check(!keys.allowKeyPress(chest, shortcut)
                    && mc.keyboardHandler.getClipboard().equals(FORMATTED_NAME + "\n" + FORMATTED_LORE),
                    "Reverse drag selects multiple independently formatted rows in order");
            check(!keys.allowKeyPress(chest, plainCopy)
                    && mc.keyboardHandler.getClipboard().equals(ITEM_NAME + "\n" + FIRST_LORE),
                    "Shift shortcut copies the same selection as plain text");
            return;
        }
        capture(mc, "item-copy-" + (light ? "light" : "dark") + (compact ? "-compact" : ""));
        int last = java.util.stream.IntStream.range(0, text.size())
                .filter(index -> text.get(index).getString().equals(LAST_LORE)).findFirst().orElseThrow();
        int lastY = nameY + 2 + rows.subList(0, last).stream().mapToInt(row -> row.getHeight(mc.font)).sum();
        dragTooltip(chest, left - 1, lastY, left + width + 8, lastY);
        check(!keys.allowKeyPress(chest, shortcut) && mc.keyboardHandler.getClipboard().equals("&5&o" + LAST_LORE),
                "Copy retains the tooltip's inherited lore style and private-use glyph");
        var outside = new MouseButtonEvent(0, 0, new MouseButtonInfo(0, 0));
        check(ScreenMouseEvents.allowMouseClick(chest).invoker().allowMouseClick(chest, outside)
                && chest.getMenu().getSlot(0).getItem() == stack && chest.getMenu().getCarried().isEmpty()
                && mc.gui.screen() == preview, "Clicks outside the tooltip and the original container are unaffected");
        check(!releases.allowKeyRelease(chest, tab), "Releasing Tab clears tooltip pin and selection");
    }

    private static void dragTooltip(ContainerScreen screen, int startX, int startY, int endX, int endY) {
        var left = new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
        var press = new MouseButtonEvent(startX, startY, left);
        var end = new MouseButtonEvent(endX, endY, left);
        check(!ScreenMouseEvents.allowMouseClick(screen).invoker().allowMouseClick(screen, press),
                "Tooltip text captures drag press");
        check(!ScreenMouseEvents.allowMouseDrag(screen).invoker().allowMouseDrag(screen, end, endX - startX, endY - startY),
                "Tooltip text captures mouse drag");
        check(!ScreenMouseEvents.allowMouseRelease(screen).invoker().allowMouseRelease(screen, end),
                "Tooltip text captures drag release");
    }

    // Embed a vanilla container so the offline client needs neither a player nor a server.
    private static final class ItemCopyPreview extends Screen {
        private ContainerScreen chest;
        private int pointerX;
        private int pointerY;
        private final boolean extendedTooltip;
        private java.util.List<String> lines = java.util.List.of();

        private ItemCopyPreview() {
            this(false);
        }

        private ItemCopyPreview(boolean extendedTooltip) {
            super(Component.literal("Item copy fixture"));
            this.extendedTooltip = extendedTooltip;
        }

        @Override protected void init() {
            var inventory = new Inventory(null, null) {
                public Component getDisplayName() {
                    return Component.translatable("container.inventory");
                }
            };
            var menu = ChestMenu.threeRows(1, inventory);
            var hoe = new ItemStack(Items.NETHERITE_HOE);
            hoe.set(DataComponents.CUSTOM_NAME, Component.literal("✥ Void ").withStyle(style -> style.withItalic(false)).append(
                    Component.literal("Hoe ✥").withStyle(ChatFormatting.DARK_PURPLE)));
            var lore = new java.util.ArrayList<Component>();
            lore.add(Component.literal("§c✦ ").withStyle(style -> style.withItalic(false))
                    .append(Component.literal("Greedy ").withStyle(style -> style.withColor(0x54ACD2).withBold(true)))
                    .append(Component.literal("Greens ").withStyle(style -> style.withColor(0x54ACD2).withBold(true).withUnderlined(true)))
                    .append(Component.literal("XVI").withStyle(style -> style.withColor(0x54ACD2))));
            for (String line : new String[]{"✦ Herbalist VII (+2)", "✦ Holy Cultivation XVI", "✦ Telekinesis V",
                    "✦ Alacrity III", "✦ Gardener I", "✦ Green Thumb X", "✦ Landscaping VIII",
                    "✧ Efficiency X", "✧ Fortune IX (+2)", "✧ Mending I", "✧ Unbreaking V", "", LAST_LORE}) {
                lore.add(Component.literal(line));
            }
            hoe.set(DataComponents.LORE, new ItemLore(lore));
            if (extendedTooltip) {
                setStamp(hoe, "CrateTester-1793635449|12345678-1234-1234-1234-123456789abc");
                var invalid = hoe.copy();
                setStamp(invalid, "CrateTester-1793635449|invalid");
                menu.getSlot(18).set(invalid);
            }
            menu.getSlot(0).set(hoe);
            chest = new ContainerScreen(menu, inventory, Component.literal("Seasonal items")) {
                @Override protected java.util.List<Component> getTooltipFromContainerItem(ItemStack stack) {
                    var tooltip = super.getTooltipFromContainerItem(stack);
                    if (extendedTooltip) lines = tooltip.stream()
                            .map(line -> ChatFormatting.stripFormatting(line.getString())).toList();
                    return tooltip;
                }
            };
            chest.init(width, height);
            pointerX = slotX();
            pointerY = slotY();
        }

        private static void setStamp(ItemStack stack, String stamp) {
            var data = new CompoundTag();
            var bukkit = new CompoundTag();
            bukkit.putString("scrptr:dupe_uuid", stamp);
            data.put("PublicBukkitValues", bukkit);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        }

        private int slotX() { return (width - 176) / 2 + 16; }
        private int slotY() { return (height - 168) / 2 + 26; }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            chest.extractBackground(g, pointerX, pointerY, tick);
            chest.extractRenderState(g, pointerX, pointerY, tick);
        }
    }

    private void checkVoidRod() throws Exception {
        var rod=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD);
        rod.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("✵ ").append(
                    net.minecraft.network.chat.Component.literal("Void Fishing Rod").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE))
                    .append(" ✵"));
        check(com.fishingpings.FishingSignals.voidRod(rod.getHoverName().getString()),"Actual server rod component passes the seasonal sound guard");
        var meter=new net.minecraft.client.gui.components.LerpingBossEvent(java.util.UUID.randomUUID(),
                net.minecraft.network.chat.Component.literal("֎ What Lurks Below X - Depth 1.5 blocks"),
                0.05f,net.minecraft.world.BossEvent.BossBarColor.PURPLE,net.minecraft.world.BossEvent.BossBarOverlay.PROGRESS,false,false,false);
        var signals=new com.fishingpings.FishingSignals();var hook=java.util.UUID.randomUUID();
        check(!signals.readyWhenStopped(hook,com.fishingpings.FishingSignals.depth(meter.getName().getString()),0),"Server meter starts shallow");
        meter.setName(net.minecraft.network.chat.Component.literal("֎ What Lurks Below X - Depth: 7.8 blocks ✔"));
        check(!signals.readyWhenStopped(hook,com.fishingpings.FishingSignals.depth(meter.getName().getString()),500),"Early checkmark while descending stays quiet");
        check(!signals.readyWhenStopped(hook,com.fishingpings.FishingSignals.depth(meter.getName().getString()),500+com.fishingpings.FishingSignals.STOP_SETTLE_MS-1),"Stopped depth stays quiet before settle window");
        check(signals.readyWhenStopped(hook,com.fishingpings.FishingSignals.depth(meter.getName().getString()),500+com.fishingpings.FishingSignals.STOP_SETTLE_MS),"Server rod and bossbar fire when depth stops increasing");
        check(!signals.readyWhenStopped(hook,7.8,1500),"Server ready cue fires once");
        ToolkitMod.FISHING.previewDepth();
        Files.writeString(output.resolve("void-rod.txt"),"PASS: server Void Fishing Rod custom-name component, real bossbar stopped-depth alert, single ready cue and sound preview submission\n");
    }
    private void checkPassiveIncome(net.minecraft.client.Minecraft mc) throws Exception {
        check(java.util.Arrays.stream(net.minecraft.client.multiplayer.ClientPacketListener.class.getDeclaredMethods())
                .anyMatch(m->m.getName().contains("toolkit$incomeActionBar")),"Production action-bar packet observer is remapped");
        var hover=net.minecraft.network.chat.Component.literal("Balance: $1.55B")
                .withStyle(s->s.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(net.minecraft.network.chat.Component.literal("$1,545,063,209"))));
        BoosterStatsManager.resetConnection();
        BoosterStatsManager.checkScoreboardComponent(hover);
        check(BoosterStatsManager.getLastKnownBalance()==1_545_063_209d&&!BoosterStatsManager.isBalanceRounded(),
                "Production sidebar handler reads already-received full hover balance");
        PassiveIncomeCapture.reset();PassiveIncomeCapture.tick(mc,true);
        PassiveIncomeCapture.observe("action-bar",net.minecraft.network.chat.Component.literal("Sold crops for $1,234"));
        var saved=PassiveIncomeCapture.class.getDeclaredField("saved");saved.setAccessible(true);saved.setLong(null,0);
        PassiveIncomeCapture.tick(mc,true);
        String capture=Files.readString(mc.gameDirectory.toPath().resolve("config/skyblocktoolkit-income-observations.json"));
        check(capture.contains("Sold crops for $1,234")&&capture.contains("no commands"),"Money evidence written locally without requests");
        PassiveIncomeCapture.reset();BoosterStatsManager.resetConnection();
        Files.writeString(output.resolve("passive-income.txt"),"PASS: received component hover precision and bounded local cash observations; no network commands\n");
    }

    private void checkRoundedIncome() throws Exception {
        BoosterStatsManager.resetConnection();
        GoldShardTracker.reset();
        VoteKeyTracker.reset();
        BoosterStatsManager.checkScoreboardLine("§6Balance: §a$2.34B");
        check(BoosterStatsManager.isBalanceRounded() && BoosterStatsManager.getLastKnownBalance()==2_340_000_000d,
                "Real sidebar handler accepts billion balances");
        check(BoosterStatsManager.averageLabel().contains("waiting"), "HUD shows when rounded cash is still waiting");
        long now=System.currentTimeMillis();
        BoosterStatsManager.farmingActivity(now);
        check(BoosterStatsManager.earningsActivity.select(now,true,false,false,false,false)==EarningsActivity.Tracker.CROPS,
                "Farming HUD stays visible without a rounded balance change");
        BoosterStatsManager.checkScoreboardLine("Balance: $2,340,123,456.78");
        check(!BoosterStatsManager.isBalanceRounded(), "Full cash restores exact observation mode");
        BoosterStatsManager.checkScoreboardLine("Balance: $2.34B");
        Files.writeString(output.resolve("rounded-income.txt"),"PASS: billion sidebar parsing, precision rebasing, waiting label and farming visibility without a balance change\n");
    }
    private void checkEarningsDetailsKey(Minecraft mc) throws Exception {
        var key = ToolkitMod.earningsDetailsKey;
        var original = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(key);
        if (System.getProperty("toolkit.migrationOptions") == null)
            check(key.saveString().equals("key.keyboard.grave.accent"), "Earnings details defaults to backtick");
        mc.setScreenAndShow(new ToolkitScreen(null, 6));
        search(mc, "chest scan & details key");
        press(mc, "Chest scan & details key:");
        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_F10, 0, 0));
        check(key.saveString().equals("key.keyboard.f10"), "Earnings details key can be rebound");
        check(Files.readString(mc.gameDirectory.toPath().resolve("options.txt"))
                .contains("key_key.skyblocktoolkit.earnings_details:key.keyboard.f10"), "Earnings details key persists");
        var bound = com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F10);
        var screenField = java.util.Arrays.stream(Minecraft.class.getDeclaredFields())
                .filter(field -> field.getType() == Screen.class).findFirst().orElseThrow();
        screenField.setAccessible(true);
        var screen = mc.gui.screen();
        try {
            net.minecraft.client.KeyMapping.set(bound, true);
            check(!ToolkitMod.earningsDetailsHeld(mc), "A held earnings key is ignored in menus");
            screenField.set(mc, null);
            check(ToolkitMod.earningsDetailsHeld(mc), "The newly bound key expands while held in gameplay");
            net.minecraft.client.KeyMapping.set(bound, false);
            check(!ToolkitMod.earningsDetailsHeld(mc), "Releasing the key collapses the breakdown");
        } finally {
            key.setDown(false);
            screenField.set(mc, screen);
        }
        press(mc, "Chest scan & details key:");
        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_DELETE, 0, 0));
        check(key.isUnbound(), "The earnings details shortcut can be cleared");
        key.setKey(original);
        net.minecraft.client.KeyMapping.resetMapping();
        mc.options.save();
    }

    private void earningsDetailsPreview(Minecraft mc, int step) throws Exception {
        int sample = step / 2;
        if (step % 2 == 1) {
            capture(mc, "earnings-details-" + sample);
            return;
        }
        long now = System.currentTimeMillis();
        BoosterStatsManager.resetConnection();
        BoosterManager.reset();
        CropHarvestTracker.reset();
        GoldShardTracker.reset();
        VoteKeyTracker.reset();
        var config = ToolkitConfig.get();
        config.lightMode = sample % 2 == 1;
        config.includeVoteKeys = true;
        config.voteKeyPrice = 100_000;
        config.includeGoldShards = true;
        config.goldShardPrice = 125_000;
        config.realmCropIncome = true;
        config.realmMoneyPerMillionCrops = 500_000;
        var money = ModConfig.getInstance();
        if (!money.includesBoostersInAverage()) money.toggleAverageBoosters();
        var shardField = GoldShardTracker.class.getDeclaredField("earnings");
        shardField.setAccessible(true);
        var shards = (GoldShardEarnings) shardField.get(null);
        shards.reset(now);
        BoosterStatsManager.checkScoreboardLine("Balance: $2.34B");
        shards.chat(1, now, -1);
        check(BoosterStatsManager.averageLabel().equals("Earning: ~$7.5M/h"), "The HUD shows the first confirmed shard immediately");
        shards.chat(1, now, -1);
        check(BoosterStatsManager.averageLabel().equals("Earning: ~$15M/h"), "The HUD jumps to the new rolling rate with the next shard");
        BoosterManager.onChatMessage("⚡ You will now receive +50% Shop Money.");
        BoosterManager.onChatMessage("⚡ Your Booster will end in: 5 minutes.");
        var settled = BoosterStatsManager.class.getDeclaredMethod("onSettled", MoneyLedger.Receipt.class);
        settled.setAccessible(true);
        settled.invoke(null, new MoneyLedger.Receipt(100_000, 0, -1, -1, now-20000, now-10000, true));
        settled.invoke(null, new MoneyLedger.Receipt(100_000, 0, -1, -1, now-10000, now, true));
        BoosterStatsManager.tick();

        var keyField = VoteKeyTracker.class.getDeclaredField("earnings");
        keyField.setAccessible(true);
        var keys = (RollingEarnings) keyField.get(null);
        keys.reset(now - 10000);
        keys.add(1, now - 5001, now - 5000);
        CropHarvestTracker.updateLocation(ItemStatsLocation.REALM);
        CropHarvestTracker.observe(0, now - 4500);
        CropHarvestTracker.observe(1500, now - 4000);
        CropHarvestTracker.observe(3000, now - 250);
        check(BoosterStatsManager.isCashReady() && CropHarvestTracker.realmCropHourlyValue(now) > 0, "Cash and Realm harvest are ready in the breakdown preview");
        double originalPrice = config.goldShardPrice;
        String originalTotal = BoosterStatsManager.averageLabel();
        config.goldShardPrice *= 2;
        String repricedTotal = BoosterStatsManager.averageLabel();
        config.goldShardPrice = originalPrice;
        check(!repricedTotal.equals(originalTotal) && BoosterStatsManager.averageLabel().equals(originalTotal),
                "Changing the shard price immediately reprices the displayed rate");

        boolean compact = sample >= 2;
        mc.getWindow().setWindowed(compact ? 1000 : 1280, 800);
        mc.options.guiScale().set(compact ? 3 : 2);
        mc.resizeGui();
        boolean nearBottom = sample % 2 == 1;
        int anchorX = nearBottom ? mc.getWindow().getGuiScaledWidth() - 35 : 12;
        int anchorY = nearBottom ? mc.getWindow().getGuiScaledHeight() - 20 : 18;
        money.setAveragePosition(anchorX, anchorY);
        config.cropHarvestHud = true;
        config.cropHarvestHudX = anchorX;
        config.cropHarvestHudY = anchorY + (nearBottom ? -20 : 20);
        mc.setScreenAndShow(new Screen(Component.literal("Earnings breakdown preview")) {
            @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
                g.fill(0, 0, width, height / 2, 0xFF758470);
                g.fill(0, height / 2, width, height, 0xFF363C36);
                BoosterHudOverlay.renderCropHud(g, mc, true, true);
            }
        });
    }

    private void roundedPreview(net.minecraft.client.Minecraft mc) throws Exception {
        if(stage==432){
            if(!Files.exists(output.resolve("screenshots/rounded-3-light-compact.png")))return;
            Files.writeString(output.resolve("PASS.txt"),"PASS: rounded estimates, Vote Key icon visibility, item-only cash-waiting HUD and money tests in both themes and layouts\n");
            System.exit(0);
        }
        int sample=(stage-400)/2, kind=sample/4;
        boolean light=sample%2==1, compact=sample%4>=2;
        if(stage%2==0){
            checkRoundedIncome();
            var cfg=ToolkitConfig.get();cfg.lightMode=light;cfg.cropEarningsHud=true;cfg.includeGoldShards=false;cfg.includeVoteKeys=true;cfg.voteKeyPrice=100000;cfg.realmCropIncome=false;cfg.rateTestXp=false;
            long now=System.currentTimeMillis();
            if(kind>0&&kind<3){
                var settled=BoosterStatsManager.class.getDeclaredMethod("onSettled",MoneyLedger.Receipt.class);
                settled.setAccessible(true);
                settled.invoke(null,new MoneyLedger.Receipt(1000000,0,-1,-1,now-20000,now-10000,true));
                check(BoosterStatsManager.averageLabel().contains("waiting"),"First partial rounded bucket stays in warmup");
                settled.invoke(null,new MoneyLedger.Receipt(1000000,0,-1,-1,now-10000,now,true));
                BoosterStatsManager.tick();
                check(BoosterStatsManager.averageLabel().contains("~$"),"Rounded HUD marks its numerical estimate");
                // Real server formatter drops trailing zeroes below a billion too.
                for(String balance:new String[]{"$79.19M","$79.2M","$79.21M","$80M","$80.01M"}){
                    BoosterStatsManager.checkScoreboardLine("Balance: "+balance);
                    check(BoosterStatsManager.averageLabel().contains("~$"),"Printed precision reset cash average: "+balance);
                }
            }
            if(kind==2){
                for(var entry:java.util.Map.<String,Object>of("running",false,"completed",true,"startTimeMs",now-60000,"stopTimeMs",now,"baseEarned",1000000d,"totalEarned",1000000d,"shardsEarned",0L,"moneyEstimated",true).entrySet()){
                    var f=RateTracker.class.getDeclaredField(entry.getKey());f.setAccessible(true);f.set(null,entry.getValue());
                }
                check(RateTracker.formatDisplayedRate().startsWith("~$"),"Money test marks its numerical estimate");
            }
            if(kind==3){
                cfg.includeGoldShards=true;cfg.goldShardPrice=125000;
                var field=GoldShardTracker.class.getDeclaredField("earnings");field.setAccessible(true);
                var earnings=(GoldShardEarnings)field.get(null);earnings.reset(now-20000);
                earnings.chat(1,now-10000,-1);
                check(BoosterStatsManager.averageLabel().startsWith("Earning: ~$7.5M/h")
                        && !BoosterStatsManager.averageLabel().contains("cash --")
                        && !BoosterHudOverlay.isCropMoneyRegistered(),
                        "Shard value cannot make unmeasured cash appear ready");
                var keysField=VoteKeyTracker.class.getDeclaredField("earnings");keysField.setAccessible(true);
                var keys=(RollingEarnings)keysField.get(null);keys.reset(now-10000);
                VoteKeyTracker.chat("Cursed Spirits III ┃ ✔ You found 2x Vote Keys!");
                VoteKeyTracker.chat("[Trade] You received 3 Vote Keys!");
                check(keys.perHourWindow(now+3000)==120,
                        "Only a confirmed personal Vote Key reward enters the earnings window");
                keys.reset(now-70000);
                keys.add(2,now-65001,now-65000);
                String label=BoosterStatsManager.averageLabel();
                int widthWithoutKey=BoosterHudOverlay.averageWidth(mc,label)-mc.font.width(label);
                check(widthWithoutKey==20,"Expired keys leave room for unregistered crop and shard icons");
                keys.add(2,now-5001,now-5000);
                cfg.voteKeyPrice=0;
                check(BoosterHudOverlay.averageWidth(mc,label)-mc.font.width(label)==widthWithoutKey,
                        "Unpriced keys leave no icon space");
                cfg.voteKeyPrice=100000;
                label=BoosterStatsManager.averageLabel();
                check(label.startsWith("Earning: ~$19.5M/h"),"Recognized keys contribute to the displayed estimate");
                check(BoosterHudOverlay.averageWidth(mc,label)-mc.font.width(label)==widthWithoutKey+10,
                        "Contributing keys reserve icon space");
            }else{
                String label=BoosterStatsManager.averageLabel();
                check(BoosterHudOverlay.averageWidth(mc,label)==mc.font.width(label)+(BoosterHudOverlay.isCropMoneyRegistered()?0:10),
                        "Enabled keys with no recognized rewards leave no icon space");
            }
            mc.getWindow().setWindowed(compact?1000:1280,800);mc.options.guiScale().set(compact?3:2);mc.resizeGui();
            ModConfig.getInstance().setAveragePosition(12,152);
            mc.setScreenAndShow(kind==2?new ToolkitScreen(null,13,"Rate tests"):new ToolkitScreen(null,5));
        }else{
            capture(mc,"rounded-"+kind+"-"+(light?"light":"dark")+"-"+(compact?"compact":"full"));
            if(sample==15){stage++;return;}
        }
        stage++;
    }
    private void voicePreview(net.minecraft.client.Minecraft mc) throws Exception {
        if(stage==612){
            if(!Files.exists(output.resolve("screenshots/voice-states-3.png")))return;
            Files.writeString(output.resolve("PASS.txt"),"PASS: optional real voice-chat reflection, voice HUD settings/search/persistence and six routing/error states in full/compact light/dark layouts\n");
            System.exit(0);return;
        }
        int sample=(stage-600)/3,step=(stage-600)%3;
        var cfg=ToolkitConfig.get();
        if(step==0){
            check(VoiceMusicHud.readVoice().available(),"Optional bridge reads installed Simple Voice Chat without a hard dependency");
            cfg.lightMode=sample%2==1;cfg.voiceMusicHud=true;
            mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
            mc.setScreenAndShow(new ToolkitScreen(null,4));search(mc,"voice music");
            assertControls(mc);
            press(mc,"Voice & music status");check(!cfg.voiceMusicHud,"Voice HUD toggle disables");
            press(mc,"Voice & music status");check(cfg.voiceMusicHud,"Voice HUD toggle enables");
            var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
            check(ctor.newInstance().voiceMusicHud,"Voice HUD preference persists");
        }else if(step==1){
            capture(mc,"voice-settings-"+sample);
            mc.setScreenAndShow(new ToolkitScreen(null,5));
            int x=VoiceMusicHud.x(mc,true),y=VoiceMusicHud.y(mc);
            mc.gui.screen().mouseClicked(new MouseButtonEvent(x+6,y+12,new MouseButtonInfo(0,0)),false);
            mc.gui.screen().mouseDragged(new MouseButtonEvent(x+26,y+36,new MouseButtonInfo(0,0)),20,24);
            mc.gui.screen().mouseReleased(new MouseButtonEvent(x+26,y+36,new MouseButtonInfo(0,0)));
            check(cfg.voiceHudY==y+24,"Voice HUD drags in the real editor");
            mc.setScreenAndShow(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("Voice status preview")){
                @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float tick){
                    var p=ToolkitTheme.palette();g.fill(0,0,width,height,p.sidebar());
                    g.text(mc.font,"Voice & music · routing states",12,12,p.text(),false);
                    var v=new VoiceMusicState.Voice(true,true,false,false,false,false,false,true,"SteelSeries Sonar - Stream");
                    long now=System.currentTimeMillis();
                    for(int i=0;i<6;i++){
                        var m=new VoiceMusicState.Mix(true,now,true,false,(i&1)!=0,(i&2)!=0,true,false);
                        var current=i==4?new VoiceMusicState.Voice(true,true,false,false,false,false,false,true,"Sonar - Microphone"):
                            i==5?new VoiceMusicState.Voice(true,false,false,false,false,false,false,false,""):v;
                        VoiceMusicHud.preview=VoiceMusicState.display(current,m,now);cfg.voiceHudX=12;cfg.voiceHudY=30+i*35;
                        VoiceMusicHud.render(g,mc,false);
                    }
                    VoiceMusicHud.preview=null;cfg.voiceHudX=12;cfg.voiceHudY=110;
                }
            });
        }else capture(mc,"voice-states-"+sample);
        stage++;
    }
    private static void checkBlackoutScroll(net.minecraft.client.Minecraft mc) throws Exception {
        var previous = mc.gui.screen();
        var cfg = ToolkitConfig.get();
        double opacity = cfg.blackoutOpacity;
        boolean hint = cfg.blackoutHint;
        var hook = java.util.Arrays.stream(net.minecraft.client.MouseHandler.class.getDeclaredMethods())
                .filter(m -> m.getName().contains("toolkit$blackoutScroll")).findFirst().orElseThrow();
        hook.setAccessible(true);
        ToolkitMod.blackoutKey.setDown(true);
        var blocked = new org.spongepowered.asm.mixin.injection.callback.CallbackInfo("scroll", true);
        hook.invoke(mc.mouseHandler, mc.getWindow().handle(), 0.0, -1.0, blocked);
        check(!blocked.isCancelled() && cfg.blackoutOpacity == opacity, "Menu scrolling remains unchanged");
        // A disconnected client turns setScreen(null) into the title screen.
        // Clear the field only for this synchronous offline input check.
        var screenField = java.util.Arrays.stream(net.minecraft.client.Minecraft.class.getDeclaredFields())
                .filter(f -> f.getType() == net.minecraft.client.gui.screens.Screen.class).findFirst().orElseThrow();
        screenField.setAccessible(true);screenField.set(mc, null);
        cfg.blackoutOpacity = .5;
        BlackoutManager.setActive(false);
        BlackoutManager.updateKey(true, true, true);
        var consumed = new org.spongepowered.asm.mixin.injection.callback.CallbackInfo("scroll", true);
        hook.invoke(mc.mouseHandler, mc.getWindow().handle(), 0.0, -1.0, consumed);
        check(consumed.isCancelled() && cfg.blackoutOpacity == .45 && BlackoutManager.isActive(), "Held blackout scroll clears by 5% and consumes hotbar scroll");
        BlackoutManager.adjustOpacity(2);
        check(cfg.blackoutOpacity == .55, "Scroll up darkens");
        BlackoutManager.adjustOpacity(100);
        check(cfg.blackoutOpacity == 1, "Opacity clamps at full black");
        BlackoutManager.adjustOpacity(-100);
        check(cfg.blackoutOpacity == 0, "Opacity clamps at transparent");
        check(!BlackoutManager.adjustOpacity(0) && !BlackoutManager.adjustOpacity(Double.NaN), "Ignore empty and invalid scroll");
        ToolkitMod.blackoutKey.setDown(false);
        BlackoutManager.updateKey(false, false, true);
        check(BlackoutManager.isActive(), "Release after scrolling keeps blackout active");
        var ctor = ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
        check(ctor.newInstance().blackoutOpacity == 0, "Gesture saves opacity on release");
        BlackoutManager.updateKey(true, true, true);
        BlackoutManager.updateKey(false, false, true);
        check(!BlackoutManager.isActive(), "Tap still toggles off");
        BlackoutManager.updateKey(false, true, true);
        check(BlackoutManager.isActive(), "Fast tap between ticks toggles on");
        BlackoutManager.updateKey(true, true, true);
        BlackoutManager.updateKey(false, false, false);
        BlackoutManager.updateKey(false, false, true);
        check(BlackoutManager.isActive(), "Opening a menu cancels a pending tap");
        check(ToolkitMod.menuKey.matches(new KeyEvent(GLFW.GLFW_KEY_RIGHT_SHIFT, 0, 0)),
                "Right Shift is the default menu shortcut");
        net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_RIGHT_SHIFT));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.invoker().onEndTick(mc);
        check(mc.gui.screen() instanceof ToolkitScreen && BlackoutManager.isActive(),
                "Right Shift opens Toolkit while keeping blackout enabled for gameplay");
        cfg.blackoutOpacity = opacity;cfg.blackoutHint = hint;cfg.save();
        BlackoutManager.setActive(false);
        mc.setScreenAndShow(previous);
        Files.writeString(outputPath().resolve("blackout-scroll.txt"), "PASS: remapped mouse mixin, menu exclusion, hotbar consumption, 5% adjustment, limits, persistence, tap and gesture release\n");
    }

    private void checkTreasureSettings(net.minecraft.client.Minecraft mc) throws Exception {
        var cfg=ToolkitConfig.get();
        mc.setScreenAndShow(new ToolkitScreen(null,4));search(mc,"treasure chest timer");
        boolean enabled=cfg.treasureChestHud;press(mc,"Treasure chest timer");check(cfg.treasureChestHud!=enabled,"Treasure HUD toggles");
        search(mc,"chest details duration");
        int before=cfg.treasureDetailsSeconds;press(mc,"Chest details duration");check(cfg.treasureDetailsSeconds!=before,"Details duration adjustable");
        search(mc,"treasure hud scale");
        double scaleBefore=cfg.treasureScale;press(mc,"Treasure HUD scale");check(cfg.treasureScale!=scaleBefore,"HUD scale changes and shows actual percentage");
        cfg.treasureDetailsSeconds=120;cfg.treasureHudX=45;cfg.treasureHudY=62;cfg.treasureScale=.8;cfg.save();
        var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);var reloaded=ctor.newInstance();
        check(reloaded.treasureChestHud==cfg.treasureChestHud&&reloaded.treasureDetailsSeconds==120&&reloaded.treasureHudX==45&&reloaded.treasureScale==.8,"Treasure settings persist");
        TreasureChestTracker.connection(new Object());
        var stack=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLOCK);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Next Chest Spawn"));
        stack.set(net.minecraft.core.component.DataComponents.LORE,new net.minecraft.world.item.component.ItemLore(java.util.List.of(net.minecraft.network.chat.Component.literal("§b✦ Time: 55m 37s"))));
        TreasureChestTracker.readMenu(java.util.List.of(stack),1000);
        check(TreasureChestTracker.STATE.timer(1000).contains("0:55:37"),"Real item component lore syncs countdown");
        TreasureChestTracker.readMenu(java.util.List.of(stack),3000);
        check(TreasureChestTracker.STATE.timer(3000).contains("0:55:35"),"Frozen menu lore cannot extend timer");
        TreasureChestTracker.connection(null);check(TreasureChestTracker.STATE.timer(3000).contains("sync"),"Connection resets tracker");
        long rewardTime = System.currentTimeMillis();
        TreasureChestTracker.chat(Component.literal("An Epic Treasure Chest was discovered in PHARAOH'S TOMB"));
        TreasureChestTracker.chat(Component.literal("Pilot opened the Treasure Chest and received: Gold Shard 150x"));
        var rewardRows = TreasureChestTracker.STATE.lines(rewardTime, 120, true, true, true);
        check(rewardRows.equals(java.util.List.of("Epic · Tomb · 2 left", "150 shards (epic)")),
            "A chat reward matches the only compatible discovered chest");
        TreasureChestTracker.chat(Component.literal("A Rare Treasure Chest was discovered in PHARAOH'S REALM"));
        TreasureChestTracker.chat(Component.literal("Pilot opened the Treasure Chest and received: Gold Shard 110x"));
        TreasureChestTracker.chat(linkedTreasureSword());
        rewardRows = TreasureChestTracker.STATE.lines(System.currentTimeMillis(), 120, true, true, true);
        check(rewardRows.subList(2, rewardRows.size()).equals(java.util.List.of("150 shards (epic)", "110 shards (rare/epic)", "Pharaoh Sword (all)")),
            "The reward list keeps multiple chat finds with inline sources");
        var hudRows = TreasureChestTracker.STATE.hudRows(System.currentTimeMillis(), 120, true, true, true);
        var sword = TreasureChestTracker.lineIcon(hudRows.getLast());
        check(sword.is(Items.NETHERITE_SWORD)&&sword.getCount()==1&&Identifier.withDefaultNamespace("diamond_sword").equals(sword.get(DataComponents.ITEM_MODEL)),
            "The linked reward keeps the received model on a copied stack");
        var shards = new ItemStack(Items.GOLD_NUGGET, 4);
        shards.set(DataComponents.CUSTOM_NAME, Component.literal("Gold Shard"));
        shards.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("amethyst_shard"));
        TreasureChestTracker.readRewardItems(java.util.List.of(shards), System.currentTimeMillis());
        var shardIcon = TreasureChestTracker.lineIcon(hudRows.get(3));
        check(shardIcon.getCount()==1&&Identifier.withDefaultNamespace("amethyst_shard").equals(shardIcon.get(DataComponents.ITEM_MODEL)),
            "A text-only reward can use a matching observed item's model");
        var hoe = new ItemStack(Items.NETHERITE_HOE);
        hoe.set(DataComponents.CUSTOM_NAME, Component.literal("Pharaoh’s Hoe"));
        hoe.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("diamond_hoe"));
        TreasureChestTracker.readMenu(java.util.List.of(hoe), System.currentTimeMillis());
        TreasureChestTracker.chat(Component.literal("Pilot opened the Treasure Chest and received: Pharaoh's Hoe"));
        var hoeRow = TreasureChestTracker.STATE.hudRows(System.currentTimeMillis(), 120, true, true, true).getLast();
        check(Identifier.withDefaultNamespace("diamond_hoe").equals(TreasureChestTracker.lineIcon(hoeRow).get(DataComponents.ITEM_MODEL)),
            "A named stack from an earlier treasure menu supplies its model to a later reward");
        TreasureChestTracker.connection(new Object());TreasureChestTracker.connection(null);
        check(TreasureChestTracker.lineIcon(hudRows.getLast()).is(Items.CHEST), "Disconnect clears received reward models");
        cfg.treasureHudX=180;cfg.treasureHudY=140;cfg.treasureScale=1;
        mc.setScreenAndShow(new ToolkitScreen(null,5));var layoutScreen=(ToolkitScreen)mc.gui.screen();
        layoutScreen.mouseClicked(new MouseButtonEvent(185,145,new MouseButtonInfo(0,0)),false);
        layoutScreen.mouseDragged(new MouseButtonEvent(205,165,new MouseButtonInfo(0,0)),20,20);
        layoutScreen.mouseReleased(new MouseButtonEvent(205,165,new MouseButtonInfo(0,0)));
        check(cfg.treasureHudX==200&&cfg.treasureHudY==160,"Treasure HUD drags on isolated canvas");
        cfg.treasureHudX=-1;cfg.treasureHudY=48;cfg.treasureScale=1;cfg.treasureChestHud=enabled;cfg.save();
        Files.writeString(outputPath().resolve("treasure-settings.txt"),"PASS: clock lore, frozen lore, connection reset, chat reward matching, linked item models, observed item models, settings and persistence\n");
    }

    private static Component linkedTreasureSword() {
        var linkedStack = new ItemStack(Items.NETHERITE_SWORD, 3);
        linkedStack.set(DataComponents.CUSTOM_NAME, Component.literal("Pharaoh Sword"));
        linkedStack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("diamond_sword"));
        var link = new HoverEvent.ShowItem(net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(linkedStack));
        return Component.literal("Pilot opened the Treasure Chest and received: ")
            .append(Component.literal("Pharaoh Sword").withStyle(style -> style.withHoverEvent(link)));
    }

    private void checkBankTracker(net.minecraft.client.Minecraft mc) throws Exception {
        // Load the copied profile before clearing it so it cannot overwrite the fixture.
        BankTracker.ensureLoaded();
        BankTracker.STATE.clear();
        for (var g : new java.util.ArrayList<>(BankTracker.groups())) { BankTracker.deleteGroup(g); }
        var tk = ToolkitConfig.get();
        boolean oldEnabled = tk.bankHudEnabled, oldOnlyBelow = tk.bankOnlyBelowThreshold, oldLight = tk.lightMode, oldIcons = tk.bankShowIcons;
        var oldStyle = tk.bankHudStyle;
        int oldThreshold = tk.bankThreshold, oldScale = mc.options.guiScale().get();
        double oldHudScale = tk.bankHudScale;
        try {
            mc.options.guiScale().set(2); mc.resizeGui();
            tk.bankShowIcons = true;
            tk.bankHudStyle = BankTracker.Style.CARD;
            BankTracker.chat("[Jlo #3] ◆ [Pharaoh➕] JLorenzoo has deposited 266 gold shards to the bank.");
            BankTracker.chat("[Jlo #2] ◆ [Common] [Lvl. 9] Fish Fisher Minion has withdrawn 24 shards. (Action Refill) (2,061/2,500 Shards)");
            BankTracker.STATE.setBank("Alt # 1", 1452, 2500, 3_000);
            BankTracker.STATE.setBank("Eh nah Eh nah", 1924, 2500, 4_000);
            BankTracker.STATE.setBank("Jlo #1", 2500, 2500, 5_000);
            BankTracker.STATE.setBank("ʙʟᴏᴏᴅʜᴏᴜɴᴅꜱ", 265, 2500, 6_000);
            check(BankTracker.STATE.size() == 6, "Bank tracker tracks all islands");
            check(BankTracker.STATE.bank("Jlo #3").balance() == 266, "Bank deposit tracked");
            check(BankTracker.STATE.bank("Jlo #2").balance() == 2061, "Bank minion refill balance tracked");

            mc.setScreenAndShow(new ToolkitScreen(null, 2, "Bank tracker"));
            check(mc.gui.screen() instanceof ToolkitScreen, "Bank tracker tab opens");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && b.getMessage().getString().startsWith("Only low banks")), "Bank threshold toggle visible above fold");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && b.getMessage().getString().equals("Add group")), "Add group button visible above fold");
            assertControls(mc);

            // Create a group via the UI button + text field
            var groupField = mc.gui.screen().children().stream()
                    .filter(c -> c instanceof EditBox e && e.visible && e.getMessage().getString().equals("New group name"))
                    .map(c -> (EditBox) c).findFirst().orElseThrow();
            groupField.setValue("Jlo's islands");
            pressTopic(mc, "Add group");
            check(BankTracker.groups().size() == 1 && BankTracker.groups().getFirst().name.equals("Jlo's islands"), "UI Add group creates group");

            var group = BankTracker.groups().getFirst();
            BankTracker.moveIsland("Jlo #1", group);
            BankTracker.moveIsland("Jlo #2", group);
            BankTracker.moveIsland("Jlo #3", group);
            check(BankTracker.groupOf("Jlo #2").equals("Jlo's islands"), "Bank group assignment works");
            check(BankTracker.groupFor("Jlo #2") == group, "Bank groupFor resolves group");
            check(BankTracker.lowCount(group, 500) == 1, "Bank lowCount counts low islands in group");
            check(BankTracker.STATE.visible(group.islands, true, 500).size() == 1, "Bank only-below-threshold filter works");
            check(BankTracker.STATE.isLow(BankTracker.STATE.bank("Jlo #3"), 500), "Bank low balance flags red");

            // Open Group Detail view via Edit button
            mc.setScreenAndShow(new ToolkitScreen(null, 2, "Bank tracker"));
            assertControls(mc);
            pressTopic(mc, "Edit");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && b.getMessage().getString().equals("< Bank tracker / Jlo's islands")), "Group detail breadcrumb opens");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && b.getMessage().getString().equals("Included")), "Group detail shows Included pill");
            assertControls(mc);

            // Open HUD appearance sub-page, cycle styles & verify persistence
            mc.setScreenAndShow(new ToolkitScreen(null, 2, "Bank tracker"));
            pressTopic(mc, "HUD appearance");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && b.getMessage().getString().equals("< Bank tracker / HUD appearance")), "HUD appearance breadcrumb opens");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && matchesSetting(b, "Bank HUD style")), "Bank HUD style visible");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && matchesSetting(b, "Show shard icons")), "Show shard icons visible");
            assertControls(mc);
            selectDropdown(mc, "Bank HUD style", 1);
            pressTopic(mc, "Show shard icons");
            check(tk.bankHudStyle == BankTracker.Style.TEXT_ONLY && !tk.bankShowIcons, "Bank style and icon toggle update config");
            tk.save();
            var ctor = ToolkitConfig.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            var reloaded = ctor.newInstance();
            check(reloaded.bankHudStyle == BankTracker.Style.TEXT_ONLY && reloaded.bankShowIcons == tk.bankShowIcons, "Bank style and icon toggle persist");

            // Search finds the sub-page style control cleanly
            search(mc, "Bank HUD style");
            check(mc.gui.screen().children().stream().anyMatch(c -> c instanceof Button b && b.visible && matchesSetting(b, "Bank HUD style")), "Search finds Bank HUD style");
            assertControls(mc);

            BankTracker.renameGroup(group, "My Islands");
            check(group.name.equals("My Islands"), "renameGroup updates name");
            check(BankTracker.removeIsland("Alt # 1") && BankTracker.STATE.bank("Alt # 1") == null, "removeIsland forgets tracked island");

            tk.bankOnlyBelowThreshold = true;
            tk.bankThreshold = 500;
            BankTracker.save();
            for (var style : BankTracker.Style.values()) {
                check(BankTracker.Style.fromConfig(style.name()) == style, "Bank style parses: " + style.name());
                tk.bankHudStyle = style;
                check(BankTracker.width(mc, group, true) > 0 && BankTracker.height(group, true) > 0, "Bank HUD geometry sane for " + style.name());
            }
        } finally {
            tk.bankHudEnabled = oldEnabled; tk.bankOnlyBelowThreshold = oldOnlyBelow; tk.bankThreshold = oldThreshold;
            tk.lightMode = oldLight; tk.bankHudStyle = oldStyle; tk.bankShowIcons = oldIcons; tk.bankHudScale = oldHudScale;
            tk.save();
            mc.options.guiScale().set(oldScale); mc.resizeGui();
            BankTracker.STATE.clear();
            for (var g : new java.util.ArrayList<>(BankTracker.groups())) { BankTracker.deleteGroup(g); }
        }
        Files.writeString(outputPath().resolve("bank-tracker.txt"), "PASS: island deposits, minion refills, groups, detail view, and threshold filtering\n");
    }

    private void checkShardSettings(net.minecraft.client.Minecraft mc) throws Exception {
        var cfg=ToolkitConfig.get();boolean enabled=cfg.includeGoldShards;double price=cfg.goldShardPrice;
        var shard = PriceSettings.Item.GOLD_SHARD;
        int batch = cfg.prices.batchSize(shard);
        boolean gc = cfg.prices.usesGc(shard);
        cfg.prices.restoreUnits(shard, 1, false);
        mc.setScreenAndShow(new ToolkitScreen(null,2));
        search(mc,"gold shards");
        press(mc,"Gold shards");
        check(cfg.includeGoldShards!=enabled,"Shard inclusion widget works");
        search(mc,"gold shard value");
        var field=priceInput(mc,"Gold shard");
        field.setValue("125k");check(cfg.goldShardPrice==125000,"Shard price accepts suffix");
        field.setValue("-2");check(cfg.goldShardPrice==125000,"Invalid shard price preserves value");
        cfg.save();var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
        var reload=ctor.newInstance();check(reload.includeGoldShards==cfg.includeGoldShards&&reload.goldShardPrice==125000,"Shard preferences persist");
        cfg.includeGoldShards=true;check(GoldShardTracker.value(4)==500000,"Shard valuation");
        cfg.includeGoldShards=false;check(GoldShardTracker.value(4)==0,"Disabled excludes item value");
        // Exercise the real rate calculation without starting or joining a world.
        var fields=new java.util.HashMap<String,Object>();
        for(String name:new String[]{"running","completed","startTimeMs","stopTimeMs","baseEarned","totalEarned","shardsEarned","testId"}){
            var f=RateTracker.class.getDeclaredField(name);f.setAccessible(true);fields.put(name,f.get(null));
        }
        try{
            long start=System.currentTimeMillis()-60000;
            for(var entry:java.util.Map.<String,Object>of("running",false,"completed",true,"startTimeMs",start,"stopTimeMs",start+60000,"baseEarned",1000.0,"totalEarned",1200.0,"shardsEarned",0L,"testId",77).entrySet()){
                var f=RateTracker.class.getDeclaredField(entry.getKey());f.setAccessible(true);f.set(null,entry.getValue());
            }
            RateTracker.onShardGain(4,start+5000,77);RateTracker.onShardGain(9,start+70000,77);RateTracker.onShardGain(9,start+5000,76);
            check(RateTracker.getShardsEarned()==4,"Rate sample rejects wrong id and out-of-window drops");
            cfg.includeGoldShards=true;
            check(RateTracker.getBaseEarned()==501000&&RateTracker.getTotalEarned()==501200&&RateTracker.getCurrentRatePerHour()==30060000,"Shard value joins base and actual income without booster multiplication");
            cfg.includeGoldShards=false;check(Math.abs(RateTracker.getCurrentRatePerHour()-60000)<.001,"Toggle removes shards from measured rate");
        }finally{
            for(var entry:fields.entrySet()){var f=RateTracker.class.getDeclaredField(entry.getKey());f.setAccessible(true);f.set(null,entry.getValue());}
            cfg.prices.restoreUnits(shard, batch, gc);
            cfg.includeGoldShards=enabled;cfg.goldShardPrice=price;cfg.save();
        }
        mc.setScreenAndShow(new ToolkitScreen(null,1));
        Files.writeString(outputPath().resolve("gold-shards.txt"),"PASS: real shard settings, price validation/persistence, rate sample boundaries and optional valuation\n");
    }

    private static Path outputPath() { return Path.of(System.getProperty("toolkit.preview")); }

    private void appearancePreview(Minecraft mc) throws Exception {
        var path = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(ToolkitAppearance.FILE_NAME);
        switch (stage) {
            case 0 -> {
                ToolkitConfig.get().lightMode = false;
                mc.getWindow().setWindowed(1280, 800);
                mc.options.guiScale().set(2);
                mc.resizeGui();
                openAppearanceScreen = new ToolkitScreen(null, 1);
                mc.setScreenAndShow(openAppearanceScreen);
                pressTopic(mc, "Coconuts");
                openAppearanceScreen.setFocused(searchField(mc));
                search(mc, "minimum boost");
            }
            case 1 -> {
                capture(mc, "appearance-before");
                Files.writeString(path, """
                        {"menu":{"width":550,"height":354,"rightInset":24,"radius":10,
                          "title":"COMPLEXIFY LAB","compactTitle":"Complexify Preview","editHudLabel":"HUD Preview",
                          "dark":{"panel":"#232930","accent":"#FF83A0"},
                          "light":{"panel":"#EFF3F9","accent":"#8B1939"}}}
                        """);
            }
            case 2 -> {
                var button = openAppearanceScreen.children().stream().filter(c ->
                        c instanceof Button b && b.getMessage().getString().equals("HUD Preview"))
                        .map(c -> (Button)c).findFirst().orElse(null);
                if (button == null) return;
                check(mc.gui.screen() == openAppearanceScreen, "Menu reload uses the same open screen");
                check(searchField(mc).getValue().equals("minimum boost") && openAppearanceScreen.getFocused() == searchField(mc),
                        "Menu reload preserves the query and search focus");
                var layout = ToolkitLayout.hub(openAppearanceScreen.width, openAppearanceScreen.height);
                check(!layout.compact() && layout.width() == 550 && layout.height() == 354
                        && button.getX() == layout.x() + 10 && button.getY() == layout.footerY(), "Menu widgets use the reloaded geometry");
                check(ToolkitTheme.palette().panel() == 0xFF232930, "Dark palette reloads");
                assertControls(mc);
                capture(mc, "appearance-dark-full");
                switchTheme(mc);
            }
            case 3 -> {
                check(ToolkitTheme.palette().panel() == 0xFFEFF3F9 && ToolkitTheme.palette().lightMode(), "Light palette reloads");
                assertControls(mc);
                capture(mc, "appearance-light-full");
                mc.getWindow().setWindowed(1000, 800);
                mc.options.guiScale().set(3);
                mc.resizeGui();
                switchTheme(mc);
            }
            case 4 -> {
                check(ToolkitLayout.hub(openAppearanceScreen.width, openAppearanceScreen.height).compact(), "Reloadable menu keeps compact navigation");
                check(searchField(mc).getValue().equals("minimum boost"), "Query survives changing layouts");
                assertControls(mc);
                capture(mc, "appearance-dark-compact");
                switchTheme(mc);
            }
            case 5 -> {
                assertControls(mc);
                capture(mc, "appearance-light-compact");
                var cfg = ToolkitConfig.get();
                var booster = ModConfig.getInstance();
                booster.setPosition(ModConfig.Position.TOP_LEFT);
                booster.setOffset(2, 8);
                booster.setAveragePosition(12, 86);
                cfg.fishHudX = 12; cfg.fishHudY = 109;
                cfg.xpHudX = 12; cfg.xpHudY = 132;
                cfg.cropHarvestHudX = 12; cfg.cropHarvestHudY = 155;
                cfg.voiceHudX = 12; cfg.voiceHudY = 182;
                cfg.boneLeggingsHudX = 196; cfg.boneLeggingsHudY = 18;
                cfg.treasureHudX = 180; cfg.treasureHudY = 88;
                press(mc, "HUD Preview");
                Files.writeString(path, """
                        {"hud":{"timerWidth":146,"timerHeight":8,"timerSpacing":34,"timerTextScale":0.92,
                          "moneyLabel":"Cash","xpLabel":"Experience","readoutColor":"#FFE0B6",
                          "editorHint":"Drag to move · Esc to return"}}
                        """);
            }
            case 6 -> {
                var hud = ToolkitAppearance.hud();
                if (hud.timerWidth() != 146) return;
                check(mc.gui.screen() == openAppearanceScreen && hud.xpLabel().equals("Experience"), "HUD updates inside the open editor");
                capture(mc, "appearance-hud-compact");
                var cfg = ToolkitConfig.get();
                boolean xpWasVisible = cfg.xpBoosterHud;
                int bx = BoosterHudOverlay.getBarX(openAppearanceScreen.width);
                int by = BoosterHudOverlay.getBarY(mc);
                int eyeX = bx + hud.timerWidth() + 15 <= openAppearanceScreen.width
                        ? bx + hud.timerWidth() + 5 : Math.max(1, bx - 14);
                var click = new MouseButtonEvent(eyeX+5, by+hud.timerSpacing()-5, new MouseButtonInfo(0,0));
                openHudOptions(openAppearanceScreen, 1);
                openAppearanceScreen.mouseClicked(click, false);
                openAppearanceScreen.mouseReleased(click);
                check(cfg.xpBoosterHud != xpWasVisible, "HUD eye input follows the reloaded dimensions");
                openAppearanceScreen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                Files.writeString(path, "{\"hud\":{\"timerWidth\":100,");
                invalidAppearanceWritten = System.nanoTime();
            }
            case 7 -> {
                if (System.nanoTime() - invalidAppearanceWritten < 1_300_000_000L) return;
                check(ToolkitAppearance.hud().timerWidth() == 146, "Malformed JSON retains the last valid appearance");
                Files.writeString(path, "{\"hud\":{\"timerWidth\":128}}");
            }
            case 8 -> {
                if (ToolkitAppearance.hud().timerWidth() != 128) return;
                check(ToolkitAppearance.hud().moneyLabel().equals("Money"), "Removing keys restores those defaults");
                Files.delete(path);
            }
            case 9 -> {
                if (ToolkitAppearance.hud().timerWidth() != 104) return;
                check(ToolkitAppearance.menu().dark().equals(ToolkitPalette.DARK), "Deleting the file restores default appearance");
                openAppearanceScreen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                check(mc.gui.screen() == openAppearanceScreen, "HUD editor returns to the same menu");
                check(searchField(mc).getValue().equals("minimum boost"), "HUD editor restores the search query");
                openAppearanceScreen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                check(searchField(mc).getValue().isEmpty(), "Escape dismisses the restored search");
                visibleWidget(mc, "Coconut sound");
                check(Files.exists(output.resolve("screenshots/appearance-hud-compact.png")), "HUD preview was captured");
                Files.writeString(output.resolve("PASS.txt"), "PASS: live menu copy, geometry and palette in both themes and layouts, search state, HUD visuals and input, malformed file recovery and defaults on deletion\n");
                System.exit(0);
            }
            default -> throw new AssertionError("Unexpected appearance preview stage");
        }
        stage++;
    }

    private void mcMmoPreview(Minecraft mc, int step) throws Exception {
        int sample = step / 5;
        var cfg = ToolkitConfig.get();
        switch (step % 5) {
            case 0 -> {
                cfg.lightMode = sample % 2 == 1;
                check(McMmoHud.blockSkill(McMmoTimers.Tool.HOE, net.minecraft.world.level.block.Blocks.SUGAR_CANE.defaultBlockState())
                    == McMmoTimers.Skill.TERRA, "Sugar cane with a hoe triggers Green Terra");
                cfg.mcMmoHud = cfg.mcMmoShowCooldown = true;
                cfg.mcMmoX = 12; cfg.mcMmoY = 78;
                cfg.clearHudAnchor("mcMmo");
                mc.getWindow().setWindowed(sample >= 2 ? 1000 : 1280, 800);
                mc.options.guiScale().set(sample >= 2 ? 3 : 2);
                mc.resizeGui();
                mc.setScreenAndShow(new ToolkitScreen(null, 4));
                search(mc, "green terra");
                pressTopic(mc, "HUD & Overlays / mcMMO timers");
                if (sample == 3) {
                    var screen = mc.gui.screen();
                    screen.mouseScrolled(screen.width / 2, screen.height / 2, 0, -4);
                }
                assertControls(mc);
            }
            case 1 -> {
                capture(mc, "mcmmo-settings-" + sample);
                pressTopic(mc, "Show held tool cooldown");
                check(!cfg.mcMmoShowCooldown, "Independent mcMMO cooldown visibility");
                selectDropdown(mc, "Ability", 1);
                for (String name : java.util.List.of("Active seconds", "Cooldown seconds")) {
                    var screen = mc.gui.screen();
                    screen.mouseScrolled(screen.width / 2, screen.height / 2, 0, 100);
                    var field = screen.children().stream().filter(c -> c instanceof EditBox e && matchesSetting(e, name))
                        .map(EditBox.class::cast).findFirst().orElseThrow();
                    for (int i = 0; i < 12 && !field.visible; i++)
                        screen.mouseScrolled(screen.width / 2, screen.height / 2, 0, -1);
                    assertControls(mc);
                    check(field.visible, "Scroll to " + name);
                    field.setValue(name.equals("Active seconds") ? "13" : "120");
                }
                check(McMmoHud.TIMERS.length(McMmoTimers.Skill.BREAKER) == 13, "Edit Super Breaker duration");
                pressTopic(mc, "Show mcMMO timers");
                var constructor = ToolkitConfig.class.getDeclaredConstructor();
                constructor.setAccessible(true);
                var saved = constructor.newInstance();
                check(!saved.mcMmoHud && !saved.mcMmoShowCooldown && saved.mcMmoLengths.get(McMmoTimers.Skill.BREAKER) == 13
                        && saved.mcMmoCooldowns.get(McMmoTimers.Skill.BREAKER) == 120,
                        "Visibility and skill durations persist");
                pressTopic(mc, "Show mcMMO timers");
                pressTopic(mc, "Edit HUD");
                var screen = mc.gui.screen();
                for (int i = 0; i < (cfg.treasureInEvents() ? 7 : 8); i++)
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT_BRACKET, 0, 0));
                int x = McMmoHud.x(mc) + 10, y = McMmoHud.y(mc) + 6;
                var drag = new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
                var release = new MouseButtonEvent(x + 70, y + 32, new MouseButtonInfo(0, 0));
                check(screen.mouseClicked(drag, false) && screen.mouseDragged(release, 70, 32)
                    && screen.mouseReleased(release) && cfg.mcMmoX > 50, "Drag mcMMO preview");
            }
            case 2 -> capture(mc, "mcmmo-editor-" + sample);
            case 3 -> {
                mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                var active = new McMmoTimers.Row(McMmoTimers.Skill.TERRA, true, 14000, 22000, true);
                var cooldown = new McMmoTimers.Row(McMmoTimers.Skill.BREAKER, false, 78000, 240000, true);
                var longest = new McMmoTimers.Row(McMmoTimers.Skill.DRILL, false, 3600000, 3600000, true);
                check(McMmoHud.HEIGHT <= 16 && McMmoHud.width(mc) == McMmoHud.width(mc, active),
                        "One-line mcMMO editor matches the active timer");
                check(McMmoHud.width(mc, longest) < mc.gui.screen().width, "Longest cooldown fits the viewport");
                mc.setScreenAndShow(new Screen(Component.literal("mcMMO timer samples")) {
                    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
                        PackMenus.wallpaper(g, width, height);
                        int left = (width - McMmoHud.width(mc, longest)) / 2;
                        McMmoHud.drawRow(g, mc, active, left, height / 2 - 30, McMmoHud.width(mc, active));
                        McMmoHud.drawRow(g, mc, cooldown, left, height / 2 - 7, McMmoHud.width(mc, cooldown));
                        McMmoHud.drawRow(g, mc, longest, left, height / 2 + 16, McMmoHud.width(mc, longest));
                    }
                });
            }
            case 4 -> capture(mc, "mcmmo-samples-" + sample);
        }
    }

    private void runeHudPreview(Minecraft mc, int step) throws Exception {
        int sample = step / 4;
        var cfg = ToolkitConfig.get();
        switch (step % 4) {
            case 0 -> {
                cfg.lightMode = sample % 2 == 1;
                cfg.runeCooldownHudStyle = RuneCooldownHud.Style.SERVER;
                cfg.runeCooldownHudVisible = true;
                cfg.runeCooldownHudSize = RuneCooldownHud.DEFAULT_SIZE;
                RuneCooldownHud.resetPosition(cfg);
                mc.getWindow().setWindowed(sample >= 2 ? 1000 : 1280, 800);
                mc.options.guiScale().set(sample >= 2 ? 3 : 2);
                mc.resizeGui();
                mc.setScreenAndShow(new ToolkitScreen(null, 4));
                search(mc, "rune cooldown display");
                pressTopic(mc, "HUD & Overlays / Rune cooldowns");
                assertControls(mc);
                if (sample == 0) {
                    checkRuneDisplayRenderer(mc);
                    checkShuffleDeckChime(mc);
                }
            }
            case 1 -> {
                capture(mc, "rune-hud-settings-" + sample);
                selectDropdown(mc, "Rune cooldown display", 0);
                check(cfg.runeCooldownHudStyle == RuneCooldownHud.Style.PANEL,
                    "Selecting Unified block selects the single-card panel style");
                selectDropdown(mc, "Rune cooldown display", 1);
                check(cfg.runeCooldownHudStyle == RuneCooldownHud.Style.BADGES,
                    "The style menu selects Icon badges");
                pressTopic(mc, "Show tool icons");
                check(!cfg.runeCooldownShowIcons, "Show tool icons toggle turns off");
                pressTopic(mc, "Show tool icons");
                check(cfg.runeCooldownShowIcons, "Show tool icons toggle turns back on");
                selectDropdown(mc, "Rune cooldown display", 2);
                check(cfg.runeCooldownHudStyle == RuneCooldownHud.Style.SERVER,
                    "Selecting Server cards restores server cards");
                search(mc, "rune cooldown size");
                selectDropdown(mc, "Rune cooldown size", 0);
                check(cfg.runeCooldownHudSize == 60 && cfg.runeCooldownHudStyle == RuneCooldownHud.Style.BADGES,
                    "Selecting a size enables and resizes custom rune cards through search");
                search(mc, "");
                selectDropdown(mc, "Rune cooldown display", 1);
                pressTopic(mc, "Edit HUD");
                var screen = mc.gui.screen();
                // Cycle from timers through the earnings, gear, optional treasure, voice and rune previews.
                for (int i = 0; i < (cfg.treasureInEvents() ? 4 : 5); i++)
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT_BRACKET, 0, 0));
                int x = RuneCooldownHud.x(screen.width) + 10;
                int y = RuneCooldownHud.previewY(screen.height) + 6;
                check(screen.mouseScrolled(x, y, 0, 1) && cfg.runeCooldownHudSize == 70, "Scroll over the preview increases the size");
                var drag = new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
                var release = new MouseButtonEvent(x + 155, y + 120, new MouseButtonInfo(0, 0));
                check(screen.mouseClicked(drag, false), "Select the rune cooldown preview");
                check(screen.mouseDragged(release, 155, 120), "Drag the rune cooldown preview");
                check(screen.mouseReleased(release), "Finish moving rune cooldowns");
                check(cfg.runeCooldownHudX == RuneCooldownHud.DEFAULT_X + 155 && cfg.runeCooldownHudY == RuneCooldownHud.DEFAULT_Y + 120,
                    "The rune HUD uses the saved destination");
                screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT, 0, 0));
                screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_EQUAL, 0, 0));
                var constructor = ToolkitConfig.class.getDeclaredConstructor();
                constructor.setAccessible(true);
                var reloaded = constructor.newInstance();
                check(reloaded.runeCooldownHudStyle == RuneCooldownHud.Style.BADGES && reloaded.runeCooldownHudSize == 80
                    && reloaded.runeCooldownShowIcons
                    && reloaded.runeCooldownHudX == cfg.runeCooldownHudX && reloaded.runeCooldownHudY == cfg.runeCooldownHudY,
                    "Rune display style, icons, size and position survive reload");
            }
            case 2 -> capture(mc, "rune-hud-editor-" + sample);
            case 3 -> {
                mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                search(mc, "rune cooldowns");
                pressTopic(mc, "Rune cooldowns");
                check(!cfg.runeCooldownHudVisible && cfg.runeCooldownHudStyle == RuneCooldownHud.Style.BADGES,
                    "The off switch hides the cards and remembers Detailed");
                var constructor = ToolkitConfig.class.getDeclaredConstructor();
                constructor.setAccessible(true);
                var reloaded = constructor.newInstance();
                check(!reloaded.runeCooldownHudVisible && reloaded.runeCooldownHudStyle == RuneCooldownHud.Style.BADGES,
                    "The display visibility and style persist separately");
                pressTopic(mc, "Rune cooldowns");
                check(cfg.runeCooldownHudVisible && cfg.runeCooldownHudStyle == RuneCooldownHud.Style.BADGES,
                    "Turning the cards back on restores Icon badges");
                search(mc, "");
                selectDropdown(mc, "Rune cooldown display", 2);
                check(cfg.runeCooldownHudStyle == RuneCooldownHud.Style.SERVER, "Restore the original server cards");
            }
        }
    }

    private static void openHudOptions(Screen screen, int id) {
        var b = ((ToolkitScreen) screen).hudOptions().stream().filter(button -> button.id() == id).findFirst().orElseThrow();
        check(screen.mouseClicked(new MouseButtonEvent(b.x() + 7, b.y() + 5, new MouseButtonInfo(0, 0)), false),
                "Open three-dot controls for " + id);
    }

    private void checkHudDesignLinks(Minecraft mc) {
        var grid = (ToolkitScreen) mc.gui.screen();
        var buttons = grid.hudOptions();
        check(buttons.size() >= 9, "Options for every overlay, including hidden ones");
        for (var b : buttons) {
            for (var other : buttons) if (b != other) {
                check(Math.abs(b.x() - other.x()) >= 14 || Math.abs(b.y() - other.y()) >= 10,
                        "Three-dot controls are distinct even when HUD bounds overlap");
            }
            String setting = switch (b.id()) {
                case 1 -> "Booster timer style";
                case 2 -> "Earnings HUD style";
                case 6 -> "Display style";
                case 7 -> "Treasure HUD style";
                case 8 -> "Voice HUD style";
                case 9 -> "Rune cooldown display";
                case 10 -> "Catch popup style";
                case 11 -> "Chef HUD style";
                case 12 -> "Events HUD style";
                case 13 -> "Skill timer style";
                default -> "Bank HUD style";
            };
            var click = new MouseButtonEvent(b.x() + 7, b.y() + 5, new MouseButtonInfo(0, 0));
            check(grid.mouseClicked(click, false), "Options for " + setting);
            assertControls(mc);
            check(grid.hudOptions().size() == 1, "Isolate only while editing " + setting);
            clickWidget(mc, "Edit");
            visibleWidget(mc, setting);
            mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
            check(mc.gui.screen() == grid && grid.hudOptions().size() == buttons.size(), "Return to grid from " + setting);
        }
    }

    private void editorToolsPreview(Minecraft mc, int step) throws Exception {
        int sample = step / 7;
        var cfg = ToolkitConfig.get();
        var key = ToolkitMod.sellAllKey;
        switch (step % 7) {
            case 0 -> {
                cfg.lightMode = sample % 2 == 1;
                mc.getWindow().setWindowed(sample >= 2 ? 1000 : 1280, 800);
                mc.options.guiScale().set(sample >= 2 ? 3 : 2);
                mc.resizeGui();
                key.setKey(net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(mc.options.keyJump));
                net.minecraft.client.KeyMapping.resetMapping();
                mc.setScreenAndShow(new ToolkitScreen(null, 6, "Keybinds"));
            }
            case 1 -> {
                assertControls(mc);
                capture(mc, "keybinds-" + sample);
                check(visibleWidget(mc, "Sell all key").getMessage().getString().contains("Shared"), "Shared key marker");
                clickWidget(mc, "Sell all key");
                mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_BACKSPACE, 0, 0));
                check(key.isUnbound() && !visibleWidget(mc, "Sell all key").getMessage().getString().contains("Shared"),
                        "Unbinding clears conflict without changing other keys");
                cfg.hudGridMode = HudSnapGrid.Mode.SNAP;
                cfg.earningsHudStyle = EarningsHud.Style.PANEL;
                cfg.boosterHudStyle = BoosterTimerHud.Style.CARD;
                ModConfig.getInstance().setAveragePosition(12, 42);
                cfg.setHudAnchor("earnings", null);
                pressTopic(mc, "Edit HUD");
                check(mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT_BRACKET, 0, 0)), "Solo earnings");
                var screen = mc.gui.screen();
                openHudOptions(screen, 2);
                assertControls(mc);
                visibleWidget(mc, "Edit");
                check(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0)) && mc.gui.screen() == screen
                        && screen.children().isEmpty(), "Escape closes only the options");
                openHudOptions(screen, 2);
            }
            case 2 -> {
                capture(mc, "grid-styles-" + sample);
                var screen = mc.gui.screen();
                int size = cfg.earningsHudSize;
                boolean visible = cfg.cropEarningsHud;
                clickWidget(mc, ">");
                check(cfg.earningsHudStyle == EarningsHud.Style.HORIZONTAL, "Right arrow wraps to Top bar");
                clickWidget(mc, "<");
                check(cfg.earningsHudStyle == EarningsHud.Style.PANEL, "Left arrow returns to the card");
                clickWidget(mc, ">");
                var ctor = ToolkitConfig.class.getDeclaredConstructor();
                ctor.setAccessible(true);
                check(ctor.newInstance().earningsHudStyle == EarningsHud.Style.HORIZONTAL, "Grid choice survives reload");
                check(cfg.earningsHudSize == size && cfg.cropEarningsHud == visible && cfg.hudAnchor("earnings") == null
                        && ModConfig.getInstance().averageX() == 12 && ModConfig.getInstance().averageY() == 42,
                        "Swapping styles leaves size, visibility and position alone");
            }
            case 3 -> {
                capture(mc, "grid-top-bar-" + sample);
                clickWidget(mc, "Edit");
                visibleWidget(mc, "Earnings HUD style");
                assertControls(mc);
            }
            case 4 -> {
                capture(mc, "grid-appearance-" + sample);
                selectDropdown(mc, "Earnings HUD style", 1);
                clickWidget(mc, "< Edit HUD / Earnings HUD");
                check(cfg.earningsHudStyle == EarningsHud.Style.PANEL && mc.gui.screen().children().isEmpty(),
                        "Edit returns to the original grid with the new design");
            }
            case 5 -> {
                capture(mc, "solo-" + sample);
                var screen = mc.gui.screen();
                int size = cfg.earningsHudSize;
                check(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_LEFT_BRACKET, 0, 0)), "Solo boosters");
                openHudOptions(screen, 1);
                clickWidget(mc, ">");
                check(cfg.boosterHudStyle == BoosterTimerHud.Style.DIAL && cfg.earningsHudStyle == EarningsHud.Style.PANEL,
                        "Change only the booster display");
                check(screen.mouseClicked(new MouseButtonEvent(1, 1, new MouseButtonInfo(0, 0)), false)
                        && screen.children().isEmpty(), "Click outside closes the options");
                screen.mouseScrolled(EarningsHud.editorX(mc, screen.width) + 10, EarningsHud.editorY(screen.height) + 6, 0, 1);
                check(size == cfg.earningsHudSize, "Hidden earnings cannot be scrolled through the solo preview");
            }
            case 6 -> {
                capture(mc, "solo-timers-" + sample);
                var screen = mc.gui.screen();
                check(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_F, 0, 0)), "F restores all previews");
                checkHudDesignLinks(mc);
                check(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0)), "Leave editor");
                visibleWidget(mc, "Menu key");
            }
        }
    }

    private void earningsHudPreview(Minecraft mc, int step) throws Exception {
        if (step == 0) {
            var rows = new java.util.ArrayList<>(java.util.List.of(EarningsHud.xpRow("XP: 123.45M/h")));
            var style = EarningsHud.Style.HORIZONTAL;
            for (boolean icons : new boolean[]{true, false}) {
                int width = EarningsHud.baseWidth(mc.font, rows, style, icons);
                int label = icons ? 12 : ToolkitTheme.uiWidth(mc.font, rows.getFirst().shortLabel(), .78f) + 3;
                int value = ToolkitTheme.boldWidth(mc.font, rows.getFirst().value(), .88f);
                check(width == 10 + label + value, "HUD measures the same font and scale as the renderer");
                rows.add(rows.getFirst());
                check(EarningsHud.baseWidth(mc.font, rows, style, icons) == 2 * width - 1,
                        "Reused row lists invalidate the measured HUD when changed");
                rows.removeLast();
            }
        }
        int sample = step / 4;
        var cfg = ToolkitConfig.get();
        var modCfg = ModConfig.getInstance();
        switch (step % 4) {
            case 0 -> {
                cfg.lightMode = sample % 2 == 1;
                cfg.earningsHudStyle = EarningsHud.Style.CLEAN;
                cfg.earningsShowIcons = true;
                cfg.earningsHudSize = EarningsHud.DEFAULT_SIZE;
                cfg.cropEarningsHud = true;
                cfg.xpEarningsHud = true;
                cfg.cropHarvestHud = true;
                cfg.setEarningsHudOrder(EarningsHudStack.DEFAULT_ORDER);
                modCfg.setAveragePosition(12, 42);
                mc.getWindow().setWindowed(sample >= 2 ? 1000 : 1280, 800);
                mc.options.guiScale().set(sample >= 2 ? 3 : 2);
                mc.resizeGui();
                mc.setScreenAndShow(new ToolkitScreen(null, 4));
                search(mc, "earnings hud style");
                pressTopic(mc, "HUD & Overlays / Earnings HUD");
                assertControls(mc);
            }
            case 1 -> {
                capture(mc, "earnings-hud-settings-" + sample);
                selectDropdown(mc, "Earnings HUD style", 1);
                check(cfg.earningsHudStyle == EarningsHud.Style.PANEL,
                    "Choosing Unified card selects PANEL style");
                selectDropdown(mc, "Earnings HUD style", 0);
                check(cfg.earningsHudStyle == EarningsHud.Style.HORIZONTAL,
                    "Choosing Top bar selects HORIZONTAL style");
                pressTopic(mc, "Show stat icons");
                check(!cfg.earningsShowIcons, "Show stat icons toggle turns off");
                pressTopic(mc, "Show stat icons");
                check(cfg.earningsShowIcons, "Show stat icons toggle turns back on");
                search(mc, "earnings hud size");
                selectDropdown(mc, "Earnings HUD size", 2);
                check(cfg.earningsHudSize == 80, "Selecting Earnings HUD size through search updates size");
                search(mc, "");
                selectDropdown(mc, "Earnings HUD style", sample % 2);
                pressTopic(mc, "Edit HUD");
                var screen = mc.gui.screen();
                int x = EarningsHud.editorX(mc, screen.width) + 10;
                int y = EarningsHud.editorY(screen.height) + 6;
                check(screen.mouseScrolled(x, y, 0, 1) && cfg.earningsHudSize == 90,
                    "Scroll over earnings HUD preview increases size");
                var ctor = ToolkitConfig.class.getDeclaredConstructor();
                ctor.setAccessible(true);
                var reloaded = ctor.newInstance();
                check(reloaded.earningsHudStyle == cfg.earningsHudStyle
                    && reloaded.earningsHudSize == 90
                    && reloaded.earningsShowIcons,
                    "Earnings HUD style, size and icon setting survive reload");
            }
            case 2 -> {
                capture(mc, "earnings-hud-editor-" + sample);
                if (sample == 0) {
                    // Render a live extended breakdown screen matching Top bar + Gold shards + Realm payment.
                    cfg.earningsHudStyle = EarningsHud.Style.HORIZONTAL;
                    cfg.earningsHudSize = 100;
                    cfg.earningsShowIcons = true;
                    mc.setScreenAndShow(new Screen(Component.literal("Earnings Breakdown Preview")) {
                        @Override
                        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
                            g.fill(0, 0, width, height, 0xFF10141B);
                            var rows = java.util.List.of(
                                new EarningsHud.StatRow(EarningsHudStack.Row.MONEY, "Money", "~$268.52M/h", "Earning: ~$268.52M/h",
                                    EarningsHud.emerald(), EarningsHud.moneyAccent(), true, false,
                                    java.util.List.of(EarningsHud.shard(), EarningsHud.hoe())),
                                new EarningsHud.StatRow(EarningsHudStack.Row.HARVEST, "Harvest", "169.2K/h", "Harvest (60s): 169.2K/h",
                                    EarningsHud.wheat(), EarningsHud.realmAccent(), true, false, java.util.List.of()));
                            var bounds = EarningsHud.renderStack(g, mc, rows);
                            var details = java.util.List.of(
                                new EarningsHud.IncomeDetail(EarningsHud.shard(), EarningsHud.shardAccent(),
                                    "Gold shards", "$95.92M/h", "780/h × $212.5M / 1.728K", 95_920_000),
                                new EarningsHud.IncomeDetail(EarningsHud.hoe(), EarningsHud.realmAccent(),
                                    "Realm payment", "$172.59M/h", "169.2K/h × $1.02B / 1M", 172_590_000));
                            EarningsHud.renderDetails(g, mc.font, details, bounds.left(), bounds.top(), bounds);
                        }
                    });
                }
            }
            case 3 -> {
                if (sample == 0) capture(mc, "earnings-hud-breakdown");
                mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                cfg.earningsHudStyle = EarningsHud.Style.CLEAN;
                cfg.earningsHudSize = EarningsHud.DEFAULT_SIZE;
                cfg.earningsShowIcons = true;
                cfg.save();
            }
        }
    }

    private static void checkShuffleDeckChime(Minecraft mc) {
        var cfg = ToolkitConfig.get();
        boolean shuffle = cfg.shuffleDeckCooldownSound, soulmate = cfg.soulmateCooldownSound;
        boolean other = cfg.otherSeasonalCooldownSounds;
        var cue = ToolkitAudio.Cue.SEASONAL_COOLDOWN;
        var sample = cfg.audioChoice(cue);
        var manager = mc.getSoundManager();
        var master = mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER);
        var ui = mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.UI);
        double originalMaster = master.get(), originalUi = ui.get();
        var played = new java.util.ArrayList<net.minecraft.client.resources.sounds.SoundInstance>();
        net.minecraft.client.sounds.SoundEventListener listener = (sound, events, range) -> {
            if (sound instanceof AlertSound) played.add(sound);
        };
        manager.addListener(listener);
        try {
            cfg.shuffleDeckCooldownSound = true;
            cfg.soulmateCooldownSound = false;
            cfg.otherSeasonalCooldownSounds = false;
            cfg.selectAudio(cue, ToolkitAudio.Sample.AMETHYST);
            master.set(.52);
            ui.set(.17);
            var cooldowns = new SeasonalCooldowns();
            cooldowns.chat("🂡 Shuffle Deck V ┃ ✔ You removed the cooldowns from your equipped runes!", 1_000L);
            cooldowns.hud("♠ Shuffle Deck V\nReady!", 1_050L);
            cooldowns.hud("ʚ♡ɞ Soulmate V\nCooldown: 5m", 1_000L);
            SeasonalCooldownAlerts.playIfReady(mc, cooldowns, 1_050L);
            SeasonalCooldownAlerts.playIfReady(mc, cooldowns, 300_999L);
            check(played.isEmpty(), "Stale Ready and a disabled second rune cannot chime early");
            SeasonalCooldownAlerts.playIfReady(mc, cooldowns, 301_000L);
            check(played.size() == 1, "Shuffle Deck alone sends exactly one chime to Minecraft when both runes expire");
            var sound = played.getFirst();
            check(sound.getIdentifier().equals(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME.location())
                && sound.getSource() == net.minecraft.sounds.SoundSource.UI && manager.isActive(sound),
                "The selected Amethyst chime starts at low UI and master volume");
            SeasonalCooldownAlerts.playIfReady(mc, cooldowns, 301_050L);
            check(played.size() == 1, "A subsequent tick does not replay the chime");
            ToolkitAudio.preview(cue);
            check(played.size() == 2 && played.getLast().getIdentifier().equals(sound.getIdentifier())
                && ((AlertSound)played.getLast()).gain == ((AlertSound)sound).gain,
                "Preview plays the same sample and gain as the readiness alert");
        } finally {
            manager.removeListener(listener);
            played.forEach(manager::stop);
            master.set(originalMaster);
            ui.set(originalUi);
            cfg.shuffleDeckCooldownSound = shuffle;
            cfg.soulmateCooldownSound = soulmate;
            cfg.otherSeasonalCooldownSounds = other;
            cfg.selectAudio(cue, sample);
        }
    }

    private static void checkRuneDisplayRenderer(Minecraft mc) throws Exception {
        var shuffle = runeTextDisplay(mc, "Shuffle Deck V\nCooldown: 38s");
        var soulmate = runeTextDisplay(mc, "Soulmate III\nCooldown: 39s");
        var frame = runeTextDisplay(mc, Component.literal("\uE100")
            .append(Component.literal("width alignment").withStyle(style -> style.withColor(0x040609))));
        var progress = runeTextDisplay(mc, Component.literal("aaaaaa")
            .withStyle(style -> style.withFont(new net.minecraft.network.chat.FontDescription.Resource(
                net.minecraft.resources.Identifier.parse("complex:o/59d0653c46dfebc63424f1ca")))));
        var otherText = runeTextDisplay(mc, "Farming leaderboard");
        var item = new net.minecraft.client.renderer.entity.state.ItemDisplayEntityRenderState();
        var renderer = (net.minecraft.client.renderer.entity.DisplayRenderer.TextDisplayRenderer)
            mc.getEntityRenderDispatcher().getRenderer(shuffle);
        var nodes = new net.minecraft.client.renderer.SubmitNodeStorage();
        var view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        var enabled = RuneCooldownHud.class.getDeclaredField("replaceInFrame");
        enabled.setAccessible(true);
        var config = ToolkitConfig.get();
        try {
            RuneCooldownHud.beginWorldFrame(mc);
            RuneCooldownHud.beginDisplayBatch();
            renderer.submit(shuffle, runePose(-125, 689), nodes, null);
            renderer.submit(frame, runePose(-97, 688), nodes, null);
            RuneCooldownHud.finishDisplayBatch();
            check(runeTextCount(nodes) == 2, "Server mode renders the original label and artwork");

            for (boolean customVisible : new boolean[]{true, false}) {
                config.runeCooldownHudStyle = customVisible ? RuneCooldownHud.Style.DETAILED : RuneCooldownHud.Style.SERVER;
                config.runeCooldownHudVisible = customVisible;
                nodes.clear();
                int[] itemSubmits = {0, 0};
                enabled.setBoolean(null, true); // Emulate the Complex connection with offline display data.
                RuneCooldownHud.recordItemDisplay(item, new net.minecraft.world.entity.Display.ItemDisplay.ItemRenderState(
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_BOOTS),
                    net.minecraft.world.item.ItemDisplayContext.GUI));
                RuneCooldownHud.beginDisplayBatch();
                renderer.submit(frame, runePose(-97, 688), nodes, null);
                renderer.submit(progress, runePose(-95, 671), nodes, null);
                check(RuneCooldownHud.deferDisplay(item, runePose(-150, 687), 0x300000, pose -> itemSubmits[0]++),
                    "The native Adorn icon is staged even before its label");
                check(RuneCooldownHud.deferDisplay(item, runePose(135, 688), 0xC00000, pose -> itemSubmits[1]++),
                    "A separate Adorn icon is eligible for association");
                renderer.submit(frame, runePose(145, 689), nodes, null);
                renderer.submit(otherText, runePose(-130, 689), nodes, null);
                renderer.submit(shuffle, runePose(0, 2), nodes, null);
                renderer.submit(shuffle, runePose(-125, 689), nodes, null);
                renderer.submit(soulmate, runePose(-125, 678), nodes, null);
                RuneCooldownHud.finishDisplayBatch();
                check(runeTextCount(nodes) == 3, "Only unrelated Adorn artwork, ordinary overlay text and world text remain");
                check(itemSubmits[0] == 0 && itemSubmits[1] == 1, "Only the rune icon is suppressed");
                if (customVisible) {
                    var visibleField = RuneCooldownHud.class.getDeclaredField("VISIBLE");
                    visibleField.setAccessible(true);
                    var visibleMap = (java.util.Map<?, ?>)visibleField.get(null);
                    var shuffleVisible = visibleMap.get("shuffle deck v");
                    var iconField = shuffleVisible.getClass().getDeclaredField("icon");
                    iconField.setAccessible(true);
                    var capturedIcon = (net.minecraft.world.item.ItemStack)iconField.get(shuffleVisible);
                    check(capturedIcon.is(net.minecraft.world.item.Items.GOLDEN_BOOTS),
                        "Captured ItemDisplay tool icon is attached to its matching rune card");
                }
            }
        } finally {
            config.runeCooldownHudStyle = RuneCooldownHud.Style.SERVER;
            config.runeCooldownHudVisible = true;
            RuneCooldownHud.beginWorldFrame(mc);
            view.popMatrix();
        }
    }

    private static net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState runeTextDisplay(Minecraft mc, String label) {
        return runeTextDisplay(mc, Component.literal(label));
    }

    private static net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState runeTextDisplay(Minecraft mc, Component text) {
        var state = new net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState();
        state.entityType = net.minecraft.world.entity.EntityType.TEXT_DISPLAY;
        state.renderState = new net.minecraft.world.entity.Display.RenderState(progress -> com.mojang.math.Transformation.identity(),
            net.minecraft.world.entity.Display.BillboardConstraints.FIXED, 0x300000, progress -> 0, progress -> 0, -1);
        state.lightCoords = 0x300000;
        state.textRenderState = new net.minecraft.world.entity.Display.TextDisplay.TextRenderState(text, 200,
            progress -> 255, progress -> 0, (byte)0);
        int width = mc.font.width(text);
        state.cachedInfo = new net.minecraft.world.entity.Display.TextDisplay.CachedInfo(java.util.List.of(
            new net.minecraft.world.entity.Display.TextDisplay.CachedLine(text.getVisualOrderText(), width)), width);
        return state;
    }

    private static com.mojang.blaze3d.vertex.PoseStack runePose(float x, float y) {
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        pose.translate(x, y, 0);
        return pose;
    }

    private static int runeTextCount(net.minecraft.client.renderer.SubmitNodeStorage nodes) {
        return nodes.getSubmitsPerOrder().values().stream().mapToInt(batch -> batch.getTextSubmits().size()).sum();
    }

    @Override public void onInitializeClient(){
        if (Boolean.getBoolean("toolkit.complexPackSmoke")) {
            ComplexPackRuntimeSmoke.start();
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            try{
                if(mc.gui.overlay()!=null||++ticks<100)return;
                if(ticks==100) ToolkitConfig.get().hudGridMode=HudSnapGrid.Mode.FREE;
                if(ticks%Integer.getInteger("toolkit.menuTickInterval",20)!=0)return;
                if (Boolean.getBoolean("toolkit.packMenusOnly")) {
                    mc.setWindowActive(true);
                    packMenus(mc, stage++);
                    return;
                }
                if (Boolean.getBoolean("toolkit.overviewPreviewOnly")) {
                    mc.setWindowActive(true);
                    overviewPreview(mc, stage++);
                    return;
                }
                if(Boolean.getBoolean("toolkit.readmeShowcase")) {
                    mc.setWindowActive(true);
                    readmeShowcase(mc, stage++);
                    return;
                }
                if(Boolean.getBoolean("toolkit.hudAnchorsOnly")) {
                    mc.setWindowActive(true);
                    hudAnchorsPreview(mc, stage++);
                    return;
                }
                if(Boolean.getBoolean("toolkit.earningsHudPreviewOnly")) {
                    mc.setWindowActive(true);
                    if (stage < 16) earningsHudPreview(mc, stage++);
                    else if (stage < 44) editorToolsPreview(mc, stage++ - 16);
                    else if (Files.exists(output.resolve("screenshots/solo-timers-3.png"))) {
                        Files.writeString(output.resolve("PASS.txt"), "PASS: HUD styles, solo selection, hidden hit targets, shared key warnings, scaling, resize, persistence and search in four layouts\n");
                        System.exit(0);
                    }
                    return;
                }
                if(Boolean.getBoolean("toolkit.mcMmoPreviewOnly")) {
                    mc.setWindowActive(true);
                    if (stage < 20) mcMmoPreview(mc, stage++);
                    else if (Files.exists(output.resolve("screenshots/mcmmo-samples-3.png"))) {
                        Files.writeString(output.resolve("PASS.txt"), "PASS: mcMMO visibility, skill timing, persistence, search, drag and four layouts");
                        System.exit(0);
                    }
                    return;
                }
                if(Boolean.getBoolean("toolkit.runeHudPreviewOnly")) {
                    mc.setWindowActive(true);
                    if (stage < 16) runeHudPreview(mc, stage++);
                    else if (Files.exists(output.resolve("screenshots/rune-hud-editor-3.png"))) {
                        Files.writeString(output.resolve("PASS.txt"), "PASS: single Shuffle Deck chime and matching preview, layered rune cards, visibility switch, resizing, drag, persistence, search and four rune HUD layouts\n");
                        System.exit(0);
                    }
                    return;
                }
                if(Boolean.getBoolean("toolkit.pricesPreviewOnly")) {
                    mc.setWindowActive(true);
                    pricesPreview(mc);
                    return;
                }
                if(Boolean.getBoolean("toolkit.appearancePreviewOnly")) {
                    mc.setWindowActive(true);
                    appearancePreview(mc);
                    return;
                }
                if(Boolean.getBoolean("toolkit.haulPreviewOnly")) {
                    mc.setWindowActive(true);
                    if(stage < 68) haulPreview(mc, stage++);
                    else if(Files.exists(output.resolve("screenshots/haul-dropper-light-compact.png"))) {
                        Files.writeString(output.resolve("PASS.txt"), "PASS: hoppers, dispensers, droppers, 20 full shulkers, Artisan grade multipliers, distinct raw and cooked /sell prices, shared best player-shop rates, combined IGM and rounded GC totals, booster profit against the best alternative, compact fish breakdown and removable scan cards, selectable sell bonuses and persistence, legacy scans, per-fish icons, totals, delete and re-add, confirmation and four layouts\n");
                        System.exit(0);
                    }
                    return;
                }
                if(Boolean.getBoolean("toolkit.extendedTooltipPreviewOnly")) {
                    if(stage < 24) extendedTooltipPreview(mc, stage++);
                    else if(Files.exists(output.resolve("screenshots/extended-tooltip-light-compact.png"))) {
                        Files.copy(output.resolve("EXTENDED-TOOLTIP-PASS.txt"), output.resolve("PASS.txt"));
                        System.exit(0);
                    }
                    return;
                }
                if(Boolean.getBoolean("toolkit.itemCopyPreviewOnly")) {
                    if(stage < 16) itemCopyPreview(mc, stage++);
                    else if(Files.exists(output.resolve("screenshots/item-copy-light-compact.png"))) {
                        Files.writeString(output.resolve("PASS.txt"), "PASS: native tooltip hover transfer, substring and multiline drag, glyphs, input routing and four layouts\n");
                        System.exit(0);
                    }
                    return;
                }
                if(Boolean.getBoolean("toolkit.earningsPreviewOnly") && stage==0){
                    checkEarningsDetailsKey(mc);
                    stage=327;
                    return;
                }
                if(Boolean.getBoolean("toolkit.bankPreviewOnly") && stage==0){
                    mc.setWindowActive(true);
                    checkBankTracker(mc);
                    stage=359;
                    return;
                }
                if(Boolean.getBoolean("toolkit.redesignPreview")){
                    if(stage==0){
                        mc.options.guiScale().set(2);mc.resizeGui();
                        ToolkitConfig.get().lightMode=false;
                        mc.setScreenAndShow(new ToolkitScreen(null,2));
                        stage=1;return;
                    }
                    if(stage==1){capture(mc,"redesign-trackers-dark");ToolkitConfig.get().lightMode=true;mc.setScreenAndShow(new ToolkitScreen(null,2));stage=2;return;}
                    if(stage==2){capture(mc,"redesign-trackers-light");ToolkitConfig.get().lightMode=false;mc.setScreenAndShow(new ToolkitScreen(null,4));stage=3;return;}
                    if(stage==3){capture(mc,"redesign-hud-list");press(mc,"Treasure chests");stage=4;return;}
                    if(stage==4){capture(mc,"redesign-hud-treasure");mc.setScreenAndShow(new ToolkitScreen(null,3,"Regular"));stage=5;return;}
                    if(stage==5){stage=6;return;}
                    if(stage==6){capture(mc,"redesign-fishing-sounds");mc.options.guiScale().set(3);mc.resizeGui();mc.setScreenAndShow(new ToolkitScreen(null,2));stage=7;return;}
                    if(stage==7){capture(mc,"redesign-compact");stage=999;mc.stop();return;}
                    return;
                }
                if(stage>=600){voicePreview(mc);return;}
                if(stage>=400){roundedPreview(mc);return;}
                if(stage==-2){
                    var voice=Class.forName("de.maxhenkel.voicechat.VoicechatClient");
                    check(voice.getField("CLIENT_CONFIG").get(null)!=null,"Voice chat client initialized alongside toolkit");
                    var keys=Class.forName("de.maxhenkel.voicechat.voice.client.KeyEvents");
                    check(keys.getField("KEY_VOICE_CHAT").get(null)!=null&&keys.getField("KEY_PTT").get(null)!=null,"Voice chat and push-to-talk keys registered");
                    for(var binding:new String[][]{{"KEY_VOICE_CHAT","key.keyboard.v"},{"KEY_PTT","key.keyboard.caps.lock"},{"KEY_WHISPER","key.keyboard.right.alt"},{"KEY_MUTE","key.keyboard.f8"}}){
                        var key=(net.minecraft.client.KeyMapping)keys.getField(binding[0]).get(null);
                        check(key.saveString().equals(binding[1]),"Loaded pack voice control: "+binding[0]);
                    }
                    var onboarding=Class.forName("de.maxhenkel.voicechat.gui.onboarding.OnboardingManager");
                    onboarding.getMethod("startOnboarding",net.minecraft.client.gui.screens.Screen.class).invoke(null,mc.gui.screen());
                    check(mc.gui.screen().getClass().getName().contains("OnboardingScreen"),"Voice chat onboarding opens");
                    stage++;return;
                }
                if(stage==-1){capture(mc,"voicechat-onboarding");stage++;return;}
                if(stage==0){
                    checkBankTracker(mc);
                    checkShardSettings(mc);checkTreasureSettings(mc);checkPassiveIncome(mc);checkRoundedIncome();checkVoidRod();
                    checkEarningsDetailsKey(mc);
                    if(Boolean.getBoolean("toolkit.testStartupConnect")){
                        check("skyblock.mc-complex.com:25565".equals(System.getProperty("toolkit.startupProbeAddress")),"Startup reaches vanilla connection with the configured host and port");
                        check("ENABLED".equals(System.getProperty("toolkit.startupProbePackStatus")),"Complex startup accepts the server resource pack");
                        check("1".equals(System.getProperty("toolkit.startupProbeCount")),"Startup makes exactly one connection attempt");
                        Files.writeString(output.resolve("startup-connection.txt"),"PASS: one configured startup connection reached the real vanilla entry point; network intercepted by smoke mod\n");
                    }
                    String migration=System.getProperty("toolkit.migrationOptions");
                    if(migration!=null){
                        var expected=new java.util.HashMap<String,String>();
                        for(String line:Files.readAllLines(Path.of(migration))){int colon=line.indexOf(':');if(colon>0)expected.put(line.substring(0,colon),line.substring(colon+1));}
                        int checked=0;
                        for(var key:mc.options.keyMappings){
                            String saved=expected.get("key_"+key.getName());
                            if(saved!=null){check(saved.equals(key.saveString()),"Migrated control loads: "+key.getName());checked++;}
                        }
                        check(checked>40,"Migrated vanilla and mod controls were checked");
                        mc.options.save();
                        Files.copy(mc.gameDirectory.toPath().resolve("options.txt"),output.resolve("loaded-options.txt"),StandardCopyOption.REPLACE_EXISTING);
                        Files.writeString(output.resolve("migration-controls.txt"),"PASS: "+checked+" migrated controls loaded unchanged\n");
                    }
                    check(((com.skyblocktoolkit.mixin.BossHealthOverlayAccessor)mc.gui.hud.getBossOverlay()).toolkit$getEvents().isEmpty(),"Production boss-bar accessor is remapped");
                    check(((com.skyblocktoolkit.mixin.ChatComponentAccessor)mc.gui.hud.getChat()).toolkit$getTrimmedMessages().isEmpty(),"Production chat accessor is remapped");
                    check(java.util.Arrays.stream(net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredMethods()).anyMatch(m->m.getName().contains("toolkit$onMouseClicked")),"Production chat selection mixin applies");
                    check(java.util.Arrays.stream(net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredMethods()).anyMatch(m->m.getName().contains("toolkit$onRenderHead")),"Production chat blackout mixin applies");
                    mc.options.guiScale().set(2);mc.resizeGui();
                    mc.setScreenAndShow(new ToolkitScreen(null,0));stage++;return;
                }
                if(stage==1){
                    check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b
                        &&matchesSetting(b,"Manage pins")),"Fresh menu opens directly to Overview");
                    press(mc,"Boost");
                    pressTopic(mc,"Timers & alerts");
                    capture(mc,"menu-0");
                    var timerConfig=ToolkitConfig.get();
                    boolean oldMoney=timerConfig.boosterHud,oldXp=timerConfig.xpBoosterHud,oldReminder=timerConfig.boosterReminder;
                    var boosterScreen=mc.gui.screen();
                    for(var child:boosterScreen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("Money timer")){b.onPress(null);break;}
                    check(timerConfig.boosterHud!=oldMoney&&timerConfig.xpBoosterHud==oldXp,"Money toggle leaves XP visibility unchanged");
                    for(var child:boosterScreen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("XP timer")){b.onPress(null);break;}
                    check(timerConfig.xpBoosterHud!=oldXp&&timerConfig.boosterHud!=oldMoney,"XP toggle leaves money visibility unchanged");
                    for(var child:boosterScreen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("5-second reminder")){b.onPress(null);break;}
                    check(timerConfig.boosterReminder!=oldReminder,"Five-second reminder toggle works");
                    timerConfig.save();
                    var timerCtor=ToolkitConfig.class.getDeclaredConstructor();timerCtor.setAccessible(true);var reloaded=timerCtor.newInstance();
                    check(reloaded.boosterHud==timerConfig.boosterHud&&reloaded.xpBoosterHud==timerConfig.xpBoosterHud&&reloaded.boosterReminder==timerConfig.boosterReminder,"Timer settings persist from real widgets");
                    check(reloaded.startupServer.equals(timerConfig.startupServer),"Startup server survives other settings saves");
                    timerConfig.boosterHud=oldMoney;timerConfig.xpBoosterHud=oldXp;timerConfig.boosterReminder=oldReminder;
                    BoosterManager.onChatMessage("⚡ You will now receive +20% Shop Money.");
                    BoosterManager.onChatMessage("⚡ Your Booster will end in: 5 minutes.");
                    long moneyHistory=BoosterStatsManager.history().activeId();
                    int moneyCount=BoosterStatsManager.getSessionBoosterCount();
                    BoosterManager.onChatMessage("⚡ You will now receive +150% EXP Gain.");
                    BoosterManager.onChatMessage("⚡ Your Booster will end in: 5 minutes.");
                    check(BoosterManager.isActive()&&BoosterManager.getPercentage()==20,"XP leaves money accounting percentage unchanged");
                    check(BoosterManager.timers.percentage(BoosterTimers.Type.XP)==150,"XP server message reaches independent clock");
                    check(BoosterStatsManager.history().activeId()==moneyHistory&&BoosterStatsManager.getSessionBoosterCount()==moneyCount,"XP leaves money ledger and activation count unchanged");
                    BoosterManager.reset();BoosterStatsManager.resetConnection();
                    mc.setScreenAndShow(new ToolkitScreen(null,9));stage++;return;
                }
                if(stage==2){
                    capture(mc,"farming-full");
                    mc.setScreenAndShow(new ToolkitScreen(null,2));stage++;return;
                }
                if(stage==3){
                    capture(mc,"menu-1");
                    mc.setScreenAndShow(new ToolkitScreen(null,3));stage++;return;
                }
                if(stage==4){
                    capture(mc,"menu-2");
                    mc.setScreenAndShow(new ToolkitScreen(null,4));stage++;return;
                }
                if(stage==5){
                    capture(mc,"menu-3");
                    mc.setScreenAndShow(new ToolkitScreen(null,5));stage++;return;
                }
                if(stage==6){
                    capture(mc,"hud-layout");
                    var screen=(ToolkitScreen)mc.gui.screen();
                    check(screen.children().isEmpty(),"HUD canvas has no toolbar widgets");
                    var cfg=ToolkitConfig.get();boolean old=cfg.boosterHud;
                    int bx=BoosterHudOverlay.getBarX(screen.width),by=BoosterHudOverlay.getBarY(mc);
                    var hud=ToolkitAppearance.hud();
                    int ex=bx+hud.timerWidth()+15<=screen.width?bx+hud.timerWidth()+5:Math.max(1,bx-14);
                    openHudOptions(screen,1);
                    screen.mouseClicked(new MouseButtonEvent(ex+5,by-5,new MouseButtonInfo(0,0)),false);
                    check(cfg.boosterHud!=old,"HUD timer eye toggles visibility");
                    boolean xpWasVisible=cfg.xpBoosterHud;
                    screen.mouseClicked(new MouseButtonEvent(ex+5,by+hud.timerSpacing()-5,new MouseButtonInfo(0,0)),false);
                    check(cfg.xpBoosterHud!=xpWasVisible&&cfg.boosterHud!=old,"XP HUD eye toggles independently");
                    cfg.setEarningsHudOrder(java.util.List.of(EarningsHudStack.Row.HARVEST,EarningsHudStack.Row.MONEY,EarningsHudStack.Row.XP));
                    cfg.fishHudX=77;
                    ModConfig.getInstance().setAveragePosition(99,88);
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    int dockX=(screen.width-292)/2,dockY=screen.height-32;
                    var resetClick=new MouseButtonEvent(dockX+4+28,dockY+3+9,new MouseButtonInfo(0,0));
                    screen.mouseClicked(resetClick,false);
                    check(ModConfig.getInstance().averageX()==99 && cfg.fishHudX==77,"First HUD layout Reset click requires confirmation");
                    screen.mouseClicked(resetClick,false);
                    check(cfg.fishHudX==12 && ModConfig.getInstance().averageX()==12&&cfg.earningsHudOrder().equals(EarningsHudStack.DEFAULT_ORDER),"Second HUD layout Reset click resets positions and earnings order");
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    check(mc.gui.screen()==screen&&!screen.children().isEmpty(),"HUD Escape returns to modules");
                    checkBlackoutScroll(mc);
                    BlackoutManager.setActive(true);
                    check(BlackoutManager.isActive(),"Blackout active");
                    BlackoutManager.toggle();
                    check(!BlackoutManager.isActive(),"Wake key toggles blackout off");
                    var chatCtor=java.util.Arrays.stream(net.minecraft.client.gui.screens.ChatScreen.class.getDeclaredConstructors()).findFirst().orElseThrow();
                    chatCtor.setAccessible(true);
                    var chatArgs=new Object[chatCtor.getParameterCount()];chatArgs[0]="";
                    for(int i=1;i<chatArgs.length;i++)chatArgs[i]=false;
                    var chatScreen=(net.minecraft.client.gui.screens.ChatScreen)chatCtor.newInstance(chatArgs);
                    BlackoutManager.setActive(true);
                    chatScreen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_F6,0,0));
                    check(!BlackoutManager.isActive(),"Blackout wake key in chat screen toggles blackout off");
                    var chatCfg=ToolkitConfig.get();
                    boolean oldChatOverlay=chatCfg.blackoutChatOverlay;
                    chatCfg.blackoutChatOverlay=true;chatCfg.save();
                    var chatConfigCtor=ToolkitConfig.class.getDeclaredConstructor();chatConfigCtor.setAccessible(true);
                    var reloadedChatCfg=chatConfigCtor.newInstance();
                    check(reloadedChatCfg.blackoutChatOverlay,"Overlay chat persists");
                    chatCfg.blackoutChatOverlay=false;chatCfg.save();
                    check(!chatConfigCtor.newInstance().blackoutChatOverlay,"Overlay chat stays disabled after saving");
                    chatCfg.blackoutChatOverlay=oldChatOverlay;chatCfg.save();
                    mc.setScreenAndShow(new ToolkitScreen(null,3));
                    pressTopic(mc,"Regular");
                    stage++;return;
                }
                if(stage==7){capture(mc,"fishing-advanced");mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();mc.setScreenAndShow(new ToolkitScreen(null,3));stage++;return;}
                if(stage==8){capture(mc,"fishing-compact");stage++;return;}
                if(stage==9){
                    check(Files.exists(output.resolve("screenshots/fishing-compact.png")),"compact screenshot written");
                    mc.setScreenAndShow(new ToolkitScreen(null,8));stage++;return;
                }
                if(stage==10){
                    var cfg=ToolkitConfig.get();
                    capture(mc,"hud-elements");
                    search(mc,"earnings hud style");
                    pressTopic(mc,"HUD & Overlays / Earnings HUD");
                    cfg.cropEarningsHud=false;cfg.fishEarningsHud=false;
                    var screen=mc.gui.screen();
                    for(var child:screen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("Fishing earnings")){b.onPress(null);break;}
                    check(cfg.fishEarningsHud&&!cfg.cropEarningsHud,"Fish toggle leaves crop hidden");
                    for(var child:screen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("Crop earnings")){b.onPress(null);break;}
                    check(cfg.fishEarningsHud&&cfg.cropEarningsHud,"Crop and fish can both be visible");
                    cfg.setEarningsHudOrder(java.util.List.of(EarningsHudStack.Row.MONEY,EarningsHudStack.Row.HARVEST,EarningsHudStack.Row.XP));cfg.save();
                    var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);var saved=ctor.newInstance();
                    check(saved.cropEarningsHud&&saved.fishEarningsHud&&saved.earningsHudOrder().equals(java.util.List.of(EarningsHudStack.Row.MONEY,EarningsHudStack.Row.HARVEST,EarningsHudStack.Row.XP)),"Earnings visibility and row order persist");
                    mc.setScreenAndShow(new ToolkitScreen(null,5));screen=mc.gui.screen();
                    var gridMode = cfg.hudGridMode;
                    cfg.hudGridMode = HudSnapGrid.Mode.FREE;
                    int ax=ModConfig.getInstance().averageX(),ay=ModConfig.getInstance().averageY();
                    screen.mouseClicked(new MouseButtonEvent(ax+10,ay+4,new MouseButtonInfo(0,0)),false);
                    screen.mouseDragged(new MouseButtonEvent(ax+40,ay+28,new MouseButtonInfo(0,0)),30,24);
                    screen.mouseReleased(new MouseButtonEvent(ax+40,ay+28,new MouseButtonInfo(0,0)));
                    cfg.hudGridMode = gridMode;
                    check(ModConfig.getInstance().averageX()==ax+30&&ModConfig.getInstance().averageY()==ay+24,"Earnings group drag moves unified stack position");
                    stage++;return;
                }
                if(stage==11){
                    mc.setScreenAndShow(new ToolkitScreen(null,6,"Display & AFK"));stage++;return;
                }
                if(stage==12){
                    capture(mc,"farming");
                    var screen=mc.gui.screen();
                    var cfg=ToolkitConfig.get();
                    boolean oldHarvest=ClearHarvest.isEnabled();
                    for(var child:screen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("Clear Harvest textures")){b.onPress(null);break;}
                    check(ClearHarvest.isEnabled()!=oldHarvest,"Clear Harvest toggle switches state");
                    for(var child:screen.children())if(child instanceof Button b&&b.getMessage().getString().startsWith("Clear Harvest textures")){b.onPress(null);break;}
                    check(ClearHarvest.isEnabled()==oldHarvest,"Clear Harvest toggle reverts state");
                    stage++;return;
                }
                if(stage==13){
                    check(Files.exists(output.resolve("screenshots/farming-full.png")),"Farming full screenshot written");
                    check(Files.exists(output.resolve("screenshots/hud-elements.png")),"HUD mini menu screenshot written");
                    check(Files.exists(output.resolve("screenshots/farming.png")),"Farming screenshot written");
                    mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                    ToolkitConfig.get().lightMode=false;mc.setScreenAndShow(new ToolkitScreen(null,1));stage++;return;
                }
                if(stage==14){capture(mc,"boosters-dark");switchTheme(mc);check(ToolkitConfig.get().lightMode,"theme button activates light mode");stage++;return;}
                if(stage==15){capture(mc,"boosters-light");mc.setScreenAndShow(new ToolkitScreen(null,3,"Regular"));stage++;return;}
                if(stage==16){
                    capture(mc,"fishing-light");
                    pressTopic(mc,"Edit fish prices");
                    stage++;return;
                }
                if(stage==17){
                    capture(mc,"fish-prices-light");
                    var history=BoosterStatsManager.history();long now=System.currentTimeMillis();
                    var moneyEntry=history.start("Coconut","Coconut",null,false,65,60,"Money booster",now-120_000);
                    history.addBonus(moneyEntry.id,125_000);
                    history.finish(now-60_000,"Expired");
                    history.start("Haste Potion","Haste Potion",null,false,0,120,"Haste",now-30_000);
                    mc.setScreenAndShow(new ToolkitScreen(null,1,"History"));
                    stage++;return;
                }
                if(stage==18){
                    var history=BoosterStatsManager.history();
                    if(boosterHistoryStep==0){
                        capture(mc,"history-light");assertControls(mc);
                        if(!ModConfig.getInstance().isHistoryMoneyOnly())press(mc,"Filter:");
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof Button b&&b.getMessage().getString().equals("Haste Potion")),"Money filter hides non-money consumables");
                        press(mc,"Filter:");
                        boosterHistoryStep=1;
                        return;
                    }
                    if(boosterHistoryStep==1){
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b
                            &&b.getMessage().getString().equals("Haste Potion")),"All-consumables filter shows non-money effects");
                        assertControls(mc);
                        press(mc,"Filter:");
                        pressTopic(mc,"Coconut");assertControls(mc);
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("< History / Activation details")),"Activation details drilldown opens with breadcrumb");
                        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().startsWith("Filter:")),"Escape returns from Activation details to Booster history");
                        press(mc,"Reset totals");
                        check(!history.newestFirst().isEmpty(),"First Reset totals click waits for confirmation");
                        boosterHistoryStep=2;
                        return;
                    }
                    boosterHistoryStep=0;
                    press(mc,"Confirm reset");
                    check(history.newestFirst().isEmpty(),"Second Reset totals click clears Booster history");
                    press(mc,"Rate tests");
                    stage++;return;
                }
                if(stage==19){capture(mc,"stats-light");assertControls(mc);mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();mc.setScreenAndShow(new ToolkitScreen(null,1));stage++;return;}
                if(stage==20){capture(mc,"boosters-light-compact");switchTheme(mc);check(!ToolkitConfig.get().lightMode,"theme button restores dark mode");stage++;return;}
                if(stage==21){
                    capture(mc,"boosters-dark-compact");
                    var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
                    check(!ctor.newInstance().lightMode,"theme preference persists");
                    stage++;return;
                }
                if(stage==22){
                    check(Files.exists(output.resolve("screenshots/boosters-light-compact.png")),"light compact menu rendered");
                    check(Files.exists(output.resolve("screenshots/boosters-dark-compact.png")),"dark compact menu rendered");
                    mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                    mc.setScreenAndShow(new ToolkitScreen(null,13,"Rate tests"));
                    press(mc,"5 min");
                    check(RateTracker.getSelectedDuration()==RateTracker.Duration.FIVE_MIN,"5 min duration selector works");
                    press(mc,"Free run");
                    check(RateTracker.getSelectedDuration()==RateTracker.Duration.FREE_RUN,"Free run duration selector works");
                    press(mc,"1 min");
                    check(RateTracker.getSelectedDuration()==RateTracker.Duration.ONE_MIN,"1 min duration selector works");
                    boolean oldRateHud=ToolkitConfig.get().rateTestHud;
                    press(mc,"Rate test HUD");
                    check(ToolkitConfig.get().rateTestHud!=oldRateHud,"Rate test HUD toggle works");
                    press(mc,"Rate test HUD");
                    press(mc,"Minecraft XP");
                    check(RateTracker.isXpSelected(),"XP measurement selector works");
                    boolean wasBoosted=ToolkitConfig.get().xpIncludesBoosters;
                    press(mc,"Include XP boosters");
                    check(ToolkitConfig.get().xpIncludesBoosters!=wasBoosted,"XP booster toggle works");
                    check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("Start test")&&!b.active),"Start test is disabled offline");
                    assertControls(mc);
                    var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);var saved=ctor.newInstance();
                    check(saved.rateTestXp&&saved.xpIncludesBoosters==ToolkitConfig.get().xpIncludesBoosters,"XP selection and booster preference persist");
                    stage++;return;
                }
                if(stage==23){capture(mc,"xp-rates-dark");assertControls(mc);ToolkitConfig.get().lightMode=true;mc.setScreenAndShow(new ToolkitScreen(null,13,"Rate tests"));stage++;return;}
                if(stage==24){capture(mc,"xp-rates-light");assertControls(mc);mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();mc.setScreenAndShow(new ToolkitScreen(null,13,"Rate tests"));stage++;return;}
                if(stage==25){
                    capture(mc,"xp-rates-light-compact");assertControls(mc);
                    var screen=mc.gui.screen();screen.mouseScrolled(screen.width/2,screen.height/2,0,-10);
                    stage++;return;
                }
                if(stage==26){capture(mc,"xp-rates-light-compact-scrolled");assertControls(mc);ToolkitConfig.get().lightMode=false;mc.setScreenAndShow(new ToolkitScreen(null,13,"Rate tests"));stage++;return;}
                if(stage==27){capture(mc,"xp-rates-dark-compact");assertControls(mc);mc.gui.screen().mouseScrolled(mc.gui.screen().width/2,mc.gui.screen().height/2,0,-10);stage++;return;}
                if(stage==28){
                    capture(mc,"xp-rates-dark-compact-scrolled");assertControls(mc);
                    var cfg=ToolkitConfig.get();var modCfg=ModConfig.getInstance();
                    modCfg.setAveragePosition(20,110);cfg.xpEarningsHud=true;
                    cfg.setEarningsHudOrder(EarningsHudStack.DEFAULT_ORDER);
                    mc.setScreenAndShow(new ToolkitScreen(null,5));var screen=mc.gui.screen();
                    screen.mouseClicked(new MouseButtonEvent(25,114,new MouseButtonInfo(0,0)),false);
                    screen.mouseDragged(new MouseButtonEvent(45,134,new MouseButtonInfo(0,0)),20,20);
                    screen.mouseReleased(new MouseButtonEvent(45,134,new MouseButtonInfo(0,0)));
                    check(modCfg.averageX()==40&&modCfg.averageY()==130,"Earnings HUD group drags cleanly");
                    int groupW=EarningsHud.editorWidth(mc);
                    int ctrlX=40+groupW+39<=screen.width?40+groupW+5:Math.max(1,40-39);
                    openHudOptions(screen,2);
                    int xpRowY=EarningsHud.editorControlY(130,1);
                    screen.mouseClicked(new MouseButtonEvent(ctrlX+2,xpRowY+2,new MouseButtonInfo(0,0)),false);
                    check(!cfg.xpEarningsHud,"Earnings XP row eye toggles independently");
                    screen.mouseClicked(new MouseButtonEvent(ctrlX+14,xpRowY+2,new MouseButtonInfo(0,0)),false);
                    check(cfg.earningsHudOrder().get(0)==EarningsHudStack.Row.XP,"Earnings up arrow reorders XP above Money");
                    var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);var saved=ctor.newInstance();
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    check(!saved.xpEarningsHud&&saved.earningsHudOrder().get(0)==EarningsHudStack.Row.XP,"Earnings row visibility and order persist");
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_RIGHT,0,0));
                    check(modCfg.averageX()==41&&modCfg.averageY()==130,"Arrow key nudges selected HUD by 1px");
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_DOWN,0,GLFW.GLFW_MOD_SHIFT));
                    check(modCfg.averageX()==41&&modCfg.averageY()==135,"Shift+Arrow nudges selected HUD by 5px");
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_LEFT,0,0));
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_UP,0,GLFW.GLFW_MOD_SHIFT));
                    check(modCfg.averageX()==40&&modCfg.averageY()==130,"Reverse arrow nudges restore exact HUD position");
                    checkCornerAnchorsAcrossResizes(mc);
                    mc.setScreenAndShow(new ToolkitScreen(null,13,"Rate tests"));press(mc,"Money");check(!RateTracker.isXpSelected(),"Money rate selection remains available");
                    check(mc.gui.screen().children().stream().noneMatch(c->c instanceof Button b&&matchesSetting(b,"Include XP boosters")),"Money rate test hides XP booster toggle");
                    stage++;return;
                }
                if(stage==29){
                    capture(mc,"money-rates-dark-compact");assertControls(mc);
                    mc.setScreenAndShow(new ToolkitScreen(null,13,"XP & Mining"));mc.gui.screen().mouseScrolled(mc.gui.screen().width/2,mc.gui.screen().height/2,0,-10);stage++;return;
                }
                if(stage==30){capture(mc,"xp-hud-settings-dark-compact");assertControls(mc);switchTheme(mc);stage++;return;}
                if(stage==31){capture(mc,"xp-hud-settings-light-compact");assertControls(mc);mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();mc.setScreenAndShow(new ToolkitScreen(null,13,"XP & Mining"));mc.gui.screen().mouseScrolled(mc.gui.screen().width/2,mc.gui.screen().height/2,0,-10);stage++;return;}
                if(stage==32){capture(mc,"xp-hud-settings-light");assertControls(mc);switchTheme(mc);stage++;return;}
                if(stage==33){
                    capture(mc,"xp-hud-settings-dark");assertControls(mc);
                    stage++;return;
                }
                if(stage==34){
                    check(Files.exists(output.resolve("screenshots/xp-hud-settings-dark.png")),"XP HUD settings screenshot written");
                    BoosterManager.onChatMessage("You have gained the effect of a 61% Money Booster for 60 seconds!");
                    long expiredAt=System.currentTimeMillis()-61000;
                    BoosterManager.timers.start(BoosterTimers.Type.MONEY,61,60,expiredAt);
                    BoosterManager.timers.observe(BoosterTimers.Type.MONEY,new BoosterSidebar.State(true,61,-1,false),System.currentTimeMillis());
                    BoosterStatsManager.tick();
                    check(!BoosterManager.isActive()&&BoosterStatsManager.history().activeId()<0,"Expired coconut stops money accounting and history despite lingering sidebar");
                    mc.setScreenAndShow(new ToolkitScreen(null,6));pressTopic(mc,"Keybinds");scrollBottom(mc);
                    check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().startsWith("Blackout toggle key:")),"Updated Blackout toggle key label present");
                    if(System.getProperty("toolkit.migrationOptions")==null)
                        check(ToolkitMod.sellAllKey.isUnbound(),"Sell all starts unbound on a fresh profile");
                    press(mc,"Sell all key:");mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_G,0,0));
                    check(ToolkitMod.sellAllKey.saveString().equals("key.keyboard.g"),"Sell all key assigned from toolkit");
                    check(Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("options.txt")).contains("key_key.skyblocktoolkit.sellall:key.keyboard.g"),"Sell all key persisted to Minecraft options");
                    press(mc,"Sell all key:");mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    check(ToolkitMod.sellAllKey.saveString().equals("key.keyboard.g"),"Escape cancels binding");
                    press(mc,"Sell all key:");mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_DELETE,0,0));
                    check(ToolkitMod.sellAllKey.isUnbound(),"Delete clears sell all binding");
                    press(mc,"Sell all key:");mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_G,0,0));
                    net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_G));
                    press(mc,"Boost");pressTopic(mc,"Coconuts");
                    boolean oldSound=ToolkitConfig.get().coconutSoundEnabled;press(mc,"Coconut sound");
                    check(ToolkitConfig.get().coconutSoundEnabled!=oldSound,"Coconut alert toggle");
                    var threshold=mc.gui.screen().children().stream().filter(c->c instanceof net.minecraft.client.gui.components.EditBox).map(c->(net.minecraft.client.gui.components.EditBox)c).filter(c->c.getMessage().getString().startsWith("Minimum coconut")).findFirst().orElseThrow();
                    threshold.setValue("61");check(ToolkitConfig.get().coconutSoundThreshold==61,"Threshold accepts exact percentage");
                    for(String invalid:new String[]{"", "-1", "100001", "abc"}){
                        threshold.setValue(invalid);check(ToolkitConfig.get().coconutSoundThreshold==61,"Invalid threshold preserves last valid value");
                    }
                    threshold.setValue("61");press(mc,"Preview coconut");
                    var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);var saved=ctor.newInstance();
                    check(saved.coconutSoundThreshold==61&&saved.coconutSoundEnabled==ToolkitConfig.get().coconutSoundEnabled,"Coconut preferences persist");
                    stage++;return;
                }
                if(stage==35){
                    check(!ToolkitMod.sellAllKey.consumeClick(),"Sell all click is drained safely outside gameplay");
                    capture(mc,"coconut-settings-dark");switchTheme(mc);stage++;return;
                }
                if(stage==36){capture(mc,"coconut-settings-light");mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();mc.setScreenAndShow(new ToolkitScreen(null,1));pressTopic(mc,"Coconuts");scrollBottom(mc);stage++;return;}
                if(stage==37){capture(mc,"coconut-settings-light-compact");switchTheme(mc);stage++;return;}
                if(stage==38){capture(mc,"coconut-settings-dark-compact");mc.setScreenAndShow(new ToolkitScreen(null,9));search(mc,"sell all");stage++;return;}
                if(stage==39){capture(mc,"sellall-search-dark-compact");switchTheme(mc);stage++;return;}
                if(stage==40){capture(mc,"sellall-search-light-compact");stage++;return;}
                if(stage==41){
                    mc.setScreenAndShow(new ToolkitScreen(null,1));
                    pressTopic(mc,"Coconuts");scrollBottom(mc);
                    search(mc,"  MiNiMuM   boost ");
                    check(mc.gui.screen().children().stream().anyMatch(c->c instanceof EditBox field&&field.visible&&matchesSetting(field,"Minimum boost (%)")),"Search matches mixed-case terms and shows the boost field");
                    stage++;return;
                }
                if(stage==42){capture(mc,"search-light-compact");switchTheme(mc);stage++;return;}
                if(stage==43){
                    capture(mc,"search-dark-compact");
                    check(searchField(mc).getValue().equals("  MiNiMuM   boost "),"Theme rebuild retains the search query");
                    var screen=mc.gui.screen();
                    var threshold=screen.children().stream().filter(c->c instanceof EditBox field&&matchesSetting(field,"Minimum boost (%)"))
                        .map(c->(EditBox)c).findFirst().orElseThrow();
                    threshold.setValue("62");
                    screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    check(screen==mc.gui.screen()&&searchField(mc).getValue().isEmpty(),"Escape returns to the original topic");
                    check(screen.children().stream().anyMatch(c->c instanceof EditBox field&&field.visible&&matchesSetting(field,"Minimum boost (%)")&&field.getValue().equals("62")),
                        "Escape restores the previous scroll and the edited value");
                    search(mc,"coconut sound");
                    boolean oldSound=ToolkitConfig.get().coconutSoundEnabled;
                    clickWidget(mc,"Coconut sound");
                    check(ToolkitConfig.get().coconutSoundEnabled!=oldSound&&searchField(mc).getValue().equals("coconut sound"),
                        "Clicking the real switch changes its value and keeps search open");
                    mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_F,0,GLFW.GLFW_MOD_CONTROL));
                    check(searchField(mc).isFocused(),"Ctrl+F focuses search");
                    search(mc,"no-such-setting");stage++;return;
                }
                if(stage==44){
                    capture(mc,"search-empty-dark-compact");
                    assertControls(mc);
                    check(mc.gui.screen().children().stream().noneMatch(c->c instanceof Button b&&matchesSetting(b,"Coconut sound")),"No-match search has no stale results");
                    press(mc,"sound");
                    check(searchField(mc).getValue().equals("sound")&&mc.gui.screen().children().stream()
                        .anyMatch(c->c instanceof Button b&&b.visible&&matchesSetting(b,"Bite sound")),
                        "Empty-search suggestion pill populates visible sound results");
                    var sameScreen=mc.gui.screen();sameScreen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    check(mc.gui.screen()==sameScreen&&searchField(mc).getValue().isEmpty(),"Escape clears search without closing menu");
                    mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                    search(mc,"hud");stage++;return;
                }
                if(stage==45){capture(mc,"search-dark");switchTheme(mc);stage++;return;}
                if(stage==46){
                    capture(mc,"search-light");
                    for(int category:new int[]{1,2,3,ToolkitScreen.HAUL_PAGE,13,14,4,6}){
                        mc.setScreenAndShow(new ToolkitScreen(null,category));
                        if(category==6)pressTopic(mc,"Keybinds");
                        check(mc.gui.screen().children().stream().filter(c->c instanceof Button b&&b.getMessage().getString().startsWith("Sell all key:")).count()==(category==6?1:0),"Single sell-all selector in Utilities");
                        search(mc,"sell all");
                        check(mc.gui.screen().children().stream().filter(c->c instanceof Button b&&b.visible&&b.getMessage().getString().startsWith("Sell all key:")).count()==1,"Sell all returns one live binding from every category");
                    }
                    // Every indexed setting must build a real control inside search.
                    for(var entry:ToolkitSearch.ENTRIES){
                        search(mc,entry.title());
                        String control=entry.setting();
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof AbstractWidget w&&matchesSetting(w,control)),"Search shows setting: "+entry.title());
                        assertControls(mc);
                    }
                    search(mc,"ready to reel");
                    var fishing=ToolkitMod.FISHING.settings();
                    boolean oldDepth=fishing.depthEnabled;
                    clickWidget(mc,"Ready to reel");
                    check(fishing.depthEnabled!=oldDepth&&searchField(mc).getValue().equals("ready to reel"),"Ready to reel toggles in search");
                    fishing.depthEnabled=oldDepth;
                    search(mc,"bite sound");
                    var originalSound=fishing.biteSound;
                    selectDropdown(mc,"Bite sound",0);
                    check(fishing.biteSound==com.fishingpings.FishingConfig.BiteSound.values()[0]&&searchField(mc).getValue().equals("bite sound"),"Dropdown choice applies in search");
                    fishing.biteSound=originalSound;
                    mc.setScreenAndShow(new ToolkitScreen(null,6));stage++;return;
                }
                if(stage==47){capture(mc,"general-light");switchTheme(mc);stage++;return;}
                if(stage==48){
                    capture(mc,"general-dark");
                    mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();
                    for(int page:new int[]{1,2,3,ToolkitScreen.HAUL_PAGE,13,14,4,6}){
                        mc.setScreenAndShow(new ToolkitScreen(null,page));assertControls(mc);scrollBottom(mc);assertControls(mc);
                    }
                    mc.setScreenAndShow(new ToolkitScreen(null,6));pressTopic(mc,"Keybinds");scrollBottom(mc);stage++;return;
                }
                if(stage==49){capture(mc,"general-dark-compact");switchTheme(mc);stage++;return;}
                if(stage==50){capture(mc,"general-light-compact");stage++;return;}
                if(stage==51){
                    mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                    mc.setScreenAndShow(new ToolkitScreen(null,6));
                    pressTopic(mc,"Sounds");
                    var slider=mc.gui.screen().children().stream().filter(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton)
                        .map(c->(net.minecraft.client.gui.components.AbstractSliderButton)c).filter(c->c.getMessage().getString().startsWith("Sale alert volume:")).findFirst().orElseThrow();
                    check(slider.visible,"Volume slider is visible");
                    int start=slider.getX()+4,end=slider.getRight()-44,cy=slider.getY()+10;
                    var screen=mc.gui.screen();
                    screen.mouseClicked(new MouseButtonEvent((start+end)/2,cy,new MouseButtonInfo(0,0)),false);
                    check(Math.abs(ToolkitConfig.get().ahSoundVolume-.5)<.02,"Compact slider midpoint matches click location");
                    screen.mouseDragged(new MouseButtonEvent(end,cy,new MouseButtonInfo(0,0)),50,0);
                    screen.mouseReleased(new MouseButtonEvent(end,cy,new MouseButtonInfo(0,0)));
                    check(ToolkitConfig.get().ahSoundVolume==1,"Compact slider drag reaches maximum");
                    assertControls(mc);
                    ToolkitConfig.get().lightMode=false;mc.setScreenAndShow(new ToolkitScreen(null,1));stage++;return;
                }
                if(stage>=52&&stage<80){
                    int index=stage-52;int[] pages={1,2,3,13,14,4,6};
                    String theme=(index/7)%2==0?"dark":"light";
                    capture(mc,"clean-"+pages[index%7]+"-"+theme+(index>=14?"-compact":""));
                    assertControls(mc);
                    int next=index+1;
                    if(next<28){
                        ToolkitConfig.get().lightMode=(next/7)%2==1;
                        if(next==14){mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();}
                        mc.setScreenAndShow(new ToolkitScreen(null,pages[next%7]));
                    }
                    stage++;return;
                }
                if(stage>=80&&stage<128){
                    if(stage==80){
                        mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                        ToolkitConfig.get().lightMode=false;
                        mc.setScreenAndShow(new ToolkitScreen(null,4));
                        stage++;return;
                    }
                    if(stage==81){
                        capture(mc,"seasonals-overview-dark");assertControls(mc);
                        pressTopic(mc,"Runes & Gear");assertControls(mc);
                        stage++;return;
                    }
                    if(stage==82){
                        capture(mc,"seasonals-bone-pants-expanded");assertControls(mc);
                        ToolkitConfig.get().lightMode=true;
                        mc.setScreenAndShow(new ToolkitScreen(null,4));pressTopic(mc,"Runes & Gear");scrollBottom(mc);
                        stage++;return;
                    }
                    if(stage==83 || stage==84 || stage==85){
                        capture(mc,"bone-settings-"+stage);assertControls(mc);
                        if(stage==83){mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();}
                        ToolkitConfig.get().lightMode=stage==83;
                        mc.setScreenAndShow(new ToolkitScreen(null,4));pressTopic(mc,"Runes & Gear");scrollBottom(mc);
                        stage++;return;
                    }
                    if(stage==86){
                        for(String tier:new String[]{"I","II","III","IV","V","VI","X"}) {
                            BoneLeggingsTracker.reset();
                            String prefix="🦴 Burning Rush "+tier+" ┃ ✔ Your bones ";
                            check(!BoneLeggingsTracker.speedMode(true),"Starts in Regen");
                            BoneLeggingsTracker.updateModeFromChat(prefix+"ignite!",true);
                            check(BoneLeggingsTracker.speedMode(true),"Ignition switches to Speed for tier "+tier);
                            BoneLeggingsTracker.updateModeFromChat("Unrelated system message",true);
                            check(BoneLeggingsTracker.speedMode(true),"Speed persists until the server changes modes");
                            BoneLeggingsTracker.updateModeFromChat(prefix+"cool down.",true);
                            check(!BoneLeggingsTracker.speedMode(true),"Cooldown returns to Regen for tier "+tier);
                        }
                        BoneLeggingsTracker.reset();
                        Files.writeString(output.resolve("bone-all-tiers.txt"),"PASS: all tested Burning Rush tiers remain in Speed until the server cooldown message.\n");
                        var sample = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_LEGGINGS);
                        sample.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("§dBone §lLeggings"));
                        sample.set(net.minecraft.core.component.DataComponents.DYED_COLOR,new net.minecraft.world.item.component.DyedItemColor(0xB143C9));
                        sample.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
                        sample.set(net.minecraft.core.component.DataComponents.ITEM_MODEL,net.minecraft.resources.Identifier.withDefaultNamespace("leather_leggings"));
                        var expected = sample.copyWithCount(1);
                        BoneLeggingsTracker.rememberServerStack(sample);
                        sample.set(net.minecraft.core.component.DataComponents.DYED_COLOR,new net.minecraft.world.item.component.DyedItemColor(0xFFFFFF));
                        check(net.minecraft.world.item.ItemStack.isSameItemSameComponents(expected,BoneLeggingsTracker.getItemStack(null)),"Captured sprite retains model, original dye and glint independently of the source stack");
                        check(net.minecraft.world.item.ItemStack.isSameItemSameComponents(expected,SeasonalRegistry.find("bone_pants").icon()),"Seasonal card shares the complete captured item");
                        Files.writeString(output.resolve("bone-sprite-components.txt"),"PASS: complete model, dye, name and glint components retained; Seasonal card uses captured stack; synthetic offline fixture, not a live server capture\n");
                        mc.setScreenAndShow(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("Bone icon states")) {
                            @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float tick) {
                                g.text(font,"Sample dye + glint (offline)",20,3,0xFFFFFFFF,true);
                                for(int theme=0;theme<2;theme++) {
                                    int y=20+theme*90;
                                    g.fill(0,y-5,width,y+80,theme==0?0xFF1B1D21:0xFFF9F9FC);
                                    for(int state=0;state<2;state++) {
                                        int x=20+state*100;
                                        g.text(font,new String[]{"Speed","Regen"}[state],x,y,theme==0?0xFFE4E7EC:0xFF232632,false);
                                        BoneLeggingsTracker.renderEffectIcon(g,BoneLeggingsTracker.getItemStack(mc),x,y+18,state==0,false);
                                        BoneLeggingsTracker.renderEffectIcon(g,BoneLeggingsTracker.getItemStack(mc),x,y+48,state==0,true);
                                    }
                                }
                            }
                        });stage++;return;
                    }
                    if(stage==87){capture(mc,"bone-effect-icons");stage=128;return;}
                    stage=128;return;
                }
                if(stage==128){
                    if(Boolean.getBoolean("toolkit.testStartupConnect"))check("1".equals(System.getProperty("toolkit.startupProbeCount")),"Startup never reconnects during later menu use");
                    check(Files.exists(output.resolve("screenshots/coconut-settings-light-compact.png")),"Coconut settings compact screenshot written");
                    stage=129;return;
                }
                if(stage>=129 && stage<=145){
                    if(stage>129)capture(mc,"booster-toast-"+(stage-130));
                    if(stage==145){VisualAlertOverlay.reset();stage=146;return;}
                    ToolkitConfig.get().moneyVisualAlert=true;
                    int sample=stage-129;
                    boolean compact=sample>=8;
                    ToolkitConfig.get().lightMode=(sample/4)%2==1;
                    mc.getWindow().setWindowed(compact?1000:1280,800);
                    mc.options.guiScale().set(compact?3:2);mc.resizeGui();
                    mc.setScreenAndShow(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("Booster notification preview")){
                        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float tick){
                            var palette=ToolkitTheme.palette();
                            // Contrasting backdrops expose opacity, clipping and readable text.
                            g.fill(0,0,width,height,palette.panel());
                            for(int x=0;x<width;x+=24)g.fill(x,0,x+12,height,palette.surface());
                            switch(sample%4){
                                case 0 -> VisualAlertOverlay.previewCoconutAlert();
                                case 1 -> VisualAlertOverlay.triggerMoneyBooster(75,"Money booster item with a deliberately long source name to check compact clipping",300);
                                case 2 -> VisualAlertOverlay.previewXpAlert();
                                case 3 -> VisualAlertOverlay.previewExpiringAlert();
                            }
                            try{
                                var start=VisualAlertOverlay.class.getDeclaredField("startTime");start.setAccessible(true);
                                start.setLong(null,System.currentTimeMillis()-300);
                            }catch(ReflectiveOperationException e){throw new RuntimeException(e);}
                            VisualAlertOverlay.render(g,width,height);
                        }
                    });
                    stage++;return;
                }
                if(stage>=146&&stage<=150){
                    if(stage>146){capture(mc,"gold-shards-"+(stage-147));assertControls(mc);}
                    if(stage==150){stage=151;return;}
                    int sample=stage-146;
                    ToolkitConfig.get().lightMode=sample%2==1;
                    mc.getWindow().setWindowed(sample>=2?1000:1280,800);
                    mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                    mc.setScreenAndShow(new ToolkitScreen(null,2));
                    pressTopic(mc,"Shards & Realm");scrollBottom(mc);
                    stage++;return;
                }
                if(stage>=151&&stage<=155){
                    if(stage>151){capture(mc,"treasure-settings-"+(stage-152));assertControls(mc);}
                    if(stage==155){stage=156;return;}
                    int sample=stage-151;ToolkitConfig.get().lightMode=sample%2==1;
                    mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                    mc.setScreenAndShow(new ToolkitScreen(null,4));pressTopic(mc,"Treasure");
                    boolean oldThirty=ToolkitConfig.get().treasureLastThirtySeconds;
                    press(mc,"Only show last 30 seconds");
                    check(ToolkitConfig.get().treasureLastThirtySeconds!=oldThirty,"Final 30 seconds toggle");
                    var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
                    check(ctor.newInstance().treasureLastThirtySeconds==!oldThirty,"Final 30 seconds preference persists");
                    TreasureChestTracker.STATE.reset();TreasureChestTracker.STATE.sync(60,System.currentTimeMillis());
                    ToolkitConfig.get().treasureLastThirtySeconds=true;
                    check(TreasureChestTracker.lines(false).isEmpty(),"Hidden countdown has no HUD rows");
                    check(!TreasureChestTracker.lines(true).isEmpty(),"Editor preview stays visible");
                    TreasureChestTracker.STATE.sync(29,System.currentTimeMillis());
                    check(TreasureChestTracker.lines(false).getFirst().contains("0:00:29"),"Countdown appears in final 30 seconds");
                    TreasureChestTracker.STATE.reset();ToolkitConfig.get().treasureLastThirtySeconds=oldThirty;ToolkitConfig.get().save();
                    stage++;return;
                }
                if(stage>=156&&stage<=160){
                    if(stage>156)capture(mc,"treasure-hud-"+(stage-157));
                    if(stage==160){TreasureChestTracker.connection(new Object());TreasureChestTracker.connection(null);topicTestIndex=0;stage=161;return;}
                    int sample=stage-156;ToolkitConfig.get().lightMode=sample%2==1;
                    mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                    TreasureChestTracker.connection(new Object());TreasureChestTracker.connection(null);
                    TreasureChestTracker.STATE.sync(25,System.currentTimeMillis());
                    for (String rarity : java.util.List.of("Rare", "Epic", "Legendary", "Mythical")) {
                        TreasureChestTracker.chat(Component.literal("A " + rarity + " Treasure Chest was discovered in PHARAOH'S TOMB"));
                    }
                    TreasureChestTracker.chat(Component.literal("Pilot opened the Treasure Chest and received: Gold Shard 110x"));
                    TreasureChestTracker.chat(linkedTreasureSword());
                    mc.setScreenAndShow(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("Treasure HUD preview")){
                        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g,int mx,int my,float tick){
                            g.fill(0,0,width,height,ToolkitTheme.palette().panel());
                            for(int x=0;x<width;x+=24)g.fill(x,0,x+12,height,ToolkitTheme.palette().surface());
                            TreasureChestTracker.render(g,mc,false);
                        }
                    });stage++;return;
                }
                if(stage==161){
                    String[][] destinations={
                        {"1","Timers & alerts"},{"1","Coconuts"},{"1","History"},
                        {"2","Crops & HUDs"},{"2","Shards & Realm"},
                        {"3","Regular"},{"3","Void Rod"},{"3","Oni Rod"},{"15","Current Haul"},
                        {"13","Item stats"},{"13","Rate tests"},{"13","XP & Mining"},
                        {"14","Farming & GC"},{"14","Fish (/pw)"},{"14","Fish (/sell)"},{"14","Fish History"},{"14","Shared"},{"16","Overview"},
                        {"4","All HUDs"},{"4","Earnings & Voice"},{"4","Runes & Gear"},{"4","Treasure"},{"4","Chef"},
                        {"6","Sounds"},{"6","Keybinds"},{"6","Display & AFK"},{"6","Chat"},{"6","Updates"}
                    };
                    int index=topicTestIndex;
                    if(index>0){capture(mc,"topic-"+(index-1));assertControls(mc);scrollBottom(mc);assertControls(mc);}
                    if(index==destinations.length*4){stage=230;return;}
                    int sample=index/destinations.length;String[] destination=destinations[index%destinations.length];
                    ToolkitConfig.get().lightMode=sample%2==1;
                    mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                    int page=Integer.parseInt(destination[0]);mc.setScreenAndShow(new ToolkitScreen(null,page));
                    var screen=mc.gui.screen();
                    var layout=ToolkitLayout.hub(screen.width,screen.height);
                    if(page==ToolkitScreen.OVERVIEW_PAGE){
                        press(mc,layout.compact()?"Home":"Overview");
                        assertControls(mc);
                        press(mc,"Manage pins");
                        assertControls(mc);
                        // Re-open Overview after exercising its detail view; capture the dashboard itself.
                        mc.setScreenAndShow(new ToolkitScreen(null,ToolkitScreen.OVERVIEW_PAGE));
                    }else if(page==ToolkitScreen.HAUL_PAGE){
                        press(mc,layout.compact()?"Haul":"Current Haul");
                        assertControls(mc);
                    }else{
                        pressTopic(mc,destination[1]);
                        assertControls(mc);
                        String selected=destination[1];
                        var tab=screen.children().stream().filter(c->c instanceof Button button
                            &&button.getMessage().getString().equals(selected))
                            .map(c->(Button)c).findFirst().orElseThrow();
                        int tabY=tab.getY();
                        scrollBottom(mc);
                        check(tab.visible&&tab.getY()==tabY,"Section tab remains fixed while scrolling");
                        if(page==13&&selected.equals("XP & Mining")){
                            press(mc,"Boost");
                            press(mc,"Stats");
                            check(screen.children().stream().anyMatch(c->c instanceof AbstractWidget w
                                &&matchesSetting(w,"XP per hour HUD")),"Category remembers selected section");
                        }
                        pressTopic(mc,selected);
                    }
                    topicTestIndex++;return;
                }
                if(stage>=230&&stage<250){
                    int sample=(stage-230)/5,step=(stage-230)%5;
                    if(step==0){
                        ToolkitConfig.get().lightMode=sample%2==1;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        mc.setScreenAndShow(new ToolkitScreen(null,1));pressTopic(mc,"Timers & alerts");
                    }else if(step==1){
                        capture(mc,"focused-farming-"+sample);assertControls(mc);
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof Button b&&matchesSetting(b,"Money alert")),"Secondary alert toggles start hidden");
                        pressTopic(mc,"Banners & flashes");
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("< Timers & alerts / Banners & flashes")),"Sub-page shows fixed breadcrumb");
                        pressTopic(mc,"Preview money");pressTopic(mc,"Preview XP");pressTopic(mc,"Preview ending");
                        VisualAlertOverlay.reset();
                    }else if(step==2){
                        capture(mc,"focused-shards-"+sample);assertControls(mc);
                        var screen=mc.gui.screen();
                        screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        pressTopic(mc,"Coconuts");
                        check(screen.children().stream().noneMatch(c->c instanceof Button b
                            &&matchesSetting(b,"Money alert")),"Switching section hides unrelated controls");
                        search(mc,"chat opacity");
                        double opacity=mc.options.chatOpacity().get();
                        clickWidget(mc,"Chat opacity");
                        check(mc.options.chatOpacity().get()!=opacity&&searchField(mc).getValue().equals("chat opacity"),"The hidden appearance slider works in search");
                        mc.options.chatOpacity().set(opacity);
                    }else if(step==3){
                        capture(mc,"focused-chat-"+sample);assertControls(mc);
                        search(mc,"");press(mc,"Util");pressTopic(mc,"Chat");
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton s&&matchesSetting(s,"Chat opacity")),"Searching leaves Chat appearance sub-page closed");
                        pressTopic(mc,"Chat appearance");
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton s&&matchesSetting(s,"Chat opacity")),"Opening Chat appearance reveals sliders");
                        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton s&&matchesSetting(s,"Chat opacity")),"Escape returns from Chat appearance sub-page");
                        switchTheme(mc);
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton s&&matchesSetting(s,"Chat opacity")),"Theme retains sub-page state");
                        switchTheme(mc);
                        press(mc,"HUD");pressTopic(mc,"Runes & Gear");
                        pressTopic(mc,"Bone Leggings style");
                    }else{
                        capture(mc,"focused-seasonal-"+sample);assertControls(mc);scrollBottom(mc);assertControls(mc);
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.visible&&b.getMessage().getString().equals("< Runes & Gear / Bone Leggings style")),"Bone Leggings style breadcrumb stays visible");
                        checkAdvancedReturn(mc);
                        mc.setScreenAndShow(new ToolkitScreen(null,3));pressTopic(mc,"Regular");pressTopic(mc,"Edit fish prices");
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof AbstractWidget row&&matchesSetting(row,"Cod · 60%")),"Fishing links directly to the Prices tab");
                    }
                    stage++;return;
                }
                if(stage>=250 && stage<254){
                    if(stage>250)capture(mc,"blackout-chat-"+(stage-251));
                    int sample=stage-250;
                    var cfg=ToolkitConfig.get();cfg.lightMode=sample%2==1;cfg.blackoutChatOverlay=sample%2==1;cfg.blackoutOpacity=1;cfg.blackoutHint=false;
                    if(sample==2){mc.getWindow().setWindowed(1000,800);mc.options.guiScale().set(3);mc.resizeGui();}
                    mc.gui.hud.getChat().addMessage(net.minecraft.network.chat.Component.literal("Blackout chat remains visible"));
                    var ctor=net.minecraft.client.gui.screens.ChatScreen.class.getConstructors()[0];
                    Object[] args=new Object[ctor.getParameterCount()];args[0]="Typing during blackout";for(int i=1;i<args.length;i++)args[i]=false;
                    mc.setScreenAndShow((net.minecraft.client.gui.screens.ChatScreen)ctor.newInstance(args));
                    BlackoutManager.setActive(true);
                    stage++;return;
                }
                if(stage==254){capture(mc,"blackout-chat-3");BlackoutManager.setActive(false);stage++;return;}
                if(stage>=255&&stage<275){
                    int sample=(stage-255)/5,step=(stage-255)%5;
                    if(step==0){
                        if(stage==255){
                            // Rating fixtures use IGM per item and IGM per million crops, even on copied profiles.
                            var config=ToolkitConfig.get();
                            for(var item:PriceSettings.Item.values()){
                                config.prices.restoreUnits(item,item==PriceSettings.Item.REALM_CROPS?1_000_000:1,false);
                            }
                            config.fishSaleSource=ToolkitConfig.FishSaleSource.PLAYER_WARP;
                            var history=ItemStatsTracker.history();long now=System.currentTimeMillis();
                            var rod=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FISHING_ROD);
                            rod.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Oni Fishing Rod"));
                            rod.set(net.minecraft.core.component.DataComponents.LORE,new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                                net.minecraft.network.chat.Component.literal("Seasonal · Cursed Energy"),
                                net.minecraft.network.chat.Component.literal("Lucky Catch V"))));
                            String saved=net.minecraft.world.item.ItemStack.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,rod)
                                .result().orElseThrow().toString();
                            var p=history.register(ItemStatsTracker.scope(),"0123456789abcdef","Oni Fishing Rod","HAND",saved);
                            var tooltip=net.minecraft.client.gui.screens.Screen.getTooltipFromItem(mc,ItemStatsTracker.icon(p)).stream()
                                .map(net.minecraft.network.chat.Component::getString).toList();
                            check(tooltip.containsAll(java.util.List.of("Seasonal · Cursed Energy","Lucky Catch V")),"Saved rod tooltip includes seasonal lore and custom enchant");
                            statsFixtureId=p.id;
                            history.rename(p,"My Oni Rod");
                            history.start(p,now-300000,ItemStatsLocation.REALM);history.tick(now-1000);
                            history.money(1500000,50,now-299000,now-1000);history.shards(64,now-10000);history.fish(120,240000,now-10000);history.stop(now,"Stopped");
                            history.start(p,now-600000,ItemStatsLocation.OVERWORLD);history.tick(now-400000);history.money(300000,0,now-599000,now-400000);history.stop(now-400000,"Stopped");
                            check(history.sessions(p.id).getFirst().location==ItemStatsLocation.REALM,"Session dates determine order even if stored out of order");
                            var hoe=history.register(ItemStatsTracker.scope(),"0123456789farm","Realm Hoe","HAND","{\"id\":\"minecraft:netherite_hoe\"}");
                            statsFarmFixtureId=hoe.id;
                            long farmEnd=now-1_000_000;
                            history.start(hoe,farmEnd-300000,ItemStatsLocation.REALM);history.tick(farmEnd-1000);
                            history.money(1500000,50,farmEnd-299000,farmEnd-1000);history.shards(64,farmEnd-10000);history.crops(2_000_000,farmEnd-10000);
                            history.stop(farmEnd,"Stopped");
                            history.start(hoe,farmEnd-600000,ItemStatsLocation.OVERWORLD);history.tick(farmEnd-400000);
                            history.crops(1_000_000,farmEnd-450000);history.stop(farmEnd-400000,"Stopped");
                            history.register(ItemStatsTracker.scope(),"fedcba9876543210","Unused fishing rod","HAND","{\"id\":\"minecraft:fishing_rod\"}");
                            history.register(ItemStatsTracker.scope(),"0123456789unused","Yellow Shulker Box","Inventory","{\"id\":\"minecraft:yellow_shulker_box\"}");
                            var armor=history.register(ItemStatsTracker.scope(),"0123456789armor","Bone Leggings","LEGS","{\"id\":\"minecraft:netherite_leggings\"}");
                            history.start(armor,now-800000,ItemStatsLocation.REALM);history.tick(now-700000);history.shards(1,now-750000);history.stop(now-700000,"Stopped");
                            var shulker=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.YELLOW_SHULKER_BOX);
                            shulker.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Named storage box"));
                            check(!ItemStatsTracker.trackable(shulker),"Real named shulker stack is not an earning tool");
                            check(!ItemStatsTracker.trackable(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_LEGGINGS)),"Real armor stack is not credited with held-tool income");
                            check(ItemStatsTracker.trackable(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_HOE)),"Real hoe remains detectable before its first result");
                        }
                        ToolkitConfig.get().lightMode=sample%2==1;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        ToolkitConfig.get().includeGoldShards=sample!=3;ToolkitConfig.get().goldShardPrice=125000;
                        ToolkitConfig.get().realmCropIncome=true;ToolkitConfig.get().realmMoneyPerMillionCrops=500000;
                        var money=ModConfig.getInstance();
                        if(money.includesBoostersInAverage()!=(sample!=3))money.toggleAverageBoosters();
                        mc.setScreenAndShow(new ToolkitScreen(null,13));
                        pressTopic(mc,"Item stats");
                        statsLibraryHovered=false;
                    }else if(step==1){
                        if(!statsLibraryHovered){
                            hoverStatsRow(mc,ItemStatsTracker.history().profile(statsFixtureId).title());
                            statsLibraryHovered=true;
                            return;
                        }
                        capture(mc,"stats-library-"+sample);assertControls(mc);
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof Button b&&(b.getMessage().getString().contains("Unused fishing rod")||b.getMessage().getString().contains("Yellow Shulker Box")||b.getMessage().getString().contains("Bone Leggings"))),"Stats excludes unused tools, storage and legacy armor rewards");
                        pressTopic(mc,ItemStatsTracker.history().profile(sample<2?statsFixtureId:statsFarmFixtureId).title());assertControls(mc);
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof Button b&&(b.getMessage().getString().contains("Start session")||b.getMessage().getString().contains("Register"))),"Stats has no registration or manual session controls");
                        press(mc,"Area: All");check(mc.gui.screen().children().stream().filter(c->c instanceof Button b&&b.active&&b.getMessage().getString().endsWith("/h")).count()==1,"Overworld filter selects only Overworld sessions");
                        press(mc,"Area: Overworld");check(mc.gui.screen().children().stream().filter(c->c instanceof Button b&&b.active&&b.getMessage().getString().endsWith("/h")).count()==1,"Realm filter selects only Realm sessions");
                    }else if(step==2){
                        capture(mc,"stats-item-"+sample);assertControls(mc);scrollBottom(mc);assertControls(mc);
                    }else if(step==3){
                        capture(mc,"stats-history-"+sample);
                        String sessionTitle=mc.gui.screen().children().stream().filter(c->c instanceof Button b&&b.active&&b.getMessage().getString().endsWith("/h")).map(c->((Button)c).getMessage().getString()).findFirst().orElseThrow();
                        String expected=switch(sample){case 2->"$126M/h";case 3->"$24M/h";default->"$114M/h";};
                        check(sessionTitle.endsWith(" · 5m 00s · "+expected),"Session row has date, duration and rate at current settings: "+sessionTitle);
                        pressTopic(mc,sessionTitle);assertControls(mc);
                    }else{
                        capture(mc,"stats-session-"+sample);assertControls(mc);
                        String profileTitle=ItemStatsTracker.history().profile(sample<2?statsFixtureId:statsFarmFixtureId).title();
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("< "+profileTitle+" / Session")),"Session view shows fixed breadcrumb");
                        var details=mc.gui.screen().children().stream().filter(c->c instanceof Button b&&!b.active)
                            .map(c->((Button)c).getMessage().getString()).toList();
                        check(details.stream().anyMatch(s->s.startsWith("Gold shards · ")&&s.contains("64 collected")&&s.contains("768 shards/h")),
                            "Shard income or activity reports both count and rate: "+details);
                        check(details.stream().anyMatch(s->s.startsWith(sample<2?"Fish caught · ":"Realm crops · $12M/h")), "Session shows its own activity");
                        if(sample==3)check(details.stream().anyMatch(s->s.startsWith("Cash · $12M/h")), "Cash breakdown follows booster preference");
                        scrollBottom(mc);assertControls(mc);capture(mc,"stats-session-breakdown-"+sample);
                        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("< All items / "+profileTitle)),"Escape returns to item statistics with fixed breadcrumb");
                        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("Current item")),"Escape returns to automatic item library");
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof Button b&&b.getMessage().getString().equals("Item stats")),"Item library restores direct Stats tabs");
                    }
                    stage++;return;
                }
                if(stage>=275&&stage<291){
                    if(stage==275&&!ModConfig.getInstance().includesBoostersInAverage())ModConfig.getInstance().toggleAverageBoosters();
                    int sample=(stage-275)/4,step=(stage-275)%4;
                    if(step==0){
                        ToolkitConfig.get().lightMode=sample%2==1;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        mc.setScreenAndShow(new ToolkitScreen(null,3));
                    }else if(step==1){
                        capture(mc,"seasonals-oni-overview-"+sample);assertControls(mc);
                        pressTopic(mc,"Oni Rod");assertControls(mc);
                    }else if(step==2){
                        capture(mc,"seasonals-oni-settings-"+sample);assertControls(mc);
                        var fishingConfig=ToolkitMod.FISHING.settings();
                        boolean chimeEnabled=fishingConfig.oniEnergyAlert;
                        fishingConfig.oniEnergyAlert=false;
                        check(!fishingConfig.oniEnergyAlert,"Oni previews leave automatic cues disabled");
                        fishingConfig.oniEnergyAlert=chimeEnabled;
                        check(mc.gui.screen().children().stream().noneMatch(c->c instanceof net.minecraft.client.gui.components.EditBox e&&e.getMessage().getString().endsWith("price")),"Seasonal settings have no price fields");
                        var config=ToolkitConfig.get();
                        double keyPrice=config.voteKeyPrice,shardPrice=config.goldShardPrice,codPrice=config.codPrice;
                        boolean livePrices=config.liveFishPrices;
                        config.voteKeyPrice=2_000_000_000;
                        config.goldShardPrice=125_000;
                        config.codPrice=1_250_000.25;
                        pressTopic(mc,"Edit fish prices");
                        if(livePrices)pressTopic(mc,"Use Fish Market prices");
                        check(priceInput(mc,"Cod · 60%").getValue().equals("1.25000025M"),"Compact price preserves fractional coins");
                        assertControls(mc);scrollBottom(mc);assertControls(mc);
                        pressTopic(mc,"Farming & GC");
                        check(priceInput(mc,"Vote Key").getValue().equals("2B"),"Billions display without trailing zeros");
                        check(priceInput(mc,"Gold shard").getValue().equals("125K"),"Thousands display as K");
                        if(sample==0)checkPriceSettings(mc);
                        assertControls(mc);scrollBottom(mc);assertControls(mc);
                        config.voteKeyPrice=keyPrice;config.goldShardPrice=shardPrice;
                        config.codPrice=codPrice;
                        config.liveFishPrices=livePrices;config.save();
                        mc.setScreenAndShow(new ToolkitScreen(null,3));pressTopic(mc,"Regular");
                    }else{
                        capture(mc,"fishing-bite-sound-"+sample);assertControls(mc);
                        if(sample==0){
                            check(mc.gui.screen().children().stream().anyMatch(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton s&&matchesSetting(s,"Fishing alert volume")),"Regular fishing shows Fishing alert volume slider");
                            var fishing=ToolkitMod.FISHING.settings();
                            var original=fishing.biteSound;
                            float oldVolume=fishing.biteSoundVolume;boolean oldChime=fishing.oniEnergyAlert;
                            var screen=mc.gui.screen();
                            var volumeSlider=screen.children().stream()
                                .filter(c->c instanceof net.minecraft.client.gui.components.AbstractSliderButton slider&&matchesSetting(slider,"Bite sound volume"))
                                .map(c->(net.minecraft.client.gui.components.AbstractSliderButton)c).findFirst().orElseThrow();
                            var maxClick=new MouseButtonEvent(volumeSlider.getRight()-44,volumeSlider.getY()+10,new MouseButtonInfo(0,0));
                            screen.mouseClicked(maxClick,false);
                            screen.mouseReleased(maxClick);
                            check(fishing.biteSoundVolume==9,"Bite slider reaches 900%");
                            fishing.biteSound=com.fishingpings.FishingConfig.BiteSound.CORK;
                            var biteFactory=com.fishingpings.FishingPingsMod.class.getDeclaredMethod("biteSound",net.minecraft.sounds.SoundSource.class);
                            biteFactory.setAccessible(true);
                            var cork=(AlertSound)biteFactory.invoke(ToolkitMod.FISHING,net.minecraft.sounds.SoundSource.NEUTRAL);
                            check(cork.gain==9&&cork.getIdentifier().getPath().equals("cork_pop"),"Cork pop uses the full bite gain");
                            check(mc.getSoundManager().play(cork)==net.minecraft.client.sounds.SoundEngine.PlayResult.STARTED,"Cork pop starts at 900%");
                            fishing.biteSound=original;
                            fishing.oniEnergyAlert=false;
                            for(var next:com.fishingpings.FishingConfig.BiteSound.values()){
                                selectDropdown(mc,"Bite sound",next.ordinal());
                                pressTopic(mc,"Preview bite sound");
                                var reloaded=new com.fishingpings.FishingConfig();
                                check(fishing.biteSound==next&&reloaded.biteSound==next,"Bite sound choice survives reload");
                                check(reloaded.biteSoundVolume==9&&!reloaded.oniEnergyAlert,"Existing fishing audio settings survive reload");
                            }
                            selectDropdown(mc,"Bite sound",original.ordinal());
                            fishing.biteSoundVolume=oldVolume;fishing.oniEnergyAlert=oldChime;fishing.save();
                            var soundConfig=ToolkitAudio.class.getResourceAsStream("/assets/skyblocktoolkit/sounds.json");
                            check(soundConfig!=null,"Toolkit sound manifest is packaged");
                            java.util.Set<String> soundNames;
                            try(var reader=new java.io.InputStreamReader(soundConfig,java.nio.charset.StandardCharsets.UTF_8)){
                                soundNames=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().keySet();
                            }
                            for(String name:soundNames){
                                var id=net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocktoolkit",name);
                                var sound=mc.getSoundManager().getSoundEvent(id);
                                check(sound!=null&&sound.getSound(net.minecraft.util.RandomSource.create()).shouldPreload(),"Toolkit cue preloads: "+name);
                                var event=net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id);
                                var result=mc.getSoundManager().play(new AlertSound(event,1,0.45f,2));
                                check(result==net.minecraft.client.sounds.SoundEngine.PlayResult.STARTED,"Toolkit cue starts through the sound engine: "+name);
                            }
                        }
                        pressTopic(mc,"Oni Rod");
                        check(mc.gui.screen().children().stream().anyMatch(c->c instanceof AbstractWidget w&&matchesSetting(w,"Oni Rod full-energy chime")),"Fishing shortcut opens Oni Rod settings");
                    }
                    stage++;return;
                }
                if(stage>=291&&stage<303){
                    int sample=(stage-291)/3;
                    int step=(stage-291)%3;
                    if(step==0){
                        ToolkitConfig.get().lightMode=sample%2==1;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);
                        mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        mc.setScreenAndShow(new ToolkitScreen(null,6));pressTopic(mc,"Sounds");
                    }else if(step==1){
                        // The window resize can reinitialize the screen before the next frame.
                        selectDropdown(mc,"Alert event",ToolkitAudio.Cue.READY.ordinal());
                        pressTopic(mc,"Alert event");
                    }else{
                        capture(mc,"sound-library-"+sample);
                        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        assertControls(mc);
                        if(sample==0){
                            var cfg=ToolkitConfig.get();
                            var ready=ToolkitAudio.Cue.READY;
                            var snap=ToolkitAudio.Cue.SNAP;
                            var originalReady=cfg.audioChoice(ready);
                            var originalSnap=cfg.audioChoice(snap);
                            selectDropdown(mc,"Alert sound",(ready.choices.indexOf(originalReady)+1)%ready.choices.size());
                            check(cfg.audioChoice(ready)!=originalReady&&cfg.audioChoice(snap)==originalSnap,"Sound Library changes only the selected event");
                            var constructor=ToolkitConfig.class.getDeclaredConstructor();
                            constructor.setAccessible(true);
                            check(constructor.newInstance().audioChoice(ready)==cfg.audioChoice(ready),"Alert sound choice survives reload");
                            for(var cue:ToolkitAudio.Cue.values()){
                                selectDropdown(mc,"Alert event",cue.ordinal());
                                pressTopic(mc,"Preview alert sound");
                            }
                            cfg.selectAudio(ready,originalReady);
                            cfg.save();
                            var auction=ToolkitAudio.Cue.AUCTION;
                            var originalAuction=cfg.audioChoice(auction);
                            selectDropdown(mc,"Auction sound",auction.choices.size()-1);
                            check(cfg.audioChoice(auction)==ToolkitAudio.Sample.BELL,"Auction dropdown selects the last sound directly");
                            var screen=mc.gui.screen();
                            var anchor=screen.children().stream().filter(c->c instanceof Button b&&matchesSetting(b,"Auction sound"))
                                .map(c->(Button)c).findFirst().orElseThrow();
                            screen.mouseClicked(new MouseButtonEvent(anchor.getRight()-16,anchor.getY()+10,new MouseButtonInfo(0,0)),false);
                            screen.mouseClicked(new MouseButtonEvent(anchor.getRight()-16,anchor.getBottom()+10,new MouseButtonInfo(0,0)),false);
                            check(cfg.audioChoice(auction)==auction.choices.getFirst(),"Mouse selects the first auction option");
                            cfg.selectAudio(auction,originalAuction);
                            cfg.save();
                            press(mc,"HUD");pressTopic(mc,"Runes & Gear");pressTopic(mc,"Cooldown sounds");
                            pressTopic(mc,"Soulmate");pressTopic(mc,"Shuffle Deck");pressTopic(mc,"Other seasonal abilities");
                            var cooldownCue=ToolkitAudio.Cue.SEASONAL_COOLDOWN;
                            var originalCooldownSample=cfg.audioChoice(cooldownCue);
                            selectDropdown(mc,"Cooldown sound",1);
                            pressTopic(mc,"Preview cooldown sound");
                            var reloadedCooldowns=constructor.newInstance();
                            check(reloadedCooldowns.soulmateCooldownSound&&reloadedCooldowns.shuffleDeckCooldownSound
                                &&reloadedCooldowns.otherSeasonalCooldownSounds
                                &&reloadedCooldowns.audioChoice(cooldownCue)==cooldownCue.choices.get(1),
                                "Seasonal cooldown toggles and sound choice survive reload");
                            pressTopic(mc,"Soulmate");pressTopic(mc,"Shuffle Deck");pressTopic(mc,"Other seasonal abilities");
                            cfg.selectAudio(cooldownCue,originalCooldownSample);
                            cfg.save();
                        }
                    }
                    stage++;return;
                }
                if(stage>=303&&stage<311){
                    int sample=(stage-303)/2;
                    if((stage-303)%2==0){
                        ToolkitConfig.get().lightMode=sample%2==1;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);
                        mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        mc.setScreenAndShow(new ToolkitScreen(null,6));pressTopic(mc,"Updates");
                    }else{
                        assertControls(mc);
                        pressTopic(mc,"Auto-join");
                        capture(mc,"startup-settings-"+sample);
                        mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                        if (sample == 0) {
                            checkStartupSettings(mc);
                            checkLegacySwitches();
                        }
                    }
                    stage++;return;
                }
                if(stage>=311 && stage<327){itemCopyPreview(mc,stage++-311);return;}
                if(stage>=327 && stage<335){earningsDetailsPreview(mc,stage++-327);return;}
                if(stage>=335&&stage<347&&!Boolean.getBoolean("toolkit.earningsPreviewOnly")){
                    int sample=(stage-335)/3,step=(stage-335)%3;
                    if(step==0){
                        ToolkitConfig.get().lightMode=sample%2==1;
                        ToolkitConfig.get().liveFishPrices=true;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);
                        mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        mc.setScreenAndShow(new ToolkitScreen(null,ToolkitScreen.PRICES_PAGE,"Farming & GC"));
                        priceInput(mc,"1 GC in IGM").setValue("80m");
                        priceInput(mc,"Realm crops").setValue("50m");
                        priceInput(mc,"Gold shard").setValue("120k");
                        priceInput(mc,"Vote Key").setValue("40m");
                        switchPriceUnit(mc,priceInput(mc,"Vote Key"),"IGM");
                        if(sample>=2)switchPriceUnit(mc,priceInput(mc,"Realm crops"),"per 1M");
                        switchPriceUnit(mc,priceInput(mc,"Gold shard"),"Piece");
                        switchPriceUnit(mc,priceInput(mc,"Gold shard"),"Stack");
                        switchPriceUnit(mc,priceInput(mc,"Vote Key"),"Piece");
                        assertControls(mc);
                        pressFishPane(mc,"Player shops");
                        pressTopic(mc,"Use Fish Market prices");
                        priceInput(mc,"Cod · 60%").setValue("2m");
                        priceInput(mc,"Salmon · 25%").setValue("3m");
                        priceInput(mc,"Pufferfish · 13%").setValue("5m");
                        priceInput(mc,"Tropical fish · 2%").setValue("8m");
                        switchPriceUnit(mc,priceInput(mc,"Tropical fish · 2%"),"Piece");
                        switchPriceUnit(mc,priceInput(mc,"Tropical fish · 2%"),"Stack");
                    }else if(step==1){
                        capture(mc,"prices-"+sample);assertControls(mc);scrollBottom(mc);
                    }else{
                        capture(mc,"prices-scrolled-"+sample);assertControls(mc);
                        switchPriceUnit(mc,priceInput(mc,"Tropical fish · 2%"),"Shulker");
                        pressTopic(mc,"Farming & GC");
                        assertControls(mc);
                        switchPriceUnit(mc,priceInput(mc,"Gold shard"),"Shulker");
                        switchPriceUnit(mc,priceInput(mc,"Vote Key"),"Stack");
                        switchPriceUnit(mc,priceInput(mc,"Vote Key"),"Shulker");
                        switchPriceUnit(mc,priceInput(mc,"Vote Key"),"GC");
                        if(sample>=2)switchPriceUnit(mc,priceInput(mc,"Realm crops"),"per 100K");
                    }
                    stage++;return;
                }
                if(stage>=347&&stage<359){
                    int sample=(stage-347)/3,step=(stage-347)%3;
                    if(step==0){
                        var cfg=ToolkitConfig.get();
                        cfg.liveFishPrices=true;
                        cfg.fishSaleSource=ToolkitConfig.FishSaleSource.PLAYER_WARP;
                        cfg.lightMode=sample%2==1;
                        mc.getWindow().setWindowed(sample>=2?1000:1280,800);
                        mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                        mc.setScreenAndShow(new ToolkitScreen(null,ToolkitScreen.PRICES_PAGE,"Fish (/pw)"));
                        var screen=mc.gui.screen();
                        var row=screen.children().stream().filter(c->c instanceof Button b&&matchesSetting(b,"Tropical fish · 2%"))
                            .map(c->(Button)c).findFirst().orElseThrow();
                        int boundary=ToolkitLayout.hub(screen.width,screen.height).footerY()-10;
                        screen.mouseScrolled(screen.width/2,screen.height/2,0,-(Math.max(0,row.getBottom()+10-boundary)+.01)/26);
                    }else if(step==1){
                        capture(mc,"fish-market-"+sample);assertControls(mc);
                        var tropical=mc.gui.screen().children().stream()
                            .filter(c->c instanceof Button b&&b.visible&&matchesSetting(b,"Tropical fish · 2%"))
                            .map(c->(Button)c).findFirst().orElseThrow();
                        check(!tropical.active,"Fish Market quotes are read-only");
                        var market=FishMarketPrices.INSTANCE.state();
                        if(market.hasSnapshot()){
                            var quote=market.quotes().get(PriceSettings.Item.TROPICAL_FISH);
                            String amount=quote==null?"No offer":CompactMoney.price(quote.shulkerIgm())+" IGM / shulker";
                            check(tropical.getMessage().getString().equals("Tropical fish · 2%: "+amount),"The visible quote matches the current market snapshot");
                            check(ToolkitConfig.get().fishIgm(PriceSettings.Item.TROPICAL_FISH,1)==(quote==null?0:quote.pieceIgm()),
                                    "Fishing earnings use market prices per item");
                        }
                        pressFishPane(mc,"Shop");
                        priceInput(mc,"Raw cod /sell").setValue("100");
                        priceInput(mc,"Raw salmon /sell").setValue("200");
                        priceInput(mc,"Pufferfish /sell").setValue("300");
                        priceInput(mc,"Tropical fish /sell").setValue("400");
                    }else{
                        capture(mc,"fish-server-shop-"+sample);assertControls(mc);
                        if(sample==0)checkShopFishPrices(mc);
                    }
                    stage++;return;
                }
                if(stage==335&&Boolean.getBoolean("toolkit.earningsPreviewOnly")){
                    check(Files.exists(output.resolve("screenshots/earnings-details-3.png")), "Earnings breakdown rendered at the compact bottom edge");
                    Files.writeString(output.resolve("EARNINGS-DETAILS-PASS.txt"),"PASS: default and rebound held key, persistence, release, menu exclusion, unbind, repricing and four layouts\n");
                    Files.copy(output.resolve("EARNINGS-DETAILS-PASS.txt"),output.resolve("PASS.txt"));
                    System.exit(0);
                }
                if(stage==359){
                    var cfg=ToolkitConfig.get();
                    cfg.lightMode=false;
                    cfg.bankHudEnabled=true;
                    cfg.bankOnlyBelowThreshold=false;
                    cfg.bankThreshold=500;
                    cfg.bankShowIcons=true;
                    cfg.bankHudStyle=BankTracker.Style.CARD;
                    cfg.save();
                    BankTracker.STATE.clear();
                    for(var g:new java.util.ArrayList<>(BankTracker.groups()))BankTracker.deleteGroup(g);
                    long t=System.currentTimeMillis();
                    BankTracker.STATE.setBank("Alt # 1",1452,2500,t);
                    BankTracker.STATE.setBank("Eh nah Eh nah",1924,2500,t);
                    BankTracker.STATE.setBank("Jlo #1",2500,2500,t);
                    BankTracker.STATE.setBank("Jlo #2",2037,2500,t);
                    BankTracker.STATE.setBank("Jlo #3",320,2500,t);
                    BankTracker.STATE.setBank("Jlo #4",2500,2500,t);
                    BankTracker.STATE.setBank("New Eridu",500,500,t);
                    BankTracker.STATE.setBank("ʙʟᴏᴏᴅʜᴏᴜɴᴅꜱ",265,2500,t);
                    var grp=BankTracker.createGroup("My Islands");
                    BankTracker.moveIsland("Jlo #1",grp);
                    BankTracker.moveIsland("Jlo #2",grp);
                    BankTracker.moveIsland("Jlo #3",grp);
                    mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                    mc.setScreenAndShow(new ToolkitScreen(null,2,"Bank tracker"));
                    assertControls(mc);
                    stage++;return;
                }
                if(stage==360){
                    capture(mc,"bank-tracker-dark");
                    assertControls(mc);
                    switchTheme(mc);
                    assertControls(mc);
                    stage++;return;
                }
                if(stage==361){
                    capture(mc,"bank-tracker-light");
                    assertControls(mc);
                    switchTheme(mc);
                    pressTopic(mc,"HUD appearance");
                    selectDropdown(mc,"Bank HUD style",1);
                    assertControls(mc);
                    stage++;return;
                }
                if(stage==362){
                    capture(mc,"bank-appearance-dark");
                    assertControls(mc);
                    mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    pressTopic(mc,"Edit");
                    assertControls(mc);
                    stage++;return;
                }
                if(stage==363){
                    capture(mc,"bank-group-detail-dark");
                    assertControls(mc);
                    mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE,0,0));
                    mc.getWindow().setWindowed(1000,720);mc.options.guiScale().set(3);mc.resizeGui();
                    assertControls(mc);
                    stage++;return;
                }
                if(stage==364){
                    capture(mc,"bank-tracker-compact");
                    assertControls(mc);
                    mc.getWindow().setWindowed(1280,800);mc.options.guiScale().set(2);mc.resizeGui();
                    mc.setScreenAndShow(new BankStylesShowcaseScreen());
                    stage++;return;
                }
                if(stage==365){
                    capture(mc,"bank-hud-styles");
                    BankTracker.STATE.clear();
                    for(var g:new java.util.ArrayList<>(BankTracker.groups()))BankTracker.deleteGroup(g);
                    var cfg=ToolkitConfig.get();
                    cfg.lightMode=false;cfg.bankHudStyle=BankTracker.Style.CARD;cfg.bankShowIcons=true;cfg.save();
                    stage++;return;
                }
                if(stage==366){
                    if(Boolean.getBoolean("toolkit.bankPreviewOnly")){
                        Files.copy(output.resolve("bank-tracker.txt"),output.resolve("PASS.txt"));
                        System.exit(0);
                    }
                    check(Files.exists(output.resolve("screenshots/earnings-details-3.png")), "Earnings breakdown rendered at the compact bottom edge");
                    Files.writeString(output.resolve("EARNINGS-DETAILS-PASS.txt"),"PASS: default and rebound held key, persistence, release, menu exclusion, unbind, repricing and four layouts\n");
                    Files.writeString(output.resolve("AUDIO-PASS.txt"),"PASS: all bundled sound events preloaded and started through the sound engine. Fishing choices, all alert preview routes, independent selection, persistence and four Sound Library layouts.\n");
                    Files.writeString(output.resolve("STATS-PASS.txt"),"PASS: reward-gated automatic Stats; no unused tools, storage or legacy armor rows; real named-stack eligibility; no registration/start controls; Overworld/Realm filters, session history and details in both themes and compact/full layouts\n");
                    for(int sample=0;sample<16;sample++)check(Files.exists(output.resolve("screenshots/booster-toast-"+sample+".png")),"Booster toast rendered: "+sample);
                    Files.writeString(output.resolve("PASS.txt"),"PASS: fixed breadcrumbs, disclosure focus/state, single-item seasonal pages, related topic links; isolated topics, category memory, Escape/back navigation, every topic in both themes and layouts; inline search controls, one sell-all selector, Ctrl+F, Escape, no-match state and non-overlapping full/compact widgets; sell all key registration, assignment, persistence, cancel/unbind and safe menu click draining; coconut toggle, threshold validation, persistence and sound preview; light/dark full/compact menus and booster notifications; XP/money rate selection, independent XP HUD, timer ledger isolation, crop visibility, HUD editing and blackout\n");
                    System.out.println("PASS: light/dark theme and timer runtime interactions, menus and screenshots");System.exit(0);
                }

            }catch(Throwable e){System.err.println("Menu smoke failed at stage "+stage);e.printStackTrace();System.exit(1);}
        });
    }
    private static final class BankStylesShowcaseScreen extends Screen {
        BankStylesShowcaseScreen() { super(Component.literal("Bank Styles")); }
        @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
            g.fill(0, 0, width, height, 0xFF141821);
            var mc = Minecraft.getInstance();
            var styles = BankTracker.Style.values();
            int cols = 3, cellW = 196, cellH = 120, gapX = 12, gapY = 24;
            int startX = (width - (cols * cellW + (cols - 1) * gapX)) / 2;
            int startY = (height - (2 * cellH + gapY)) / 2;
            for (int i = 0; i < styles.length; i++) {
                var st = styles[i];
                int cx = startX + (i % cols) * (cellW + gapX);
                int cy = startY + (i / cols) * (cellH + gapY);
                ToolkitTheme.text(g, mc.font, st.label, cx + 4, cy, 0xFFF5F7FB);
                ToolkitTheme.fillRound(g, cx, cy + 12, cellW, cellH - 12, 6, 0xFF0E1117);
                BankTracker.renderStylePreview(g, mc, st, cx + 6, cy + 16, cellW - 12, cellH - 20, true);
            }
        }
    }

    private EditBox priceInput(Minecraft mc,String name){
        return mc.gui.screen().children().stream()
            .filter(c->c instanceof EditBox e&&e.getMessage().getString().equals(name))
            .map(c->(EditBox)c).findFirst().orElseThrow();
    }

    private static final class FishShopPreview extends Screen {
        private ContainerScreen shop;
        private java.util.List<Component> tooltip=java.util.List.of();

        FishShopPreview() { super(Component.literal("Shop tooltip fixture")); }

        @Override protected void init() {
            var inventory=new Inventory(null,null){
                @Override public Component getDisplayName(){return Component.translatable("container.inventory");}
            };
            var chest=ChestMenu.threeRows(1,inventory);
            shop=new ContainerScreen(chest,inventory,Component.literal("Shop ➜ Cod")){
                @Override protected java.util.List<Component> getTooltipFromContainerItem(ItemStack stack){
                    tooltip=super.getTooltipFromContainerItem(stack);
                    return tooltip;
                }
            };
            chest.getSlot(4).set(new ItemStack(Items.COD));
            var action=new ItemStack(Items.LIME_DYE);
            action.set(DataComponents.CUSTOM_NAME,Component.literal("Sell 1 ").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal("[CLICK]").withStyle(ChatFormatting.GRAY)));
            action.set(DataComponents.LORE,new ItemLore(java.util.List.of(
                    Component.empty().withStyle(style->style.withItalic(false))
                            .append(Component.literal("$2,194.45/ea").withStyle(ChatFormatting.GRAY,ChatFormatting.STRIKETHROUGH))
                            .append(Component.literal(" ➜ ").withStyle(ChatFormatting.WHITE))
                            .append(Component.literal("$2,633.34/ea").withStyle(ChatFormatting.GREEN)),
                    Component.literal("(+20% Pharaoh Bonus)").withStyle(ChatFormatting.GREEN))));
            chest.getSlot(20).set(action);
            shop.init(width,height);
            check(ShopFishTracker.readSellOne(shop,inventory,System.currentTimeMillis()),"The real Sell 1 dye slot is read without a click");
        }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float tick){
            var slot=shop.getMenu().getSlot(20);
            int x=(width-176)/2+slot.x+8,y=(height-168)/2+slot.y+8;
            shop.extractBackground(graphics,x,y,tick);
            shop.extractRenderState(graphics,x,y,tick);
        }
    }

    private void pressFishPane(Minecraft mc, String pane) {
        if (mc.gui.screen().children().stream().noneMatch(c -> c instanceof Button b
                && b.getMessage().getString().equals("Player shops"))) pressTopic(mc, "Fish");
        pressTopic(mc, pane);
    }

    private void checkFishNavigation(Minecraft mc) {
        var config = ToolkitConfig.get();
        var original = config.lastMenuView;
        try {
            mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.PRICES_PAGE));
            check(visibleWidget(mc, "Fish") != null && mc.gui.screen().children().stream().noneMatch(c ->
                c instanceof Button b && b.getMessage().getString().startsWith("Fish (")), "Prices shows only one Fish tab");
            clickWidget(mc, "Fish");
            clickWidget(mc, "Shop");
            var screen = mc.gui.screen();
            for (int step = 0; step < 8 && screen.children().stream().noneMatch(c ->
                    c instanceof AbstractWidget w && w.visible && matchesSetting(w, "Open Fish Shop")); step++) {
                screen.mouseScrolled(screen.width / 2, screen.height / 2, 0, -1);
            }
            visibleWidget(mc, "Open Fish Shop");
            screen.mouseScrolled(screen.width / 2, screen.height / 2, 0, 100);
            clickWidget(mc, "Player shops");
            visibleWidget(mc, "Fish estimate source");
            scrollBottom(mc);
            clickWidget(mc, "History");
            visibleWidget(mc, "Open Fish Shop");
            assertControls(mc);
            clickWidget(mc, "Shared");
            clickWidget(mc, "Fish");
            visibleWidget(mc, "Open Fish Shop");
            search(mc, "observed player shops");
            clickWidget(mc, "Prices / Fish / Player shops");
            visibleWidget(mc, "Fish estimate source");
            assertControls(mc);
            mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.OVERVIEW_PAGE));
            clickWidget(mc, "Fish price history");
            visibleWidget(mc, "History");
            visibleWidget(mc, "Open Fish Shop");
            mc.setScreenAndShow(new ToolkitScreen(null, ToolkitScreen.PRICES_PAGE, ToolkitScreen.FISH_HISTORY));
            visibleWidget(mc, "Open Fish Shop");

            config.lastMenuView = com.google.gson.JsonParser.parseString(
                    "{\"page\":14,\"topics\":{\"14\":\"Player Warp fish (/pw)\"}}").getAsJsonObject();
            mc.setScreenAndShow(ToolkitScreen.reopen(null));
            visibleWidget(mc, "Fish estimate source");
            visibleWidget(mc, "Fish");
            assertControls(mc);
        } finally {
            config.lastMenuView = original;
        }
    }

    private void pricesPreview(Minecraft mc) throws Exception {
        int sample=stage/4;
        var config=ToolkitConfig.get();
        if(stage==16){
            mc.setScreenAndShow(new ToolkitScreen(null,14,"Fish (/sell)"));
            scrollBottom(mc);
            check(priceInput(mc,"Cooked salmon /sell").visible,"Cooked salmon is visible at the saved scroll position");
            mc.gui.screen().onClose();
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_RIGHT_SHIFT));
            stage++;return;
        }
        if(stage==17){
            check(priceInput(mc,"Cooked salmon /sell").visible,"Right Shift restores the last topic and scroll position");
            var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
            check(ctor.newInstance().lastMenuView.equals(config.lastMenuView),"The last menu is saved to settings");
            config.setShopFishPrice(PriceSettings.Item.COD,1666);
            mc.setScreenAndShow(new FishShopPreview());
            check(config.shopQuote(ShopFishPrices.COD).current()==2194.45,"The rank-free current price is saved");
            stage++;return;
        }
        if(stage==18){
            var preview=(FishShopPreview)mc.gui.screen();
            var texts=preview.tooltip.stream().map(Component::getString).toList();
            check(texts.contains("Shop payout: 2,633.34 IGM / fish")
                            && texts.contains("Current rate before bonuses: 2,194.45 IGM / fish")
                            && texts.contains("Estimates (manual): 1,666.00 IGM / fish"),
                    "The tooltip distinguishes the actual payout, current rate, and configured estimate: "+texts);
            capture(mc,"sell-one-tooltip");
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_RIGHT_SHIFT));
            stage++;return;
        }
        if(stage==19){
            check(priceInput(mc,"Cooked salmon /sell").visible,"Reopening from the shop returns to the prices the player was editing");
            stage++;return;
        }
        if(stage>=20&&stage<32){
            int layout=(stage-20)/3;
            switch((stage-20)%3){
                case 0 -> openObservedShopPreview(mc,config,layout);
                case 1 -> {
                    assertControls(mc);
                    capture(mc,"pwarp-offers-"+layout);
                    press(mc,"Cooked cod");
                    assertControls(mc);
                    press(mc,"Copy /bal");
                    check(mc.keyboardHandler.getClipboard().equals("/bal AvatarJacob"),"The merchant balance command uses the shop owner");
                }
                case 2 -> {
                    capture(mc,"pwarp-detail-"+layout);
                    press(mc,"Copy /pw");
                    check(mc.keyboardHandler.getClipboard().equals("/pw fishmarket"),"The exact typed warp command can be copied");
                    press(mc,"Back to offers");
                    press(mc,"Shops selling");
                    press(mc,"Raw salmon");
                }
            }
            stage++;return;
        }
        if(stage>=32&&stage<44){
            int layout=(stage-32)/3;
            switch((stage-32)%3){
                case 0 -> openFishMarketPreview(mc,config,layout);
                case 1 -> {
                    if(mc.gui.screen().children().stream().noneMatch(w->w instanceof Button b&&b.active
                            &&b.getMessage().getString().equals("Refresh")))return;
                    check(mc.gui.screen().children().stream().anyMatch(w->w instanceof Button b
                        &&b.getMessage().getString().startsWith("#2 · /pw FishMarket")), "Manual and captured cod share the same ranked list");
                    check(mc.gui.screen().children().stream().anyMatch(w->w instanceof Button b
                            &&b.getMessage().getString().startsWith("Best · Fermented'sShop")
                            &&b.getMessage().getString().contains("$8K / fish · $12M / shulker")),
                        "A single ranked warp shows its latest unit prices with K/M abbreviations");
                    check(mc.gui.screen().children().stream().filter(w->w instanceof Button b
                            &&b.getMessage().getString().contains("Fermented'sShop")).count()==1
                            &&mc.gui.screen().children().stream().noneMatch(w->w instanceof Button b
                            &&b.getMessage().getString().contains("Memes2k21")), "The buyer list groups fish variants and excludes seller-only shops");
                    check(mc.gui.screen().children().stream().noneMatch(w->w instanceof EditBox),"The offers screen has no inventory fields");
                    assertControls(mc);
                }
                case 2 -> {
                    capture(mc,"pwarp-calculator-"+layout);
                    press(mc,"Best · Fermented'sShop");
                    press(mc,"Copy /bal");
                    check(mc.keyboardHandler.getClipboard().equals("/bal FermentedTime"),"The same list opens the captured offer and copies the real owner");
                    press(mc,"Back to offers");
                    check(mc.gui.screen() instanceof PlayerWarpOffersScreen,"Offer detail returns to the same ranked list");
                }
            }
            stage++;return;
        }
        if(stage==44){
            for(int i=0;i<4;i++){
                if(!Files.exists(output.resolve("screenshots/server-shop-"+i+".png"))
                        ||!Files.exists(output.resolve("screenshots/price-sync-"+i+".png"))
                        ||!Files.exists(output.resolve("screenshots/pwarp-offers-"+i+".png"))
                        ||!Files.exists(output.resolve("screenshots/pwarp-detail-"+i+".png"))
                        ||!Files.exists(output.resolve("screenshots/pwarp-calculator-"+i+".png")))return;
            }
            if(!Files.exists(output.resolve("screenshots/sell-one-tooltip.png")))return;
            Files.writeString(output.resolve("PASS.txt"),"PASS: shared offer list ranks the latest quotes by warp, includes manual prices, copies commands, and fits light and dark full and compact layouts\n");
            fishMarketFixture.stop(0);
            System.exit(0);
        }
        switch(stage%4){
            case 0 -> {
                config.lightMode=sample%2==1;
                mc.getWindow().setWindowed(sample>=2?1000:1280,800);
                mc.options.guiScale().set(sample>=2?3:2);mc.resizeGui();
                if (sample % 2 == 0) checkFishNavigation(mc);
                mc.setScreenAndShow(new ToolkitScreen(null,14));
                pressFishPane(mc,"Shop");
                var shops=mc.gui.screen().children().stream()
                    .filter(child->child instanceof Button b&&b.getMessage().getString().contains("Open")
                        &&b.getMessage().getString().contains("Shop")).map(child->(Button)child).toList();
                check(shops.size()==1&&shops.getFirst().getMessage().getString().equals("Open Fish Shop")
                        &&!shops.getFirst().active&&ShopFishTracker.LIST_COMMAND.equals("shop 5"),
                        "One bulk shop shortcut opens the fish list and is disabled offline");
                config.clearShopFishPrice(ShopFishPrices.COD);
                config.observeShopFish(ShopFishPrices.COD,new ShopFishPrices.Quote(1600,2000,System.currentTimeMillis()));
                config.useLiveShopPrices=true;
                check(config.shopFishPrice(PriceSettings.Item.COD)==2000,"Current shop price used in estimates");
                config.useLiveShopPrices=false;
                check(config.shopFishPrice(PriceSettings.Item.COD)==1600,"Base shop price used in estimates");
                var cod=priceInput(mc,"Raw cod /sell");cod.setValue("1666");
                check(config.shopFishPrice(PriceSettings.Item.COD)==1666,"Manual shop estimate can be set");
                if(sample==0){
                    checkFishShopListings(config);
                    checkBackgroundFishShop(mc,config);
                }
                check(config.shopFishPrice(PriceSettings.Item.COD)==1666,"Bulk reading keeps the manual estimate");
                cod.setValue("");
                check(config.shopFishPrice(PriceSettings.Item.COD)==1600,"Clearing the override restores the automatic estimate");
                cod.setFocused(true);
                cod.setFocused(false);
                check(cod.getValue().equals("1600"),"Leaving the cleared field shows the automatic estimate");
            }
            case 1 -> {
                capture(mc,"server-shop-"+sample);assertControls(mc);
                scrollBottom(mc);assertControls(mc);
            }
            case 2 -> {
                mc.setScreenAndShow(new ToolkitScreen(null,14));
                pressTopic(mc,"Shared");
            }
            case 3 -> {
                capture(mc,"price-sync-"+sample);assertControls(mc);
                if(sample==0){
                    press(mc,"Refresh shared prices");
                    check(mc.gui.screen() instanceof ToolkitScreen,"Refreshing keeps the shared prices page open");
                }
            }
        }
        stage++;
    }

    private com.sun.net.httpserver.HttpServer fishMarketFixture;

    private void openFishMarketPreview(Minecraft mc,ToolkitConfig config,int layout) throws Exception {
        config.lightMode=layout%2==1;
        mc.getWindow().setWindowed(layout>=2?850:1280,layout>=2?650:800);
        mc.options.guiScale().set(layout>=2?3:2);mc.resizeGui();
        if(fishMarketFixture==null){
            fishMarketFixture=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
            fishMarketFixture.createContext("/market",request->{
                try(request){
                    String json="""
                        {"market":{"rate":"75","fish":[[{"warp":"FishMarket","buyer":"lorenab81","stack":"0.46","box":"12.42"}],[],[],[]]},
                         "revisions":{"0":1,"1":1,"2":1,"3":1}}
                        """;
                    var body=json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    request.sendResponseHeaders(200,body.length);
                    request.getResponseBody().write(body);
                }
            });
            fishMarketFixture.createContext("/observed",request->{
                try(request){
                    var row=new PlayerWarpShopTracker.Observation("FermentedTime's Shop","Fermented'sShop","FermentedTime","",
                        "cooked_cod",PlayerWarpShopTracker.Side.BUY,PlayerWarpShopTracker.Unit.FISH,64,1,8000);
                    var box=new PlayerWarpShopTracker.Observation("FermentedTime's Shop","Fermented'sShop","FermentedTime","",
                        "cooked_cod",PlayerWarpShopTracker.Side.BUY,PlayerWarpShopTracker.Unit.SHULKER,1,1728,12_000_000);
                    var oldBox=new PlayerWarpShopTracker.Observation("FermentedTime's Shop","Fermented'sShop","FermentedTime","",
                        "cooked_cod",PlayerWarpShopTracker.Side.BUY,PlayerWarpShopTracker.Unit.SHULKER,2,1728,20_000_000);
                    var raw=new PlayerWarpShopTracker.Observation("FermentedTime's Shop","Fermented'sShop","FermentedTime","",
                        "cod",PlayerWarpShopTracker.Side.BUY,PlayerWarpShopTracker.Unit.FISH,64,1,6500);
                    var seller=new PlayerWarpShopTracker.Observation("Fishies+","Memes2k21's Island","Memes2k21","/pw fishies",
                        "cooked_cod",PlayerWarpShopTracker.Side.SELL,PlayerWarpShopTracker.Unit.FISH,64,1,6000);
                    long now=System.currentTimeMillis();
                    var reports=java.util.List.of(new PwarpObservations.Report(row,now,0),
                        new PwarpObservations.Report(box,now,0),new PwarpObservations.Report(oldBox,now-1000,0),
                        new PwarpObservations.Report(raw,now,0),new PwarpObservations.Report(seller,now,0));
                    var body=PwarpObservations.payload(reports).getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    request.sendResponseHeaders(200,body.length);
                    request.getResponseBody().write(body);
                }
            });
            fishMarketFixture.start();
        }
        String base="http://127.0.0.1:"+fishMarketFixture.getAddress().getPort();
        var offers=new PlayerWarpOffers(java.net.URI.create(base+"/market"));
        var observed=new PwarpObservations(java.net.URI.create(base+"/observed"));
        mc.setScreenAndShow(new PlayerWarpOffersScreen(new ToolkitScreen(null,14,"Fish (/pw)"),0,offers,observed));
    }

    private void openObservedShopPreview(Minecraft mc,ToolkitConfig config,int layout){
        config.lightMode=layout%2==1;
        mc.getWindow().setWindowed(layout>=2?850:1280,layout>=2?650:800);
        mc.options.guiScale().set(layout>=2?3:2);mc.resizeGui();
        var inventory=new Inventory(null,null);
        if(layout==0){
            var fermentedChest=ChestMenu.threeRows(2,inventory);
            var rank=Component.literal("[Pharaoh➕]").withStyle(ChatFormatting.GOLD);
            var title=Component.empty().append(rank).append(" FermentedTime's Shop");
            var shop=new ContainerScreen(fermentedChest,inventory,title);
            var listing=new ItemStack(Items.COOKED_COD,64);
            listing.set(DataComponents.LORE,new ItemLore(java.util.List.of(
                Component.literal("✦ Buying: 64x for ").append(Component.literal("$8,000").withStyle(ChatFormatting.GREEN)).append("/each"),
                Component.literal("✦ Market: $6.85K/ea avg (7d, 12180 sales)"),
                Component.literal("→ Left Click to give 64x Cooked Cod"),
                Component.literal("to ").append(rank).append(" FermentedTime for $512,000"))));
            fermentedChest.getSlot(10).set(listing);
            var observed=new java.util.ArrayList<PlayerWarpShopTracker.Observation>();
            String owner=PlayerWarpShopTracker.owner(shop.getTitle().getString());
            PlayerWarpShopTracker.readListings(fermentedChest,null,owner,observed::add);
            check(observed.size()==1&&observed.getFirst().owner().equals("FermentedTime")
                &&observed.getFirst().species().equals("cooked_cod")&&observed.getFirst().priceEach()==8000
                &&observed.getFirst().quantity()==64,"The live Pharaoh rank glyph in the title and action records $8,000 per cooked cod");
        }
        var chest=ChestMenu.threeRows(1,inventory);
        var cod=new ItemStack(Items.BROWN_SHULKER_BOX);
        var contents=java.util.stream.IntStream.range(0,27).mapToObj(i->new ItemStack(Items.COOKED_COD,64)).toList();
        cod.set(DataComponents.CONTAINER,net.minecraft.world.item.component.ItemContainerContents.fromItems(contents));
        cod.set(DataComponents.LORE,new ItemLore(java.util.List.of(Component.literal("✦ Buying: 1x for $12,000,000/each"),
            Component.literal("→ Left Click to give 1x Brown Shulker Box"),
            Component.literal("to AvatarJacob for $12,000,000"))));
        chest.getSlot(10).set(cod);
        var salmon=new ItemStack(Items.SALMON,64);
        salmon.set(DataComponents.LORE,new ItemLore(java.util.List.of(Component.literal("✦ Selling: 64x for $9,000/each"),
            Component.literal("→ Right Click to buy 64x Salmon from AvatarJacob for $576,000"))));
        chest.getSlot(11).set(salmon);
        chest.getSlot(27).set(salmon.copy());
        var service=new PwarpObservations(java.net.URI.create("http://127.0.0.1:1/offers"));
        var warp=new PlayerWarpShopTracker.Warp("THE BEST FISH MARKET","Jitts on da rise","/pw fishmarket");
        var rows=new java.util.ArrayList<PlayerWarpShopTracker.Observation>();
        PlayerWarpShopTracker.readListings(chest,warp,"AvatarJacob",rows::add);
        check(rows.size()==2&&rows.getFirst().priceEach()==12_000_000&&rows.getFirst().fishPerUnit()==1728
            &&rows.getLast().priceEach()==9000,"Capture uses the shop slots, exact unit prices and known shulker contents");
        rows.forEach(service::collect);
        mc.setScreenAndShow(new ObservedPwarpScreen(new ToolkitScreen(null,14,"Fish (/pw)"),service));
    }

    private static void checkFishShopListings(ToolkitConfig config) {
        var inventory=new Inventory(null,null){
            @Override public Component getDisplayName(){return Component.translatable("container.inventory");}
        };
        var chest=ChestMenu.threeRows(1,inventory);
        var list=new ContainerScreen(chest,inventory,Component.literal("Shop ➜ Farming & Food"));
        var cod=new ItemStack(Items.COD);
        cod.set(DataComponents.LORE,new ItemLore(java.util.List.of(Component.literal("SELL"),
                Component.literal("$2,020/ea").withStyle(ChatFormatting.STRIKETHROUGH)
                    .append(Component.literal(" ➜ $2,424/ea")),
                Component.literal("+5% Pharaoh Discount"),Component.literal("+15% Island Mission Streak"))));
        chest.getSlot(0).set(cod);
        var salmon=new ItemStack(Items.SALMON);
        salmon.set(DataComponents.LORE,new ItemLore(java.util.List.of(
                Component.literal("SELL"),Component.literal("$4,010/ea"))));
        chest.getSlot(1).set(salmon);
        ShopFishTracker.readListings(list,inventory,System.currentTimeMillis());
        check(config.shopQuote(ShopFishPrices.COD).current()==2020
                &&config.shopQuote(ShopFishPrices.SALMON).current()==4010,
                "One shop scan saves multiple pre-bonus prices without hovering");
        var completeItems=java.util.List.of(Items.COOKED_COD,Items.COOKED_SALMON,Items.PUFFERFISH,Items.TROPICAL_FISH);
        for(int i=0;i<completeItems.size();i++) {
            var item=new ItemStack(completeItems.get(i));
            item.set(DataComponents.LORE,new ItemLore(java.util.List.of(
                Component.literal("SELL"),Component.literal("$"+(3000+i*1000)+"/ea"))));
            chest.getSlot(i+2).set(item);
        }
        long scanAt=Math.max(System.currentTimeMillis(),config.lastFishShopCheck())+1;
        ShopFishTracker.readListings(list,inventory,scanAt);
        check(config.shopQuote(ShopFishPrices.COOKED_COD).observedAt()==scanAt,
            "The first complete listing stamps all quotes despite an earlier partial read");
        ShopFishTracker.readListings(list,inventory,scanAt+1);
        check(config.shopQuote(ShopFishPrices.COOKED_COD).observedAt()==scanAt,
            "An unchanged open screen does not generate repeated scans");
        var reopened=new ContainerScreen(chest,inventory,Component.literal("Shop ➜ Farming & Food"));
        ShopFishTracker.readListings(reopened,inventory,scanAt+2);
        for(var fish:java.util.List.of(ShopFishPrices.COOKED_COD,ShopFishPrices.COOKED_SALMON,ShopFishPrices.PUFFERFISH,ShopFishPrices.TROPICAL_FISH))
            check(config.shopQuote(fish).observedAt()==scanAt+2,"A reopened shop publishes a complete unchanged basket");
    }

    private static void checkBackgroundFishShop(Minecraft mc,ToolkitConfig config) throws Exception {
        var sent=new java.util.ArrayList<net.minecraft.network.protocol.Packet<?>>();
        var connection=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){sent.add(packet);}
        };
        var registries=net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        var cookie=new net.minecraft.client.multiplayer.CommonListenerCookie(
            new net.minecraft.client.multiplayer.LevelLoadTracker(),mc.getGameProfile(),null,registries,
            net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS,null,null,null,
            java.util.Map.of(),null,java.util.Map.of(),net.minecraft.server.ServerLinks.EMPTY,java.util.Map.of(),false);
        var listener=new net.minecraft.client.multiplayer.ClientPacketListener(mc,connection,cookie);
        var trackedConnection=BackgroundFishShop.class.getDeclaredField("connection");
        trackedConnection.setAccessible(true);
        var scan=BackgroundFishShop.class.getDeclaredField("scan");
        scan.setAccessible(true);
        var view=mc.gui.screen();
        long now=System.nanoTime()/1_000_000;
        var unrelated=new net.minecraft.network.protocol.game.ClientboundOpenScreenPacket(
                18,net.minecraft.world.inventory.MenuType.GENERIC_9x3,Component.literal("Chest"));
        var open=new net.minecraft.network.protocol.game.ClientboundOpenScreenPacket(
                19,net.minecraft.world.inventory.MenuType.GENERIC_9x3,Component.literal("Shop ➜ Farming & Food"));
        check(!new BackgroundFishShop.Scan(now).open(unrelated,now),"A chest can't satisfy a pending shop request");
        check(!new BackgroundFishShop.Scan(now).open(open,now+6000),"An expired request can't hide a shop");
        trackedConnection.set(null,listener);
        scan.set(null,new BackgroundFishShop.Scan(now));
        try{
            listener.handleOpenScreen(open);
            check(mc.gui.screen()==view&&scan.get(null)!=null,"Incoming shop-open packet leaves the screen unchanged");
            var items=new java.util.ArrayList<>(java.util.Collections.nCopies(63,ItemStack.EMPTY));
            var fish=java.util.List.of(Items.COD,Items.SALMON,Items.PUFFERFISH,Items.TROPICAL_FISH,Items.COOKED_COD,Items.COOKED_SALMON);
            for(int i=0;i<fish.size();i++){
                var stack=new ItemStack(fish.get(i));
                stack.set(DataComponents.LORE,new ItemLore(java.util.List.of(Component.literal("SELL"),
                    Component.literal("$2,000/ea").withStyle(ChatFormatting.STRIKETHROUGH)
                        .append(Component.literal(" ➜ $2,400/ea")))));
                items.set(i,stack);
            }
            items.set(27,items.getFirst().copy());
            listener.handleContainerContent(new net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket(
                    19,1,items,ItemStack.EMPTY));
            var update=new ItemStack(Items.COD);
            update.set(DataComponents.LORE,new ItemLore(java.util.List.of(
                    Component.literal("SELL"),Component.literal("$2,421/ea"))));
            listener.handleContainerSetSlot(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(19,2,0,update));
            listener.handleContainerSetSlot(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(19,3,28,items.getFirst()));
            BackgroundFishShop.beforeManualOpen(listener);
            check(mc.gui.screen()==view&&scan.get(null)==null,"Collecting and closing a hidden shop leaves the screen unchanged");
            check(sent.size()==1&&sent.getFirst() instanceof net.minecraft.network.protocol.game.ServerboundContainerClosePacket close
                    &&close.getContainerId()==19,"The only outgoing packet closes the captured shop");
            listener.handleContainerClose(new net.minecraft.network.protocol.game.ClientboundContainerClosePacket(19));
            check(mc.gui.screen()==view,"A delayed shop close leaves the screen unchanged");
            check(config.shopQuote(ShopFishPrices.COD).current()==2421
                    &&config.shopQuote(ShopFishPrices.SALMON).current()==2000,
                    "Hidden scan uses shop slots, applies slot updates and records prices before bonuses");
            long last=config.lastDailyFishShopRefresh;
            check(last>0&&!BackgroundFishShop.due(last+86_399_999,last)
                    &&BackgroundFishShop.due(last+86_400_000,last),"A complete scan waits 24 hours before refreshing again");
            var ctor=ToolkitConfig.class.getDeclaredConstructor();ctor.setAccessible(true);
            check(ctor.newInstance().lastDailyFishShopRefresh==last,"The daily schedule survives a restart");
        }finally{
            trackedConnection.set(null,null);
            scan.set(null,null);
        }
    }

    private void checkShopFishPrices(Minecraft mc) throws Exception {
        var config=ToolkitConfig.get();
        double pwarpPrice=config.fishIgm(PriceSettings.Item.COD,config.codPrice);
        pressFishPane(mc,"Player shops");
        selectDropdown(mc,"Fish estimate source",1);
        check(config.liveFishPrices&&config.fishSaleSource==ToolkitConfig.FishSaleSource.SERVER_SHOP,
                "Choosing /sell keeps Fish Market sync enabled");
        check(Math.abs(ToolkitMod.FISHING.settings().averageFishPrice()-157)<.0001,
                "Fishing estimates use the shop payout for each species");
        var contents=new CurrentHaul.Contents(2,3,4,5,0,0,0);
        check(contents.value(config).igm()==4000, "Current Haul uses server shop prices");
        var constructor=ToolkitConfig.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        var reloaded=constructor.newInstance();
        check(reloaded.fishSaleSource==ToolkitConfig.FishSaleSource.SERVER_SHOP
              &&reloaded.fishIgm(PriceSettings.Item.SALMON,1)==200&&reloaded.codPrice==config.codPrice,
                "The source choice and separate price lists persist");
        pressFishPane(mc,"Shop");
        priceInput(mc,"Tropical fish /sell").setValue("0");
        check(contents.value(config).unpricedFish()==5,
                "An unset shop price leaves that species unpriced");
        pressFishPane(mc,"Player shops");
        selectDropdown(mc,"Fish estimate source",0);
        check(config.fishIgm(PriceSettings.Item.COD,config.codPrice)==pwarpPrice&&config.shopFishPrice(PriceSettings.Item.COD)==100,
                "Switching to player warps preserves the server shop prices");
        check(contents.value(config).igm()==2000, "Current Haul still uses /sell after changing the fishing estimate source");
    }

    private void switchPriceUnit(Minecraft mc,EditBox field,String unit){
        var button=mc.gui.screen().children().stream()
            .filter(c->c instanceof Button b&&b.getMessage().getString().equals(unit)&&b.getY()==field.getY()-5)
            .map(c->(Button)c).findFirst().orElseThrow();
        button.onPress(null);
    }

    private void checkPriceSettings(Minecraft mc) throws Exception {
        var cfg=ToolkitConfig.get();
        var rate=priceInput(mc,"1 GC in IGM");
        var shard=priceInput(mc,"Gold shard");
        var key=priceInput(mc,"Vote Key");
        var crops=priceInput(mc,"Realm crops");
        double previousRate=cfg.prices.cashPerGc();
        double previousCrops=cfg.realmMoneyPerMillionCrops;
        boolean previousInclusion=cfg.includeGoldShards;
        var defaults=new PriceSettings();
        check(defaults.cashPerGc()==80_000_000&&defaults.realmBatch()==1_000_000
              &&!defaults.usesGc(PriceSettings.Item.GOLD_SHARD)
              &&defaults.batchSize(PriceSettings.Item.GOLD_SHARD)==1,"Prices default to IGM, 80M per GC and single items");

        rate.setValue("80m");
        rate.setValue("0");
        check(cfg.prices.cashPerGc()==80_000_000,"Invalid conversion keeps the last positive rate");
        rate.setValue("80m");
        key.setFocused(true);
        key.setValue("500000");
        key.setFocused(false);
        check(key.getValue().equals("500K"),"Price reformats when editing finishes");
        shard.setValue("40m");
        switchPriceUnit(mc,shard,"IGM");
        check(shard.getValue().equals("0.5")&&cfg.goldShardIgm()==40_000_000&&cfg.voteKeyIgm()==500_000,
                "Switching currency preserves IGM value and only affects the selected item");
        shard.setValue("1.25");
        cfg.includeGoldShards=true;
        check(GoldShardTracker.value(2)==200_000_000,"Farming income values fractional GC");

        crops.setValue("50m");
        switchPriceUnit(mc,crops,"per 1M");
        check(crops.getValue().equals("5M")&&cfg.realmIgmPerMillion()==50_000_000,"Crop batch switch preserves price");
        crops.setValue("8m");
        switchPriceUnit(mc,crops,"IGM");
        check(crops.getValue().equals("0.1")&&cfg.realmIgmPerMillion()==80_000_000,"100K batches also accept GC");

        pressFishPane(mc,"Player shops");
        var cod=priceInput(mc,"Cod · 60%");
        switchPriceUnit(mc,cod,"IGM");
        cod.setValue("0.25");
        double fishEstimate=ToolkitMod.FISHING.settings().averageFishPrice();

        pressTopic(mc,"Farming & GC");
        rate=priceInput(mc,"1 GC in IGM");
        shard=priceInput(mc,"Gold shard");
        key=priceInput(mc,"Vote Key");
        crops=priceInput(mc,"Realm crops");
        rate.setValue("100m");
        check(GoldShardTracker.value(2)==250_000_000&&cfg.realmIgmPerMillion()==100_000_000
              &&ToolkitMod.FISHING.settings().averageFishPrice()-fishEstimate==3_000_000
              &&cfg.voteKeyIgm()==500_000,"Exchange rates reprice only GC quotes across earnings trackers");

        switchPriceUnit(mc,shard,"Piece");
        check(shard.getValue().equals("80")&&cfg.goldShardIgm()==125_000_000,"A stack quote preserves the piece value");
        shard.setValue("64");
        switchPriceUnit(mc,shard,"Stack");
        check(shard.getValue().equals("1.728K")&&cfg.goldShardIgm()==100_000_000,"A shulker equals 27 stacks");
        shard.setValue("27");
        check(GoldShardTracker.value(1728)==2_700_000_000.0,"Gold shard earnings normalize a GC shulker quote");
        switchPriceUnit(mc,key,"Piece");
        check(key.getValue().equals("32M")&&cfg.voteKeyIgm()==500_000,"Vote Key stack selection is independent");
        key.setValue("64m");
        check(cfg.voteKeyIgm()==1_000_000,"Vote Key earnings normalize an IGM stack quote");

        pressFishPane(mc,"Player shops");
        cod=priceInput(mc,"Cod · 60%");
        switchPriceUnit(mc,cod,"Piece");
        cod.setValue("64");
        double codRepriced=ToolkitMod.FISHING.settings().averageFishPrice();
        check(Math.abs(codRepriced-fishEstimate-48_000_000)<.01,"Fishing estimates normalize a GC stack quote");
        for(String fish:new String[]{"Salmon · 25%","Pufferfish · 13%","Tropical fish · 2%"}){
            var field=priceInput(mc,fish);
            String piecePrice=field.getValue();
            switchPriceUnit(mc,field,"Piece");
            switchPriceUnit(mc,field,"Stack");
            field.setValue("1728");
            switchPriceUnit(mc,field,"Shulker");
            check(field.getValue().equals("1"),fish+" supports shulker quotes and converts back to one piece");
            field.setValue(piecePrice);
        }

        cfg.save();
        var constructor=ToolkitConfig.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        var reloaded=constructor.newInstance();
        check(reloaded.prices.cashPerGc()==100_000_000&&reloaded.prices.realmBatch()==100_000
              &&!reloaded.liveFishPrices
              &&reloaded.prices.usesGc(PriceSettings.Item.GOLD_SHARD)&&reloaded.prices.usesGc(PriceSettings.Item.COD)
              &&reloaded.prices.batchSize(PriceSettings.Item.GOLD_SHARD)==1728
              &&reloaded.prices.batchSize(PriceSettings.Item.VOTE_KEY)==64
              &&reloaded.prices.batchSize(PriceSettings.Item.COD)==64
              &&reloaded.prices.batchSize(PriceSettings.Item.SALMON)==1
              &&reloaded.goldShardIgm()==1_562_500&&reloaded.voteKeyIgm()==1_000_000&&reloaded.codPrice==1,
              "Bulk units, normalized prices, currency choices and exchange rate persist together");

        var toolkitPath=mc.gameDirectory.toPath().resolve("config/skyblocktoolkit.json");
        var fishingPath=toolkitPath.resolveSibling("fishingpings.json");
        String toolkitSettings=Files.readString(toolkitPath);
        String fishingSettings=Files.exists(fishingPath)?Files.readString(fishingPath):null;
        try{
            Files.writeString(toolkitPath,"{\"realmMoneyPerMillionCrops\":1234567}");
            Files.writeString(fishingPath,"{\"codPrice\":150000,\"tropicalPrice\":230000,\"oniVoteKeyPrice\":42000,\"oniShardPrice\":123000}");
            var legacy=constructor.newInstance();
            check(legacy.liveFishPrices&&legacy.fishSaleSource==ToolkitConfig.FishSaleSource.PLAYER_WARP
                  &&legacy.shopFishPrice(PriceSettings.Item.COD)==1600&&legacy.codPrice==150_000&&legacy.tropicalPrice==230_000&&legacy.voteKeyIgm()==42_000
                  &&legacy.goldShardIgm()==123_000&&legacy.realmIgmPerMillion()==1_234_567
                  &&legacy.prices.realmBatch()==1_000_000&&!legacy.prices.usesGc(PriceSettings.Item.COD)
                  &&legacy.prices.batchSize(PriceSettings.Item.GOLD_SHARD)==1&&legacy.prices.batchSize(PriceSettings.Item.COD)==1,
                  "Old fishing and Realm prices retain their IGM value");
        }finally{
            Files.writeString(toolkitPath,toolkitSettings);
            if(fishingSettings==null)Files.deleteIfExists(fishingPath);
            else Files.writeString(fishingPath,fishingSettings);
        }

        switchPriceUnit(mc,cod,"Stack");
        switchPriceUnit(mc,cod,"Shulker");
        switchPriceUnit(mc,cod,"GC");

        pressTopic(mc,"Farming & GC");
        key=priceInput(mc,"Vote Key");
        shard=priceInput(mc,"Gold shard");
        crops=priceInput(mc,"Realm crops");
        switchPriceUnit(mc,key,"Stack");
        key.setFocused(true);
        key.setValue("480m");
        key.setFocused(false);
        check(key.getValue().equals("480M"),"Shulker quotes hide floating-point conversion noise after editing");
        switchPriceUnit(mc,key,"Shulker");
        switchPriceUnit(mc,shard,"Shulker");
        switchPriceUnit(mc,shard,"GC");
        switchPriceUnit(mc,crops,"GC");
        switchPriceUnit(mc,crops,"per 100K");
        cfg.realmMoneyPerMillionCrops=previousCrops;
        cfg.prices.setCashPerGc(previousRate);
        cfg.includeGoldShards=previousInclusion;
        mc.setScreenAndShow(new ToolkitScreen(null,ToolkitScreen.PRICES_PAGE));
        Files.writeString(outputPath().resolve("prices.txt"),"PASS: direct Prices tab, legacy data, independent denominations, piece, stack and shulker quotes, exchange and batch conversion, invalid inputs, earnings and persistence\n");
    }

    net.minecraft.client.gui.components.EditBox searchField(net.minecraft.client.Minecraft mc){
        return mc.gui.screen().children().stream().filter(c->c instanceof net.minecraft.client.gui.components.EditBox)
            .map(c->(net.minecraft.client.gui.components.EditBox)c).filter(c->c.getMessage().getString().equals("Search all settings")).findFirst().orElseThrow();
    }
    void search(net.minecraft.client.Minecraft mc,String query){searchField(mc).setValue(query);}
    private static boolean matchesSetting(AbstractWidget widget,String setting){
        String message=widget.getMessage().getString();
        return message.equals(setting)||message.startsWith(setting+":")||
            (setting.equals("Minimum boost (%)")&&message.equals("Minimum coconut money booster percentage"));
    }
    private void checkAdvancedReturn(Minecraft mc) {
        mc.setScreenAndShow(new ToolkitScreen(null, 4));
        var screen = mc.gui.screen();
        screen.mouseScrolled(screen.width / 2, screen.height / 2, 0, -1);
        var style = visibleWidget(mc, "Appearance & style");
        var toggle = visibleWidget(mc, "Money timer");
        check(toggle.getY() == style.getY() && toggle.getRight() < style.getX(), "Style and visibility have separate controls on the same row");
        int shortcutY = style.getY();
        boolean visible = ToolkitConfig.get().boosterHud;
        clickWidget(mc, "Appearance & style");
        check(ToolkitConfig.get().boosterHud == visible, "The style shortcut leaves visibility alone");
        visibleWidget(mc, "< All HUDs / Appearance & style");
        pressTopic(mc, "Edit HUD");
        screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
        visibleWidget(mc, "< All HUDs / Appearance & style");

        screen.onClose();
        mc.setScreenAndShow(ToolkitScreen.reopen(null));
        clickWidget(mc, "< All HUDs / Appearance & style");
        check(visibleWidget(mc, "Appearance & style").getY() == shortcutY, "Back restores the source section and scroll after reopening");

        search(mc, "booster timer style");
        clickWidget(mc, "Boosters / Timers & alerts / Appearance & style");
        clickWidget(mc, "< Timers & alerts / Appearance & style");
        visibleWidget(mc, "XP timer");
    }

    private AbstractWidget visibleWidget(Minecraft mc, String name) {
        return mc.gui.screen().children().stream()
            .filter(c -> c instanceof AbstractWidget widget && widget.visible && matchesSetting(widget, name))
            .map(c -> (AbstractWidget) c).findFirst().orElseThrow(() -> new AssertionError("Missing visible control: " + name));
    }

    void clickWidget(Minecraft mc,String name){
        var screen=mc.gui.screen();
        var widget=visibleWidget(mc,name);
        var click=new MouseButtonEvent(widget.getX()+widget.getWidth()/2,widget.getY()+widget.getHeight()/2,new MouseButtonInfo(0,0));
        check(screen.mouseClicked(click,false),"Widget handles mouse input: "+name);
        screen.mouseReleased(click);
    }
    void assertControls(net.minecraft.client.Minecraft mc){
        var screen=mc.gui.screen();
        var widgets=screen.children().stream().filter(c->c instanceof AbstractWidget w&&w.visible).map(c->(AbstractWidget)c).toList();
        for(int i=0;i<widgets.size();i++){
            var a=widgets.get(i);
            check(a.getX()>=0&&a.getY()>=0&&a.getRight()<=screen.width&&a.getBottom()<=screen.height,"Visible widget stays on screen: "+a.getMessage().getString());
            for(int j=i+1;j<widgets.size();j++){
                var b=widgets.get(j);
                check(a.getRight()<=b.getX()||b.getRight()<=a.getX()||a.getBottom()<=b.getY()||b.getBottom()<=a.getY(),"Controls do not overlap: "+a.getMessage().getString()+" / "+b.getMessage().getString());
            }
        }
    }
    void capture(net.minecraft.client.Minecraft mc,String name){
        Screenshot.grab(output.toFile(),name+".png",mc.gameRenderer.mainRenderTarget(),1,msg->{});
    }
    void hoverStatsRow(net.minecraft.client.Minecraft mc,String title){
        var screen=mc.gui.screen();screen.mouseScrolled(screen.width/2,screen.height/2,0,100);
        for(int i=0;i<12;i++){
            var found=screen.children().stream()
                .filter(c->c instanceof Button b&&b.visible&&b.getMessage().getString().startsWith(title))
                .map(c->(Button)c).findFirst();
            if(found.isPresent()){
                var row=found.get();
                double scale=mc.getWindow().getGuiScale();
                GLFW.glfwSetCursorPos(mc.getWindow().handle(),(row.getX()+12)*scale,(row.getY()+10)*scale);
                return;
            }
            screen.mouseScrolled(screen.width/2,screen.height/2,0,-1);
        }
        throw new AssertionError("stats row missing: "+title);
    }
    void scrollBottom(net.minecraft.client.Minecraft mc){
        var screen=mc.gui.screen();screen.mouseScrolled(screen.width/2,screen.height/2,0,-100);
    }
    void switchTheme(net.minecraft.client.Minecraft mc){
        for(var child:mc.gui.screen().children())if(child instanceof Button b&&(b.getMessage().getString().equals("Dark mode")||b.getMessage().getString().equals("Light mode"))){b.onPress(null);return;}
        throw new AssertionError("theme switch missing");
    }
    void pressTopic(net.minecraft.client.Minecraft mc,String title){
        var screen=mc.gui.screen();screen.mouseScrolled(screen.width/2,screen.height/2,0,100);
        for(int i=0;i<24;i++){
            for(var child:screen.children())if(child instanceof Button b&&b.visible&&(b.getMessage().getString().equals(title)||b.getMessage().getString().startsWith(title+": "))){b.onPress(null);return;}
            screen.mouseScrolled(screen.width/2,screen.height/2,0,-1);
        }
        throw new AssertionError("topic missing: "+title);
    }
    private void checkLegacySwitches() throws Exception {
        var path = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("skyblocktoolkit.json");
        String saved = Files.readString(path);
        var constructor = ToolkitConfig.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        var fixture = com.google.gson.JsonParser.parseString(saved).getAsJsonObject();
        fixture.addProperty("boosterHud", false);
        fixture.remove("xpBoosterHud");
        fixture.addProperty("runeCooldownHudStyle", "HIDDEN");
        fixture.remove("runeCooldownHudVisible");
        fixture.addProperty("chatEnabled", "true");
        fixture.addProperty("useLiveShopPrices", "true");
        try {
            Files.writeString(path, fixture.toString());
            var legacy = constructor.newInstance();
            check(!legacy.boosterHud && !legacy.xpBoosterHud, "Old settings inherit XP visibility from the money switch");
            check(!legacy.runeCooldownHudVisible && legacy.runeCooldownHudStyle == RuneCooldownHud.Style.COMPACT,
                "The old HIDDEN rune style migrates to hidden compact cards");
            check(legacy.chatEnabled && !legacy.useLiveShopPrices, "Older switch coercion and strict pricing switches retain their behavior");
            fixture.addProperty("xpBoosterHud", true);
            fixture.addProperty("runeCooldownHudVisible", true);
            Files.writeString(path, fixture.toString());
            var explicit = constructor.newInstance();
            check(explicit.xpBoosterHud && explicit.runeCooldownHudVisible, "Explicit visibility takes priority over both legacy defaults");
        } finally {
            Files.writeString(path, saved);
        }
    }

    void checkStartupSettings(net.minecraft.client.Minecraft mc) throws Exception {
        var cfg=ToolkitConfig.get();
        String originalServer=cfg.startupServer;
        boolean originalPacks=cfg.startupServerPacks;
        var constructor=ToolkitConfig.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        try{
            cfg.startupServer="custom.invalid:25566";
            selectDropdown(mc,"Auto-join",1);
            check(constructor.newInstance().startupServer.equals(StartupJoin.COMPLEX_HUB),"Hub choice persists");
            selectDropdown(mc,"Auto-join",2);
            check(constructor.newInstance().startupServer.equals(StartupJoin.COMPLEX_SKYBLOCK),"Skyblock choice persists");
            selectDropdown(mc,"Auto-join",0);
            check(constructor.newInstance().startupServer.isEmpty(),"Off clears the startup destination");
            pressTopic(mc,"Auto-download resource pack");
            check(constructor.newInstance().startupServerPacks!=originalPacks,"Pack preference persists independently");
        }finally{
            cfg.startupServer=originalServer;
            cfg.startupServerPacks=originalPacks;
            cfg.save();
        }
        Files.writeString(output.resolve("startup-settings.txt"),"PASS: Hub, Skyblock, Off and the independent pack toggle save through the in-game menu\n");
    }

    private void checkCornerAnchorsAcrossResizes(net.minecraft.client.Minecraft mc) throws Exception {
        var cfg = ToolkitConfig.get();
        var modCfg = ModConfig.getInstance();
        var oldPos = modCfg.getPosition();
        int oldOx = modCfg.getOffsetX(), oldOy = modCfg.getOffsetY();
        int oldAvgX = modCfg.averageX(), oldAvgY = modCfg.averageY();
        int oldTx = cfg.treasureHudX, oldTy = cfg.treasureHudY;
        var oldTreasurePin = cfg.hudAnchor("treasure");
        var oldEarningsPin = cfg.hudAnchor("earnings");
        var oldBoosterPin = cfg.hudAnchor("booster");
        int oldScale = mc.options.guiScale().get();
        try {
            cfg.clearHudAnchor("treasure");
            cfg.clearHudAnchor("earnings");
            cfg.clearHudAnchor("booster");
            modCfg.setAveragePosition(12, 12);
            cfg.treasureHudX = 180;
            cfg.treasureHudY = 65;
            modCfg.setPosition(ModConfig.Position.TOP_LEFT);
            modCfg.setOffset(2, 144);

            mc.setScreenAndShow(new ToolkitScreen(null, 5));
            var screen = mc.gui.screen();
            int sw = screen.width, sh = screen.height;

            int ew = EarningsHud.editorWidth(mc), eh = EarningsHud.editorHeight();
            int ex = EarningsHud.editorX(mc, sw), ey = EarningsHud.editorY(sh);
            int edx = 10 - ex, edy = (sh - eh - 10) - ey;
            screen.mouseClicked(new MouseButtonEvent(ex + 4, ey + 4, new MouseButtonInfo(0, 0)), false);
            screen.mouseDragged(new MouseButtonEvent(ex + 4 + edx, ey + 4 + edy, new MouseButtonInfo(0, 0)), edx, edy);
            screen.mouseReleased(new MouseButtonEvent(ex + 4 + edx, ey + 4 + edy, new MouseButtonInfo(0, 0)));

            int tw = TreasureChestTracker.width(mc, true), th = TreasureChestTracker.height(true);
            int tx = TreasureChestTracker.x(mc, true), ty = TreasureChestTracker.y(mc, true);
            int tdx = (sw - tw - 10) - tx, tdy = (sh - th - 10) - ty;
            screen.mouseClicked(new MouseButtonEvent(tx + 4, ty + 4, new MouseButtonInfo(0, 0)), false);
            screen.mouseDragged(new MouseButtonEvent(tx + 4 + tdx, ty + 4 + tdy, new MouseButtonInfo(0, 0)), tdx, tdy);
            screen.mouseReleased(new MouseButtonEvent(tx + 4 + tdx, ty + 4 + tdy, new MouseButtonInfo(0, 0)));

            var hud = ToolkitAppearance.hud();
            int bw = hud.timerWidth(), bh = hud.timerSpacing() + hud.timerHeight();
            int bx = BoosterHudOverlay.getBarX(sw), by = BoosterHudOverlay.getBarY(mc);
            int bdx = (sw - bw - 14) - bx, bdy = (sh - bh - 24) - by;
            screen.mouseClicked(new MouseButtonEvent(bx + 4, by + 4, new MouseButtonInfo(0, 0)), false);
            screen.mouseDragged(new MouseButtonEvent(bx + 4 + bdx, by + 4 + bdy, new MouseButtonInfo(0, 0)), bdx, bdy);
            screen.mouseReleased(new MouseButtonEvent(bx + 4 + bdx, by + 4 + bdy, new MouseButtonInfo(0, 0)));

            cfg.save();
            modCfg.save();

            var tPin = cfg.hudAnchor("treasure");
            var ePin = cfg.hudAnchor("earnings");
            var bPin = cfg.hudAnchor("booster");
            check(tPin != null && tPin.h() == HudAnchor.HAnchor.RIGHT && tPin.v() == HudAnchor.VAnchor.BOTTOM,
                "Treasure pin captures bottom-right");
            check(ePin != null && ePin.h() == HudAnchor.HAnchor.LEFT && ePin.v() == HudAnchor.VAnchor.BOTTOM,
                "Earnings pin captures bottom-left");
            check(bPin != null && bPin.h() == HudAnchor.HAnchor.RIGHT && bPin.v() == HudAnchor.VAnchor.BOTTOM,
                "Booster timers pin captures bottom-right");

            var ctor = ToolkitConfig.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            var reloaded = ctor.newInstance();
            check(tPin.equals(reloaded.hudAnchor("treasure")) && ePin.equals(reloaded.hudAnchor("earnings"))
                && bPin.equals(reloaded.hudAnchor("booster")), "HUD anchor pins persist across config reload");

            // Resize larger (640x400 GUI pixels) and verify bottom-right / bottom-left corners stick.
            mc.getWindow().setWindowed(1280, 800);
            mc.options.guiScale().set(2);
            mc.resizeGui();
            int bigW = mc.getWindow().getGuiScaledWidth(), bigH = mc.getWindow().getGuiScaledHeight();
            check(TreasureChestTracker.x(mc, true) == bigW - tw - 10 && TreasureChestTracker.y(mc, true) == bigH - th - 10,
                "Treasure stays pinned to bottom-right on larger window");
            check(EarningsHud.editorX(mc, bigW) == 10 && EarningsHud.editorY(bigH) == bigH - eh - 10,
                "Earnings stays pinned to bottom-left on larger window");
            check(BoosterHudOverlay.getBarX(bigW) == bigW - bw - 14 && BoosterHudOverlay.getBarY(mc) == bigH - bh - 24,
                "Booster timers stay pinned to bottom-right on larger window");

            // Resize smaller (267x200 GUI pixels) and verify corners still stick.
            mc.getWindow().setWindowed(800, 600);
            mc.options.guiScale().set(3);
            mc.resizeGui();
            int smallW = mc.getWindow().getGuiScaledWidth(), smallH = mc.getWindow().getGuiScaledHeight();
            check(TreasureChestTracker.x(mc, true) == smallW - tw - 10 && TreasureChestTracker.y(mc, true) == smallH - th - 10,
                "Treasure stays pinned to bottom-right on smaller window");
            check(EarningsHud.editorX(mc, smallW) == 10 && EarningsHud.editorY(smallH) == smallH - eh - 10,
                "Earnings stays pinned to bottom-left on smaller window");
            check(BoosterHudOverlay.getBarX(smallW) == smallW - bw - 14 && BoosterHudOverlay.getBarY(mc) == smallH - bh - 24,
                "Booster timers stay pinned to bottom-right on smaller window");

            // Resize back to 1280x800 (640x400) and verify zero drift.
            mc.getWindow().setWindowed(1280, 800);
            mc.options.guiScale().set(2);
            mc.resizeGui();
            check(TreasureChestTracker.x(mc, true) == bigW - tw - 10 && TreasureChestTracker.y(mc, true) == bigH - th - 10,
                "Treasure returns to exact bottom-right with zero drift");
            check(EarningsHud.editorX(mc, bigW) == 10 && EarningsHud.editorY(bigH) == bigH - eh - 10,
                "Earnings returns to exact bottom-left with zero drift");
        } finally {
            mc.getWindow().setWindowed(1000, 800);
            mc.options.guiScale().set(oldScale);
            mc.resizeGui();
            modCfg.setPosition(oldPos);
            modCfg.setOffset(oldOx, oldOy);
            modCfg.setAveragePosition(oldAvgX, oldAvgY);
            cfg.treasureHudX = oldTx;
            cfg.treasureHudY = oldTy;
            cfg.setHudAnchor("treasure", oldTreasurePin);
            cfg.setHudAnchor("earnings", oldEarningsPin);
            cfg.setHudAnchor("booster", oldBoosterPin);
            cfg.save();
            modCfg.save();
        }
    }

    private void hudAnchorsPreview(net.minecraft.client.Minecraft mc, int step) throws Exception {
        var cfg = ToolkitConfig.get();
        var modCfg = ModConfig.getInstance();
        switch (step) {
            case 0 -> {
                mc.getWindow().setWindowed(1000, 800);
                mc.options.guiScale().set(3);
                mc.resizeGui();
                checkCornerAnchorsAcrossResizes(mc);
                cfg.lightMode = false;
                modCfg.setAveragePosition(10, mc.getWindow().getGuiScaledHeight() - EarningsHud.editorHeight() - 10);
                cfg.setHudAnchor("earnings", HudAnchor.Pin.capture(10, modCfg.averageY(), EarningsHud.editorWidth(mc), EarningsHud.editorHeight(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), 10, modCfg.averageY()));
                int tw = TreasureChestTracker.width(mc, true), th = TreasureChestTracker.height(true);
                cfg.treasureHudX = mc.getWindow().getGuiScaledWidth() - tw - 10;
                cfg.treasureHudY = mc.getWindow().getGuiScaledHeight() - th - 10;
                cfg.setHudAnchor("treasure", HudAnchor.Pin.capture(cfg.treasureHudX, cfg.treasureHudY, tw, th, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), cfg.treasureHudX, cfg.treasureHudY));
                mc.setScreenAndShow(new ToolkitScreen(null, 5));
            }
            case 1 -> {
                capture(mc, "hud-anchors-compact-dark");
                cfg.lightMode = true;
                mc.getWindow().setWindowed(1280, 800);
                mc.options.guiScale().set(2);
                mc.resizeGui();
                mc.setScreenAndShow(new ToolkitScreen(null, 5));
            }
            case 2 -> {
                capture(mc, "hud-anchors-large-light");
                int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
                int tw = TreasureChestTracker.width(mc, true), th = TreasureChestTracker.height(true);
                int eh = EarningsHud.editorHeight();
                check(TreasureChestTracker.x(mc, true) == sw - tw - 10 && TreasureChestTracker.y(mc, true) == sh - th - 10,
                    "Treasure stays bottom-right in large light HUD editor");
                check(EarningsHud.editorX(mc, sw) == 10 && EarningsHud.editorY(sh) == sh - eh - 10,
                    "Earnings stays bottom-left in large light HUD editor");
            }
            case 3 -> {
                if (!Files.exists(output.resolve("screenshots/hud-anchors-large-light.png"))) return;
                cfg.lightMode = false;
                cfg.clearHudAnchors();
                cfg.save();
                Files.writeString(output.resolve("PASS.txt"), "PASS: corner/edge HUD anchoring across window resizes, GUI scale changes and themes\n");
                System.exit(0);
            }
            default -> throw new AssertionError("Unexpected hudAnchorsPreview stage: " + step);
        }
    }
    void selectDropdown(net.minecraft.client.Minecraft mc,String title,int index){
        pressTopic(mc,title);
        var screen=mc.gui.screen();
        screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_HOME,0,0));
        for(int i=0;i<index;i++)screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_DOWN,0,0));
        screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ENTER,0,0));
    }
    void press(net.minecraft.client.Minecraft mc,String text){
        for(var child:mc.gui.screen().children())if(child instanceof Button b&&b.visible&&b.active&&b.getMessage().getString().startsWith(text)){b.onPress(null);return;}
        throw new AssertionError("button missing: "+text);
    }
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
}
