package dev.sonnn.wintertide.visual;

import dev.sonnn.wintertide.WintertideClient;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.mixin.AbstractContainerScreenAccessor;
import dev.sonnn.wintertide.ui.UiDraw;
import dev.sonnn.wintertide.ui.WinterTheme;
import dev.sonnn.wintertide.ui.WintertideOnboardingScreen;
import dev.sonnn.wintertide.ui.WintertideScreen;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

/**
 * Decorates ALL game menus (TitleScreen, Singleplayer, Multiplayer, Create World, Options,
 * Pause, Server Edit/Connect) and Inventory/Container screens using Fabric ScreenEvents.
 * Also enables opening the Wintertide menu directly from ANY game menu using the user's hotkey
 * (default F8) without cluttering the TitleScreen with an extra button.
 */
public final class WinterScreenDecorator {
    private static final int MENU_FLAKES = 55;
    private static final float[] fx = new float[MENU_FLAKES];
    private static final float[] fy = new float[MENU_FLAKES];
    private static final float[] fSpeed = new float[MENU_FLAKES];
    private static final float[] fPhase = new float[MENU_FLAKES];
    private static boolean flakesReady = false;
    private static boolean onboardingTriggeredThisSession = false;
    private static long lastNanos = System.nanoTime();

    private static final int[] GARLAND_COLORS = {
            0xFFFFD166, // Warm Gold
            0xFF64B5FF, // Ice Blue
            0xFFFF6B8A, // Festive Red
            0xFF56F0B8  // Mint Emerald
    };

    private WinterScreenDecorator() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            // 0. Show first-launch Onboarding screen once on TitleScreen if not yet completed
            if (screen instanceof TitleScreen && !onboardingTriggeredThisSession
                    && !ConfigManager.get().onboardingCompleted) {
                onboardingTriggeredThisSession = true;
                client.execute(() -> client.gui.setScreen(new WintertideOnboardingScreen(screen)));
                return;
            }

            // 1. Allow opening Wintertide menu directly from menus via the configured hotkey
            // Exclude WintertideScreen, OnboardingScreen, and KeyBindsScreen
            if (!(screen instanceof WintertideScreen) && !(screen instanceof WintertideOnboardingScreen)
                    && !(screen instanceof KeyBindsScreen)) {
                ScreenKeyboardEvents.afterKeyPress(screen).register((scr, keyEvent) -> {
                    if (scr.getFocused() instanceof EditBox) return;
                    if (WintertideClient.getOpenMenuKey() != null
                            && KeyMappingHelper.isActiveAndMatches(WintertideClient.getOpenMenuKey(), keyEvent)) {
                        client.gui.setScreen(new WintertideScreen(scr));
                    }
                });
            }

