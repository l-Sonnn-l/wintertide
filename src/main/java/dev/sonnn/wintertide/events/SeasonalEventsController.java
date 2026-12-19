package dev.sonnn.wintertide.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.sonnn.wintertide.compat.IrisCompat;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.snow.WorldLightHelper;
import dev.sonnn.wintertide.snow.WorldSnowCoverRenderer;
import dev.sonnn.wintertide.ui.UiTextures;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.oit.OitPipelineSet;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.LocalDate;
import java.util.Random;

/**
 * Handles all atmospheric seasonal effects and holiday events (purely client-side, zero-allocation hot paths):
 * - Cold breath vapor (player + optional nearby players)
 * - Snow footprints ring buffer (fade smoothly over time)
 * - Snow crunch footsteps (optional)
 * - Aurora Borealis shimmering sky ribbons at night
 * - Optional holiday extras (OFF by default): spruce garlands, santa hats, shooting stars, sky fireworks
 */
public final class SeasonalEventsController {
    private static final Random RNG = new Random();
    private static final BlockPos.MutableBlockPos MUT_POS = new BlockPos.MutableBlockPos();
    private static final Vector3f RIGHT_VEC = new Vector3f();
    private static final Vector3f UP_VEC = new Vector3f();

    // Breath & footsteps state
    private static int breathCooldown = 30;
    private static double lastStepX, lastStepZ;
    private static boolean leftFoot = true;
    private static boolean stepInitialized = false;

    // Footprints ring buffer (zero allocations; stores exact 4-corner Y heights matching 3D snowdrifts!)
    private static final int MAX_FOOTPRINTS = 160;
    private static final double[] fpX = new double[MAX_FOOTPRINTS];
    private static final double[] fpZ = new double[MAX_FOOTPRINTS];
    private static final float[] fpY00 = new float[MAX_FOOTPRINTS];
    private static final float[] fpY01 = new float[MAX_FOOTPRINTS];
    private static final float[] fpY11 = new float[MAX_FOOTPRINTS];
    private static final float[] fpY10 = new float[MAX_FOOTPRINTS];
    private static final float[] fpYaw = new float[MAX_FOOTPRINTS];
    private static final long[] fpBirthMs = new long[MAX_FOOTPRINTS];
    private static int fpCursor = 0;

    // Dedicated soft pixelated breath steam puff pool (replaces fast-falling vanilla cloud/snowflake)
    private static final int MAX_BREATH = 64;
    private static final float[] brX = new float[MAX_BREATH];
    private static final float[] brY = new float[MAX_BREATH];
    private static final float[] brZ = new float[MAX_BREATH];
    private static final float[] brVx = new float[MAX_BREATH];
    private static final float[] brVy = new float[MAX_BREATH];
    private static final float[] brVz = new float[MAX_BREATH];
    private static final float[] brLife = new float[MAX_BREATH];
    private static final float[] brMaxLife = new float[MAX_BREATH];
    private static final float[] brBaseSize = new float[MAX_BREATH];
    private static final float[] brBuoyancy = new float[MAX_BREATH];
    private static final int[] brRgb = new int[MAX_BREATH];
    private static int brCursor = 0;

    // Spruce garland light cache (rebuilt lazily every ~1.5s when enabled)
    private static final int MAX_GARLANDS = 256;
    private static final float[] garX = new float[MAX_GARLANDS];
    private static final float[] garY = new float[MAX_GARLANDS];
    private static final float[] garZ = new float[MAX_GARLANDS];
    private static final int[] garColor = new int[MAX_GARLANDS];
    private static int garCount = 0;
    private static long lastGarlandScanMs = 0L;
    private static final int[] GARLAND_PALETTE = {0xFFFFD166, 0xFFFF5C77, 0xFF56F0B8, 0xFF64B5FF};

    // Shooting star state
    private static boolean starActive = false;
    private static float starX, starY, starZ, starDx, starDy, starDz, starAge, starLife;

    // Rising firework rockets pool (streaking skyward with golden spark trails before detonation!)
    private static final int MAX_ROCKETS = 16;
    private static final boolean[] rkActive = new boolean[MAX_ROCKETS];
    private static final float[] rkX = new float[MAX_ROCKETS];
    private static final float[] rkY = new float[MAX_ROCKETS];
    private static final float[] rkZ = new float[MAX_ROCKETS];
    private static final float[] rkTargetX = new float[MAX_ROCKETS];
    private static final float[] rkTargetY = new float[MAX_ROCKETS];
    private static final float[] rkTargetZ = new float[MAX_ROCKETS];
    private static final float[] rkStartX = new float[MAX_ROCKETS];
    private static final float[] rkStartY = new float[MAX_ROCKETS];
    private static final float[] rkStartZ = new float[MAX_ROCKETS];
    private static final float[] rkAge = new float[MAX_ROCKETS];
    private static final float[] rkFlight = new float[MAX_ROCKETS];
    private static final int[] rkColor1 = new int[MAX_ROCKETS];
    private static final int[] rkColor2 = new int[MAX_ROCKETS];
    private static final float[] rkScale = new float[MAX_ROCKETS];

    // Client-side firework burst pool (up to 720 vivid sparks with bright cores & trails!)
    private static final int MAX_SPARKS = 720;
    private static final float[] spX = new float[MAX_SPARKS];
    private static final float[] spY = new float[MAX_SPARKS];
    private static final float[] spZ = new float[MAX_SPARKS];
    private static final float[] spVx = new float[MAX_SPARKS];
    private static final float[] spVy = new float[MAX_SPARKS];
    private static final float[] spVz = new float[MAX_SPARKS];
    private static final float[] spLife = new float[MAX_SPARKS];
    private static final float[] spMaxLife = new float[MAX_SPARKS];
    private static final float[] spSize = new float[MAX_SPARKS];
    private static final int[] spColor = new int[MAX_SPARKS];
    private static int sparkCursor = 0;
    private static int fireworkAutoCooldown = 140;

    private static long lastRenderNanos = System.nanoTime();
    private static final long AURORA_EPOCH_NANOS = System.nanoTime();
    private static RenderType auroraRenderType;

