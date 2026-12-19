package dev.sonnn.wintertide.events;

import dev.sonnn.wintertide.ui.WintertideScreen;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Orchestrates the cinematic "Launch Test Firework" showcase:
 * 1. Closes WintertideScreen (remembering parent screen, active tab, and scroll offset).
 * 2. Smoothly flies the camera out behind & above the player (with wall-collision zoom clamping),
 *    tilting up toward the sky over the player's shoulder.
 * 3. Launches a choreographed 6-wave multi-color holiday firework finale ahead in the sky.
 * 4. Smoothly glides the camera back into the player's eyes and reopens WintertideScreen!
 */
public final class FireworkShowcaseController {
    private static final Identifier ID_SHOWCASE_BARS = Identifier.fromNamespaceAndPath("wintertide", "showcase_letterbox");
    private static final float TOTAL_DURATION = 5.85f;
    private static final float FLY_OUT_TIME = 0.95f;
    private static final float FLY_BACK_START = 4.75f;

    private static boolean active = false;
    private static long startNanos = 0L;
    private static float elapsedSec = 0f;
    private static int waveStage = 0;

    private static Screen savedParent = null;
    private static WintertideScreen.Tab savedTab = WintertideScreen.Tab.EVENTS;
    private static float savedScrollY = 0f;

    private static float baseYaw = 0f;
    private static double stageDirX = 0.0;
    private static double stageDirZ = 1.0;
    private static double stageRightX = -1.0;
    private static double stageRightZ = 0.0;

    private FireworkShowcaseController() {}

    public static void registerHud() {
        HudElementRegistry.addLast(ID_SHOWCASE_BARS, FireworkShowcaseController::renderCinematicOverlay);
    }

    public static boolean isActive() {
        return active;
    }

    public static void startShowcase(Screen parentScreen, WintertideScreen.Tab tab, float scrollY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return;
        }

        savedParent = parentScreen;
        savedTab = tab != null ? tab : WintertideScreen.Tab.EVENTS;
        savedScrollY = scrollY;

        LocalPlayer p = mc.player;
        baseYaw = p.getYRot();
        double rad = Math.toRadians(baseYaw);
        stageDirX = -Math.sin(rad);
        stageDirZ = Math.cos(rad);
        stageRightX = Math.cos(rad);
        stageRightZ = Math.sin(rad);

        active = true;
        startNanos = System.nanoTime();
        elapsedSec = 0f;
        waveStage = 0;

        // Close the menu so the player gets a full-screen unobstructed view of the sky show
        mc.gui.setScreen(null);

