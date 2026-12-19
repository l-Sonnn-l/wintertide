package dev.sonnn.wintertide.snow;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;

/**
 * Computes natural daylight, moonlight, and warm torch/lantern lighting directly into vertex RGB
 * for emissive translucent geometry (snowflakes, snow cover, footprints), avoiding grey entity diffuse shading
 * while preserving full day/night and torchlight realism.
 */
public final class WorldLightHelper {
    private WorldLightHelper() {}

    /**
     * Returns 0.0 (midnight) .. 1.0 (bright noon) based on the Overworld day time.
     */
    public static float getDaylightFactor(ClientLevel level) {
        long time = level.getOverworldClockTime() % 24000L;
        if (time < 0) time += 24000L;
        // 0 = sunrise (6:00), 6000 = noon, 12000 = sunset (18:00), 18000 = midnight
        double angle = (time - 6000.0) / 24000.0 * Math.PI * 2.0;
        float sun = (float) Math.cos(angle); // +1 at noon, -1 at midnight
        // Smooth transition through dawn/dusk
        return Math.max(0.0f, Math.min(1.0f, (sun + 0.25f) / 0.65f));
    }

    /**
     * Computes packed ARGB vertex color for snow at a given block position and alpha (0..255).
     */
    public static int computeSnowColor(ClientLevel level, BlockPos pos, float daylight, int alpha, float nightBoost) {
        int sky = level.getBrightness(LightLayer.SKY, pos);
        int block = level.getBrightness(LightLayer.BLOCK, pos);

        float skyNorm = sky / 15.0f;
        float blockNorm = block / 15.0f;

        // Daylight contribution: crisp pure white (1.0, 1.0, 1.0) at noon, cool pale moonlight at night
        float dayR = skyNorm * (0.28f + nightBoost + (0.72f - nightBoost) * daylight);
        float dayG = skyNorm * (0.33f + nightBoost + (0.67f - nightBoost) * daylight);
        float dayB = skyNorm * (0.44f + nightBoost + (0.56f - nightBoost) * daylight);

        // Warm block light contribution (torches, lanterns, campfires)
        float blkR = blockNorm * 1.00f;
        float blkG = blockNorm * 0.93f;
        float blkB = blockNorm * 0.80f;

        float r = Math.min(1.0f, Math.max(dayR, blkR));
        float g = Math.min(1.0f, Math.max(dayG, blkG));
        float b = Math.min(1.0f, Math.max(dayB, blkB));

        int ri = Math.min(255, Math.max(0, Math.round(r * 255f)));
        int gi = Math.min(255, Math.max(0, Math.round(g * 255f)));
        int bi = Math.min(255, Math.max(0, Math.round(b * 255f)));
        return ((alpha & 0xFF) << 24) | (ri << 16) | (gi << 8) | bi;
    }
}
