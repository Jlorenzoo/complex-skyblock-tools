package com.skyblocktoolkit;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Subtle multi-layer atmospheric animation over the dusk shrine wallpaper with zero per-frame allocations. */
public final class DuskWallpaper {
    private static final Identifier DUSK = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/dusk.png");
    private static final Identifier SOFT_GLOW = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/soft_glow.png");
    private static final Identifier LIGHT_RAY = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/light_ray.png");
    private static final Identifier CLOUD_WISP = Identifier.fromNamespaceAndPath("skyblocktoolkit", "textures/gui/cloud_wisp.png");

    private static final float OVERSCAN = 0.992f;
    private static final float RAY_ANGLE_RAD = (float) Math.toRadians(32.0);

    // Layer 2: Twinkling stars (u: 0.04..0.66, v: 0.02..0.38)
    private static final int STAR_COUNT = 26;
    private static final float[] STAR_U = new float[STAR_COUNT];
    private static final float[] STAR_V = new float[STAR_COUNT];
    private static final float[] STAR_SIZE = new float[STAR_COUNT];
    private static final float[] STAR_PERIOD = new float[STAR_COUNT];
    private static final float[] STAR_PHASE = new float[STAR_COUNT];
    private static final int[] STAR_RGB = new int[STAR_COUNT];

    // Layer 3: Subtle twilight light rays (u: 0.50..0.94, v: 0.04..0.66)
    private static final int RAY_COUNT = 4;
    private static final float[] RAY_U = {0.59f, 0.70f, 0.81f, 0.90f};
    private static final float[] RAY_V = {0.26f, 0.28f, 0.30f, 0.34f};
    private static final float[] RAY_W = {0.10f, 0.13f, 0.11f, 0.09f};
    private static final float[] RAY_H = {0.54f, 0.62f, 0.58f, 0.48f};
    private static final float[] RAY_TILT = {-0.03f, 0.0f, 0.02f, 0.04f};
    private static final float[] RAY_PERIOD = {12.5f, 15.8f, 13.7f, 17.4f};
    private static final float[] RAY_PHASE = {0.15f, 0.52f, 0.81f, 0.34f};
    private static final float[] RAY_MAX_ALPHA = {0.115f, 0.140f, 0.125f, 0.110f};
    private static final int[] RAY_RGB = {0xFFA888, 0xFFB896, 0xFFA284, 0xFFBC9C};

    // Layer 4: Flowing waterfalls (left u: 0.718..0.735 v: 0.535..0.905, right u: 0.842..0.851 v: 0.575..0.890)
    private static final int STREAK_COUNT = 8;
    private static final float[] STREAK_U = {0.721f, 0.725f, 0.729f, 0.733f, 0.727f, 0.844f, 0.847f, 0.849f};
    private static final float[] STREAK_V0 = {0.538f, 0.535f, 0.540f, 0.542f, 0.536f, 0.576f, 0.575f, 0.580f};
    private static final float[] STREAK_V1 = {0.902f, 0.905f, 0.898f, 0.895f, 0.904f, 0.888f, 0.890f, 0.884f};
    private static final float[] STREAK_PERIOD = {1.6f, 1.9f, 1.75f, 2.1f, 2.3f, 1.65f, 2.0f, 2.2f};
    private static final float[] STREAK_PHASE = {0.05f, 0.38f, 0.71f, 0.19f, 0.56f, 0.14f, 0.49f, 0.83f};
    private static final float[] STREAK_W = {0.008f, 0.010f, 0.009f, 0.008f, 0.011f, 0.006f, 0.007f, 0.006f};
    private static final float[] STREAK_ALPHA = {0.34f, 0.42f, 0.36f, 0.28f, 0.40f, 0.26f, 0.34f, 0.24f};

    private static final int MIST_COUNT = 4;
    private static final float[] MIST_U = {0.722f, 0.727f, 0.732f, 0.846f};
    private static final float[] MIST_V = {0.905f, 0.915f, 0.900f, 0.885f};
    private static final float[] MIST_PERIOD = {2.8f, 3.4f, 3.0f, 3.2f};
    private static final float[] MIST_PHASE = {0.00f, 0.33f, 0.67f, 0.45f};
    private static final float[] MIST_SIZE = {0.055f, 0.068f, 0.052f, 0.044f};
    private static final float[] MIST_ALPHA = {0.22f, 0.28f, 0.20f, 0.16f};

