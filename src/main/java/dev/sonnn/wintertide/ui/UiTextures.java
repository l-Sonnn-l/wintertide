package dev.sonnn.wintertide.ui;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Generates high-resolution, 4x supersampled anti-aliased textures with hardware LINEAR
 * min/mag filtering and CLAMP_TO_EDGE addressing — completely eliminating UI shimmering/aliasing.
 */
public final class UiTextures {
    public static final Identifier ROUNDED_FILL = Identifier.fromNamespaceAndPath("wintertide", "ui/rounded_fill");
    public static final Identifier ROUNDED_BORDER = Identifier.fromNamespaceAndPath("wintertide", "ui/rounded_border");
    public static final Identifier CIRCLE = Identifier.fromNamespaceAndPath("wintertide", "ui/circle");
    public static final Identifier SOFT_GLOW = Identifier.fromNamespaceAndPath("wintertide", "ui/soft_glow");
    public static final Identifier CRYSTAL = Identifier.fromNamespaceAndPath("wintertide", "ui/crystal");
    public static final Identifier FROST_VIGNETTE = Identifier.fromNamespaceAndPath("wintertide", "fx/frost_vignette");
    public static final Identifier FOOTPRINT = Identifier.fromNamespaceAndPath("wintertide", "fx/footprint");
    public static final Identifier BREATH_STEAM = Identifier.fromNamespaceAndPath("wintertide", "textures/particle/breath_steam.png");
    public static final Identifier AURORA_BAND = Identifier.fromNamespaceAndPath("wintertide", "fx/aurora_band");
    public static final Identifier GARLAND_GLOW = Identifier.fromNamespaceAndPath("wintertide", "fx/garland_glow");

    public static final int TEX_SIZE = 64;
    public static final int CORNER_UV = 24;

    private static boolean initialized = false;

    private UiTextures() {}

    /**
     * DynamicTexture subclass that sets CLAMP_TO_EDGE + LINEAR filtering for both min and mag.
     */
    private static final class SmoothDynamicTexture extends DynamicTexture {
        SmoothDynamicTexture(String label, NativeImage image) {
            super(() -> label, image);
            this.sampler = RenderSystem.getSamplerCache().getSampler(
                    AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.LINEAR, false
            );
        }
    }

    /**
     * DynamicTexture subclass with CLAMP_TO_EDGE + NEAREST filtering for crisp authentic Minecraft pixel-art FX.
     */
    private static final class PixelArtDynamicTexture extends DynamicTexture {
        PixelArtDynamicTexture(String label, NativeImage image) {
            super(() -> label, image);
            this.sampler = RenderSystem.getSamplerCache().getSampler(
                    AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.NEAREST, FilterMode.NEAREST, false
            );
        }
    }

    public static void ensureInitialized() {
        if (initialized) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null) return;

