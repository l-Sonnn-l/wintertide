package dev.sonnn.wintertide.visual;

import dev.sonnn.wintertide.compat.IrisCompat;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.events.CozyWarmthController;
import dev.sonnn.wintertide.events.FireworkShowcaseController;
import dev.sonnn.wintertide.music.MusicPlaylistManager;
import dev.sonnn.wintertide.music.WintertideMusicEngine;
import dev.sonnn.wintertide.ui.UiDraw;
import dev.sonnn.wintertide.ui.UiMotion;
import dev.sonnn.wintertide.ui.UiTextures;
import dev.sonnn.wintertide.ui.WebUiCanvas;
import dev.sonnn.wintertide.ui.WinterTheme;
import dev.sonnn.wintertide.ui.WintertideI18n;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Renders all Wintertide HUD layers:
 * - Atmospheric Winter Tone grading (Iris-aware + Cozy Warmth shift)
 * - Blizzard Screen Freeze crystalline vignette
 * - Custom Hotbar & Offhand frames rendered ON TOP OF all resource-pack textures via HudHotbarMixin
 *   (Frost Glass, New Year Santa Red/Green/Gold, Pixel Art Snow, or Vanilla)
 * - High-DPI 1:1 WebUiCanvas Music Switch Widget with smooth dual-title crossfade & 4-bar visualizer
 * - High-DPI 1:1 WebUiCanvas Live New Year Countdown Widget with spinning snowflake, drifting snow,
 *   shimmering border, and per-second flip-slide digits!
 */
public final class WinterHudRenderer {
    private static final Identifier ID_TONE_AND_FROST = Identifier.fromNamespaceAndPath("wintertide", "tone_and_frost");
    private static final Identifier ID_WIDGETS = Identifier.fromNamespaceAndPath("wintertide", "widgets");

    // Dedicated High-DPI 1:1 canvases for HUD widgets (crisp fractional typography at any GUI scale!)
    private static final WebUiCanvas MUSIC_CANVAS = new WebUiCanvas("ui/hud_music_widget");
    private static final WebUiCanvas COUNTDOWN_CANVAS = new WebUiCanvas("ui/hud_countdown_widget");

    // Smooth animations
    private static final UiMotion widgetSlide = new UiMotion(0f, 0.085f);
    private static final UiMotion trackSwitchAnim = new UiMotion(1f, 0.11f);
    private static final UiMotion countdownSlide = new UiMotion(0f, 0.085f);
    private static final UiMotion secFlipAnim = new UiMotion(1f, 0.075f);
    private static final UiMotion hotbarSlotAnim = new UiMotion(0f, 0.042f);

    private static String lastSeenTrackId = "";
    private static String outgoingTrackTitle = "";
    private static String currentCachedTitle = "";
    private static long lastSeenSecond = -1L;
    private static long prevSecondVal = 0L;

    // Micro-particles drifting continuously inside the New Year Countdown card
    private static final int CD_FLAKES = 9;
    private static final float[] cdFx = new float[CD_FLAKES];
    private static final float[] cdFy = new float[CD_FLAKES];
    private static final float[] cdSpd = new float[CD_FLAKES];
    private static boolean cdFlakesReady = false;

    private static long lastHudNanos = System.nanoTime();
    private static float frameDt = 0.016f;

    private WinterHudRenderer() {}

    public static void register() {
        HudElementRegistry.addFirst(ID_TONE_AND_FROST, WinterHudRenderer::renderToneAndFrost);
        HudElementRegistry.addLast(ID_WIDGETS, WinterHudRenderer::renderWidgets);
    }

    public static boolean shouldOverrideHotbar() {
        if (FireworkShowcaseController.isActive()) {
            return false;
        }
        WintertideConfig cfg = ConfigManager.get();
        return cfg.modEnabled && cfg.ui.hudStyle != null && cfg.ui.hudStyle != WintertideConfig.HudStyle.VANILLA;
    }