    // Layer 5: Warm beacon & shrine lantern halos
    private static final int HALO_COUNT = 3;
    private static final float[] HALO_U = {0.119f, 0.742f, 0.900f};
    private static final float[] HALO_V = {0.455f, 0.326f, 0.295f};
    private static final float[] HALO_SIZE = {0.125f, 0.068f, 0.058f};
    private static final float[] HALO_PERIOD = {5.4f, 4.7f, 6.1f};
    private static final float[] HALO_PHASE = {0.10f, 0.47f, 0.79f};
    private static final int[] HALO_RGB = {0xFFC56B, 0xFFB85C, 0xFFBC64};

    // Layer 6: Drifting cloud wisps across lower cloud sea (v: 0.64..0.97)
    private static final int WISP_COUNT = 6;
    private static final float[] WISP_U0 = {0.05f, 0.32f, 0.64f, 0.88f, 0.18f, 0.52f};
    private static final float[] WISP_V = {0.72f, 0.84f, 0.68f, 0.91f, 0.94f, 0.79f};
    private static final float[] WISP_W = {0.26f, 0.32f, 0.24f, 0.34f, 0.28f, 0.30f};
    private static final float[] WISP_H = {0.10f, 0.12f, 0.09f, 0.13f, 0.11f, 0.11f};
    private static final float[] WISP_PERIOD = {32f, 42f, 28f, 48f, 36f, 44f};
    private static final float[] WISP_ALPHA = {0.115f, 0.135f, 0.105f, 0.150f, 0.125f, 0.110f};
    private static final int[] WISP_RGB = {0xFFD2DC, 0xE8C8E2, 0xFFC6CC, 0xFFD9C8, 0xDFC4E0, 0xFFCECE};

    // Layer 7: Gentle wind-drifting maple petals from canopy (u: 0.64..0.88, v: 0.14..0.34)
    private static final int PETAL_COUNT = 18;
    private static final float[] PETAL_U = new float[PETAL_COUNT];
    private static final float[] PETAL_V = new float[PETAL_COUNT];
    private static final float[] PETAL_PERIOD = new float[PETAL_COUNT];
    private static final float[] PETAL_PHASE = new float[PETAL_COUNT];
    private static final float[] PETAL_DRIFT_U = new float[PETAL_COUNT];
    private static final float[] PETAL_DRIFT_V = new float[PETAL_COUNT];
    private static final float[] PETAL_SIZE = new float[PETAL_COUNT];
    private static final float[] PETAL_ALPHA = new float[PETAL_COUNT];
    private static final int[] PETAL_RGB = new int[PETAL_COUNT];

    static {
        long seed = 0x5EED_D05CL;
        int[] starColors = {0xEAF0FF, 0xFFFFFF, 0xFFEEDD, 0xDCE8FF};
        for (int i = 0; i < STAR_COUNT; i++) {
            seed = nextSeed(seed);
            float rx = frac(seed);
            seed = nextSeed(seed);
            float ry = frac(seed);
            seed = nextSeed(seed);
            float r3 = frac(seed);
            // Quasi-uniform spread with gentle stratification across upper indigo sky
            float u = 0.04f + ((i + 0.2f + 0.6f * rx) / STAR_COUNT) * 0.62f;
            float v = 0.02f + ry * 0.35f;
            // Keep clear of the lighthouse spire (u: 0.08..0.16, v > 0.33)
            if (u > 0.08f && u < 0.17f && v > 0.31f) v -= 0.12f;
            STAR_U[i] = u;
            STAR_V[i] = v;
            STAR_SIZE[i] = 4.2f + r3 * 3.0f; // 2..4px visible Gaussian core
            STAR_PERIOD[i] = 4.0f + ((i * 7 + (int) (rx * 13)) % 11) * 0.48f; // 4.0..8.8s
            STAR_PHASE[i] = ry;
            STAR_RGB[i] = starColors[i % starColors.length];
        }

        int[] petalColors = {0xE83B5A, 0xFF6884, 0xD62A4C, 0xF24E6E};
        for (int i = 0; i < PETAL_COUNT; i++) {
            seed = nextSeed(seed);
            float a = frac(seed);
            seed = nextSeed(seed);
            float b = frac(seed);
            seed = nextSeed(seed);
            float c = frac(seed);
            PETAL_U[i] = 0.64f + a * 0.24f;
            PETAL_V[i] = 0.14f + b * 0.20f;
            PETAL_PERIOD[i] = 6.5f + c * 4.5f;
            PETAL_PHASE[i] = (i / (float) PETAL_COUNT + a * 0.2f) % 1f;
            PETAL_DRIFT_U[i] = -(0.14f + b * 0.12f);
            PETAL_DRIFT_V[i] = 0.22f + c * 0.16f;
            PETAL_SIZE[i] = 5.5f + (i % 4) * 0.56f;
            PETAL_ALPHA[i] = 0.45f + (i % 4) * 0.10f;
            PETAL_RGB[i] = petalColors[i % petalColors.length];
        }
    }