    // 3 layered procedural aurora curtains (segments, baseHeight, baseSpan, width, dist, yawDeg, speed, alphaWeight)
    private static final int AURORA_TIERS = 6;
    private static final int[] AURORA_SEGS = {64, 60, 52};
    private static final float[] AURORA_BASE_Y = {54f, 68f, 86f};
    private static final float[] AURORA_HEIGHT = {34f, 42f, 48f};
    private static final float[] AURORA_WIDTH = {280f, 330f, 380f};
    private static final float[] AURORA_DIST = {-92f, -132f, -172f};
    private static final float[] AURORA_YAW_RAD = {-0.105f, 0.192f, -0.314f};
    private static final float[] AURORA_SPEED = {0.34f, 0.25f, 0.18f};
    private static final float[] AURORA_ALPHA_WEIGHT = {0.80f, 0.58f, 0.42f};
    private static final float[] AURORA_CURVE = {44f, -38f, 56f};
    private static final float[] AURORA_TILT_OUT = {9f, 13f, 16f};
    private static final float[] AURORA_SPINE_0 = new float[2];
    private static final float[] AURORA_SPINE_1 = new float[2];

    private static RenderType getAuroraRenderType() {
        if (auroraRenderType == null) {
            RenderPipeline pipeline = RenderPipelines.register(
                    RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                            .withLocation(Identifier.fromNamespaceAndPath("wintertide", "pipeline/aurora"))
                            .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                            .build()
            );
            OitPipelineSet oitSet = RenderPipelines.register(
                    OitPipelineSet.builder(
                            "wintertide_aurora",
                            RenderPipeline.builder(RenderPipelines.OIT_DEBUG_FILLED_SNIPPET)
                                    .withShaderDefine("OIT_ADDITIVE")
                    ).build()
            );
            auroraRenderType = RenderType.create(
                    "wintertide_aurora",
                    RenderSetup.builder(pipeline)
                            .setOitPipelines(oitSet)
                            .createRenderSetup()
            );
        }
        return auroraRenderType;
    }

    private SeasonalEventsController() {}

    public static void reset() {
        stepInitialized = false;
        fpCursor = 0;
        for (int i = 0; i < MAX_FOOTPRINTS; i++) fpBirthMs[i] = 0L;
        for (int i = 0; i < MAX_BREATH; i++) brLife[i] = 0f;
        for (int i = 0; i < MAX_SPARKS; i++) spLife[i] = 0f;
        for (int i = 0; i < MAX_ROCKETS; i++) rkActive[i] = false;
        garCount = 0;
        starActive = false;
    }

    /**
     * Launches a rising firework rocket that streaks skyward with a golden trail and detonates at (tx, ty, tz).
     */
    public static void launchRocket(ClientLevel level,
                                    double sx, double sy, double sz,
                                    double tx, double ty, double tz,
                                    float flightSec, int color1, int color2, float burstScale) {
        for (int i = 0; i < MAX_ROCKETS; i++) {
            if (!rkActive[i]) {
                rkActive[i] = true;
                rkStartX[i] = rkX[i] = (float) sx;
                rkStartY[i] = rkY[i] = (float) sy;
                rkStartZ[i] = rkZ[i] = (float) sz;
                rkTargetX[i] = (float) tx;
                rkTargetY[i] = (float) ty;
                rkTargetZ[i] = (float) tz;
                rkAge[i] = 0f;
                rkFlight[i] = Math.max(0.25f, flightSec);
                rkColor1[i] = color1;
                rkColor2[i] = color2;
                rkScale[i] = burstScale;
                if (level != null) {
                    level.playLocalSound(sx, sy, sz, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT,
                            0.78f, 0.96f + RNG.nextFloat() * 0.14f, false);
                }
                return;
            }
        }
    }