    /**
     * Replaces/overlays resource-pack HOTBAR_SPRITE directly inside Hud.extractItemHotbar BEFORE items render,
     * so resource packs (Unique Dark, Pepeland Pack, etc.) never obscure Wintertide's hotbar!
     */
    public static void renderHotbarMainFrame(GuiGraphicsExtractor g, int hbX, int hbY, int hbW, int hbH) {
        UiTextures.ensureInitialized();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        WintertideConfig cfg = ConfigManager.get();
        WinterTheme theme = WinterTheme.of(cfg.menu);
        WintertideConfig.HudStyle style = resolveEffectiveHudStyle(cfg, theme);

        float sel = hotbarSlotAnim.advance(mc.player.getInventory().getSelectedSlot(), frameDt, cfg.menu.animations);
        int slotX = hbX + Math.round(sel * 20f);

        if (style == WintertideConfig.HudStyle.NEW_YEAR) {
            // Festive New Year Santa Hotbar: deep evergreen glass + golden border + 9 recessed wells + Santa crimson active slot!
            UiDraw.drawGlassPanel(g, hbX - 2, hbY - 1, hbW + 4, hbH + 2, 7,
                    0xEC0C221A, 0xE0F6C96B, 0x45FFE8A8);
            for (int i = 0; i < 9; i++) {
                int sx = hbX + 3 + i * 20;
                UiDraw.fillRoundedRect(g, sx, hbY + 3, 16, 16, 4, 0x6606120D);
            }
            // Glowing Santa-crimson & gold selection frame
            UiDraw.drawSoftGlow(g, slotX - 3, hbY - 3, 28, 28, 0x66D93848);
            UiDraw.drawGlassPanel(g, slotX, hbY - 1, 22, 24, 6,
                    0xD8C92A3A, 0xFFFFDF8E, 0x55FFFFFF);
        } else if (style == WintertideConfig.HudStyle.FROST_GLASS) {
            // High-opacity frosted crystal dark glass (completely covers any resource pack!) + 9 crisp slot wells
            UiDraw.drawGlassPanel(g, hbX - 2, hbY - 1, hbW + 4, hbH + 2, 7,
                    0xE80F182B, WinterTheme.withAlpha(theme.accent, 0xB8), 0x38FFFFFF);
            for (int i = 0; i < 9; i++) {
                int sx = hbX + 3 + i * 20;
                UiDraw.fillRoundedRect(g, sx, hbY + 3, 16, 16, 4, 0x58070C17);
            }
            UiDraw.drawSoftGlow(g, slotX - 3, hbY - 3, 28, 28, WinterTheme.withAlpha(theme.accent, 0x5C));
            UiDraw.drawGlassPanel(g, slotX, hbY - 1, 22, 24, 6,
                    WinterTheme.withAlpha(theme.accentPill, 0x98),
                    WinterTheme.withAlpha(theme.accent, 0xEE), 0x44FFFFFF);
        } else if (style == WintertideConfig.HudStyle.PIXEL_ART) {
            // Classic winter pixel-art slate & ice hotbar
            g.fill(hbX, hbY, hbX + hbW, hbY + hbH, 0xEC152033);
            g.fill(hbX - 1, hbY + 1, hbX, hbY + hbH, 0xFFD64550);
            g.fill(hbX + hbW, hbY + 1, hbX + hbW + 1, hbY + hbH, 0xFFD64550);
            for (int i = 0; i < 9; i++) {
                int sx = hbX + 3 + i * 20;
                g.fill(sx, hbY + 3, sx + 16, hbY + 19, 0x880A111D);
                g.fill(sx, hbY + 19, sx + 16, hbY + 20, 0x38A8D8FF);
            }
            g.fill(slotX, hbY - 1, slotX + 22, hbY + 22, 0x5558A6FF);
            g.fill(slotX, hbY - 1, slotX + 22, hbY + 1, 0xFFF2FAFF);
            g.fill(slotX, hbY + 21, slotX + 22, hbY + 22, 0xFF8CC8FF);
            g.fill(slotX, hbY, slotX + 1, hbY + 22, 0xFFDFF2FF);
            g.fill(slotX + 21, hbY, slotX + 22, hbY + 22, 0xFFDFF2FF);
        }
    }