            // 2. Apply winter atmosphere to all main & sub menus (Title, Singleplayer, Multiplayer, Options, Pause, etc.)
            if (isDecoratedMenuScreen(screen)) {
                attachMenuAtmosphere(screen, !(screen instanceof PauseScreen));
            } else if (screen instanceof AbstractContainerScreen<?>) {
                attachContainerScreen(screen);
            }
        });
    }

    private static boolean isDecoratedMenuScreen(Screen screen) {
        return screen instanceof TitleScreen
                || screen instanceof SelectWorldScreen
                || screen instanceof JoinMultiplayerScreen
                || screen instanceof CreateWorldScreen
                || screen instanceof OptionsScreen
                || screen instanceof OptionsSubScreen
                || screen instanceof PauseScreen
                || screen instanceof DirectJoinServerScreen
                || screen instanceof ManageServerScreen
                || screen instanceof ConnectScreen
                || screen instanceof ProgressScreen;
    }

    private static void attachMenuAtmosphere(Screen screen, boolean showGarland) {
        if (!flakesReady) {
            for (int i = 0; i < MENU_FLAKES; i++) {
                fx[i] = (float) Math.random();
                fy[i] = (float) Math.random();
                fSpeed[i] = 0.024f + (float) Math.random() * 0.052f;
                fPhase[i] = (float) (Math.random() * Math.PI * 2.0);
            }
            flakesReady = true;
        }

        ScreenEvents.afterBackground(screen).register((scr, g, mouseX, mouseY, delta) -> {
            WintertideConfig c = ConfigManager.get();
            if (!c.modEnabled || !c.ui.customTitleScreen) return;

            int w = scr.width;
            int h = scr.height;

            // Tasteful winter gradient wash over menu background (adapts to New Year Santa preset!)
            boolean ny = c.menu.theme == WintertideConfig.MenuTheme.NEW_YEAR_SANTA;
            int topWash = ny ? (showGarland ? 0x3C0B2219 : 0x2A091C14) : (showGarland ? 0x380B1A33 : 0x2609162B);
            int botWash = ny ? (showGarland ? 0x222A1218 : 0x18221015) : (showGarland ? 0x1E162B4D : 0x16122440);
            g.fillGradient(0, 0, w, h, topWash, botWash);

            if (showGarland) {
                renderGarland(g, w);
            }
            if (c.ui.titleScreenSnow) {
                renderMenuSnow(g, w, h);
            }
        });
    }

    private static void attachContainerScreen(Screen screen) {
        ScreenEvents.afterBackground(screen).register((scr, g, mouseX, mouseY, delta) -> {
            WintertideConfig cfg = ConfigManager.get();
            if (!cfg.modEnabled || cfg.ui.inventoryStyle == WintertideConfig.HudStyle.VANILLA) return;
            if (!(scr instanceof AbstractContainerScreenAccessor acc)) return;

            int left = acc.wintertide$getLeftPos();
            int top = acc.wintertide$getTopPos();
            int panelW = acc.wintertide$getImageWidth();
            int panelH = acc.wintertide$getImageHeight();
            if (panelW <= 0 || panelH <= 0) return;

            boolean isCreative = scr instanceof CreativeModeInventoryScreen;
            int padTop = isCreative ? 30 : 4;
            int padBot = isCreative ? 30 : 4;
            int padSide = 4;

            WinterTheme theme = WinterTheme.of(cfg.menu);

            if (cfg.ui.inventoryStyle == WintertideConfig.HudStyle.FROST_GLASS) {
                UiDraw.drawGlassPanel(g,
                        left - padSide, top - padTop,
                        panelW + padSide * 2, panelH + padTop + padBot,
                        10, 0x36101829, WinterTheme.withAlpha(theme.accent, 0x7A), 0x2EFFFFFF);
            } else if (cfg.ui.inventoryStyle == WintertideConfig.HudStyle.NEW_YEAR) {
                int fx0 = left - padSide, fy0 = top - padTop;
                int fw = panelW + padSide * 2, fh = panelH + padTop + padBot;
                UiDraw.drawGlassPanel(g, fx0, fy0, fw, fh,
                        10, 0x440D221A, 0xCCF6C96B, 0x40FFE7A8);
                // Festive crimson & pine-emerald holiday ribbon accents along top corners
                UiDraw.fillRoundedRect(g, fx0 + 10, fy0 - 2, 28, 3, 1, 0xFFD93848);
                UiDraw.fillRoundedRect(g, fx0 + 40, fy0 - 2, 18, 3, 1, 0xFF2EAE6D);
                UiDraw.fillRoundedRect(g, fx0 + fw - 38, fy0 - 2, 28, 3, 1, 0xFFD93848);
                UiDraw.fillRoundedRect(g, fx0 + fw - 58, fy0 - 2, 18, 3, 1, 0xFF2EAE6D);
            } else if (cfg.ui.inventoryStyle == WintertideConfig.HudStyle.PIXEL_ART) {
                int capTop = top - (isCreative ? 28 : 0);
                g.fill(left - 1, capTop - 3, left + panelW + 1, capTop, 0xEEF2FAFF);
                int w1 = Math.max(20, panelW / 4);
                g.fill(left + 6, capTop - 5, left + 6 + w1, capTop - 3, 0xE6FFFFFF);
                g.fill(left + panelW - w1 - 8, capTop - 5, left + panelW - 8, capTop - 3, 0xE6FFFFFF);
                g.fill(left - 2, capTop, left, capTop + 5, 0xCCB8E4FF);
                g.fill(left + panelW, capTop, left + panelW + 2, capTop + 5, 0xCCB8E4FF);
            }
        });
    }

    private static void renderGarland(GuiGraphicsExtractor g, int width) {
        double time = System.currentTimeMillis() * 0.0025;
        int spacing = 36;
        int idx = 0;
        for (int x = 18; x < width - 12; x += spacing) {
            int sag = (int) Math.round(Math.sin((x / (double) spacing) * Math.PI) * 3.0);
            int y = 7 + Math.abs(sag);
            g.fill(x - spacing / 2, 4, x + spacing / 2, 5, 0x40101824);

            float twinkle = 0.65f + 0.35f * (float) Math.sin(time + idx * 1.15);
            int baseColor = GARLAND_COLORS[idx % GARLAND_COLORS.length];
            int glowAlpha = Math.round(twinkle * 105f);
            UiDraw.drawSoftGlow(g, x - 9, y - 9, 18, 18, WinterTheme.withAlpha(baseColor, glowAlpha));
            UiDraw.fillCircle(g, x - 2, y - 2, 4, WinterTheme.withAlpha(baseColor, Math.round(twinkle * 245f)));
            idx++;
        }
    }

    private static void renderMenuSnow(GuiGraphicsExtractor g, int w, int h) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastNanos) / 1_000_000_000.0f));
        lastNanos = now;

        for (int i = 0; i < MENU_FLAKES; i++) {
            fy[i] += fSpeed[i] * dt;
            fPhase[i] += dt * 1.4f;
            fx[i] += (float) Math.sin(fPhase[i]) * 0.010f * dt;
            if (fy[i] > 1.03f) {
                fy[i] = -0.03f;
                fx[i] = (float) Math.random();
            }
            if (fx[i] < 0f) fx[i] += 1f;
            if (fx[i] > 1f) fx[i] -= 1f;

            int px = Math.round(fx[i] * w);
            int py = Math.round(fy[i] * h);
            int sz = (i % 4 == 0) ? 4 : 3;
            int alpha = (i % 3 == 0) ? 0x84 : 0x52;
            UiDraw.fillCircle(g, px, py, sz, (alpha << 24) | 0x00F4FAFF);
        }
    }
}
