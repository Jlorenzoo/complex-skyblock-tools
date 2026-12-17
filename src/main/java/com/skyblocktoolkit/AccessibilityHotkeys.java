package com.skyblocktoolkit;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.Arrays;

/**
 * Single-key and two-key chord shortcuts that flip Minecraft's built-in
 * Accessibility toggle options (Sneak, Sprint, Attack, Use).
 */
public final class AccessibilityHotkeys {
    public enum Action {
        CROUCH("Toggle Sneak", "Sneak"),
        SPRINT("Toggle Sprint", "Sprint"),
        ATTACK("Toggle Attack", "Attack/Destroy"),
        USE("Toggle Use", "Use Item");

        public final String settingLabel;
        public final String hudLabel;

        Action(String settingLabel, String hudLabel) {
            this.settingLabel = settingLabel;
            this.hudLabel = hudLabel;
        }
    }

    public record Chord(int holdKey, int triggerKey) {
        public static final Chord UNBOUND = new Chord(0, 0);

        public Chord {
            if (triggerKey <= 0) {
                holdKey = 0;
                triggerKey = 0;
            } else if (holdKey < 0 || holdKey == triggerKey) {
                holdKey = 0;
            }
        }

        public boolean isBound() {
            return triggerKey > 0;
        }

        public static Chord parse(String raw) {
            if (raw == null) return UNBOUND;
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) return UNBOUND;
            int plus = trimmed.indexOf('+');
            if (plus < 0) {
                int trigger = parsePositiveKey(trimmed);
                return trigger > 0 ? new Chord(0, trigger) : UNBOUND;
            }
            if (trimmed.indexOf('+', plus + 1) >= 0) return UNBOUND;
            int hold = parsePositiveKey(trimmed.substring(0, plus).trim());
            int trigger = parsePositiveKey(trimmed.substring(plus + 1).trim());
            return hold > 0 && trigger > 0 ? new Chord(hold, trigger) : UNBOUND;
        }

        private static int parsePositiveKey(String token) {
            if (token.isEmpty()) return 0;
            try {
                int code = Integer.parseInt(token);
                return code > 0 ? code : 0;
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }

        public String serialize() {
            if (!isBound()) return "";
            return holdKey > 0 ? holdKey + "+" + triggerKey : Integer.toString(triggerKey);
        }

        public static String format(String raw) {
            Chord chord = parse(raw);
            if (!chord.isBound()) return "Unbound";
            if (chord.holdKey() <= 0) return keyName(chord.triggerKey());
            return keyName(chord.holdKey()) + " + " + keyName(chord.triggerKey());
        }

        public static String keyName(int keyCode) {
            if (keyCode >= GLFW.GLFW_KEY_A && keyCode <= GLFW.GLFW_KEY_Z) {
                return String.valueOf((char) keyCode);
            }
            if (keyCode >= GLFW.GLFW_KEY_0 && keyCode <= GLFW.GLFW_KEY_9) {
                return String.valueOf((char) keyCode);
            }
            if (keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25) {
                return "F" + (keyCode - GLFW.GLFW_KEY_F1 + 1);
            }
            return switch (keyCode) {
                case GLFW.GLFW_KEY_GRAVE_ACCENT -> "`";
                case GLFW.GLFW_KEY_LEFT_SHIFT -> "LShift";
                case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RShift";
                case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCtrl";
                case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCtrl";
                case GLFW.GLFW_KEY_LEFT_ALT -> "LAlt";
                case GLFW.GLFW_KEY_RIGHT_ALT -> "RAlt";
                case GLFW.GLFW_KEY_SPACE -> "Space";
                case GLFW.GLFW_KEY_TAB -> "Tab";
                case GLFW.GLFW_KEY_MINUS -> "-";
                case GLFW.GLFW_KEY_EQUAL -> "=";
                case GLFW.GLFW_KEY_LEFT_BRACKET -> "[";
                case GLFW.GLFW_KEY_RIGHT_BRACKET -> "]";
                case GLFW.GLFW_KEY_BACKSLASH -> "\\";
                case GLFW.GLFW_KEY_SEMICOLON -> ";";
                case GLFW.GLFW_KEY_APOSTROPHE -> "'";
                case GLFW.GLFW_KEY_COMMA -> ",";
                case GLFW.GLFW_KEY_PERIOD -> ".";
                case GLFW.GLFW_KEY_SLASH -> "/";
                default -> "Key " + keyCode;
            };
        }
    }

    public static final class Tracker {
        private final boolean[] wasTriggerDown = new boolean[Action.values().length];

        public void reset() {
            Arrays.fill(wasTriggerDown, false);
        }

        public boolean poll(Action action, Chord chord, boolean holdDown, boolean triggerDown) {
            if (action == null) return false;
            int idx = action.ordinal();
            if (chord == null || !chord.isBound()) {
                wasTriggerDown[idx] = false;
                return false;
            }
            boolean was = wasTriggerDown[idx];
            wasTriggerDown[idx] = triggerDown;
            return !was && triggerDown && (chord.holdKey() == 0 || holdDown);
        }
    }

    private static final Tracker TRACKER = new Tracker();

    public static void tick(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null || mc.options == null || mc.gui.screen() != null) {
            TRACKER.reset();
            return;
        }
        var window = mc.getWindow();
        if (window == null) {
            TRACKER.reset();
            return;
        }
        var cfg = ToolkitConfig.get();
        for (Action action : Action.values()) {
            Chord chord = Chord.parse(cfg.accessibilityChord(action));
            if (!chord.isBound()) {
                TRACKER.poll(action, chord, false, false);
                continue;
            }
            boolean holdDown = chord.holdKey() == 0 || InputConstants.isKeyDown(window, chord.holdKey());
            boolean triggerDown = InputConstants.isKeyDown(window, chord.triggerKey());
            if (TRACKER.poll(action, chord, holdDown, triggerDown)) {
                OptionInstance<Boolean> option = switch (action) {
                    case CROUCH -> mc.options.toggleCrouch();
                    case SPRINT -> mc.options.toggleSprint();
                    case ATTACK -> mc.options.toggleAttack();
                    case USE -> mc.options.toggleUse();
                };
                boolean next = !Boolean.TRUE.equals(option.get());
                option.set(next);
                mc.options.save();
                mc.player.sendOverlayMessage(Component.literal("§7" + action.hudLabel + ": " + (next ? "§aToggle" : "§fHold")));
            }
        }
    }

    private AccessibilityHotkeys() {}
}
