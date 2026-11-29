package com.skyblocktoolkit;

import com.skyblocktoolkit.chat.ChatSelection.LineMetrics;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Style;

/** Encodes rendered tooltip styles as ampersand codes for item commands. */
final class TooltipTextFormatting {
    private record Decoration(ChatFormatting format, Predicate<Style> enabled) {}

    private static final List<Decoration> DECORATIONS = List.of(
            new Decoration(ChatFormatting.OBFUSCATED, Style::isObfuscated),
            new Decoration(ChatFormatting.BOLD, Style::isBold),
            new Decoration(ChatFormatting.STRIKETHROUGH, Style::isStrikethrough),
            new Decoration(ChatFormatting.UNDERLINE, Style::isUnderlined),
            new Decoration(ChatFormatting.ITALIC, Style::isItalic));
    private static final Map<Integer, ChatFormatting> NAMED_COLORS = Arrays.stream(ChatFormatting.values())
            .filter(ChatFormatting::isColor)
            .collect(Collectors.toUnmodifiableMap(ChatFormatting::getColor, color -> color));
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
                int color = textColor == null ? ChatFormatting.WHITE.getColor() : textColor.getValue();
                int decorations = 0;
                for (int i = 0; i < DECORATIONS.size(); i++) {
                    if (DECORATIONS.get(i).enabled().test(style)) decorations |= 1 << i;
                }
                boolean removedDecoration = (activeDecorations & ~decorations) != 0;
                if (removedDecoration) output.append("&r");
                if (removedDecoration || color != previousColor) {
                    ChatFormatting named = NAMED_COLORS.get(color);
                    if (named == null) output.append("&#").append(HEX.toHexDigits(color, 6));
                    else output.append('&').append(named.getChar());
                    activeDecorations = 0;
                }
                for (int i = 0; i < DECORATIONS.size(); i++) {
                    if (((decorations & ~activeDecorations) & (1 << i)) != 0) {
                        output.append('&').append(DECORATIONS.get(i).format().getChar());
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
