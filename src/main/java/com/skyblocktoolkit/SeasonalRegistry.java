package com.skyblocktoolkit;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.*;
import java.util.List;

public final class SeasonalRegistry {
    public static final List<SeasonalItem> ITEMS = List.of(
        new SeasonalItem("void_rod", "Void Rod", "Seasonal Fishing Rod · Reel depth alert & line-snap cues", () -> ToolkitTheme.iconStack(Items.FISHING_ROD)),
        new SeasonalItem("oni_rod", "Oni Rod", "Seasonal Fishing Rod · Cursed Energy chime & earnings", () -> ToolkitTheme.iconStack(Items.FISHING_ROD)),
        new SeasonalItem("bone_pants", "Bone Leggings", "Seasonal Armor Piece · Burning Rush Rune (all tiers)", () -> BoneLeggingsTracker.getItemStack(Minecraft.getInstance()))
    );
    public static SeasonalItem find(String id) {
        for (var i : ITEMS) if (i.id().equals(id) || ("bone_leggings".equals(id) && i.id().equals("bone_pants"))) return i;
        return null;
    }
    private SeasonalRegistry() {}
}