    public static void renderHotbarOffhandFrame(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean isLeft) {
        UiTextures.ensureInitialized();
        WintertideConfig cfg = ConfigManager.get();
        WinterTheme theme = WinterTheme.of(cfg.menu);
        WintertideConfig.HudStyle style = resolveEffectiveHudStyle(cfg, theme);

        int boxX = isLeft ? x : x + (w - 22);
        int boxY = y + 1;

        if (style == WintertideConfig.HudStyle.NEW_YEAR) {
            UiDraw.drawGlassPanel(g, boxX, boxY, 22, 22, 6, 0xEC0C221A, 0xDAF6C96B, 0x38FFE8A8);
            UiDraw.fillRoundedRect(g, boxX + 3, boxY + 3, 16, 16, 4, 0x6606120D);
        } else if (style == WintertideConfig.HudStyle.FROST_GLASS) {
            UiDraw.drawGlassPanel(g, boxX, boxY, 22, 22, 6,
                    0xE80F182B, WinterTheme.withAlpha(theme.accent, 0xA8), 0x32FFFFFF);
            UiDraw.fillRoundedRect(g, boxX + 3, boxY + 3, 16, 16, 4, 0x58070C17);
        } else if (style == WintertideConfig.HudStyle.PIXEL_ART) {
            g.fill(boxX, boxY, boxX + 22, boxY + 22, 0xEC152033);
            g.fill(boxX + 3, boxY + 3, boxX + 19, boxY + 19, 0x880A111D);
            g.fill(boxX, boxY - 1, boxX + 22, boxY + 1, 0xFFEEF7FF);
        }
    }

    /**
     * Drawn at @At("TAIL") of Hud.extractItemHotbar — sits ON TOP OF everything (snowy caps, holiday trim)
     * without obscuring item icons or stack counts!
     */
    public static void renderHotbarTopCrown(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return;

        WintertideConfig cfg = ConfigManager.get();
        WinterTheme theme = WinterTheme.of(cfg.menu);
        WintertideConfig.HudStyle style = resolveEffectiveHudStyle(cfg, theme);

        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int hbW = 182;
        int hbH = 22;
        int hbX = sw / 2 - 91;
        int hbY = sh - hbH;
        int slotX = hbX + Math.round(hotbarSlotAnim.value() * 20f);

        if (style == WintertideConfig.HudStyle.NEW_YEAR) {
            // Fluffy white snowdrifts perched on top corners of the holiday hotbar + pine-emerald & gold holly accents!
            UiDraw.fillRoundedRect(g, hbX + 2, hbY - 3, 34, 3, 1, 0xF2F7FBFF);
            UiDraw.fillRoundedRect(g, hbX + 8, hbY - 4, 18, 2, 1, 0xFFFFFFFF);
            UiDraw.fillRoundedRect(g, hbX + 74, hbY - 3, 34, 3, 1, 0xEEF5FAFF);
            UiDraw.fillRoundedRect(g, hbX + hbW - 36, hbY - 3, 34, 3, 1, 0xF2F7FBFF);
            UiDraw.fillRoundedRect(g, hbX + hbW - 26, hbY - 4, 18, 2, 1, 0xFFFFFFFF);

            // Pine-green & crimson holly berry dots at both ends
            UiDraw.fillCircle(g, hbX - 2, hbY + 1, 4, 0xFF2EAE6D);
            UiDraw.fillCircle(g, hbX + 1, hbY - 1, 3, 0xFFD93848);
            UiDraw.fillCircle(g, hbX + hbW - 2, hbY + 1, 4, 0xFF2EAE6D);
            UiDraw.fillCircle(g, hbX + hbW - 3, hbY - 1, 3, 0xFFD93848);

            // Active slot golden crown indicator bar
            UiDraw.fillRoundedRect(g, slotX + 5, hbY - 2, 12, 2, 1, 0xFFFFE08A);
        } else if (style == WintertideConfig.HudStyle.FROST_GLASS) {
            // Delicate icy snow caps & active slot top specular indicator
            UiDraw.fillRoundedRect(g, hbX + 4, hbY - 2, 26, 2, 1, 0xCCEBF6FF);
            UiDraw.fillRoundedRect(g, hbX + hbW - 30, hbY - 2, 26, 2, 1, 0xCCEBF6FF);
            UiDraw.fillRoundedRect(g, slotX + 5, hbY - 2, 12, 2, 1, 0xFFFFFFFF);
        } else if (style == WintertideConfig.HudStyle.PIXEL_ART) {
            // Pixel-art snowdrifts & icicles hanging over the top edge
            g.fill(hbX - 1, hbY - 2, hbX + hbW + 1, hbY, 0xFFF2FAFF);
            g.fill(hbX + 6, hbY - 3, hbX + 32, hbY - 2, 0xFFFFFFFF);
            g.fill(hbX + 74, hbY - 3, hbX + 110, hbY - 2, 0xFFFFFFFF);
            g.fill(hbX + 148, hbY - 3, hbX + 175, hbY - 2, 0xFFFFFFFF);
            // Tiny pixel icicles
            g.fill(hbX + 22, hbY, hbX + 24, hbY + 3, 0xFFD8F0FF);
            g.fill(hbX + 96, hbY, hbX + 98, hbY + 4, 0xFFD8F0FF);
            g.fill(hbX + 160, hbY, hbX + 162, hbY + 3, 0xFFD8F0FF);
        }
    }

