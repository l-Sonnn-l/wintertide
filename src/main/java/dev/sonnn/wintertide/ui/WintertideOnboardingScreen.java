package dev.sonnn.wintertide.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.snow.WorldSnowCoverRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * First-launch onboarding screen for Wintertide.
 * Uses the exact same 1:1 High-DPI WebUiCanvas engine with dirty-flag caching,
 * GPU-accelerated open animation, and Apple Liquid Glass styling.
 * Shown once when onboardingCompleted is false. Contains ZERO version, author, or hotkey strings.
 */
public class WintertideOnboardingScreen extends Screen {
    private static final int WINDOW_RADIUS = 16;
    private static final int SHADOW_PAD = 18;
    private static final WebUiCanvas ONBOARD_CANVAS = new WebUiCanvas("ui/onboarding_canvas");

    private final Screen parent;

    private WintertideConfig.MenuTheme selectedTheme;
    private WintertideConfig.TonePreset selectedTone;
    private WintertideConfig.OnboardingProfile selectedProfile = WintertideConfig.OnboardingProfile.BALANCED;

    private int winX, winY, winW, winH;
    private final int[][] themeBounds = new int[4][4];
    private final int[][] toneBounds = new int[4][4];
    private final int[][] profileBounds = new int[3][4];
    private int applyX, applyY, applyW, applyH;
    private int skipX, skipY, skipW, skipH;
    private int langX, langY, langW, langH;

    private final WintertideConfig.MenuTheme[] themeChoices = {
            WintertideConfig.MenuTheme.MIDNIGHT_FROST,
            WintertideConfig.MenuTheme.AURORA_NIGHT,
            WintertideConfig.MenuTheme.OBSIDIAN_ICE,
            WintertideConfig.MenuTheme.NEW_YEAR_SANTA
    };
    private final String[] themeLabels = {
            "wintertide.theme.midnight_frost",
            "wintertide.theme.aurora_night",
            "wintertide.theme.obsidian_ice",
            "wintertide.theme.new_year_santa"
    };
    private final int[] themeSwatches = {
            0xFF5B7FFF,
            0xFF2EC4A6,
            0xFF64748B,
            0xFFD93848
    };

    private final WintertideConfig.TonePreset[] toneChoices = {
            WintertideConfig.TonePreset.FROSTY_MORNING,
            WintertideConfig.TonePreset.COZY_EVENING,
            WintertideConfig.TonePreset.WINTER_TALE,
            WintertideConfig.TonePreset.ARCTIC
    };
    private final String[] toneLabels = {
            "wintertide.preset.tone.frosty_morning",
            "wintertide.preset.tone.cozy_evening",
            "wintertide.preset.tone.winter_tale",
            "wintertide.preset.tone.arctic"
    };

    private final WintertideConfig.OnboardingProfile[] profileChoices = {
            WintertideConfig.OnboardingProfile.LIGHT,
            WintertideConfig.OnboardingProfile.BALANCED,
            WintertideConfig.OnboardingProfile.FULL_IMMERSION
    };
    private final String[] profileTitleKeys = {
            "wintertide.onboarding.profile.light",
            "wintertide.onboarding.profile.balanced",
            "wintertide.onboarding.profile.full"
    };
    private final String[] profileDescKeys = {
            "wintertide.onboarding.profile.light.desc",
            "wintertide.onboarding.profile.balanced.desc",
            "wintertide.onboarding.profile.full.desc"
    };

    // Dirty-flag & GPU animation state
    private boolean dirty = true;
    private String lastHoverKey = "";
    private final UiMotion openMotion = new UiMotion(0f, 0.07f);
    private long lastFrameNanos = System.nanoTime();

    // GPU-rendered snowflakes inside onboarding card
    private static final int FLAKE_COUNT = 18;
    private final float[] flakeX = new float[FLAKE_COUNT];
    private final float[] flakeY = new float[FLAKE_COUNT];
    private final float[] flakeSpeed = new float[FLAKE_COUNT];
    private final float[] flakeDrift = new float[FLAKE_COUNT];
    private boolean flakesReady = false;

    public static void releaseStaticResources() {
        ONBOARD_CANVAS.release();
    }

    public WintertideOnboardingScreen(Screen parent) {
        super(Component.translatable("wintertide.onboarding.title"));
        this.parent = parent;
        WintertideConfig cfg = ConfigManager.get();
        this.selectedTheme = cfg.menu.theme != null ? cfg.menu.theme : WintertideConfig.MenuTheme.MIDNIGHT_FROST;
        this.selectedTone = (cfg.tone.preset != null && cfg.tone.preset != WintertideConfig.TonePreset.OFF
                && cfg.tone.preset != WintertideConfig.TonePreset.CUSTOM)
                ? cfg.tone.preset : WintertideConfig.TonePreset.FROSTY_MORNING;
    }

