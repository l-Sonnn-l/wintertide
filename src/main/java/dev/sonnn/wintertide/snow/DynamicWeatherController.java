package dev.sonnn.wintertide.snow;

import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;

import java.util.Random;

/**
 * Controls smooth dynamic winter weather cycles (Calm -> Light -> Snowfall -> Heavy -> Blizzard).
 * Purely client-side and zero-allocation during ticks.
 */
public final class DynamicWeatherController {

    public enum Phase {
        CALM(0.18f, 0.70f, 0.25f, 0.0f),
        LIGHT(0.45f, 0.85f, 0.45f, 0.0f),
        SNOWFALL(1.00f, 1.00f, 1.00f, 0.15f),
        HEAVY(1.45f, 1.25f, 1.45f, 0.55f),
        BLIZZARD(1.90f, 1.55f, 2.15f, 1.00f);

        public final float amountMult;
        public final float speedMult;
        public final float windMult;
        public final float blizzardIntensity;

        Phase(float amountMult, float speedMult, float windMult, float blizzardIntensity) {
            this.amountMult = amountMult;
            this.speedMult = speedMult;
            this.windMult = windMult;
            this.blizzardIntensity = blizzardIntensity;
        }
    }

    private static final Random RNG = new Random();

    private static Phase currentPhase = Phase.SNOWFALL;
    private static int ticksUntilTransition = 20 * 90;

    private static float amountMult = 1.0f;
    private static float speedMult = 1.0f;
    private static float windMult = 1.0f;
    private static float blizzardFactor = 0.0f;
    private static float windAngle = 0.4f;

    private DynamicWeatherController() {}

    public static void tick() {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled || !cfg.snow.enabled) {
            blizzardFactor += (0f - blizzardFactor) * 0.05f;
            return;
        }

        // Slowly drift wind direction for natural feel
        windAngle += 0.0012f;

        if (!cfg.snow.dynamicSnow) {
            amountMult += (1.0f - amountMult) * 0.05f;
            speedMult += (1.0f - speedMult) * 0.05f;
            windMult += (1.0f - windMult) * 0.05f;
            float manualBlizzard = cfg.snow.preset == WintertideConfig.SnowPreset.BLIZZARD
                    ? 1.0f
                    : Math.max(0f, Math.min(1f, (cfg.snow.windStrength - 0.7f) * 1.4f));
            blizzardFactor += (manualBlizzard - blizzardFactor) * 0.04f;
            return;
        }

        ticksUntilTransition--;
        if (ticksUntilTransition <= 0) {
            pickNextPhase(cfg.snow.dynamicCycleMinutes);
        }

        // Smooth asymptotic transition over ~10-15 seconds
        float lerp = 0.008f;
        amountMult += (currentPhase.amountMult - amountMult) * lerp;
        speedMult += (currentPhase.speedMult - speedMult) * lerp;
        windMult += (currentPhase.windMult - windMult) * lerp;
        blizzardFactor += (currentPhase.blizzardIntensity - blizzardFactor) * lerp;
    }

    private static void pickNextPhase(int cycleMinutes) {
        int baseTicks = Math.max(1, cycleMinutes) * 60 * 20;
        ticksUntilTransition = (int) (baseTicks * (0.70f + RNG.nextFloat() * 0.60f));

        // Weighted transition favoring cozy/normal snow with periodic calm and blizzards
        float roll = RNG.nextFloat();
        Phase next;
        if (roll < 0.14f) next = Phase.CALM;
        else if (roll < 0.40f) next = Phase.LIGHT;
        else if (roll < 0.72f) next = Phase.SNOWFALL;
        else if (roll < 0.90f) next = Phase.HEAVY;
        else next = Phase.BLIZZARD;

        if (next == currentPhase) {
            Phase[] values = Phase.values();
            next = values[(currentPhase.ordinal() + 1) % values.length];
        }
        currentPhase = next;
    }

    public static Phase getCurrentPhase() {
        return currentPhase;
    }

    public static float getAmountMult() {
        return amountMult;
    }

    public static float getSpeedMult() {
        return speedMult;
    }

    public static float getWindMult() {
        return windMult;
    }

    public static float getBlizzardFactor() {
        return blizzardFactor;
    }

    public static float getWindDirX() {
        return (float) Math.cos(windAngle);
    }

    public static float getWindDirZ() {
        return (float) Math.sin(windAngle);
    }
}
