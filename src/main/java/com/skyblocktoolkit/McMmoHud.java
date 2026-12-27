package com.skyblocktoolkit;

import com.moneybooster.BoosterHudOverlay;
import com.skyblocktoolkit.McMmoTimers.Skill;
import com.skyblocktoolkit.McMmoTimers.Tool;
import java.util.Locale;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Passive observations only. Never consumes an interaction or sends a command. */
public final class McMmoHud {
    static final int HEIGHT = 24;
    private static final ToolkitConfig CFG = ToolkitConfig.get();
    static final McMmoTimers TIMERS = new McMmoTimers(CFG.mcMmoLengths, CFG.mcMmoCooldowns);
    private static Object connection;
    private static boolean complex;
    private static int haste, hasteTicks;
    private static final McMmoTimers.Row PREVIEW = new McMmoTimers.Row(Skill.TERRA, true, 14000, 22000, true);

    private McMmoHud() {}

    static void register() {
        UseItemCallback.EVENT.register((player, world, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> use(player, hand));
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (watch(player, hand)) {
                long now = System.currentTimeMillis();
                Tool tool = held(player);
                if (TIMERS.prepared(tool, now)) {
                    Skill skill = blockSkill(tool, world.getBlockState(pos));
                    if (skill != null) TIMERS.contact(skill, now);
                }
            }
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (entity instanceof LivingEntity && watch(player, hand)) {
                Tool tool = held(player);
                if (tool == Tool.AXE || tool == Tool.SWORD || tool == Tool.FISTS)
                    TIMERS.contact(tool == Tool.AXE ? Skill.SKULL : tool == Tool.SWORD ? Skill.STRIKES : Skill.BERSERK,
                            System.currentTimeMillis());
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean watch(Player player, InteractionHand hand) {
        return complex && hand == InteractionHand.MAIN_HAND && player == Minecraft.getInstance().player
            && !player.isSpectator() && !player.isCreative();
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        if (watch(player, hand)) TIMERS.use(held(player), System.currentTimeMillis());
        return InteractionResult.PASS;
    }

    private static Tool held(Player player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) return Tool.FISTS;
        if (stack.is(ItemTags.HOES)) return Tool.HOE;
        if (stack.is(ItemTags.PICKAXES)) return Tool.PICKAXE;
        if (stack.is(ItemTags.SHOVELS)) return Tool.SHOVEL;
        if (stack.is(ItemTags.AXES)) return Tool.AXE;
        if (stack.is(ItemTags.SWORDS)) return Tool.SWORD;
        return null;
    }

    static Skill blockSkill(Tool tool, BlockState block) {
        return switch (tool) {
            case HOE -> block.is(BlockTags.CROPS) || block.is(Blocks.SUGAR_CANE) || block.is(Blocks.CACTUS)
                || block.is(Blocks.MELON) || block.is(Blocks.PUMPKIN) || block.is(Blocks.NETHER_WART)
                || block.is(Blocks.COCOA) || block.is(Blocks.BAMBOO) || block.is(Blocks.SWEET_BERRY_BUSH)
                ? Skill.TERRA : null;
            case PICKAXE -> block.is(BlockTags.MINEABLE_WITH_PICKAXE) ? Skill.BREAKER : null;
            case SHOVEL -> block.is(BlockTags.MINEABLE_WITH_SHOVEL) ? Skill.DRILL : null;
            case AXE -> block.is(BlockTags.LOGS) ? Skill.TREE : null;
            case FISTS -> block.is(BlockTags.MINEABLE_WITH_SHOVEL) ? Skill.BERSERK : null;
            default -> null;
        };
    }

    static void tick(Minecraft mc) {
        if (connection != mc.getConnection()) {
            connection = mc.getConnection();
            TIMERS.reset();
            haste = hasteTicks = 0;
            var server = mc.getCurrentServer();
            String host = server == null ? "" : server.ip.toLowerCase(Locale.ROOT).split(":")[0];
            complex = connection != null && (host.equals("mc-complex.com") || host.endsWith(".mc-complex.com"));
        }
        if (!complex || mc.player == null) return;
        Tool tool = held(mc.player);
        long now = System.currentTimeMillis();
        if (mc.gui.screen() != null || !TIMERS.prepared(tool, now)) TIMERS.cancelUse();
        var effect = mc.player.getEffect(MobEffects.HASTE);
        int level = effect == null ? 0 : effect.getAmplifier();
        int ticks = effect == null ? 0 : effect.getDuration();
        // mcMMO adds ten amplifier levels and adds its duration to any existing Haste.
        if (level == haste + 10 && ticks > 0 && hasteTicks >= 0 && ticks > hasteTicks)
            TIMERS.signal(tool, now, ticks - hasteTicks);
        haste = level;
        hasteTicks = ticks;
    }

    public static void message(String text) {
        if (complex) TIMERS.message(text, System.currentTimeMillis());
    }

    public static void sound(ClientboundSoundPacket packet) {
        if (!complex || packet.getPitch() > .2f || !packet.getSound().equals(SoundEvents.TRIDENT_RIPTIDE_3)) return;
        var player = Minecraft.getInstance().player;
        if (player != null && player.distanceToSqr(packet.getX(), packet.getY(), packet.getZ()) <= 1)
            TIMERS.signal(held(player), System.currentTimeMillis(), 0);
    }

    static int width(Minecraft mc) {
        return 36 + mc.font.width("Giga Drill Breaker") + mc.font.width("~60:00");
    }
    static int x(Minecraft mc) {
        int w = width(mc);
        return HudAnchor.resolveX(CFG.hudAnchor("mcMmo"), CFG.mcMmoX, CFG.mcMmoY, CFG.mcMmoX, w, w,
                mc.getWindow().getGuiScaledWidth(), 2, 8);
    }
    static int y(Minecraft mc) {
        return HudAnchor.resolveY(CFG.hudAnchor("mcMmo"), CFG.mcMmoX, CFG.mcMmoY, CFG.mcMmoY, HEIGHT, HEIGHT,
                mc.getWindow().getGuiScaledHeight(), 2, 2);
    }

    static void render(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
        if (!preview && (!complex || !CFG.mcMmoHud || mc.player == null || mc.gui.screen() != null
                || mc.gui.hud.isHidden() || BlackoutManager.isActive())) return;
        var row = preview ? PREVIEW : TIMERS.display(held(mc.player), System.currentTimeMillis(), CFG.mcMmoShowCooldown);
        if (row == null) return;
        int x = x(mc), y = y(mc), w = width(mc);
        int tint = row.active() ? ToolkitTheme.MONEY_HIGHLIGHT : ToolkitTheme.XP_HIGHLIGHT;
        BoosterHudOverlay.drawGlassCard(g, x, y, w, HEIGHT, BoosterHudOverlay.HUD_GLASS_CARD, BoosterHudOverlay.HUD_GLASS_BORDER);
        var icon = !preview && held(mc.player) == row.skill().tool && row.skill().tool != Tool.FISTS
            ? mc.player.getMainHandItem() : ToolkitTheme.iconStack(switch (row.skill().tool) {
                case HOE -> Items.DIAMOND_HOE;
                case PICKAXE -> Items.DIAMOND_PICKAXE;
                case SHOVEL -> Items.DIAMOND_SHOVEL;
                case AXE -> Items.DIAMOND_AXE;
                case SWORD -> Items.DIAMOND_SWORD;
                case FISTS -> Items.LEATHER;
            });
        g.item(icon, x + 3, y + 4);
        g.text(mc.font, row.skill().label, x + 23, y + 3, ToolkitTheme.ALERT_TEXT, true);
        String time = row.time();
        g.text(mc.font, time, x + w - 5 - mc.font.width(time), y + 3, tint, true);
        String phase = row.active() ? "Active" : "Cooldown";
        g.text(mc.font, phase, x + 23, y + 13, tint, true);
        int left = x + 29 + mc.font.width(phase), right = x + w - 5;
        g.fill(left, y + 16, right, y + 19, BoosterHudOverlay.HUD_GLASS_BORDER);
        g.fill(left, y + 16, left + (int)Math.ceil((right - left) * row.remaining() / (double)row.total()), y + 19, tint);
    }
}