    @Override
    protected void init() {
        super.init();
        UiTextures.ensureInitialized();
        winW = Math.min(548, Math.max(360, Math.round(this.width * 0.78f)));
        winH = Math.min(342, Math.max(276, Math.round(this.height * 0.84f)));
        winW = Math.min(winW, Math.max(320, this.width - 18));
        winH = Math.min(winH, Math.max(250, this.height - 18));
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;

        if (!flakesReady) {
            for (int i = 0; i < FLAKE_COUNT; i++) {
                flakeX[i] = (float) Math.random();
                flakeY[i] = (float) Math.random();
                flakeSpeed[i] = 0.016f + (float) Math.random() * 0.025f;
                flakeDrift[i] = (float) (Math.random() * Math.PI * 2.0);
            }
            flakesReady = true;
        }
        openMotion.snap(0f);
        dirty = true;
    }

    private WinterTheme previewTheme() {
        WintertideConfig.MenuAppearanceSettings preview = new WintertideConfig.MenuAppearanceSettings();
        preview.theme = selectedTheme;
        preview.glassBlur = ConfigManager.get().menu.glassBlur;
        preview.accentColor = switch (selectedTheme) {
            case NEW_YEAR_SANTA -> 0xFFD93848;
            case AURORA_NIGHT -> 0xFF2EC4A6;
            case OBSIDIAN_ICE -> 0xFF5B7FFF;
            default -> 0xFF5B7FFF;
        };
        return WinterTheme.of(preview);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (this.minecraft != null && this.minecraft.level == null) {
            this.extractPanorama(g, delta);
        }
        g.fill(0, 0, this.width, this.height, previewTheme().backdropScrim);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        WintertideConfig cfg = ConfigManager.get();
        WinterTheme theme = previewTheme();
        boolean animate = cfg.menu.animations;

        float openP = openMotion.advance(1f, dt, animate);
        float openScale = animate ? (0.96f + 0.04f * openP) : 1.0f;
        int liftY = Math.round((1f - openP) * 10f);
        float openAlpha = animate ? Math.max(0.18f, Math.min(1f, openP)) : 1.0f;

        int adjMy = mouseY - liftY;
        String hovKey = computeHoverKey(mouseX, adjMy);
        if (!hovKey.equals(lastHoverKey)) {
            lastHoverKey = hovKey;
            dirty = true;
        }

        float guiScale = this.minecraft != null ? (float) this.minecraft.getWindow().getGuiScale() : 2.0f;
        if (ONBOARD_CANVAS.needsSurfaceResize(winW, winH, SHADOW_PAD, guiScale)) {
            dirty = true;
        }

        if (theme.isGlass) {
            LiquidGlassBackdrop.captureAndDrawWindow(g, winX, winY, winW, winH, WINDOW_RADIUS, liftY, openScale);
        }

        if (dirty || !ONBOARD_CANVAS.hasSurface()) {
            dirty = false;
            paintCanvas(mouseX, adjMy, guiScale, cfg, theme);
            ONBOARD_CANVAS.upload();
        }

        ONBOARD_CANVAS.blitCached(g, liftY, openScale, openAlpha);

        // Lightweight GPU-only drifting snowflakes inside card (zero Java2D redraw!)
        g.pose().pushMatrix();
        if (Math.abs(openScale - 1.0f) > 0.001f || liftY != 0) {
            float cx = winX + winW * 0.5f;
            float cy = winY + liftY + winH * 0.5f;
            g.pose().translate(cx, cy);
            g.pose().scale(openScale, openScale);
            g.pose().translate(-cx, -cy);
        }
        if (liftY != 0) g.pose().translate(0f, liftY);
        g.enableScissor(winX + 4, winY + 4, winX + winW - 4, winY + winH - 4);
        int snowAlpha = Math.round(0x2E * openAlpha);
        int goldAlpha = Math.round(0x38 * openAlpha);
        for (int i = 0; i < FLAKE_COUNT; i++) {
            flakeY[i] += flakeSpeed[i] * dt;
            flakeDrift[i] += dt * 1.1f;
            flakeX[i] += (float) Math.sin(flakeDrift[i]) * 0.005f * dt;
            if (flakeY[i] > 1.03f) {
                flakeY[i] = -0.03f;
                flakeX[i] = (float) Math.random();
            }
            int fx = winX + Math.round(flakeX[i] * winW);
            int fy = winY + Math.round(flakeY[i] * winH);
            int col = (theme.isNewYear && i % 3 == 0) ? ((goldAlpha << 24) | 0x00FFD97D) : ((snowAlpha << 24) | 0x00E2F2FF);
            UiDraw.fillCircle(g, fx, fy, (i % 3 == 0) ? 4 : 3, col);
        }
        g.disableScissor();
        g.pose().popMatrix();
    }