    private static WintertideConfig.HudStyle resolveEffectiveHudStyle(WintertideConfig cfg, WinterTheme theme) {
        if (cfg.ui.hudStyle == WintertideConfig.HudStyle.FROST_GLASS && theme.isNewYear) {
            return WintertideConfig.HudStyle.NEW_YEAR;
        }
        return cfg.ui.hudStyle;
    }

    private static void renderToneAndFrost(GuiGraphicsExtractor g, DeltaTracker delta) {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // 1. Atmospheric Winter Tone Grading
        if (cfg.tone.enabled && cfg.tone.intensity > 0.01f && mc.level.dimension() == Level.OVERWORLD) {
            float strength = cfg.tone.intensity;
            if (cfg.tone.respectIrisShaders && IrisCompat.isShaderPackInUse()) {
                strength *= 0.40f;
            }

            float warmthShift = cfg.events.cozyWarmthEffect ? CozyWarmthController.getWarmthFactor() * 0.28f : 0f;
            float temp = Math.max(-1f, Math.min(1f, cfg.tone.temperature + warmthShift));

            int r, gr, b;
            if (temp < 0f) {
                float c = -temp;
                r = Math.round(210 - 90 * c);
                gr = Math.round(230 - 40 * c);
                b = 255;
            } else {
                r = 255;
                gr = Math.round(220 - 35 * temp);
                b = Math.round(185 - 85 * temp);
            }

            float satFactor = Math.max(0.5f, Math.min(1.4f, cfg.tone.saturation));
            float desatMix = satFactor < 1.0f ? (1.0f - satFactor) * 0.9f : 0f;
            r = Math.round(r + (225 - r) * desatMix);
            gr = Math.round(gr + (232 - gr) * desatMix);
            b = Math.round(b + (240 - b) * desatMix);

            float contrastBoost = Math.max(0f, (cfg.tone.contrast - 1.0f) * 1.4f);
            float vibrancyBoost = Math.max(0f, (satFactor - 1.0f) * 0.6f);

            int topAlpha = Math.round(strength * (18f + cfg.tone.winterFogStrength * 22f + vibrancyBoost * 12f));
            int botAlpha = Math.round(strength * (14f + contrastBoost * 18f));
            int topCol = (Math.min(54, topAlpha) << 24) | (r << 16) | (gr << 8) | b;
            int botCol = (Math.min(44, botAlpha) << 24) | (r << 16) | (gr << 8) | b;
            g.fillGradient(0, 0, sw, sh, topCol, botCol);
        }

        // 2. Blizzard Screen Freeze Vignette
        float frost = CozyWarmthController.getScreenFrostLevel();
        if (frost > 0.01f && !FireworkShowcaseController.isActive()) {
            UiTextures.ensureInitialized();
            int alpha = Math.min(220, Math.round(frost * 210f));
            int color = (alpha << 24) | 0x00FFFFFF;
            g.blit(RenderPipelines.GUI_TEXTURED, UiTextures.FROST_VIGNETTE,
                    0, 0, 0, 0, sw, sh, 128, 128, 128, 128, color);
        }
    }