    private DuskWallpaper() {}

    public static void render(GuiGraphicsExtractor g, int w, int h) {
        if (w <= 0 || h <= 0) return;

        double t = (Util.getMillis() % 86_400_000L) * 0.001;
        float aspect = w / (float) h;
        float uSpan = Math.min(1f, aspect * 9f / 16f) * OVERSCAN;
        float vSpan = Math.min(1f, 16f / (9f * aspect)) * OVERSCAN;

        float baseU0 = (1f - uSpan) * 0.63f;
        float baseV0 = (1f - vSpan) * 0.5f;
        float du = (float) (Math.sin(t * 0.22) * 0.0025);
        float dv = (float) (Math.cos(t * 0.17) * 0.002);
        float u0 = clamp(baseU0 + du, 0f, 1f - uSpan);
        float v0 = clamp(baseV0 + dv, 0f, 1f - vSpan);

        // Layer 1: Base dusk wallpaper
        g.blit(DUSK, 0, 0, w, h, u0, u0 + uSpan, v0, v0 + vSpan);

        float uiScale = clamp(Math.min(w / 640f, h / 360f), 0.72f, 1.8f);
        float sceneW = w / uSpan;
        float sceneH = h / vSpan;

        // Layer 2: Twinkling stars
        for (int i = 0; i < STAR_COUNT; i++) {
            float sx = screenX(STAR_U[i], u0, uSpan, w);
            float sy = screenY(STAR_V[i], v0, vSpan, h);
            if (sx < -16f || sx > w + 16f || sy < -16f || sy > h + 16f) continue;
            double wave = 0.5 + 0.5 * Math.sin((t / STAR_PERIOD[i] + STAR_PHASE[i]) * (Math.PI * 2.0));
            float alpha = 0.14f + (float) (wave * wave) * 0.44f;
            int size = Math.max(3, Math.round(STAR_SIZE[i] * uiScale));
            drawTex(g, SOFT_GLOW, sx, sy, size, size, 64, 64, 0f, argb(alpha, STAR_RGB[i]));
        }

        // Layer 3: Subtle twilight light rays
        for (int i = 0; i < RAY_COUNT; i++) {
            float sx = screenX(RAY_U[i], u0, uSpan, w);
            float sy = screenY(RAY_V[i], v0, vSpan, h);
            double wave = 0.5 + 0.5 * Math.sin((t / RAY_PERIOD[i] + RAY_PHASE[i]) * (Math.PI * 2.0));
            float alpha = 0.055f + (float) wave * (RAY_MAX_ALPHA[i] - 0.055f);
            int rw = Math.max(20, Math.round(RAY_W[i] * sceneW));
            int rh = Math.max(64, Math.round(RAY_H[i] * sceneH));
            drawTex(g, LIGHT_RAY, sx, sy, rw, rh, 64, 256, RAY_ANGLE_RAD + RAY_TILT[i], argb(alpha, RAY_RGB[i]));
        }

        // Layer 4: Flowing waterfalls & plunge mist
        for (int i = 0; i < STREAK_COUNT; i++) {
            float phase = (float) ((t / STREAK_PERIOD[i] + STREAK_PHASE[i]) % 1.0);
            float fadeIn = smoothstep(0f, 0.18f, phase);
            float fadeOut = smoothstep(1f, 0.76f, phase);
            float alpha = STREAK_ALPHA[i] * fadeIn * fadeOut;
            float imgV = STREAK_V0[i] + phase * (STREAK_V1[i] - STREAK_V0[i]);
            float sx = screenX(STREAK_U[i], u0, uSpan, w);
            float sy = screenY(imgV, v0, vSpan, h);
            int sw = Math.max(3, Math.round(STREAK_W[i] * sceneW));
            int sh = Math.max(10, Math.round(sw * 3.4f));
            drawTex(g, SOFT_GLOW, sx, sy, sw, sh, 64, 64, 0f, argb(alpha, 0xD8F6FF));
        }
        for (int i = 0; i < MIST_COUNT; i++) {
            float phase = (float) ((t / MIST_PERIOD[i] + MIST_PHASE[i]) % 1.0);
            float envelope = (float) Math.sin(Math.PI * phase);
            float alpha = MIST_ALPHA[i] * envelope * envelope;
            float imgU = MIST_U[i] + (float) Math.sin(phase * Math.PI * 2.0) * 0.003f;
            float imgV = MIST_V[i] - phase * 0.030f;
            float sx = screenX(imgU, u0, uSpan, w);
            float sy = screenY(imgV, v0, vSpan, h);
            float grow = 0.75f + 0.55f * phase;
            int mw = Math.max(10, Math.round(MIST_SIZE[i] * sceneW * grow));
            int mh = Math.max(8, Math.round(mw * 0.65f));
            drawTex(g, SOFT_GLOW, sx, sy, mw, mh, 64, 64, 0f, argb(alpha, 0xE6F2FF));
        }

        // Layer 5: Warm beacon & shrine lantern glow pulse
        for (int i = 0; i < HALO_COUNT; i++) {
            float sx = screenX(HALO_U[i], u0, uSpan, w);
            float sy = screenY(HALO_V[i], v0, vSpan, h);
            double wave = 0.5 + 0.5 * Math.sin((t / HALO_PERIOD[i] + HALO_PHASE[i]) * (Math.PI * 2.0));
            float alpha = 0.18f + (float) wave * 0.16f;
            int size = Math.max(16, Math.round(HALO_SIZE[i] * sceneH * (0.96f + 0.06f * (float) wave)));
            drawTex(g, SOFT_GLOW, sx, sy, size, size, 64, 64, 0f, argb(alpha, HALO_RGB[i]));
        }

        // Layer 6: Drifting cloud wisps across lower cloud sea
        for (int i = 0; i < WISP_COUNT; i++) {
            float wrap = (float) ((WISP_U0[i] + t / WISP_PERIOD[i]) % 1.0);
            float imgU = -0.22f + wrap * 1.44f;
            float imgV = WISP_V[i] + (float) Math.sin(t * 0.14 + i * 1.3) * 0.005f;
            float sx = screenX(imgU, u0, uSpan, w);
            float sy = screenY(imgV, v0, vSpan, h);
            int ww = Math.max(48, Math.round(WISP_W[i] * sceneW));
            int wh = Math.max(20, Math.round(WISP_H[i] * sceneH));
            if (sx + ww * 0.5f < 0f || sx - ww * 0.5f > w) continue;
            float edgeFade = smoothstep(-0.22f, -0.02f, imgU) * smoothstep(1.22f, 1.02f, imgU);
            float alpha = WISP_ALPHA[i] * edgeFade;
            drawTex(g, CLOUD_WISP, sx, sy, ww, wh, 128, 64, 0f, argb(alpha, WISP_RGB[i]));
        }

        // Layer 7: Gentle wind-drifting maple petals
        for (int i = 0; i < PETAL_COUNT; i++) {
            float phase = (float) ((t / PETAL_PERIOD[i] + PETAL_PHASE[i]) % 1.0);
            float fade = smoothstep(0f, 0.12f, phase) * smoothstep(1f, 0.72f, phase);
            float alpha = PETAL_ALPHA[i] * fade;
            float flutter = (float) Math.sin(phase * 11.0 + i * 1.7);
            float imgU = PETAL_U[i] + PETAL_DRIFT_U[i] * phase + flutter * 0.008f;
            float imgV = PETAL_V[i] + PETAL_DRIFT_V[i] * phase + (float) Math.cos(phase * 8.0 + i) * 0.005f;
            float sx = screenX(imgU, u0, uSpan, w);
            float sy = screenY(imgV, v0, vSpan, h);
            if (sx < -12f || sx > w + 12f || sy < -12f || sy > h + 12f) continue;
            int pw = Math.max(3, Math.round(PETAL_SIZE[i] * uiScale));
            int ph = Math.max(2, Math.round(pw * 0.58f));
            float rot = 0.45f * flutter + phase * 2.2f + i;
            drawTex(g, SOFT_GLOW, sx, sy, pw, ph, 64, 64, rot, argb(alpha, PETAL_RGB[i]));
        }
    }

    private static float screenX(float imgU, float u0, float uSpan, int w) {
        return (imgU - u0) / uSpan * w;
    }

    private static float screenY(float imgV, float v0, float vSpan, int h) {
        return (imgV - v0) / vSpan * h;
    }

    private static void drawTex(GuiGraphicsExtractor g, Identifier tex, float cx, float cy,
            int drawW, int drawH, int texW, int texH, float angleRad, int argb) {
        if ((argb >>> 24) == 0 || drawW <= 0 || drawH <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        if (angleRad != 0f) g.pose().rotate(angleRad);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, -drawW / 2, -drawH / 2,
                0f, 0f, drawW, drawH, texW, texH, texW, texH, argb);
        g.pose().popMatrix();
    }

    private static int argb(float alpha, int rgb) {
        int a = Math.clamp(Math.round(alpha * 255f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static long nextSeed(long s) {
        return s * 6364136223846793005L + 1442695040888963407L;
    }

    private static float frac(long s) {
        return ((s >>> 40) & 0xFFFFFF) / (float) (1 << 24);
    }
}