    private void paintCanvas(int mouseX, int mouseY, float guiScale, WintertideConfig cfg, WinterTheme theme) {
        ONBOARD_CANVAS.begin(winX, winY, winW, winH, SHADOW_PAD, guiScale, cfg.menu.useModernFont);
        ONBOARD_CANVAS.drawWindowShell(winX, winY, winW, winH, WINDOW_RADIUS, theme);

        int pad = 20;
        int innerW = winW - pad * 2;
        int curY = winY + 18;

        // Language pill top-right
        langW = 48; langH = 22;
        langX = winX + winW - pad - langW;
        langY = curY;
        boolean langHov = isInside(mouseX, mouseY, langX, langY, langW, langH);
        ONBOARD_CANVAS.drawPanel(langX, langY, langW, langH, 7.5f,
                langHov ? theme.controlHoverBg : theme.controlBg,
                langHov ? theme.accentBorder : theme.cardBorder, 0);
        ONBOARD_CANVAS.drawIcon(WebUiCanvas.Icon.GLOBE, langX + 11, langY + langH * 0.5f, 9.5f,
                theme.isNewYear ? theme.goldHighlight : theme.accent);
        String langCode = WintertideI18n.shortBadge(cfg.menu.language != null ? cfg.menu.language : WintertideConfig.UiLanguage.AUTO);
        ONBOARD_CANVAS.drawCenteredText(langCode, langX + 31, langY + langH * 0.5f, 1, 8.2f, theme.textPrimary);

        // Brand emblem + Title (ZERO version/author/hotkey!)
        ONBOARD_CANVAS.drawPanel(winX + pad, curY, 32, 32, 10f,
                theme.isNewYear ? WinterTheme.withAlpha(theme.accent, 0x3A) : theme.accentSoft,
                theme.isNewYear ? theme.goldHighlight : theme.accentBorder, 0x30FFFFFF);
        ONBOARD_CANVAS.drawIcon(theme.isNewYear ? WebUiCanvas.Icon.SPARKLES : WebUiCanvas.Icon.SNOWFLAKE,
                winX + pad + 16, curY + 16, 17f, theme.isNewYear ? theme.goldHighlight : theme.accent);

        ONBOARD_CANVAS.drawText(
                ONBOARD_CANVAS.ellipsize(WintertideI18n.tr("wintertide.onboarding.title"), innerW - 96, 2, 13.5f),
                winX + pad + 42, curY + 1, 2, 13.5f, theme.textPrimary);
        ONBOARD_CANVAS.drawText(
                ONBOARD_CANVAS.ellipsize(WintertideI18n.tr("wintertide.onboarding.subtitle"), innerW - 96, 0, 8.3f),
                winX + pad + 42, curY + 19, 0, 8.3f, theme.textMuted);

        curY += 46;
        ONBOARD_CANVAS.drawHairline(winX + pad, curY - 4, winX + winW - pad, curY - 4, theme.cardBorder);

        // 1. UI Theme preset selector
        curY += 4;
        ONBOARD_CANVAS.drawText(WintertideI18n.tr("wintertide.onboarding.theme_label"),
                winX + pad, curY, 2, 8.8f, theme.textSecondary);
        curY += 14;
        int gap = 7;
        int tW = (innerW - gap * 3) / 4;
        int tH = 28;
        for (int i = 0; i < 4; i++) {
            int tx = winX + pad + i * (tW + gap);
            themeBounds[i][0] = tx; themeBounds[i][1] = curY; themeBounds[i][2] = tW; themeBounds[i][3] = tH;
            boolean active = selectedTheme == themeChoices[i];
            boolean hov = isInside(mouseX, mouseY, tx, curY, tW, tH);
            int bg = active ? theme.accentPill : (hov ? theme.cardHoverBg : theme.cardBg);
            int border = active ? (theme.isNewYear ? theme.goldHighlight : theme.accentBorder) : (hov ? theme.windowBorder : theme.cardBorder);
            ONBOARD_CANVAS.drawPanel(tx, curY, tW, tH, 8f, bg, border, active ? 0x26FFFFFF : 0);
            ONBOARD_CANVAS.fillCircle(tx + 12, curY + tH * 0.5f, 4.5f, themeSwatches[i]);
            if (active) {
                ONBOARD_CANVAS.drawCircleRing(tx + 12, curY + tH * 0.5f, 4.5f, 1.0f, 0xFFFFFFFF);
            }
            ONBOARD_CANVAS.drawText(
                    ONBOARD_CANVAS.ellipsize(WintertideI18n.tr(themeLabels[i]), tW - 24, active ? 2 : 1, 8.0f),
                    tx + 21, curY + 8.5f, active ? 2 : 1, 8.0f, active ? theme.accentText : theme.textPrimary);
        }

        // 2. Winter Tone preset selector
        curY += tH + 13;
        ONBOARD_CANVAS.drawText(WintertideI18n.tr("wintertide.onboarding.tone_label"),
                winX + pad, curY, 2, 8.8f, theme.textSecondary);
        curY += 14;
        int tnH = 24;
        for (int i = 0; i < 4; i++) {
            int tx = winX + pad + i * (tW + gap);
            toneBounds[i][0] = tx; toneBounds[i][1] = curY; toneBounds[i][2] = tW; toneBounds[i][3] = tnH;
            boolean active = selectedTone == toneChoices[i];
            boolean hov = isInside(mouseX, mouseY, tx, curY, tW, tnH);
            int bg = active ? theme.accentSoft : (hov ? theme.controlHoverBg : theme.controlBg);
            int border = active ? (theme.isNewYear ? theme.goldHighlight : theme.accentBorder) : (hov ? theme.windowBorder : theme.cardBorder);
            ONBOARD_CANVAS.drawPanel(tx, curY, tW, tnH, 7.5f, bg, border, active ? 0x1EFFFFFF : 0);
            ONBOARD_CANVAS.drawCenteredText(
                    ONBOARD_CANVAS.ellipsize(WintertideI18n.tr(toneLabels[i]), tW - 10, active ? 2 : 1, 8.0f),
                    tx + tW * 0.5f, curY + tnH * 0.5f, active ? 2 : 1, 8.0f,
                    active ? theme.textPrimary : theme.textSecondary);
        }

        // 3. Immersion Profile (3 rich cards)
        curY += tnH + 14;
        ONBOARD_CANVAS.drawText(WintertideI18n.tr("wintertide.onboarding.profile_label"),
                winX + pad, curY, 2, 8.8f, theme.textSecondary);
        curY += 14;
        int pW = (innerW - gap * 2) / 3;
        int pH = Math.max(58, winY + winH - curY - 56);
        for (int i = 0; i < 3; i++) {
            int px = winX + pad + i * (pW + gap);
            profileBounds[i][0] = px; profileBounds[i][1] = curY; profileBounds[i][2] = pW; profileBounds[i][3] = pH;
            boolean active = selectedProfile == profileChoices[i];
            boolean hov = isInside(mouseX, mouseY, px, curY, pW, pH);
            int bg = active
                    ? (theme.isNewYear ? WinterTheme.lerpColor(theme.cardBg, theme.accentPill, 0.34f) : WinterTheme.lerpColor(theme.cardBg, theme.accentPill, 0.28f))
                    : (hov ? theme.cardHoverBg : theme.cardBg);
            int border = active ? (theme.isNewYear ? theme.goldHighlight : theme.accentBorder) : (hov ? theme.windowBorder : theme.cardBorder);
            ONBOARD_CANVAS.drawPanel(px, curY, pW, pH, 10f, bg, border, active ? 0x26FFFFFF : 0);

            // Check badge top-right of selected card
            if (active) {
                ONBOARD_CANVAS.fillCircle(px + pW - 13, curY + 13, 6.5f, theme.isNewYear ? theme.secondaryAccent : theme.accentPill);
                ONBOARD_CANVAS.drawIcon(WebUiCanvas.Icon.CHECK, px + pW - 13, curY + 13, 7.5f, 0xFFFFFFFF);
            }

            ONBOARD_CANVAS.drawText(
                    ONBOARD_CANVAS.ellipsize(WintertideI18n.tr(profileTitleKeys[i]), pW - 30, 2, 9.2f),
                    px + 10, curY + 9, 2, 9.2f, theme.textPrimary);

            var lines = ONBOARD_CANVAS.wrapLines(WintertideI18n.tr(profileDescKeys[i]), pW - 20, 0, 7.7f, 3);
            for (int li = 0; li < lines.size(); li++) {
                ONBOARD_CANVAS.drawText(lines.get(li), px + 10, curY + 25 + li * 9.8f, 0, 7.7f, theme.textMuted);
            }
        }

        // Bottom actions: Skip & Apply
        int btnY = winY + winH - 38;
        ONBOARD_CANVAS.drawHairline(winX + pad, btnY - 9, winX + winW - pad, btnY - 9, theme.cardBorder);

        skipW = 104; skipH = 24;
        skipX = winX + pad;
        skipY = btnY;
        boolean skipHov = isInside(mouseX, mouseY, skipX, skipY, skipW, skipH);
        ONBOARD_CANVAS.drawPanel(skipX, skipY, skipW, skipH, 8f,
                skipHov ? theme.controlHoverBg : theme.controlBg,
                skipHov ? theme.windowBorder : theme.cardBorder, 0);
        ONBOARD_CANVAS.drawCenteredText(WintertideI18n.tr("wintertide.onboarding.skip"),
                skipX + skipW * 0.5f, skipY + skipH * 0.5f, 1, 8.8f, theme.textSecondary);

        applyW = 136; applyH = 24;
        applyX = winX + winW - pad - applyW;
        applyY = btnY;
        boolean applyHov = isInside(mouseX, mouseY, applyX, applyY, applyW, applyH);
        ONBOARD_CANVAS.drawGradientPill(applyX, applyY, applyW, applyH, 8f,
                WinterTheme.lerpColor(theme.accentPill, theme.accent, applyHov ? 1f : 0f),
                theme.accent,
                theme.isNewYear ? theme.goldHighlight : theme.accentBorder);
        ONBOARD_CANVAS.drawCenteredText(WintertideI18n.tr("wintertide.onboarding.apply"),
                applyX + applyW * 0.5f, applyY + applyH * 0.5f, 2, 9.0f, theme.accentText);
    }