        // Kick off Wave 0 rocket immediately so the player sees a rocket streaking skyward right as the camera pulls back!
        launchWave(mc.level, p, 0);
        waveStage = 1;
    }

    public static void cancelAndReset() {
        active = false;
        savedParent = null;
        waveStage = 0;
    }

    /**
     * Advances showcase choreography & reopens WintertideScreen upon completion.
     */
    public static void tick(Minecraft mc) {
        if (!active) return;
        if (mc.level == null || mc.player == null) {
            cancelAndReset();
            return;
        }
        // If user opened PauseScreen (pressed ESC) during the showcase, finish cleanly and reopen WintertideScreen
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof WintertideScreen)) {
            finishShowcase(mc);
            return;
        }

        elapsedSec = (System.nanoTime() - startNanos) / 1_000_000_000.0f;
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;

        if (waveStage == 1 && elapsedSec >= 0.55f) {
            launchWave(level, p, 1);
            waveStage = 2;
        }
        if (waveStage == 2 && elapsedSec >= 1.15f) {
            launchWave(level, p, 2);
            waveStage = 3;
        }
        if (waveStage == 3 && elapsedSec >= 1.80f) {
            launchWave(level, p, 3);
            waveStage = 4;
        }
        if (waveStage == 4 && elapsedSec >= 2.45f) {
            launchWave(level, p, 4);
            waveStage = 5;
        }
        if (waveStage == 5 && elapsedSec >= 3.05f) {
            // Grand Triple Finale!
            launchWave(level, p, 5);
            waveStage = 6;
        }

        if (elapsedSec >= TOTAL_DURATION) {
            finishShowcase(mc);
        }
    }

    private static void finishShowcase(Minecraft mc) {
        active = false;
        Screen parent = savedParent;
        WintertideScreen.Tab tab = savedTab;
        float scroll = savedScrollY;
        savedParent = null;
        mc.gui.setScreen(new WintertideScreen(parent, tab, scroll));
    }

    private static void launchWave(ClientLevel level, LocalPlayer p, int wave) {
        double px = p.getX();
        double py = p.getY();
        double pz = p.getZ();

        switch (wave) {
            case 0 -> {
                // Center-left Santa Crimson & Champagne Gold rocket
                double tx = px + stageDirX * 26.0 - stageRightX * 7.5;
                double tz = pz + stageDirZ * 26.0 - stageRightZ * 7.5;
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 14.0 - stageRightX * 4.0, py + 2.0, pz + stageDirZ * 14.0 - stageRightZ * 4.0,
                        tx, py + 21.0, tz, 0.55f, 0xFFFF4D5E, 0xFFFFD978, 1.05f);
            }
            case 1 -> {
                // Center-right Pine Emerald & Ice Cyan rocket
                double tx = px + stageDirX * 28.0 + stageRightX * 8.0;
                double tz = pz + stageDirZ * 28.0 + stageRightZ * 8.0;
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 15.0 + stageRightX * 4.5, py + 2.0, pz + stageDirZ * 15.0 + stageRightZ * 4.5,
                        tx, py + 23.5, tz, 0.58f, 0xFF3CE894, 0xFF70D6FF, 1.10f);
            }
            case 2 -> {
                // High Center Aurora Violet & Silver Starburst
                double tx = px + stageDirX * 30.0;
                double tz = pz + stageDirZ * 30.0;
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 16.0, py + 2.0, pz + stageDirZ * 16.0,
                        tx, py + 26.5, tz, 0.62f, 0xFF9B72FF, 0xFFF4FAFF, 1.20f);
            }
            case 3 -> {
                // Synchronized Twin Rockets (Left Gold/Emerald + Right Crimson/Gold)
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 15.0 - stageRightX * 7.0, py + 2.0, pz + stageDirZ * 15.0 - stageRightZ * 7.0,
                        px + stageDirX * 29.0 - stageRightX * 11.0, py + 22.0, pz + stageDirZ * 29.0 - stageRightZ * 11.0,
                        0.55f, 0xFFFFD166, 0xFF3CE894, 1.05f);
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 15.0 + stageRightX * 7.0, py + 2.0, pz + stageDirZ * 15.0 + stageRightZ * 7.0,
                        px + stageDirX * 29.0 + stageRightX * 11.0, py + 22.0, pz + stageDirZ * 29.0 + stageRightZ * 11.0,
                        0.55f, 0xFFFF4D5E, 0xFFFFE699, 1.05f);
            }
            case 4 -> {
                // Mid-high Ice Sapphire & Warm Gold prelude
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 16.0, py + 2.0, pz + stageDirZ * 16.0,
                        px + stageDirX * 27.0, py + 20.5, pz + stageDirZ * 27.0,
                        0.50f, 0xFF5CE1FF, 0xFFFFD166, 1.12f);
            }
            default -> {
                // GRAND NEW YEAR FINALE: Massive central crown burst + flanking bursts!
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 17.0, py + 2.5, pz + stageDirZ * 17.0,
                        px + stageDirX * 31.0, py + 25.5, pz + stageDirZ * 31.0,
                        0.56f, 0xFFFFDF78, 0xFFFF4458, 1.48f);
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 16.0 - stageRightX * 5.0, py + 2.0, pz + stageDirZ * 16.0 - stageRightZ * 5.0,
                        px + stageDirX * 30.0 - stageRightX * 6.5, py + 24.0, pz + stageDirZ * 30.0 - stageRightZ * 6.5,
                        0.60f, 0xFF3CE894, 0xFFFFFFFF, 1.18f);
                SeasonalEventsController.launchRocket(level,
                        px + stageDirX * 16.0 + stageRightX * 5.0, py + 2.0, pz + stageDirZ * 16.0 + stageRightZ * 5.0,
                        px + stageDirX * 30.0 + stageRightX * 6.5, py + 24.0, pz + stageDirZ * 30.0 + stageRightZ * 6.5,
                        0.60f, 0xFF64B5FF, 0xFFFFD166, 1.18f);
            }
        }
    }

    /**
     * Smooth 0..1..0 camera blend factor computed at exact render nanosecond timestamp for 144Hz+ smoothness.
     */
    public static float getCameraBlend() {
        if (!active) return 0f;
        float t = (System.nanoTime() - startNanos) / 1_000_000_000.0f;
        if (t < 0f) return 0f;
        if (t < FLY_OUT_TIME) {
            return smoothStep(t / FLY_OUT_TIME);
        }
        if (t < FLY_BACK_START) {
            return 1.0f;
        }
        if (t < TOTAL_DURATION) {
            float back = (t - FLY_BACK_START) / Math.max(0.05f, TOTAL_DURATION - FLY_BACK_START);
            return 1.0f - smoothStep(back);
        }
        return 0f;
    }

    public static float getTargetYaw() {
        if (!active) return baseYaw;
        float t = (System.nanoTime() - startNanos) / 1_000_000_000.0f;
        // Subtle gentle cinematic pan (+/- 4.5 degrees) during the show
        return baseYaw + (float) Math.sin(t * 0.85) * 4.5f;
    }

    public static float getTargetPitch() {
        // Tilt camera smoothly upward (-27 deg) so player character stands in lower frame and sky fills upper 75%!
        return -27.0f;
    }

    public static float getSideOrbitOffset() {
        if (!active) return 0f;
        float t = (System.nanoTime() - startNanos) / 1_000_000_000.0f;
        return (float) Math.sin(Math.min(1.0, t / TOTAL_DURATION) * Math.PI) * 1.15f;
    }

    private static void renderCinematicOverlay(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!active) return;
        float blend = getCameraBlend();
        if (blend <= 0.01f) return;

        int sw = g.guiWidth();
        int sh = g.guiHeight();

        // Subtle atmospheric twilight sky contrast gradient in upper sky so bright fireworks pop even at midday!
        int skyTintAlpha = Math.round(blend * 68f);
        g.fillGradient(0, 0, sw, Math.round(sh * 0.72f), (skyTintAlpha << 24) | 0x00070E20, 0x00070E20);

        // Tasteful cinematic widescreen letterbox bars (14px max) easing smoothly in & out
        int barH = Math.round(blend * Math.min(18f, sh * 0.065f));
        if (barH > 0) {
            int barCol = 0xD8050811;
            g.fill(0, 0, sw, barH, barCol);
            g.fill(0, sh - barH, sw, sh, barCol);
        }
    }

    private static float smoothStep(float x) {
        float c = Mth.clamp(x, 0f, 1f);
        return c * c * (3.0f - 2.0f * c);
    }
}
