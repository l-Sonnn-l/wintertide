package dev.sonnn.wintertide.ui;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * True Window-Only Apple Liquid Glass GPU backdrop:
 * 1. During Screen.extractRenderState, schedules capture (pendingWorldCapture = true) and emits
 *    compact rounded physical-pixel slices referencing viewQuarter into GuiRenderState.
 * 2. During GameRenderer.render() — strictly AFTER renderLevel() and BEFORE GuiRenderer.render() —
 *    captureWorldBeforeGui() runs the cached 4-pass dual-pyramid linear GPU blur
 *    (full -> half -> quarter -> eighth -> quarter) via RenderPipelines.TRACY_BLIT on the clean 3D scene
 *    (zero GUI self-feedback loop!) while keeping the world outside the menu 100% razor-sharp!
 * Textures are strictly cached and recreated ONLY on framebuffer resize.
 */
public final class LiquidGlassBackdrop {
    private static int cachedW = -1;
    private static int cachedH = -1;
    private static boolean pendingWorldCapture = false;

    private static GpuTexture texHalf, texQuarter, texEighth;
    private static GpuTextureView viewHalf, viewQuarter, viewEighth;

    private LiquidGlassBackdrop() {}

    public static void captureAndDrawWindow(GuiGraphicsExtractor g,
                                            int guiWinX, int guiWinY, int guiWinW, int guiWinH,
                                            int guiCornerRadius, int liftGuiY) {
        captureAndDrawWindow(g, guiWinX, guiWinY, guiWinW, guiWinH, guiCornerRadius, liftGuiY, 1.0f);
    }