    private String computeHoverKey(int mx, int my) {
        if (isInside(mx, my, applyX, applyY, applyW, applyH)) return "apply";
        if (isInside(mx, my, skipX, skipY, skipW, skipH)) return "skip";
        if (isInside(mx, my, langX, langY, langW, langH)) return "lang";
        for (int i = 0; i < 4; i++) {
            int[] b = themeBounds[i];
            if (isInside(mx, my, b[0], b[1], b[2], b[3])) return "th_" + i;
            int[] tb = toneBounds[i];
            if (isInside(mx, my, tb[0], tb[1], tb[2], tb[3])) return "tn_" + i;
        }
        for (int i = 0; i < 3; i++) {
            int[] b = profileBounds[i];
            if (isInside(mx, my, b[0], b[1], b[2], b[3])) return "pr_" + i;
        }
        return "none";
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        if (isInside(mx, my, langX, langY, langW, langH)) {
            WintertideConfig cfg = ConfigManager.get();
            cfg.menu.language = WintertideI18n.nextLanguage(cfg.menu.language);
            ConfigManager.save();
            dirty = true;
            return true;
        }

        for (int i = 0; i < 4; i++) {
            int[] b = themeBounds[i];
            if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                selectedTheme = themeChoices[i];
                dirty = true;
                return true;
            }
            int[] tb = toneBounds[i];
            if (isInside(mx, my, tb[0], tb[1], tb[2], tb[3])) {
                selectedTone = toneChoices[i];
                dirty = true;
                return true;
            }
        }