    private static void renderWidgets(GuiGraphicsExtractor g, DeltaTracker delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastHudNanos) / 1_000_000_000.0f));
        lastHudNanos = now;
        frameDt = dt;

        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled || FireworkShowcaseController.isActive()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        float guiScale = (float) mc.getWindow().getGuiScale();
        WinterTheme theme = WinterTheme.of(cfg.menu);

        // 1. High-DPI Smoothly Animated Music Switch Widget (OFF by default)
        MusicPlaylistManager.TrackEntry track = WintertideMusicEngine.getCurrentTrack();
        boolean showMusic = cfg.music.enabled && cfg.music.showPlayerWidget && track != null;
        float musicSlide = widgetSlide.advance(showMusic ? 1f : 0f, dt, cfg.menu.animations);

        if (track != null && !track.id().equals(lastSeenTrackId)) {
            outgoingTrackTitle = currentCachedTitle;
            currentCachedTitle = track.title();
            lastSeenTrackId = track.id();
            trackSwitchAnim.snap(0f);
        } else if (track != null && currentCachedTitle.isEmpty()) {
            currentCachedTitle = track.title();
        }
        float switchP = trackSwitchAnim.advance(1f, dt, cfg.menu.animations);

        if (musicSlide > 0.02f && track != null) {
            renderHighDpiMusicWidget(g, sw, sh, guiScale, cfg.music.widgetCorner, track, theme,
                    musicSlide, switchP, cfg.menu.useModernFont);
        }

        // 2. High-DPI Presentable Constantly-Animated New Year Countdown Widget (OFF by default)
        float cdSlide = countdownSlide.advance(cfg.events.newYearCountdown ? 1f : 0f, dt, cfg.menu.animations);
        if (cdSlide > 0.02f) {
            renderHighDpiCountdownWidget(g, sw, sh, guiScale, cfg.events.countdownCorner, theme,
                    cdSlide, dt, cfg.menu.animations, cfg.menu.useModernFont);
        }
    }

    private static void renderHighDpiMusicWidget(GuiGraphicsExtractor g, int sw, int sh, float guiScale,
                                                 WintertideConfig.WidgetCorner corner,
                                                 MusicPlaylistManager.TrackEntry track, WinterTheme theme,
                                                 float slide, float switchP, boolean modernFont) {
        int cardW = 178;
        int cardH = 38;
        int[] pos = cornerPos(corner, sw, sh, cardW, cardH, 10);

        boolean rightSide = (corner == WintertideConfig.WidgetCorner.TOP_RIGHT
                || corner == WintertideConfig.WidgetCorner.BOTTOM_RIGHT);
        int slideOffsetX = Math.round((1f - slide) * (rightSide ? 32f : -32f));
        int x = pos[0] + slideOffsetX;
        int y = pos[1];

        MUSIC_CANVAS.begin(x, y, cardW, cardH, 6, guiScale, modernFont);

        // Soft drop shadow + themed frosted card with track-change glow pulse
        float switchGlow = 1.0f - switchP;
        int borderCol = WinterTheme.lerpColor(
                theme.isNewYear ? theme.goldHighlight : theme.accentBorder,
                0xFFFFFFFF, switchGlow * 0.65f);
        int bgCol = WinterTheme.withAlpha(theme.windowBg, theme.isLight ? 0xE2 : 0xDC);
        MUSIC_CANVAS.drawPanel(x, y, cardW, cardH, 10.5f, bgCol, borderCol, theme.windowTopHighlight);

        // Subtle animated shimmer progress bar along bottom inside card
        double timeSec = System.currentTimeMillis() * 0.001;
        boolean playing = !WintertideMusicEngine.isPaused();
        float shimmerPos = (float) ((timeSec * 0.28) % 1.0);
        int barTrack = WinterTheme.withAlpha(theme.cardBorder, 0x45);
        MUSIC_CANVAS.fillRounded(x + 10, y + cardH - 4.5f, cardW - 20, 1.8f, 0.9f, barTrack);
        if (playing) {
            float segW = (cardW - 20) * 0.34f;
            float segX = x + 10 + ((cardW - 20) - segW) * (0.5f + 0.5f * (float) Math.sin(shimmerPos * Math.PI * 2.0));
            int segCol = theme.isNewYear ? theme.goldHighlight : theme.accent;
            MUSIC_CANVAS.fillRounded(segX, y + cardH - 4.5f, segW, 1.8f, 0.9f, segCol);
        }

        // Breathing / gently pulsing album icon disc on the left
        float pulse = playing ? (0.5f + 0.5f * (float) Math.sin(timeSec * 3.2)) : 0f;
        int discBg = theme.isNewYear ? WinterTheme.withAlpha(theme.accent, 0x44) : theme.accentSoft;
        int discBorder = theme.isNewYear ? theme.goldHighlight : theme.accentBorder;
        MUSIC_CANVAS.drawPanel(x + 8, y + 6.5f, 22, 22, 7.5f, discBg, discBorder, 0);
        if (pulse > 0.05f) {
            MUSIC_CANVAS.fillCircle(x + 19, y + 17.5f, 7.5f + pulse * 2.2f,
                    WinterTheme.withAlpha(theme.isNewYear ? theme.goldHighlight : theme.accent, Math.round(36 * pulse)));
        }
        MUSIC_CANVAS.drawIcon(WebUiCanvas.Icon.MUSIC, x + 19, y + 17.5f, 11.0f,
                theme.isNewYear ? theme.goldHighlight : theme.accent);

        // Dual-title vertical crossfade when switching songs!
        String sub = WintertideMusicEngine.isPaused()
                ? WintertideI18n.tr("wintertide.music.paused")
                : track.subtitle();
        float textMaxW = cardW - 64f;

        MUSIC_CANVAS.pushClip(x + 34, y + 4, textMaxW + 4, 26);
        if (switchP < 0.98f && !outgoingTrackTitle.isEmpty()) {
            int outAlpha = Math.round(255 * (1f - switchP));
            float outY = y + 6.5f - switchP * 10f;
            MUSIC_CANVAS.drawText(MUSIC_CANVAS.ellipsize(outgoingTrackTitle, textMaxW, 2, 8.8f),
                    x + 35, outY, 2, 8.8f, WinterTheme.withAlpha(theme.textPrimary, outAlpha));
        }
        int inAlpha = Math.round(255 * Math.min(1f, 0.15f + 0.85f * switchP));
        float inY = y + 6.5f + (1f - switchP) * 9f;
        MUSIC_CANVAS.drawText(MUSIC_CANVAS.ellipsize(track.title(), textMaxW, 2, 8.8f),
                x + 35, inY, 2, 8.8f, WinterTheme.withAlpha(theme.textPrimary, inAlpha));
        MUSIC_CANVAS.drawText(MUSIC_CANVAS.ellipsize(sub, textMaxW, 0, 7.5f),
                x + 35, y + 18.5f + (1f - switchP) * 4f, 0, 7.5f,
                WinterTheme.withAlpha(theme.isNewYear ? theme.secondaryAccent : theme.textMuted, inAlpha));
        MUSIC_CANVAS.popClip();

        // Live 4-bar fluid audio visualizer on right
        int eqCol = theme.isNewYear ? theme.goldHighlight : theme.accent;
        MUSIC_CANVAS.drawEqualizer(x + cardW - 23, y + 24, playing, eqCol);

        MUSIC_CANVAS.finishAndBlit(g, 0, slide);
    }

    private static void renderHighDpiCountdownWidget(GuiGraphicsExtractor g, int sw, int sh, float guiScale,
                                                     WintertideConfig.WidgetCorner corner, WinterTheme theme,
                                                     float slide, float dt, boolean animate, boolean modernFont) {
        if (!cdFlakesReady) {
            for (int i = 0; i < CD_FLAKES; i++) {
                cdFx[i] = (float) Math.random();
                cdFy[i] = (float) Math.random();
                cdSpd[i] = 0.10f + (float) Math.random() * 0.16f;
            }
            cdFlakesReady = true;
        }

        int cardW = 186;
        int cardH = 46;
        int[] pos = cornerPos(corner, sw, sh, cardW, cardH, 10);
        boolean rightSide = (corner == WintertideConfig.WidgetCorner.TOP_RIGHT
                || corner == WintertideConfig.WidgetCorner.BOTTOM_RIGHT);
        int x = pos[0] + Math.round((1f - slide) * (rightSide ? 32f : -32f));
        int y = pos[1];

        COUNTDOWN_CANVAS.begin(x, y, cardW, cardH, 6, guiScale, modernFont);

        double timeSec = System.currentTimeMillis() * 0.001;
        // Breathing border glow so the countdown card feels alive every single frame
        float shimmer = 0.5f + 0.5f * (float) Math.sin(timeSec * 2.2);
        int baseBorder = theme.isNewYear ? theme.goldHighlight : theme.accentBorder;
        int liveBorder = WinterTheme.lerpColor(baseBorder, 0xFFFFFFFF, shimmer * 0.35f);
        int bgCol = WinterTheme.withAlpha(theme.windowBg, theme.isLight ? 0xE6 : 0xE0);

        COUNTDOWN_CANVAS.drawPanel(x, y, cardW, cardH, 11f, bgCol, liveBorder, theme.windowTopHighlight);

        // Continuously drifting micro-snowflakes & golden holiday sparkles clipped inside the card!
        COUNTDOWN_CANVAS.pushRoundedClip(x + 1, y + 1, cardW - 2, cardH - 2, 10f);
        for (int i = 0; i < CD_FLAKES; i++) {
            cdFy[i] += cdSpd[i] * dt;
            cdFx[i] += (float) Math.sin(timeSec * 1.8 + i) * 0.04f * dt;
            if (cdFy[i] > 1.08f) {
                cdFy[i] = -0.08f;
                cdFx[i] = (float) Math.random();
            }
            if (cdFx[i] < 0f) cdFx[i] += 1f;
            if (cdFx[i] > 1f) cdFx[i] -= 1f;
            int pCol = (theme.isNewYear && i % 2 == 0) ? 0x42FFD97D : (theme.isLight ? 0x346D9AC8 : 0x2CE2F2FF);
            COUNTDOWN_CANVAS.fillCircle(x + cdFx[i] * cardW, y + cdFy[i] * cardH, (i % 3 == 0) ? 1.5f : 1.0f, pCol);
        }

        // Sweeping top festive ribbon / aurora bar
        float barWave = (float) ((timeSec * 0.35) % 1.0);
        float glintX = x + 12 + (cardW - 52) * (0.5f + 0.5f * (float) Math.sin(barWave * Math.PI * 2.0));
        int glintCol = theme.isNewYear ? 0x70FFD97D : WinterTheme.withAlpha(theme.accent, 0x68);
        COUNTDOWN_CANVAS.fillRounded(glintX, y + 1.2f, 28f, 1.6f, 0.8f, glintCol);
        COUNTDOWN_CANVAS.popClip();

        // Continuously rotating 6-point snowflake emblem!
        float spinAngle = (float) (timeSec * 1.15);
        int iconCol = theme.isNewYear ? theme.goldHighlight : theme.accent;
        COUNTDOWN_CANVAS.drawRotatedSnowflake(x + 13.5f, y + 10.5f, 10.5f, spinAngle, iconCol);

        LocalDateTime now = LocalDateTime.now();
        boolean isNewYearCelebration = (now.getMonthValue() == 1 && now.getDayOfMonth() <= 2);

        if (isNewYearCelebration) {
            COUNTDOWN_CANVAS.drawText(WintertideI18n.tr("wintertide.countdown.happy"),
                    x + 24, y + 15, 2, 10.5f, theme.isNewYear ? theme.goldHighlight : theme.textPrimary);
        } else {
            String header = WintertideI18n.tr("wintertide.countdown.title");
            COUNTDOWN_CANVAS.drawText(header, x + 23, y + 5.2f, 2, 7.2f,
                    theme.isNewYear ? theme.goldHighlight : theme.textSecondary);

            // Live pulsing festive dot on top-right of header
            int dotCol = theme.isNewYear ? theme.secondaryAccent : theme.statusActive;
            COUNTDOWN_CANVAS.fillCircle(x + cardW - 11f, y + 9.5f, 2.2f + shimmer * 0.8f, dotCol);

            LocalDateTime nextYear = LocalDateTime.of(now.getYear() + 1, 1, 1, 0, 0, 0);
            Duration d = Duration.between(now, nextYear);
            long totalSec = Math.max(0L, d.getSeconds());
            long days = totalSec / 86400L;
            long hours = (totalSec % 86400L) / 3600L;
            long mins = (totalSec % 3600L) / 60L;
            long secs = totalSec % 60L;

            if (secs != lastSeenSecond) {
                prevSecondVal = lastSeenSecond < 0 ? secs : lastSeenSecond;
                lastSeenSecond = secs;
                secFlipAnim.snap(0f);
            }
            float flipP = secFlipAnim.advance(1f, dt, animate);

            String[] units = WintertideI18n.tr("wintertide.countdown.units").split("\\|");
            String uD = units.length > 0 ? units[0] : "D";
            String uH = units.length > 1 ? units[1] : "H";
            String uM = units.length > 2 ? units[2] : "M";
            String uS = units.length > 3 ? units[3] : "S";

            String[] vals = {
                    String.format("%02d", days),
                    String.format("%02d", hours),
                    String.format("%02d", mins),
                    String.format("%02d", secs)
            };
            String[] lbls = {uD, uH, uM, uS};

            float tileW = 36.5f;
            float tileH = 22.5f;
            float gap = 6.5f;
            float startX = x + 9.5f;
            float tileY = y + 18.5f;
            boolean colonBright = (System.currentTimeMillis() % 1000L) < 550L;

            for (int i = 0; i < 4; i++) {
                float tx = startX + i * (tileW + gap);
                boolean isSecTile = (i == 3);
                int tileBg = isSecTile
                        ? (theme.isNewYear ? WinterTheme.withAlpha(theme.accentPill, 0xCC) : theme.accentSoft)
                        : theme.controlBg;
                int tileBorder = isSecTile
                        ? (theme.isNewYear ? theme.goldHighlight : theme.accentBorder)
                        : theme.cardBorder;
                COUNTDOWN_CANVAS.drawPanel(tx, tileY, tileW, tileH, 6f, tileBg, tileBorder, 0);

                if (isSecTile && flipP < 0.98f) {
                    // Smooth vertical flip/roll transition on the live seconds tile!
                    COUNTDOWN_CANVAS.pushClip(tx + 1, tileY + 1, tileW - 2, 13f);
                    String prevStr = String.format("%02d", prevSecondVal);
                    int outA = Math.round(255 * (1f - flipP));
                    int inA = Math.round(255 * flipP);
                    COUNTDOWN_CANVAS.drawCenteredText(prevStr, tx + tileW * 0.5f, tileY + 7.2f - flipP * 8f,
                            2, 9.2f, WinterTheme.withAlpha(theme.textPrimary, outA));
                    COUNTDOWN_CANVAS.drawCenteredText(vals[i], tx + tileW * 0.5f, tileY + 7.2f + (1f - flipP) * 8f,
                            2, 9.2f, WinterTheme.withAlpha(theme.isNewYear ? 0xFFFFFFFF : theme.textPrimary, inA));
                    COUNTDOWN_CANVAS.popClip();
                } else {
                    COUNTDOWN_CANVAS.drawCenteredText(vals[i], tx + tileW * 0.5f, tileY + 7.2f,
                            2, 9.2f, isSecTile && theme.isNewYear ? 0xFFFFFFFF : theme.textPrimary);
                }

                COUNTDOWN_CANVAS.drawCenteredText(lbls[i], tx + tileW * 0.5f, tileY + 16.8f,
                        1, 5.8f, isSecTile && theme.isNewYear ? theme.goldHighlight : theme.textMuted);

                // Blinking colon dots between tiles
                if (i < 3) {
                    float cx = tx + tileW + gap * 0.5f;
                    int cCol = WinterTheme.withAlpha(theme.isNewYear ? theme.goldHighlight : theme.accent,
                            colonBright ? 0xEE : 0x55);
                    COUNTDOWN_CANVAS.fillCircle(cx, tileY + 7.5f, 1.0f, cCol);
                    COUNTDOWN_CANVAS.fillCircle(cx, tileY + 13.5f, 1.0f, cCol);
                }
            }
        }

        COUNTDOWN_CANVAS.finishAndBlit(g, 0, slide);
    }

    private static int[] cornerPos(WintertideConfig.WidgetCorner corner, int sw, int sh, int w, int h, int margin) {
        if (corner == null) corner = WintertideConfig.WidgetCorner.TOP_RIGHT;
        return switch (corner) {
            case TOP_LEFT -> new int[]{margin, margin};
            case TOP_RIGHT -> new int[]{sw - w - margin, margin};
            case BOTTOM_LEFT -> new int[]{margin, sh - h - margin};
            case BOTTOM_RIGHT -> new int[]{sw - w - margin, sh - h - margin};
        };
    }
}