        register(mc, ROUNDED_FILL, createRoundedFill());
        register(mc, ROUNDED_BORDER, createRoundedBorder());
        register(mc, CIRCLE, createCircle());
        register(mc, SOFT_GLOW, createSoftGlow());
        register(mc, CRYSTAL, createCrystal());
        register(mc, FROST_VIGNETTE, createFrostVignette());
        registerPixelArt(mc, FOOTPRINT, createFootprint());
        register(mc, AURORA_BAND, createAuroraBand());
        register(mc, GARLAND_GLOW, createGarlandGlow());
        initialized = true;
    }

    private static void registerPixelArt(Minecraft mc, Identifier id, NativeImage image) {
        PixelArtDynamicTexture tex = new PixelArtDynamicTexture(id.toString(), image);
        tex.upload();
        mc.getTextureManager().register(id, tex);
    }

    private static void register(Minecraft mc, Identifier id, NativeImage image) {
        SmoothDynamicTexture tex = new SmoothDynamicTexture(id.toString(), image);
        tex.upload();
        mc.getTextureManager().register(id, tex);
    }

    private static NativeImage createRoundedFill() {
        NativeImage img = new NativeImage(TEX_SIZE, TEX_SIZE, false);
        float half = TEX_SIZE * 0.5f;
        float radius = CORNER_UV;
        float bx = half - radius;
        float by = half - radius;

        for (int y = 0; y < TEX_SIZE; y++) {
            for (int x = 0; x < TEX_SIZE; x++) {
                float coverage = 0f;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float px = x + (sx + 0.5f) * 0.25f - half;
                        float py = y + (sy + 0.5f) * 0.25f - half;
                        float dx = Math.abs(px) - bx;
                        float dy = Math.abs(py) - by;
                        float dist = (float) Math.hypot(Math.max(dx, 0f), Math.max(dy, 0f))
                                + Math.min(Math.max(dx, dy), 0f) - radius;
                        if (dist <= 0f) coverage += 1f;
                    }
                }
                int alpha = Math.round((coverage / 16f) * 255f);
                img.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static NativeImage createRoundedBorder() {
        NativeImage img = new NativeImage(TEX_SIZE, TEX_SIZE, false);
        float half = TEX_SIZE * 0.5f;
        float radius = CORNER_UV;
        float bx = half - radius;
        float by = half - radius;
        float thickness = 3.2f; // smooth with LINEAR minification to a crisp 1px edge

        for (int y = 0; y < TEX_SIZE; y++) {
            for (int x = 0; x < TEX_SIZE; x++) {
                float coverage = 0f;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float px = x + (sx + 0.5f) * 0.25f - half;
                        float py = y + (sy + 0.5f) * 0.25f - half;
                        float dx = Math.abs(px) - bx;
                        float dy = Math.abs(py) - by;
                        float dist = (float) Math.hypot(Math.max(dx, 0f), Math.max(dy, 0f))
                                + Math.min(Math.max(dx, dy), 0f) - radius;
                        if (dist <= 0f && dist >= -thickness) coverage += 1f;
                    }
                }
                int alpha = Math.round((coverage / 16f) * 255f);
                img.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static NativeImage createCircle() {
        NativeImage img = new NativeImage(TEX_SIZE, TEX_SIZE, false);
        float half = TEX_SIZE * 0.5f;
        float r = half - 2.0f;
        for (int y = 0; y < TEX_SIZE; y++) {
            for (int x = 0; x < TEX_SIZE; x++) {
                float coverage = 0f;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float px = x + (sx + 0.5f) * 0.25f - half;
                        float py = y + (sy + 0.5f) * 0.25f - half;
                        if (px * px + py * py <= r * r) coverage += 1f;
                    }
                }
                int alpha = Math.round((coverage / 16f) * 255f);
                img.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static NativeImage createSoftGlow() {
        NativeImage img = new NativeImage(TEX_SIZE, TEX_SIZE, false);
        float half = TEX_SIZE * 0.5f;
        for (int y = 0; y < TEX_SIZE; y++) {
            for (int x = 0; x < TEX_SIZE; x++) {
                float dx = (x + 0.5f - half) / half;
                float dy = (y + 0.5f - half) / half;
                float d = (float) Math.hypot(dx, dy);
                float a = Math.max(0f, 1f - d);
                a = a * a * (3f - 2f * a);
                int alpha = Math.round(a * 255f);
                img.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static NativeImage createCrystal() {
        NativeImage img = new NativeImage(TEX_SIZE, TEX_SIZE, false);
        float half = TEX_SIZE * 0.5f;
        float radius = 25f;
        for (int y = 0; y < TEX_SIZE; y++) {
            for (int x = 0; x < TEX_SIZE; x++) {
                float coverage = 0f;
                float shadeSum = 0f;
                for (int sy = 0; sy < 4; sy++) {
                    for (int sx = 0; sx < 4; sx++) {
                        float px = x + (sx + 0.5f) * 0.25f - half;
                        float py = y + (sy + 0.5f) * 0.25f - half;
                        float d = Math.abs(px) * 1.15f + Math.abs(py) * 0.92f;
                        if (d <= radius) {
                            coverage += 1f;
                            float facet;
                            if (px < 0 && py < 0) facet = 1.0f;
                            else if (px >= 0 && py < 0) facet = 0.88f;
                            else if (px < 0 && py >= 0) facet = 0.78f;
                            else facet = 0.66f;
                            if (Math.abs(px) < 2.2f || Math.abs(py) < 2.2f) {
                                facet = Math.min(1.0f, facet + 0.16f);
                            }
                            shadeSum += facet;
                        }
                    }
                }
                if (coverage > 0f) {
                    int alpha = Math.round((coverage / 16f) * 255f);
                    int lum = Math.min(255, Math.round((shadeSum / coverage) * 255f));
                    img.setPixel(x, y, (alpha << 24) | (lum << 16) | (lum << 8) | lum);
                } else {
                    img.setPixel(x, y, 0);
                }
            }
        }
        return img;
    }

    /**
     * 128x128 icy crystalline frost vignette for blizzard screen freeze effect.
     */
    private static NativeImage createFrostVignette() {
        int s = 128;
        NativeImage img = new NativeImage(s, s, false);
        for (int y = 0; y < s; y++) {
            float ny = (y + 0.5f) / s * 2f - 1f;
            for (int x = 0; x < s; x++) {
                float nx = (x + 0.5f) / s * 2f - 1f;
                // Distance from center (oval/rounded-box edge)
                float edgeDist = Math.max(Math.abs(nx), Math.abs(ny)) * 0.55f + (float) Math.hypot(nx, ny) * 0.45f;
                float ang = (float) Math.atan2(ny, nx);
                // Delicate crystalline frost needles along screen edges
                float crystal = (float) (Math.sin(ang * 14f) * 0.045f + Math.cos(ang * 29f + edgeDist * 10f) * 0.03f
                        + Math.sin((nx * 19f + ny * 17f)) * 0.025f);
                float f = Math.max(0f, (edgeDist + crystal - 0.56f) / 0.52f);
                f = Math.min(1f, f);
                float alphaF = f * f * (3f - 2f * f);
                int alpha = Math.round(alphaF * 220f);
                // Crisp frosty pale cyan-white
                int r = Math.min(255, Math.round(205 + 50 * f));
                int g = Math.min(255, Math.round(235 + 20 * f));
                int b = 255;
                img.setPixel(x, y, (alpha << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return img;
    }

    /**
     * 16x16 authentic Minecraft voxel/rectangular footprint matching player leg proportions.
     * Uses crisp NEAREST pixel-art edges with soft recessed blue-grey snow indentation shading.
     */
    private static NativeImage createFootprint() {
        int s = 16;
        NativeImage img = new NativeImage(s, s, false);
        // 10x10 inner rectangular print with subtle beveled rim (Minecraft pixel aesthetic)
        // Alpha level table (0..10)
        int[][] mask = {
                {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},
                {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},
                {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},
                {0,0,0,3,5,5,5,5,5,5,5,5,3,0,0,0},
                {0,0,0,5,8,9,9,9,9,9,9,8,5,0,0,0},
                {0,0,0,5,9,10,10,10,10,10,10,9,5,0,0,0},
                {0,0,0,5,9,10,9,9,9,9,10,9,5,0,0,0},
                {0,0,0,5,9,9,9,8,8,9,9,9,5,0,0,0},
                {0,0,0,5,9,9,9,8,8,9,9,9,5,0,0,0},
                {0,0,0,5,9,10,9,9,9,9,10,9,5,0,0,0},
                {0,0,0,5,9,10,10,10,10,10,10,9,5,0,0,0},
                {0,0,0,5,8,9,9,9,9,9,9,8,5,0,0,0},
                {0,0,0,3,5,5,5,5,5,5,5,5,3,0,0,0},
                {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},
                {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0},
                {0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0}
        };
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                int v = mask[y][x];
                if (v == 0) {
                    img.setPixel(x, y, 0);
                } else {
                    int alpha = Math.min(220, v * 20);
                    // Deeper center pixel recess (cool slate blue shadow reading cleanly on white snow)
                    int r = Math.max(82, 138 - v * 5);
                    int g = Math.max(112, 166 - v * 5);
                    int b = Math.max(150, 200 - v * 4);
                    img.setPixel(x, y, (alpha << 24) | (r << 16) | (g << 8) | b);
                }
            }
        }
        return img;
    }

    /**
     * 128x64 smooth vertical curtain gradient with shimmering streaks for Aurora Borealis.
     */
    private static NativeImage createAuroraBand() {
        int w = 128, h = 64;
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / h; // 0 = top, 1 = bottom
            // Bright crisp lower edge, softly fading upward into night sky
            float vert = (float) (Math.pow(v, 1.4) * Math.sin(v * Math.PI));
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / w;
                float edgeFade = (float) Math.sin(u * Math.PI);
                float curtain = 0.55f + 0.45f * (float) (Math.sin(u * 25.1327f) * 0.6 + Math.sin(u * 50.265f + v * 3f) * 0.4);
                float a = Math.max(0f, Math.min(1f, vert * edgeFade * curtain * 2.1f));
                int alpha = Math.round(a * 255f);
                img.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    /**
     * 32x32 soft warm festive bulb halo for optional spruce garlands & fireworks.
     */
    private static NativeImage createGarlandGlow() {
        int s = 32;
        NativeImage img = new NativeImage(s, s, false);
        for (int y = 0; y < s; y++) {
            float dy = (y + 0.5f - 16f) / 15f;
            for (int x = 0; x < s; x++) {
                float dx = (x + 0.5f - 16f) / 15f;
                float d = (float) Math.hypot(dx, dy);
                float core = Math.max(0f, 1f - d * 2.4f);
                float halo = Math.max(0f, 1f - d);
                float a = Math.min(1f, core + halo * halo * 0.65f);
                int alpha = Math.round(a * 255f);
                img.setPixel(x, y, (alpha << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }
}
