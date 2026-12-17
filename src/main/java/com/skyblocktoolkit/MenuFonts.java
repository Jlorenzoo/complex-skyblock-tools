package com.skyblocktoolkit;

import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Track our own atlas pages on the render thread without retaining them across resource reloads. */
public final class MenuFonts {
    private static final Set<GpuTextureView> PAGES = Collections.newSetFromMap(new WeakHashMap<>());

    private MenuFonts() {}

    public static void register(String name, GpuTextureView page) {
        if (name.startsWith("skyblocktoolkit:ui/") || name.startsWith("skyblocktoolkit:ui_bold/"))
            PAGES.add(page);
    }

    public static boolean smooth(GpuTextureView page) {
        return PAGES.contains(page);
    }
}
