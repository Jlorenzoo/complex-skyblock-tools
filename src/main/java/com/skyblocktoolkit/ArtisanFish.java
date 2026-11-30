package com.skyblocktoolkit;

import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

final class ArtisanFish {
    private static final Pattern NAME = Pattern.compile("^Artisan\\s+.+?(?:\\s+\\[([A-Za-z]+)])?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SELL_VALUE = Pattern.compile("\\bSell Value:\\s*(\\d{1,3})% of normal value\\b", Pattern.CASE_INSENSITIVE);

    record Variant(CurrentHaul.Fish fish, String grade, int sellPercent) {
        Variant {
            if (fish == null || grade == null || sellPercent < 0) throw new IllegalArgumentException("Invalid Artisan fish grade");
        }

        String label() {
            if (sellPercent == 0 || sellPercent == 100) return "Artisan " + fish.label;
            return String.format(Locale.ROOT, "Artisan %s (%+d%%)", fish.label, sellPercent - 100);
        }

        int color(ToolkitPalette palette) {
            boolean light = palette == ToolkitPalette.LIGHT;
            return switch (grade.toLowerCase(Locale.ROOT)) {
                case "crude" -> light ? 0xFF596171 : 0xFFAAAAAA;
                case "common" -> palette.text();
                case "uncommon" -> light ? 0xFF1E7A34 : 0xFF55FF55;
                case "rare" -> light ? 0xFF0E7A9B : 0xFF55FFFF;
                case "epic", "legendary" -> light ? 0xFF7B2D8E : 0xFFFF55FF;
                case "mythic", "mythical" -> light ? 0xFF9A6B00 : 0xFFFFAA00;
                default -> switch (sellPercent) {
                    case 50 -> light ? 0xFF596171 : 0xFFAAAAAA;
                    case 120 -> light ? 0xFF1E7A34 : 0xFF55FF55;
                    case 140 -> light ? 0xFF0E7A9B : 0xFF55FFFF;
                    case 160 -> light ? 0xFF7B2D8E : 0xFFFF55FF;
                    case 200 -> light ? 0xFF9A6B00 : 0xFFFFAA00;
                    default -> palette.text();
                };
            };
        }
    }

    static Variant read(ItemStack stack, CurrentHaul.Fish fish) {
        var name = NAME.matcher(plain(stack.getHoverName().getString()));
        boolean namedArtisan = name.matches();
        var lore = stack.get(DataComponents.LORE);
        boolean artisan = namedArtisan;
        int percent = 0;
        if (lore != null) {
            for (var line : lore.lines()) {
                String text = plain(line.getString());
                artisan |= text.equalsIgnoreCase("Artisan Good");
                var value = SELL_VALUE.matcher(text);
                if (value.find()) percent = Integer.parseInt(value.group(1));
            }
        }
        if (!artisan) return null;
        String grade = namedArtisan && name.group(1) != null ? name.group(1) : "";
        if (percent == 0) percent = knownGradePercent(grade);
        return new Variant(fish, grade, percent);
    }

    private static int knownGradePercent(String grade) {
        return switch (grade.toLowerCase(Locale.ROOT)) {
            case "crude" -> 50;
            case "common" -> 100;
            case "uncommon" -> 120;
            case "rare" -> 140;
            case "mythic", "mythical" -> 200;
            default -> 0;
        };
    }

    private static String plain(String text) { return ChatFormatting.stripFormatting(text).strip(); }
}
