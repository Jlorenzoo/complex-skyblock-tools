package com.skyblocktoolkit;

import com.skyblocktoolkit.chat.ChatSelection.LineMetrics;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.network.chat.Style;

/** Encodes rendered tooltip styles as ampersand codes for item commands. */
final class TooltipTextFormatting {
    private record Decoration(char code, Predicate<Style> enabled) {}

    private static final int WHITE = 0xFFFFFF;
    private static final List<Decoration> DECORATIONS = List.of(
            new Decoration('k', Style::isObfuscated),
            new Decoration('l', Style::isBold),
            new Decoration('m', Style::isStrikethrough),
            new Decoration('n', Style::isUnderlined),
            new Decoration('o', Style::isItalic));
    private static final Map<Integer, Character> NAMED_COLORS = Map.ofEntries(
            Map.entry(0x000000, '0'),
            Map.entry(0x0000AA, '1'),
            Map.entry(0x00AA00, '2'),
            Map.entry(0x00AAAA, '3'),
            Map.entry(0xAA0000, '4'),
            Map.entry(0xAA00AA, '5'),
            Map.entry(0xFFAA00, '6'),
            Map.entry(0xAAAAAA, '7'),
            Map.entry(0x555555, '8'),
            Map.entry(0x5555FF, '9'),
            Map.entry(0x55FF55, 'a'),
            Map.entry(0x55FFFF, 'b'),
            Map.entry(0xFF5555, 'c'),
            Map.entry(0xFF55FF, 'd'),
            Map.entry(0xFFFF55, 'e'),
            Map.entry(WHITE, 'f'));
    private static final HexFormat HEX = HexFormat.of().withUpperCase();

    private TooltipTextFormatting() {}

    static void append(StringBuilder output, LineMetrics line, int from, int to) {
        int previousColor = -1;
        int activeDecorations = 0;
        Style previousStyle = null;
        for (int index = from; index < to; index++) {
            Style style = line.styles().get(index);
            if (!style.equals(previousStyle)) {
                var textColor = style.getColor();
                int color = textColor == null ? WHITE : textColor.getValue();
                int decorations = 0;
                for (int i = 0; i < DECORATIONS.size(); i++) {
                    if (DECORATIONS.get(i).enabled().test(style)) decorations |= 1 << i;
                }
                boolean removedDecoration = (activeDecorations & ~decorations) != 0;
                if (removedDecoration) output.append("&r");
                if (removedDecoration || color != previousColor) {
                    Character named = NAMED_COLORS.get(color);
                    if (named == null) output.append("&#").append(HEX.toHexDigits(color, 6));
                    else output.append('&').append(named);
                    activeDecorations = 0;
                }
                for (int i = 0; i < DECORATIONS.size(); i++) {
                    if (((decorations & ~activeDecorations) & (1 << i)) != 0) {
                        output.append('&').append(DECORATIONS.get(i).code());
                    }
                }
                previousStyle = style;
                previousColor = color;
                activeDecorations = decorations;
            }
            output.appendCodePoint(line.codePoints().get(index));
        }
    }
}