    /**
     * Triggers an immediate festive client-side firework burst high in the sky ahead of the player.
     */
    public static void triggerTestFirework() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;
        Vec3 look = mc.player.getLookAngle();
        double bx = mc.player.getX() + look.x * 28.0 + (RNG.nextDouble() - 0.5) * 8.0;
        double by = mc.player.getY() + 23.0 + RNG.nextDouble() * 10.0;
        double bz = mc.player.getZ() + look.z * 28.0 + (RNG.nextDouble() - 0.5) * 8.0;
        launchRocket(mc.level,
                mc.player.getX() + look.x * 14.0, mc.player.getY() + 2.0, mc.player.getZ() + look.z * 14.0,
                bx, by, bz, 0.55f,
                GARLAND_PALETTE[RNG.nextInt(GARLAND_PALETTE.length)],
                GARLAND_PALETTE[RNG.nextInt(GARLAND_PALETTE.length)], 1.15f);
    }

    public static void tick(Minecraft mc) {
        WintertideConfig cfg = ConfigManager.get();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (!cfg.modEnabled || level == null || player == null || level.dimension() != Level.OVERWORLD) {
            return;
        }

        // 1. Cold breath vapor
        if (cfg.events.breathVapor) {
            tickBreath(level, player, cfg);
        }

        // 2. Snow footprints & optional snow crunch footsteps
        if (cfg.events.snowFootprints || cfg.music.snowCrunchFootsteps) {
            tickFootsteps(level, player, cfg);
        }

        // 3. Optional night shooting stars
        float nightFactor = 1.0f - WorldLightHelper.getDaylightFactor(level);
        if (cfg.events.shootingStars && nightFactor > 0.45f && !starActive && RNG.nextInt(260) == 0) {
            double ang = RNG.nextDouble() * Math.PI * 2.0;
            starX = (float) (player.getX() + Math.cos(ang) * 95.0);
            starY = (float) (player.getY() + 65.0 + RNG.nextDouble() * 25.0);
            starZ = (float) (player.getZ() + Math.sin(ang) * 95.0);
            starDx = (float) (-Math.sin(ang) * 42.0 + (RNG.nextFloat() - 0.5f) * 14f);
            starDy = -12f - RNG.nextFloat() * 10f;
            starDz = (float) (Math.cos(ang) * 42.0 + (RNG.nextFloat() - 0.5f) * 14f);
            starAge = 0f;
            starLife = 0.9f + RNG.nextFloat() * 0.55f;
            starActive = true;
        }

        // 4. Optional holiday fireworks at night (especially active around Dec 24 - Jan 7, or anytime toggled on)
        if (cfg.events.festiveFireworks && nightFactor > 0.50f) {
            fireworkAutoCooldown--;
            if (fireworkAutoCooldown <= 0) {
                LocalDate today = LocalDate.now();
                boolean peakHoliday = (today.getMonthValue() == 12 && today.getDayOfMonth() >= 24)
                        || (today.getMonthValue() == 1 && today.getDayOfMonth() <= 7);
                fireworkAutoCooldown = (peakHoliday ? 90 : 180) + RNG.nextInt(140);
                double ang = RNG.nextDouble() * Math.PI * 2.0;
                double dist = 32.0 + RNG.nextDouble() * 34.0;
                spawnFireworkBurst(level,
                        player.getX() + Math.cos(ang) * dist,
                        player.getY() + 28.0 + RNG.nextDouble() * 22.0,
                        player.getZ() + Math.sin(ang) * dist);
            }
        }
    }

    private static void tickBreath(ClientLevel level, LocalPlayer player, WintertideConfig cfg) {
        breathCooldown--;
        if (breathCooldown <= 0) {
            boolean sprinting = player.isSprinting();
            breathCooldown = sprinting ? 22 : 46;
            boolean coldEnough = !CozyWarmthController.isIndoors() || CozyWarmthController.getWarmthFactor() < 0.55f;
            if (coldEnough && !player.isUnderWater()) {
                spawnBreathPuff(level, player);
            }
            if (cfg.events.breathVaporOtherEntities) {
                for (Player other : level.players()) {
                    if (other == player || other.distanceToSqr(player) > 36 * 36) continue;
                    if (!other.isUnderWater() && RNG.nextFloat() < 0.65f) {
                        spawnBreathPuff(level, other);
                    }
                }
            }
        }
    }

    private static void spawnBreathPuff(ClientLevel level, Player p) {
        Vec3 look = p.getLookAngle();
        double baseX = p.getX() + look.x * 0.34;
        double baseY = p.getEyeY() - 0.15;
        double baseZ = p.getZ() + look.z * 0.34;
        float daylight = WorldLightHelper.getDaylightFactor(level);
        MUT_POS.set((int) Math.floor(baseX), (int) Math.floor(baseY), (int) Math.floor(baseZ));
        int steamRgb = WorldLightHelper.computeSnowColor(level, MUT_POS, daylight, 255, 0.14f) & 0x00FFFFFF;

        // Spawn 2..3 overlapping soft translucent puffs for a natural lingering cold exhale
        int puffs = 2 + (RNG.nextBoolean() ? 1 : 0);
        for (int k = 0; k < puffs; k++) {
            int idx = brCursor;
            brCursor = (brCursor + 1) % MAX_BREATH;

            float spread = 0.055f + k * 0.015f;
            brX[idx] = (float) (baseX + look.x * (k * 0.045) + (RNG.nextFloat() - 0.5f) * spread);
            brY[idx] = (float) (baseY + (RNG.nextFloat() - 0.5f) * 0.035f);
            brZ[idx] = (float) (baseZ + look.z * (k * 0.045) + (RNG.nextFloat() - 0.5f) * spread);

            // Soft forward impulse along player look vector (blocks/sec), slight spread, gentle rise
            float speed = 0.52f + RNG.nextFloat() * 0.28f;
            brVx[idx] = (float) (look.x * speed + (RNG.nextFloat() - 0.5f) * 0.18f);
            brVy[idx] = (float) (look.y * speed * 0.45f + 0.06f + RNG.nextFloat() * 0.09f);
            brVz[idx] = (float) (look.z * speed + (RNG.nextFloat() - 0.5f) * 0.18f);

            // Slightly negative gravity (-0.002 .. -0.0045 per tick -> +0.06 .. +0.14 blocks/s^2 upward float!)
            brBuoyancy[idx] = 0.06f + RNG.nextFloat() * 0.08f;

            // Lifetime 1.15 .. 1.75 seconds with gentle expansion
            float life = 1.15f + RNG.nextFloat() * 0.60f;
            brMaxLife[idx] = life;
            brLife[idx] = life;
            brBaseSize[idx] = 0.075f + RNG.nextFloat() * 0.032f;
            brRgb[idx] = steamRgb;
        }
    }

    private static void tickFootsteps(ClientLevel level, LocalPlayer player, WintertideConfig cfg) {
        double px = player.getX();
        double pz = player.getZ();
        if (!stepInitialized) {
            lastStepX = px;
            lastStepZ = pz;
            stepInitialized = true;
            return;
        }
        if (!player.onGround() || player.isSwimming() || player.isSpectator()) {
            lastStepX = px;
            lastStepZ = pz;
            return;
        }
        double distSq = (px - lastStepX) * (px - lastStepX) + (pz - lastStepZ) * (pz - lastStepZ);
        if (distSq < 0.28) return;

        lastStepX = px;
        lastStepZ = pz;

        float yawRad = (float) Math.toRadians(player.getYRot());
        float sideOffset = leftFoot ? -0.21f : 0.21f;
        leftFoot = !leftFoot;
        double ox = Math.cos(yawRad) * sideOffset;
        double oz = Math.sin(yawRad) * sideOffset;

        double fpWorldX = px + ox;
        double fpWorldZ = pz + oz;

        int footBlockX = (int) Math.floor(fpWorldX);
        int footBlockZ = (int) Math.floor(fpWorldZ);
        int footY = (int) Math.floor(player.getY() - 0.08);
        MUT_POS.set(footBlockX, footY, footBlockZ);
        BlockState under = level.getBlockState(MUT_POS);
        if (under.isAir()) {
            // Fallback to player center column if stepping across a block edge
            footBlockX = player.getBlockX();
            footBlockZ = player.getBlockZ();
            MUT_POS.set(footBlockX, footY, footBlockZ);
            under = level.getBlockState(MUT_POS);
        }

        BlockPos airPos = new BlockPos(footBlockX, footY + 1, footBlockZ);
        BlockState atFeet = level.getBlockState(airPos);
        boolean onSnowLayer = atFeet.is(Blocks.SNOW);
        boolean onRealSnow = onSnowLayer || under.is(Blocks.SNOW) || under.is(Blocks.SNOW_BLOCK) || under.is(Blocks.POWDER_SNOW);

        // Strictly match WorldSnowCoverRenderer: skyLight >= 11 at air above surface (never indoors/caves!)
        int skyAboveSurface = level.getBrightness(LightLayer.SKY, airPos);
        boolean isLeaves = under.getBlock() instanceof LeavesBlock;
        boolean validClientSurface = (isLeaves && cfg.snow.snowCoverTintFoliage)
                || Block.isFaceFull(under.getCollisionShape(level, MUT_POS), Direction.UP);
        boolean onClientSnow = cfg.snow.worldSnowCover && skyAboveSurface >= 11 && validClientSurface
                && !under.isAir() && under.getFluidState().isEmpty()
                && !under.is(Blocks.ICE) && !under.is(Blocks.PACKED_ICE) && !under.is(Blocks.BLUE_ICE)
                && !under.is(Blocks.FROSTED_ICE);

        if (!onRealSnow && !onClientSnow) return;

        if (cfg.events.snowFootprints) {
            float printY;
            if (onSnowLayer && atFeet.hasProperty(SnowLayerBlock.LAYERS)) {
                int layers = atFeet.getValue(SnowLayerBlock.LAYERS);
                printY = airPos.getY() + layers * 0.125f + 0.005f;
            } else if (onClientSnow) {
                int airY = footY + 1;
                int layers = WorldSnowCoverRenderer.computeVanillaSnowLayers(
                        level, footBlockX, airY, footBlockZ, isLeaves, cfg.snow.snowCoverRelief
                );
                printY = airY + layers * 0.125f + 0.005f;
            } else {
                printY = (float) (player.getY() + 0.005);
            }

            int idx = fpCursor;
            fpCursor = (fpCursor + 1) % MAX_FOOTPRINTS;
            fpX[idx] = fpWorldX;
            fpZ[idx] = fpWorldZ;
            fpY00[idx] = printY;
            fpY01[idx] = printY;
            fpY11[idx] = printY;
            fpY10[idx] = printY;
            fpYaw[idx] = yawRad;
            fpBirthMs[idx] = System.currentTimeMillis();
        }

        if (cfg.music.snowCrunchFootsteps && onClientSnow && !onRealSnow) {
            level.playLocalSound(px, player.getY(), pz, SoundEvents.SNOW_STEP, SoundSource.PLAYERS,
                    0.22f, 0.92f + RNG.nextFloat() * 0.18f, false);
        }
    }

    private static void spawnFireworkBurst(ClientLevel level, double bx, double by, double bz) {
        int mainColor = GARLAND_PALETTE[RNG.nextInt(GARLAND_PALETTE.length)];
        int altColor = GARLAND_PALETTE[RNG.nextInt(GARLAND_PALETTE.length)];
        spawnRichFireworkBurst(level, bx, by, bz, mainColor, altColor, 1.0f);
    }

    public static void spawnRichFireworkBurst(ClientLevel level, double bx, double by, double bz,
                                              int mainColor, int altColor, float scale) {
        int count = Math.round(78 * scale);
        // Outer peony sphere + inner bright ring
        for (int s = 0; s < count; s++) {
            double theta = RNG.nextDouble() * Math.PI * 2.0;
            double phi = Math.acos(2.0 * RNG.nextDouble() - 1.0);
            boolean innerRing = (s % 4 == 0);
            float speed = (innerRing ? (5.0f + RNG.nextFloat() * 3.5f) : (8.5f + RNG.nextFloat() * 7.5f)) * scale;
            int col = (s % 5 == 0) ? 0xFFFFFFFF : ((s % 2 == 0) ? mainColor : altColor);
            float life = (1.35f + RNG.nextFloat() * 0.75f) * (0.85f + 0.15f * scale);
            float size = (0.48f + RNG.nextFloat() * 0.26f) * scale;
            emitSpark((float) bx, (float) by, (float) bz,
                    (float) (Math.sin(phi) * Math.cos(theta) * speed),
                    (float) (Math.cos(phi) * speed),
                    (float) (Math.sin(phi) * Math.sin(theta) * speed),
                    life, size, col);
        }
        if (level != null) {
            level.playLocalSound(bx, by, bz,
                    scale >= 1.3f ? SoundEvents.FIREWORK_ROCKET_LARGE_BLAST : SoundEvents.FIREWORK_ROCKET_BLAST,
                    SoundSource.AMBIENT, 0.92f, 0.92f + RNG.nextFloat() * 0.18f, false);
            level.playLocalSound(bx, by, bz,
                    SoundEvents.FIREWORK_ROCKET_TWINKLE,
                    SoundSource.AMBIENT, 0.75f, 0.95f + RNG.nextFloat() * 0.2f, false);
        }
    }

    private static void emitSpark(float x, float y, float z, float vx, float vy, float vz,
                                  float life, float size, int color) {
        int idx = sparkCursor;
        sparkCursor = (sparkCursor + 1) % MAX_SPARKS;
        spX[idx] = x;
        spY[idx] = y;
        spZ[idx] = z;
        spVx[idx] = vx;
        spVy[idx] = vy;
        spVz[idx] = vz;
        spMaxLife[idx] = life;
        spLife[idx] = life;
        spSize[idx] = size;
        spColor[idx] = color;
    }

    public static void collectSubmits(LevelRenderContext context) {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled && !FireworkShowcaseController.isActive()) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level.dimension() != Level.OVERWORLD) return;

        CameraRenderState cam = context.levelState().cameraRenderState;
        if (cam == null || cam.pos == null || cam.orientation == null) return;

        UiTextures.ensureInitialized();

        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastRenderNanos) / 1_000_000_000.0f));
        lastRenderNanos = now;

        Vec3 camPos = cam.pos;
        float daylight = WorldLightHelper.getDaylightFactor(level);
        float nightFactor = Math.max(0f, Math.min(1f, 1.0f - daylight * 1.15f));

        Quaternionf orient = cam.orientation;
        RIGHT_VEC.set(1f, 0f, 0f).rotate(orient);
        UP_VEC.set(0f, 1f, 0f).rotate(orient);

        // 1. Aurora Borealis (night sky ribbons)
        if (cfg.events.auroraBorealis && nightFactor > 0.05f) {
            renderAurora(context, camPos, nightFactor, cfg);
        }

        // 2. Snow footprints
        if (cfg.events.snowFootprints) {
            renderFootprints(context, camPos, cfg);
        }

        // 3. Optional Spruce Garlands (night lights on spruce trees)
        if (cfg.events.spruceGarlands && nightFactor > 0.15f) {
            renderSpruceGarlands(context, level, camPos, nightFactor);
        }

        // 4. Optional Shooting Stars, Client Fireworks & Soft Pixelated Breath Steam Puffs
        if (!mc.isPaused()) {
            stepStarsAndFireworks(level, dt);
            stepBreathPuffs(dt);
        }
        renderBreathPuffs(context, camPos);
        renderStarsAndFireworks(context, camPos);
    }

    private static void renderAurora(LevelRenderContext context, Vec3 camPos, float nightFactor, WintertideConfig cfg) {
        // Smooth night fade-in/out curve (no abrupt pop-in at dusk/dawn)
        float nightSmooth = smoothStep01((nightFactor - 0.05f) / 0.55f);
        if (nightSmooth < 0.01f) return;

        double t = (System.nanoTime() - AURORA_EPOCH_NANOS) * 1.0e-9;
        float shaderSoften = IrisCompat.isShaderPackInUse() ? 0.82f : 1.0f;
        float baseIntensity = Math.min(1.0f, nightSmooth * cfg.events.auroraIntensity * 0.78f * shaderSoften);
        if (baseIntensity < 0.015f) return;

        // 3-stop palette: user emerald-teal base -> cool cyan-blue mid -> user violet-purple top
        int cPrimary = cfg.events.auroraPrimaryColor & 0x00FFFFFF;
        int cSecondary = cfg.events.auroraSecondaryColor & 0x00FFFFFF;
        int cMidCyan = lerpRgb(cPrimary, 0x38B8FF, 0.58f);
        int cUpper = lerpRgb(cMidCyan, cSecondary, 0.62f);

        RenderType rt;
        try {
            rt = getAuroraRenderType();
        } catch (Throwable ignored) {
            return;
        }

        context.submitNodeCollector().submitCustomGeometry(
                context.poseStack(),
                rt,
                (pose, vc) -> {
                    Matrix4f mat = pose.pose();
                    final float invTiers = 1.0f / AURORA_TIERS;

                    for (int ribbon = 0; ribbon < AURORA_SEGS.length; ribbon++) {
                        int segs = AURORA_SEGS[ribbon];
                        float baseY = AURORA_BASE_Y[ribbon];
                        float baseHeight = AURORA_HEIGHT[ribbon];
                        float width = AURORA_WIDTH[ribbon];
                        float dist = AURORA_DIST[ribbon];
                        float curve = AURORA_CURVE[ribbon];
                        float tiltOut = AURORA_TILT_OUT[ribbon];
                        float spd = AURORA_SPEED[ribbon];
                        float yaw = AURORA_YAW_RAD[ribbon];
                        float cosY = (float) Math.cos(yaw);
                        float sinY = (float) Math.sin(yaw);

                        // Gentle whole-curtain breathing through the night
                        float breathe = 0.82f + 0.18f * (float) Math.sin(t * 0.23 + ribbon * 2.05);
                        float ribbonIntensity = baseIntensity * AURORA_ALPHA_WEIGHT[ribbon] * breathe;
                        if (ribbonIntensity < 0.012f) continue;

                        double drift = t * spd;
                        float phase = ribbon * 13.7f;
                        // Subtle slow horizontal drift of the entire curtain arc
                        float arcShift = (float) Math.sin(t * 0.06 + ribbon * 1.9) * 14f;

                        // Precompute first column spine & height to seamlessly stitch adjacent discrete vertical strips
                        float prevU = 0f;
                        auroraSpine(0f, width, dist, curve, drift, phase, arcShift, cosY, sinY, AURORA_SPINE_0);
                        float prevYBase = baseY + auroraBaseWave(0f, drift, phase);

                        for (int s = 0; s < segs; s++) {
                            float u1 = (s + 1) / (float) segs;
                            float uMid = (prevU + u1) * 0.5f;

                            auroraSpine(u1, width, dist, curve, drift, phase, arcShift, cosY, sinY, AURORA_SPINE_1);
                            float nextYBase = baseY + auroraBaseWave(u1, drift, phase);

                            // Soft taper at both left/right curtain ends so ribbons dissolve cleanly into the sky
                            float edgeFade = smoothStep01(uMid / 0.16f) * smoothStep01((1.0f - uMid) / 0.16f);

                            // Discrete column-level noise & flowing vertical ray pillars (Minecraft stepped feel!)
                            float rayWaveA = valueNoise2D(uMid * 15.0f - (float) (t * (0.28 + ribbon * 0.06)), ribbon * 3.1f + (float) (t * 0.09));
                            float rayWaveB = valueNoise2D(uMid * 34.0f + (float) (t * 0.42), ribbon * 7.3f - (float) (t * 0.14));
                            float rawRay = 0.28f + 0.52f * rayWaveA + 0.45f * rayWaveB;
                            // Quantize ray brightness slightly into crisp discrete steps (subtle pixel-art look)
                            float steppedRay = Math.round(rawRay * 6.0f) / 6.0f;
                            float pillarFlicker = 0.72f + 0.28f * (float) Math.sin(t * 2.1 + s * 1.37 + ribbon * 4.1);
                            float colBright = edgeFade * Math.min(1.25f, steppedRay * pillarFlicker);

                            if (colBright > 0.025f) {
                                // Dynamic vertical height per ray pillar (tall surging light streaks + lower troughs)
                                float hNoise = valueNoise2D(uMid * 9.5f - (float) (t * 0.19), ribbon * 5.7f + 11.0f);
                                float colHeight = baseHeight * (0.62f + 0.68f * (Math.round(hNoise * 5.0f) / 5.0f));
                                float colAlpha = ribbonIntensity * colBright;

                                // Slight outward radial tilt from base to crown for 3D curtain depth when looking up
                                float tiltX = sinY * tiltOut;
                                float tiltZ = -cosY * tiltOut;

                                for (int band = 0; band < AURORA_TIERS; band++) {
                                    float v0 = band * invTiers;
                                    float v1 = (band + 1) * invTiers;

                                    // Stepped vertical pixel-noise shimmer per (column, tier)
                                    float cellNoise = valueNoise2D(s * 0.85f + ribbon * 5.0f, band * 1.15f - (float) (t * 0.45));
                                    float bandStep = 0.80f + 0.32f * (Math.round(cellNoise * 3.0f) / 3.0f);

                                    float a0 = auroraVerticalAlpha(v0) * colAlpha * bandStep;
                                    float a1 = auroraVerticalAlpha(v1) * colAlpha * bandStep;

                                    int alpha0 = Math.min(215, Math.round(a0 * 255f));
                                    int alpha1 = Math.min(215, Math.round(a1 * 255f));
                                    if (alpha0 < 2 && alpha1 < 2) continue;

                                    int rgb0 = auroraGradientColor(v0, cPrimary, cMidCyan, cUpper, cSecondary);
                                    int rgb1 = auroraGradientColor(v1, cPrimary, cMidCyan, cUpper, cSecondary);
                                    int col0 = (alpha0 << 24) | rgb0;
                                    int col1 = (alpha1 << 24) | rgb1;

                                    float y0L = prevYBase + v0 * colHeight;
                                    float y0R = nextYBase + v0 * colHeight;
                                    float y1L = prevYBase + v1 * colHeight;
                                    float y1R = nextYBase + v1 * colHeight;

                                    float x0B = AURORA_SPINE_0[0] + tiltX * v0;
                                    float z0B = AURORA_SPINE_0[1] + tiltZ * v0;
                                    float x1B = AURORA_SPINE_1[0] + tiltX * v0;
                                    float z1B = AURORA_SPINE_1[1] + tiltZ * v0;

                                    float x0T = AURORA_SPINE_0[0] + tiltX * v1;
                                    float z0T = AURORA_SPINE_0[1] + tiltZ * v1;
                                    float x1T = AURORA_SPINE_1[0] + tiltX * v1;
                                    float z1T = AURORA_SPINE_1[1] + tiltZ * v1;

                                    vc.addVertex(mat, x0B, y0L, z0B).setColor(col0);
                                    vc.addVertex(mat, x1B, y0R, z1B).setColor(col0);
                                    vc.addVertex(mat, x1T, y1R, z1T).setColor(col1);
                                    vc.addVertex(mat, x0T, y1L, z0T).setColor(col1);
                                }
                            }

                            prevU = u1;
                            AURORA_SPINE_0[0] = AURORA_SPINE_1[0];
                            AURORA_SPINE_0[1] = AURORA_SPINE_1[1];
                            prevYBase = nextYBase;
                        }
                    }
                }
        );
    }

    private static void auroraSpine(float u, float width, float dist, float curve,
                                    double drift, float phase, float arcShift,
                                    float cosY, float sinY, float[] outXZ) {
        float centered = u - 0.5f;
        float lx = centered * width + arcShift;
        float arch = centered * centered * curve;
        float wave1 = (float) Math.sin(u * 7.2 + drift + phase) * 20f;
        float wave2 = (float) Math.cos(u * 13.5 - drift * 0.65 + phase * 0.4) * 9.5f;
        float lz = dist + arch + wave1 + wave2;
        outXZ[0] = lx * cosY - lz * sinY;
        outXZ[1] = lx * sinY + lz * cosY;
    }

    private static float auroraBaseWave(float u, double drift, float phase) {
        return (float) (Math.sin(u * 5.2 - drift * 0.55 + phase) * 6.5
                + Math.cos(u * 11.4 + drift * 0.40 - phase * 0.6) * 2.8);
    }

    /** Crisp glowing lower edge peaking near v=0.14, softly dissolving toward top v=1.0. */
    private static float auroraVerticalAlpha(float v) {
        float lowerRamp = smoothStep01(v / 0.14f);
        float upperFade = (float) Math.pow(Math.max(0f, 1.0f - v), 1.55);
        return Math.min(1.0f, lowerRamp * upperFade * 1.25f);
    }

    private static int auroraGradientColor(float v, int cBase, int cMidCyan, int cUpper, int cTop) {
        if (v < 0.30f) {
            return lerpRgb(cBase, cMidCyan, v / 0.30f);
        } else if (v < 0.65f) {
            return lerpRgb(cMidCyan, cUpper, (v - 0.30f) / 0.35f);
        } else {
            return lerpRgb(cUpper, cTop, Math.min(1.0f, (v - 0.65f) / 0.35f));
        }
    }

    private static int lerpRgb(int c1, int c2, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int r = Math.round(r1 + (r2 - r1) * k);
        int g = Math.round(g1 + (g2 - g1) * k);
        int b = Math.round(b1 + (b2 - b1) * k);
        return (r << 16) | (g << 8) | b;
    }

    private static float smoothStep01(float x) {
        float c = Math.max(0f, Math.min(1f, x));
        return c * c * (3f - 2f * c);
    }

    private static float valueNoise2D(float x, float y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float xf = x - xi;
        float yf = y - yi;
        float u = xf * xf * (3f - 2f * xf);
        float v = yf * yf * (3f - 2f * yf);
        float n00 = hash2(xi, yi);
        float n10 = hash2(xi + 1, yi);
        float n01 = hash2(xi, yi + 1);
        float n11 = hash2(xi + 1, yi + 1);
        float nx0 = n00 + (n10 - n00) * u;
        float nx1 = n01 + (n11 - n01) * u;
        return nx0 + (nx1 - nx0) * v;
    }

    private static float hash2(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h = h ^ (h >>> 16);
        return (h & 0xFFFF) / 65535.0f;
    }

    private static void renderFootprints(LevelRenderContext context, Vec3 camPos, WintertideConfig cfg) {
        long now = System.currentTimeMillis();
        long maxAgeMs = Math.max(2, cfg.events.footprintLifetimeSeconds) * 1000L;

        boolean anyVisible = false;
        for (int i = 0; i < MAX_FOOTPRINTS; i++) {
            if (fpBirthMs[i] > 0 && (now - fpBirthMs[i]) < maxAgeMs) {
                anyVisible = true;
                break;
            }
        }
        if (!anyVisible) return;

        double cx = camPos.x, cy = camPos.y, cz = camPos.z;
        context.submitNodeCollector().submitCustomGeometry(
                context.poseStack(),
                RenderTypes.entityTranslucentEmissive(UiTextures.FOOTPRINT),
                (pose, vc) -> {
                    Matrix4f mat = pose.pose();
                    int fullBright = LightCoordsUtil.FULL_BRIGHT;
                    float halfW = 0.205f;
                    float halfL = 0.235f;

                    for (int i = 0; i < MAX_FOOTPRINTS; i++) {
                        long age = now - fpBirthMs[i];
                        if (fpBirthMs[i] <= 0 || age >= maxAgeMs) continue;

                        float dx = (float) (fpX[i] - cx);
                        float dz = (float) (fpZ[i] - cz);
                        if (dx * dx + dz * dz > 38f * 38f) continue;

                        float fade = 1.0f - (age / (float) maxAgeMs);
                        int a = Math.min(230, Math.round(fade * fade * 225f));
                        if (a < 6) continue;
                        int color = (a << 24) | 0x00FFFFFF;

                        float sin = (float) Math.sin(fpYaw[i]);
                        float cos = (float) Math.cos(fpYaw[i]);
                        float rx = cos * halfW, rz = sin * halfW;
                        float fx = -sin * halfL, fz = cos * halfL;

                        vc.addVertex(mat, dx - rx - fx, (float) (fpY00[i] - cy), dz - rz - fz).setColor(color).setUv(0f, 0f)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(mat, dx - rx + fx, (float) (fpY01[i] - cy), dz - rz + fz).setColor(color).setUv(0f, 1f)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(mat, dx + rx + fx, (float) (fpY11[i] - cy), dz + rz + fz).setColor(color).setUv(1f, 1f)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                        vc.addVertex(mat, dx + rx - fx, (float) (fpY10[i] - cy), dz + rz - fz).setColor(color).setUv(1f, 0f)
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                    }
                }
        );
    }

    private static void stepBreathPuffs(float dt) {
        // Drag ~0.935 per Minecraft tick (20 ticks/s) -> smooth exponential decay at any FPS
        float drag = (float) Math.pow(0.935, dt * 20.0);
        for (int i = 0; i < MAX_BREATH; i++) {
            if (brLife[i] <= 0f) continue;
            brLife[i] -= dt;
            brX[i] += brVx[i] * dt;
            brY[i] += brVy[i] * dt;
            brZ[i] += brVz[i] * dt;
            brVx[i] *= drag;
            brVz[i] *= drag;
            brVy[i] = brVy[i] * drag + brBuoyancy[i] * dt;
        }
    }

    private static void renderBreathPuffs(LevelRenderContext context, Vec3 camPos) {
        boolean any = false;
        for (int i = 0; i < MAX_BREATH; i++) {
            if (brLife[i] > 0f) {
                any = true;
                break;
            }
        }
        if (!any) return;

        final double cx = camPos.x, cy = camPos.y, cz = camPos.z;
        final float rx = RIGHT_VEC.x, ry = RIGHT_VEC.y, rz = RIGHT_VEC.z;
        final float ux = UP_VEC.x, uy = UP_VEC.y, uz = UP_VEC.z;

        context.submitNodeCollector().submitCustomGeometry(
                context.poseStack(),
                RenderTypes.entityTranslucentEmissive(UiTextures.BREATH_STEAM),
                (pose, vc) -> {
                    Matrix4f mat = pose.pose();
                    int fullBright = LightCoordsUtil.FULL_BRIGHT;
                    for (int i = 0; i < MAX_BREATH; i++) {
                        if (brLife[i] <= 0f) continue;
                        float lifeNorm = Math.max(0f, Math.min(1f, brLife[i] / Math.max(0.01f, brMaxLife[i])));
                        float ageNorm = 1.0f - lifeNorm;

                        // Smooth fade-in over first 14% and gentle linear/cubic fade-out to zero
                        float fadeIn = Math.min(1.0f, ageNorm / 0.14f);
                        float fadeOut = lifeNorm * (0.65f + 0.35f * lifeNorm);
                        int a = Math.min(175, Math.round(fadeIn * fadeOut * 165f));
                        if (a < 5) continue;

                        // Soft expansion over lifetime (quadSize grows ~3.2x from crisp exhale to delicate mist)
                        float sz = brBaseSize[i] * (1.0f + ageNorm * 2.25f);
                        int col = (a << 24) | (brRgb[i] & 0x00FFFFFF);

                        emitBillboard(mat, pose, vc,
                                (float) (brX[i] - cx), (float) (brY[i] - cy), (float) (brZ[i] - cz),
                                rx * sz, ry * sz, rz * sz,
                                ux * sz, uy * sz, uz * sz, col, fullBright);
                    }
                }
        );
    }

    private static void renderSpruceGarlands(LevelRenderContext context, ClientLevel level, Vec3 camPos, float nightFactor) {
        long now = System.currentTimeMillis();
        if (now - lastGarlandScanMs > 1500L) {
            lastGarlandScanMs = now;
            scanSpruceGarlands(level, (int) Math.floor(camPos.x), (int) Math.floor(camPos.y), (int) Math.floor(camPos.z));
        }
        if (garCount == 0) return;

        final int count = garCount;
        final double cx = camPos.x, cy = camPos.y, cz = camPos.z;
        final float rx = RIGHT_VEC.x, ry = RIGHT_VEC.y, rz = RIGHT_VEC.z;
        final float ux = UP_VEC.x, uy = UP_VEC.y, uz = UP_VEC.z;
        final double time = now * 0.003;

        context.submitNodeCollector().submitCustomGeometry(
                context.poseStack(),
                RenderTypes.entityTranslucentEmissive(UiTextures.GARLAND_GLOW),
                (pose, vc) -> {
                    Matrix4f mat = pose.pose();
                    int fullBright = LightCoordsUtil.FULL_BRIGHT;
                    for (int i = 0; i < count; i++) {
                        float dx = (float) (garX[i] - cx);
                        float dy = (float) (garY[i] - cy);
                        float dz = (float) (garZ[i] - cz);
                        float twinkle = 0.65f + 0.35f * (float) Math.sin(time + i * 1.7);
                        int a = Math.min(255, Math.round(nightFactor * twinkle * 240f));
                        int col = (a << 24) | (garColor[i] & 0x00FFFFFF);
                        float half = 0.16f + twinkle * 0.05f;
                        emitBillboard(mat, pose, vc, dx, dy, dz, rx * half, ry * half, rz * half,
                                ux * half, uy * half, uz * half, col, fullBright);
                    }
                }
        );
    }

    private static void scanSpruceGarlands(ClientLevel level, int cx, int cy, int cz) {
        int count = 0;
        int r = 20;
        for (int dz = -r; dz <= r; dz += 2) {
            for (int dx = -r; dx <= r; dx += 2) {
                int bx = cx + dx;
                int bz = cz + dz;
                if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
                int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1;
                for (int dy = 0; dy >= -6; dy -= 2) {
                    int by = topY + dy;
                    if (Math.abs(by - cy) > 18) continue;
                    MUT_POS.set(bx, by, bz);
                    if (level.getBlockState(MUT_POS).is(Blocks.SPRUCE_LEAVES)) {
                        int hash = (bx * 73856093) ^ (by * 19349663) ^ (bz * 83492791);
                        if ((hash & 7) == 0) {
                            garX[count] = bx + 0.5f + ((hash >> 4) & 3) * 0.12f - 0.18f;
                            garY[count] = by + 0.55f;
                            garZ[count] = bz + 0.5f + ((hash >> 6) & 3) * 0.12f - 0.18f;
                            garColor[count] = GARLAND_PALETTE[(hash >>> 8) & 3];
                            count++;
                            if (count >= MAX_GARLANDS) {
                                garCount = count;
                                return;
                            }
                        }
                        break;
                    }
                }
            }
        }
        garCount = count;
    }

    private static void stepStarsAndFireworks(ClientLevel level, float dt) {
        if (starActive) {
            starAge += dt;
            starX += starDx * dt;
            starY += starDy * dt;
            starZ += starDz * dt;
            if (starAge >= starLife) starActive = false;
        }
        for (int i = 0; i < MAX_ROCKETS; i++) {
            if (!rkActive[i]) continue;
            rkAge[i] += dt;
            float p = Math.min(1f, rkAge[i] / rkFlight[i]);
            float ease = 1f - (1f - p) * (1f - p); // realistic decelerating climb
            rkX[i] = rkStartX[i] + (rkTargetX[i] - rkStartX[i]) * ease;
            rkY[i] = rkStartY[i] + (rkTargetY[i] - rkStartY[i]) * ease;
            rkZ[i] = rkStartZ[i] + (rkTargetZ[i] - rkStartZ[i]) * ease;

            // Emit golden climbing sparks behind rocket
            emitSpark(rkX[i] + (RNG.nextFloat() - 0.5f) * 0.18f,
                    rkY[i] - 0.2f,
                    rkZ[i] + (RNG.nextFloat() - 0.5f) * 0.18f,
                    (RNG.nextFloat() - 0.5f) * 1.4f, -2.2f - RNG.nextFloat() * 1.5f, (RNG.nextFloat() - 0.5f) * 1.4f,
                    0.34f + RNG.nextFloat() * 0.18f, 0.34f, 0xFFFFE092);

            if (p >= 1f) {
                rkActive[i] = false;
                spawnRichFireworkBurst(level, rkTargetX[i], rkTargetY[i], rkTargetZ[i],
                        rkColor1[i], rkColor2[i], rkScale[i]);
            }
        }
        for (int i = 0; i < MAX_SPARKS; i++) {
            if (spLife[i] > 0f) {
                spLife[i] -= dt;
                spX[i] += spVx[i] * dt;
                spY[i] += spVy[i] * dt;
                spZ[i] += spVz[i] * dt;
                float drag = Math.max(0f, 1f - dt * 1.35f);
                spVx[i] *= drag;
                spVy[i] = spVy[i] * drag - 4.6f * dt;
                spVz[i] *= drag;
            }
        }
    }

    private static void renderStarsAndFireworks(LevelRenderContext context, Vec3 camPos) {
        boolean anySpark = starActive;
        if (!anySpark) {
            for (int i = 0; i < MAX_ROCKETS; i++) {
                if (rkActive[i]) { anySpark = true; break; }
            }
        }
        if (!anySpark) {
            for (int i = 0; i < MAX_SPARKS; i++) {
                if (spLife[i] > 0f) { anySpark = true; break; }
            }
        }
        if (!anySpark) return;

        final double cx = camPos.x, cy = camPos.y, cz = camPos.z;
        final float rx = RIGHT_VEC.x, ry = RIGHT_VEC.y, rz = RIGHT_VEC.z;
        final float ux = UP_VEC.x, uy = UP_VEC.y, uz = UP_VEC.z;

        context.submitNodeCollector().submitCustomGeometry(
                context.poseStack(),
                RenderTypes.entityTranslucentEmissive(UiTextures.GARLAND_GLOW),
                (pose, vc) -> {
                    Matrix4f mat = pose.pose();
                    int fullBright = LightCoordsUtil.FULL_BRIGHT;

                    if (starActive) {
                        float t = starAge / Math.max(0.01f, starLife);
                        float fade = (float) Math.sin(t * Math.PI);
                        int a = Math.min(255, Math.round(fade * 255f));
                        for (int k = 0; k < 5; k++) {
                            float back = k * 0.045f;
                            float sz = (0.75f - k * 0.12f);
                            int ka = Math.max(10, a - k * 42);
                            emitBillboard(mat, pose, vc,
                                    (float) (starX - starDx * back - cx),
                                    (float) (starY - starDy * back - cy),
                                    (float) (starZ - starDz * back - cz),
                                    rx * sz, ry * sz, rz * sz,
                                    ux * sz, uy * sz, uz * sz,
                                    (ka << 24) | 0x00E6F4FF, fullBright);
                        }
                    }

                    // Rising firework rocket heads (bright golden flare)
                    for (int i = 0; i < MAX_ROCKETS; i++) {
                        if (!rkActive[i]) continue;
                        float dx = (float) (rkX[i] - cx), dy = (float) (rkY[i] - cy), dz = (float) (rkZ[i] - cz);
                        emitBillboard(mat, pose, vc, dx, dy, dz,
                                rx * 0.65f, ry * 0.65f, rz * 0.65f, ux * 0.65f, uy * 0.65f, uz * 0.65f,
                                0xFFFFD875, fullBright);
                        emitBillboard(mat, pose, vc, dx, dy, dz,
                                rx * 0.30f, ry * 0.30f, rz * 0.30f, ux * 0.30f, uy * 0.30f, uz * 0.30f,
                                0xFFFFFFFF, fullBright);
                    }

                    // Vivid burst sparks (outer colored halo + crisp white-hot core + trailing streak!)
                    for (int i = 0; i < MAX_SPARKS; i++) {
                        if (spLife[i] <= 0f) continue;
                        float norm = Math.max(0f, spLife[i] / Math.max(0.01f, spMaxLife[i]));
                        // Twinkle flicker in final 35% of lifetime
                        float twinkle = norm < 0.35f ? (0.45f + 0.55f * (float) Math.abs(Math.sin(spLife[i] * 38.0 + i))) : 1.0f;
                        int a = Math.min(255, Math.round(Math.min(1f, norm * 1.25f) * twinkle * 255f));
                        if (a < 8) continue;

                        int rgb = spColor[i] & 0x00FFFFFF;
                        int haloCol = (a << 24) | rgb;
                        float baseSz = (spSize[i] > 0f ? spSize[i] : 0.52f) * (0.45f + norm * 0.65f);
                        float dx = (float) (spX[i] - cx);
                        float dy = (float) (spY[i] - cy);
                        float dz = (float) (spZ[i] - cz);

                        emitBillboard(mat, pose, vc, dx, dy, dz,
                                rx * baseSz, ry * baseSz, rz * baseSz,
                                ux * baseSz, uy * baseSz, uz * baseSz, haloCol, fullBright);

                        // White-hot inner core so fireworks remain brilliant even against bright daytime skies!
                        float coreSz = baseSz * 0.42f;
                        int coreA = Math.min(255, Math.round(a * 0.92f));
                        emitBillboard(mat, pose, vc, dx, dy, dz,
                                rx * coreSz, ry * coreSz, rz * coreSz,
                                ux * coreSz, uy * coreSz, uz * coreSz, (coreA << 24) | 0x00FFFFFF, fullBright);

                        // Short motion-trail puff behind fast sparks
                        if (norm > 0.30f) {
                            float trSz = baseSz * 0.58f;
                            int trA = a / 2;
                            emitBillboard(mat, pose, vc,
                                    dx - spVx[i] * 0.032f, dy - spVy[i] * 0.032f, dz - spVz[i] * 0.032f,
                                    rx * trSz, ry * trSz, rz * trSz,
                                    ux * trSz, uy * trSz, uz * trSz, (trA << 24) | rgb, fullBright);
                        }
                    }
                }
        );
    }

    private static void emitBillboard(Matrix4f mat, PoseStack.Pose pose, VertexConsumer vc,
                                      float x, float y, float z,
                                      float hrx, float hry, float hrz,
                                      float hux, float huy, float huz,
                                      int color, int light) {
        vc.addVertex(mat, x - hrx - hux, y - hry - huy, z - hrz - huz).setColor(color).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(mat, x + hrx - hux, y + hry - huy, z + hrz - huz).setColor(color).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(mat, x + hrx + hux, y + hry + huy, z + hrz + huz).setColor(color).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 1f, 0f);
        vc.addVertex(mat, x - hrx + hux, y - hry + huy, z - hrz + huz).setColor(color).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 1f, 0f);
    }
}