        for (int i = 0; i < 3; i++) {
            int[] b = profileBounds[i];
            if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                selectedProfile = profileChoices[i];
                dirty = true;
                return true;
            }
        }

        if (isInside(mx, my, applyX, applyY, applyW, applyH)) {
            applyAndClose();
            return true;
        }
        if (isInside(mx, my, skipX, skipY, skipW, skipH)) {
            skipAndClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void applyAndClose() {
        WintertideConfig cfg = ConfigManager.get();
        cfg.menu.theme = selectedTheme;
        cfg.menu.accentColor = switch (selectedTheme) {
            case NEW_YEAR_SANTA -> 0xFFD93848;
            case AURORA_NIGHT -> 0xFF2EC4A6;
            default -> 0xFF5B7FFF;
        };
        cfg.tone.applyPreset(selectedTone);
        cfg.applyOnboardingProfile(selectedProfile);
        cfg.onboardingCompleted = true;
        ConfigManager.save();
        WorldSnowCoverRenderer.onSnowCoverSettingChanged();
        closeToParent();
    }

    private void skipAndClose() {
        WintertideConfig cfg = ConfigManager.get();
        cfg.onboardingCompleted = true;
        ConfigManager.save();
        closeToParent();
    }

    private void closeToParent() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public void onClose() {
        skipAndClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
