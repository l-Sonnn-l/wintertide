package dev.sonnn.wintertide.events;

import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.snow.DynamicWeatherController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Tracks indoor shelter & nearby heat sources (campfires, lit furnaces, fire, lanterns, torches)
 * to drive the Cozy Warmth contrast (muffled wind, warm tone shift, melting blizzard screen frost).
 * Zero allocations; checks environment lazily every 10 ticks (0.5s).
 */
public final class CozyWarmthController {
    private static final BlockPos.MutableBlockPos SCAN = new BlockPos.MutableBlockPos();

    private static int tickCounter = 0;
    private static boolean indoors = false;
    private static float heatProximity = 0f;

    private static float warmthFactor = 0f;      // 0 = cold outdoors, 1 = cozy indoors / by fire
    private static float screenFrostLevel = 0f;  // 0 = clear, 1 = full blizzard frost vignette

    private CozyWarmthController() {}

    public static void reset() {
        indoors = false;
        heatProximity = 0f;
        warmthFactor = 0f;
        screenFrostLevel = 0f;
    }

    public static void tick(Minecraft mc) {
        WintertideConfig cfg = ConfigManager.get();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;

        if (!cfg.modEnabled || level == null || player == null || level.dimension() != Level.OVERWORLD) {
            warmthFactor += (0f - warmthFactor) * 0.08f;
            screenFrostLevel += (0f - screenFrostLevel) * 0.12f;
            return;
        }

        tickCounter++;
        if (tickCounter % 10 == 0) {
            sampleEnvironment(level, player);
        }

        float targetWarmth = 0f;
        if (cfg.events.cozyWarmthEffect) {
            if (indoors) targetWarmth += 0.60f;
            targetWarmth = Math.min(1.0f, targetWarmth + heatProximity * 0.75f);
        }
        warmthFactor += (targetWarmth - warmthFactor) * 0.04f;

        // Screen frost builds up outdoors during heavy snow/blizzard and melts smoothly in warmth
        float targetFrost = 0f;
        if (cfg.events.screenFreezeInBlizzard && cfg.snow.enabled) {
            float blizzard = DynamicWeatherController.getBlizzardFactor();
            if (!indoors && blizzard > 0.25f) {
                float raw = (blizzard - 0.25f) / 0.75f;
                float melt = cfg.events.cozyWarmthEffect ? (1.0f - heatProximity * 0.90f) : 1.0f;
                targetFrost = Math.max(0f, Math.min(1f, raw * cfg.events.screenFreezeIntensity * melt));
            }
        }
        float frostRate = targetFrost > screenFrostLevel ? 0.015f : 0.055f; // melts faster than it freezes
        screenFrostLevel += (targetFrost - screenFrostLevel) * frostRate;
    }

    private static void sampleEnvironment(ClientLevel level, LocalPlayer player) {
        int px = player.getBlockX();
        int py = player.getBlockY();
        int pz = player.getBlockZ();

        int skyHeight = level.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz);
        indoors = skyHeight > py + 2;

        // Scan small 5x3x5 box around player for warm blocks
        float bestHeat = 0f;
        for (int dy = -1; dy <= 2; dy++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dx = -4; dx <= 4; dx++) {
                    SCAN.set(px + dx, py + dy, pz + dz);
                    BlockState st = level.getBlockState(SCAN);
                    float strength = heatStrength(st);
                    if (strength > 0f) {
                        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                        float contrib = strength * Math.max(0f, 1.0f - dist / 5.2f);
                        if (contrib > bestHeat) bestHeat = contrib;
                    }
                }
            }
        }
        heatProximity = Math.min(1.0f, bestHeat);
    }

    private static float heatStrength(BlockState state) {
        var block = state.getBlock();
        if (block instanceof CampfireBlock) {
            return state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT) ? 1.25f : 0f;
        }
        if (block instanceof AbstractFurnaceBlock) {
            return state.hasProperty(AbstractFurnaceBlock.LIT) && state.getValue(AbstractFurnaceBlock.LIT) ? 1.0f : 0f;
        }
        if (block instanceof BaseFireBlock || state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK)) {
            return 1.2f;
        }
        if (block instanceof LanternBlock || block instanceof TorchBlock || state.is(Blocks.GLOWSTONE) || state.is(Blocks.SHROOMLIGHT)) {
            return 0.55f;
        }
        return 0f;
    }

    public static boolean isIndoors() {
        return indoors;
    }

    public static float getWarmthFactor() {
        return warmthFactor;
    }

    public static float getScreenFrostLevel() {
        return screenFrostLevel;
    }
}