    public static void captureAndDrawWindow(GuiGraphicsExtractor g,
                                            int guiWinX, int guiWinY, int guiWinW, int guiWinH,
                                            int guiCornerRadius, int liftGuiY, float scaleFactor) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.gameRenderer == null) {
            return;
        }
        RenderTarget mainTarget = mc.gameRenderer.mainRenderTarget();
        if (mainTarget == null) {
            return;
        }

        int fbW = mainTarget.width;
        int fbH = mainTarget.height;
        if (fbW <= 4 || fbH <= 4) return;

        try {
            ensureTargets(fbW, fbH);
            if (viewQuarter == null) return;

            // Mark for GPU blur capture right before GuiRenderer.render() executes this frame!
            pendingWorldCapture = true;

            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            float guiScale = (float) mc.getWindow().getGuiScale();
            int px0 = Math.round(guiWinX * guiScale);
            int py0 = Math.round((guiWinY + liftGuiY) * guiScale);
            int pw = Math.round(guiWinW * guiScale);
            int ph = Math.round(guiWinH * guiScale);
            int pr = Math.max(2, Math.min(Math.min(pw, ph) / 2, Math.round(guiCornerRadius * guiScale)));

            g.pose().pushMatrix();
            g.pose().scale(1.0f / guiScale, 1.0f / guiScale);
            if (Math.abs(scaleFactor - 1.0f) > 0.001f) {
                float cx = px0 + pw * 0.5f;
                float cy = py0 + ph * 0.5f;
                g.pose().translate(cx, cy);
                g.pose().scale(scaleFactor, scaleFactor);
                g.pose().translate(-cx, -cy);
            }

            // Coarse rounded-cap slices (step = 3..4 phys px) cut draw calls by ~75% with smooth corners
            // because WebUiCanvas's anti-aliased border cleanly masks the outer edge.
            int step = Math.max(2, Math.round(pr / 10f));

            for (int dy = 0; dy < pr; dy += step) {
                int sliceH = Math.min(step, pr - dy);
                float cy = pr - (dy + sliceH * 0.5f);
                int inset = Math.max(0, Math.round(pr - (float) Math.sqrt(Math.max(0f, pr * pr - cy * cy))));
                emitPhysicalSlice(g, viewQuarter, linear, px0 + inset, py0 + dy, px0 + pw - inset, py0 + dy + sliceH, fbW, fbH);
            }

            if (ph > pr * 2) {
                emitPhysicalSlice(g, viewQuarter, linear, px0, py0 + pr, px0 + pw, py0 + ph - pr, fbW, fbH);
            }

            for (int dy = 0; dy < pr; dy += step) {
                int sliceH = Math.min(step, pr - dy);
                float cy = dy + sliceH * 0.5f;
                int inset = Math.max(0, Math.round(pr - (float) Math.sqrt(Math.max(0f, pr * pr - cy * cy))));
                int rowY = py0 + ph - pr + dy;
                emitPhysicalSlice(g, viewQuarter, linear, px0 + inset, rowY, px0 + pw - inset, rowY + sliceH, fbW, fbH);
            }

            g.pose().popMatrix();
        } catch (Throwable ignored) {
            pendingWorldCapture = false;
        }
    }

    /**
     * Invoked by GameRendererGlassMixin right before GuiRenderer.render() so mainRenderTarget
     * holds the pure 3D world of the current frame without any previous-frame menu pixels!
     * Uses a 4-pass pyramid: full -> half -> quarter -> eighth -> quarter.
     */
    public static void captureWorldBeforeGui() {
        if (!pendingWorldCapture) return;
        pendingWorldCapture = false;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.gameRenderer == null) return;

        RenderTarget mainTarget = mc.gameRenderer.mainRenderTarget();
        if (mainTarget == null || mainTarget.getColorTextureView() == null) return;

        try {
            ensureTargets(mainTarget.width, mainTarget.height);
            if (viewQuarter == null) return;

            GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            CompiledRenderPipeline blitPipe = RenderSystem.getCompiledPipeline(RenderPipelines.TRACY_BLIT);
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();

            // 4-pass dual-pyramid blur: full -> 1/2 -> 1/4 -> 1/8 -> 1/4
            blitPass(encoder, blitPipe, linear, mainTarget.getColorTextureView(), viewHalf);
            blitPass(encoder, blitPipe, linear, viewHalf, viewQuarter);
            blitPass(encoder, blitPipe, linear, viewQuarter, viewEighth);
            blitPass(encoder, blitPipe, linear, viewEighth, viewQuarter);
        } catch (Throwable ignored) {
        }
    }

    private static void emitPhysicalSlice(GuiGraphicsExtractor g, GpuTextureView tex, GpuSampler sampler,
                                          int x0, int y0, int x1, int y1, int fbW, int fbH) {
        int cx0 = Math.max(0, Math.min(fbW, x0));
        int cx1 = Math.max(0, Math.min(fbW, x1));
        int cy0 = Math.max(0, Math.min(fbH, y0));
        int cy1 = Math.max(0, Math.min(fbH, y1));
        if (cx1 <= cx0 || cy1 <= cy0) return;

        float u0 = cx0 / (float) fbW;
        float u1 = cx1 / (float) fbW;
        float v0 = 1.0f - (cy0 / (float) fbH);
        float v1 = 1.0f - (cy1 / (float) fbH);

        g.blit(tex, sampler, cx0, cy0, cx1, cy1, u0, u1, v0, v1);
    }

    private static void blitPass(CommandEncoder encoder, CompiledRenderPipeline pipe, GpuSampler sampler,
                                 GpuTextureView src, GpuTextureView dst) {
        try (RenderPass pass = encoder.createRenderPass(
                () -> "Wintertide Liquid Glass Blur",
                dst, Optional.empty(), null, OptionalDouble.empty()
        )) {
            pass.setPipeline(pipe);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("InSampler", src, sampler);
            pass.draw(3, 1, 0, 0);
        }
    }

    private static void ensureTargets(int fbW, int fbH) {
        if (fbW == cachedW && fbH == cachedH && viewHalf != null && viewQuarter != null && viewEighth != null) {
            return;
        }
        releaseAll();
        cachedW = fbW;
        cachedH = fbH;

        GpuDevice dev = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING;

        int w2 = Math.max(2, (fbW + 1) / 2), h2 = Math.max(2, (fbH + 1) / 2);
        int w4 = Math.max(2, (fbW + 3) / 4), h4 = Math.max(2, (fbH + 3) / 4);
        int w8 = Math.max(2, (fbW + 7) / 8), h8 = Math.max(2, (fbH + 7) / 8);

        texHalf = dev.createTexture(() -> "Wintertide Glass 1/2", usage, GpuFormat.RGBA8_UNORM, w2, h2, 1, 1);
        viewHalf = dev.createTextureView(texHalf);

        texQuarter = dev.createTexture(() -> "Wintertide Glass 1/4", usage, GpuFormat.RGBA8_UNORM, w4, h4, 1, 1);
        viewQuarter = dev.createTextureView(texQuarter);

        texEighth = dev.createTexture(() -> "Wintertide Glass 1/8", usage, GpuFormat.RGBA8_UNORM, w8, h8, 1, 1);
        viewEighth = dev.createTextureView(texEighth);
    }

    public static void releaseAll() {
        pendingWorldCapture = false;
        closePair(viewEighth, texEighth); viewEighth = null; texEighth = null;
        closePair(viewQuarter, texQuarter); viewQuarter = null; texQuarter = null;
        closePair(viewHalf, texHalf); viewHalf = null; texHalf = null;
        cachedW = -1;
        cachedH = -1;
    }

    private static void closePair(GpuTextureView v, GpuTexture t) {
        try { if (v != null) v.close(); } catch (Throwable ignored) {}
        try { if (t != null) t.close(); } catch (Throwable ignored) {}
    }
}
