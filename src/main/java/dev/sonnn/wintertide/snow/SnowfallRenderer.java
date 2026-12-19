package dev.sonnn.wintertide.snow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;

/**
 * Dense, immersive two-layer 3D client-side snowfall renderer (Near immersive veil + Far depth layer)
 * using Minecraft's own vanilla snow texture (textures/environment/snow.png).
 * Uses skyLight >= 10 instead of naive heightmap-only checks so snow falls naturally under trees and
 * isolated floating blocks while staying completely out of enclosed houses and caves.
 */
public final class SnowfallRenderer {
    private static final Identifier VANILLA_SNOW_TEX = Identifier.withDefaultNamespace("textures/environment/snow.png");
    private static final int MAX_FLAKES = 11000;

    private static final float[] posX = new float[MAX_FLAKES];
    private static final float[] posY = new float[MAX_FLAKES];
    private static final float[] posZ = new float[MAX_FLAKES];
    private static final float[] speedScale = new float[MAX_FLAKES];
    private static final float[] sizeScale = new float[MAX_FLAKES];
    private static final float[] phase = new float[MAX_FLAKES];
    private static final byte[] cellCol = new byte[MAX_FLAKES];
    private static final byte[] cellRow = new byte[MAX_FLAKES];
    private static final boolean[] nearLayer = new boolean[MAX_FLAKES];
    private static final boolean[] exposedCache = new boolean[MAX_FLAKES];
    private static final int[] colorRgbCache = new int[MAX_FLAKES];
    private static final byte[] checkCountdown = new byte[MAX_FLAKES];

    private static final Random RNG = new Random(0x5A0F1A4E);
    private static final BlockPos.MutableBlockPos MUTABLE_POS = new BlockPos.MutableBlockPos();
    private static final Vector3f RIGHT_VEC = new Vector3f();
    private static final Vector3f UP_VEC = new Vector3f();

    private static boolean poolInitialized = false;
    private static double lastCamX, lastCamY, lastCamZ;
    private static long lastFrameNanos = System.nanoTime();
    private static int activeFlakeCount = 0;

    private SnowfallRenderer() {}

    public static void reset() {
        poolInitialized = false;
        activeFlakeCount = 0;
    }

    public static void collectSubmits(LevelRenderContext context) {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled || !cfg.snow.enabled) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level.dimension() != Level.OVERWORLD) return;

        CameraRenderState cam = context.levelState().cameraRenderState;
        if (cam == null || cam.pos == null || cam.orientation == null) return;

        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        Vec3 camPos = cam.pos;
        float farRadius = Math.max(10, Math.min(64, cfg.snow.renderDistance));
        float nearRadius = Math.min(14f, farRadius * 0.55f);
        float verticalSpan = Math.min(30f, Math.max(14f, farRadius * 0.72f));
        float daylight = WorldLightHelper.getDaylightFactor(level);

        // Rich, genuinely felt snowfall density across presets (Cozy ~3600, Heavy ~7800, Blizzard ~10800)
        float dynAmount = DynamicWeatherController.getAmountMult();
        float targetF = 3600f * cfg.snow.amount * cfg.snow.density * dynAmount;
        activeFlakeCount = Math.max(0, Math.min(MAX_FLAKES, Math.round(targetF)));
        if (activeFlakeCount == 0) return;

        boolean teleported = !poolInitialized
                || Math.abs(camPos.x - lastCamX) > farRadius * 1.5
                || Math.abs(camPos.y - lastCamY) > verticalSpan * 1.5
                || Math.abs(camPos.z - lastCamZ) > farRadius * 1.5;

        if (teleported) {
            initPool(level, camPos.x, camPos.y, camPos.z, nearRadius, farRadius, verticalSpan, daylight);
            poolInitialized = true;
        }
        lastCamX = camPos.x;
        lastCamY = camPos.y;
        lastCamZ = camPos.z;

        if (!mc.isPaused()) {
            simulate(level, camPos.x, camPos.y, camPos.z, nearRadius, farRadius, verticalSpan, dt, cfg, daylight);
        }

        Quaternionf orient = cam.orientation;
        RIGHT_VEC.set(1f, 0f, 0f).rotate(orient);
        UP_VEC.set(0f, 1f, 0f).rotate(orient);

        final float rx = RIGHT_VEC.x, ry = RIGHT_VEC.y, rz = RIGHT_VEC.z;
        final float ux = UP_VEC.x, uy = UP_VEC.y, uz = UP_VEC.z;
        final double cx = camPos.x, cy = camPos.y, cz = camPos.z;
        final float baseSize = 0.48f * cfg.snow.flakeSize;
        final float farFadeStartSq = (farRadius * 0.72f) * (farRadius * 0.72f);
        final float farRadiusSq = farRadius * farRadius;
        final float nearRadiusSq = nearRadius * nearRadius;
        final float nearFadeStartSq = (nearRadius * 0.72f) * (nearRadius * 0.72f);
        final int count = activeFlakeCount;

        PoseStack poseStack = context.poseStack();
        context.submitNodeCollector().submitCustomGeometry(
                poseStack,
                RenderTypes.entityTranslucentEmissive(VANILLA_SNOW_TEX),
                (pose, consumer) -> renderFlakes(pose, consumer, count, cx, cy, cz,
                        rx, ry, rz, ux, uy, uz, baseSize,
                        nearFadeStartSq, nearRadiusSq, farFadeStartSq, farRadiusSq)
        );
    }

    private static void initPool(ClientLevel level, double cx, double cy, double cz,
                                 float nearRadius, float farRadius, float verticalSpan, float daylight) {
        for (int i = 0; i < MAX_FLAKES; i++) {
            boolean isNear = (i % 10) < 4; // 40% dense near veil, 60% far depth field
            nearLayer[i] = isNear;
            float r = isNear ? nearRadius : farRadius;
            float vSpan = isNear ? Math.min(13f, verticalSpan) : verticalSpan;
            posX[i] = (float) (cx + (RNG.nextFloat() * 2f - 1f) * r);
            posY[i] = (float) (cy + (RNG.nextFloat() * 2f - 1f) * vSpan);
            posZ[i] = (float) (cz + (RNG.nextFloat() * 2f - 1f) * r);
            speedScale[i] = 0.70f + RNG.nextFloat() * 0.65f;
            sizeScale[i] = isNear ? (0.72f + RNG.nextFloat() * 0.42f) : (0.95f + RNG.nextFloat() * 0.55f);
            phase[i] = RNG.nextFloat() * 6.283185f;
            cellCol[i] = (byte) RNG.nextInt(4);
            cellRow[i] = (byte) RNG.nextInt(16);
            checkCountdown[i] = (byte) RNG.nextInt(12);
            updateExposureAndLight(level, i, daylight);
        }
    }

    private static void simulate(ClientLevel level, double cx, double cy, double cz,
                                 float nearRadius, float farRadius, float verticalSpan,
                                 float dt, WintertideConfig cfg, float daylight) {
        float fallBase = 3.1f * cfg.snow.fallSpeed * DynamicWeatherController.getSpeedMult();
        float windMag = 3.0f * cfg.snow.windStrength * DynamicWeatherController.getWindMult();
        float windX = DynamicWeatherController.getWindDirX() * windMag;
        float windZ = DynamicWeatherController.getWindDirZ() * windMag;

        float nearVSpan = Math.min(13f, verticalSpan);

        for (int i = 0; i < activeFlakeCount; i++) {
            boolean isNear = nearLayer[i];
            float r = isNear ? nearRadius : farRadius;
            float vSpan = isNear ? nearVSpan : verticalSpan;

            float minX = (float) (cx - r), maxX = (float) (cx + r);
            float minY = (float) (cy - vSpan), maxY = (float) (cy + vSpan);
            float minZ = (float) (cz - r), maxZ = (float) (cz + r);
            float spanXZ = r * 2f;
            float spanY = vSpan * 2f;

            float p = phase[i] + dt * (1.6f + speedScale[i] * 0.9f);
            phase[i] = p;

            float flutter = (float) Math.sin(p) * (0.55f + 0.45f * cfg.snow.windStrength);
            float flutterZ = (float) Math.cos(p * 0.83f) * (0.55f + 0.45f * cfg.snow.windStrength);

            float nx = posX[i] + (windX + flutter) * dt;
            float ny = posY[i] - (fallBase * speedScale[i]) * dt;
            float nz = posZ[i] + (windZ + flutterZ) * dt;

            boolean wrapped = false;
            if (nx < minX) { nx += spanXZ; wrapped = true; }
            else if (nx > maxX) { nx -= spanXZ; wrapped = true; }

            if (nz < minZ) { nz += spanXZ; wrapped = true; }
            else if (nz > maxZ) { nz -= spanXZ; wrapped = true; }

            if (ny < minY) {
                ny += spanY;
                wrapped = true;
            } else if (ny > maxY) {
                ny -= spanY;
                wrapped = true;
            }

            posX[i] = nx;
            posY[i] = ny;
            posZ[i] = nz;

            byte cd = (byte) (checkCountdown[i] - 1);
            if (wrapped || cd <= 0) {
                updateExposureAndLight(level, i, daylight);
                checkCountdown[i] = (byte) (10 + (i & 7));
            } else {
                checkCountdown[i] = cd;
            }
        }
    }

    private static void updateExposureAndLight(ClientLevel level, int i, float daylight) {
        int bx = (int) Math.floor(posX[i]);
        int by = (int) Math.floor(posY[i]);
        int bz = (int) Math.floor(posZ[i]);

        MUTABLE_POS.set(bx, by, bz);
        // Check skyLight >= 10 and non-solid air: keeps snow out of enclosed buildings/caves
        // while allowing snowflakes to drift naturally beneath trees and isolated overhangs!
        int sky = level.getBrightness(LightLayer.SKY, MUTABLE_POS);
        if (sky < 10 || !level.getBlockState(MUTABLE_POS).isAir()) {
            exposedCache[i] = false;
            return;
        }
        exposedCache[i] = true;
        colorRgbCache[i] = WorldLightHelper.computeSnowColor(level, MUTABLE_POS, daylight, 255, 0.24f) & 0x00FFFFFF;
    }

    private static void renderFlakes(PoseStack.Pose pose, VertexConsumer vc, int count,
                                     double cx, double cy, double cz,
                                     float rx, float ry, float rz,
                                     float ux, float uy, float uz,
                                     float baseSize,
                                     float nearFadeStartSq, float nearRadiusSq,
                                     float farFadeStartSq, float farRadiusSq) {
        Matrix4f mat = pose.pose();
        final int fullBright = LightCoordsUtil.FULL_BRIGHT;

        for (int i = 0; i < count; i++) {
            if (!exposedCache[i]) continue;

            float dx = (float) (posX[i] - cx);
            float dy = (float) (posY[i] - cy);
            float dz = (float) (posZ[i] - cz);

            float distSq = dx * dx + dy * dy + dz * dz;
            float rSq = nearLayer[i] ? nearRadiusSq : farRadiusSq;
            float fadeStart = nearLayer[i] ? nearFadeStartSq : farFadeStartSq;
            if (distSq > rSq || distSq < 0.70f) continue;

            float alpha = 0.96f;
            if (distSq < 2.2f) {
                alpha *= (distSq - 0.70f) / 1.50f;
            } else if (distSq > fadeStart) {
                alpha *= 1.0f - (distSq - fadeStart) / Math.max(1f, rSq - fadeStart);
            }
            int aByte = Math.min(255, Math.max(0, Math.round(alpha * 255f)));
            if (aByte < 10) continue;

            float half = baseSize * sizeScale[i];
            float hrx = rx * half, hry = ry * half, hrz = rz * half;
            float hux = ux * half, huy = uy * half, huz = uz * half;

            float u0 = cellCol[i] * 0.25f;
            float v0 = cellRow[i] * 0.0625f;
            float u1 = u0 + 0.25f;
            float v1 = v0 + 0.0625f;

            int color = (aByte << 24) | colorRgbCache[i];

            vc.addVertex(mat, dx - hrx - hux, dy - hry - huy, dz - hrz - huz)
                    .setColor(color).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(mat, dx + hrx - hux, dy + hry - huy, dz + hrz - huz)
                    .setColor(color).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(mat, dx + hrx + hux, dy + hry + huy, dz + hrz + huz)
                    .setColor(color).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
            vc.addVertex(mat, dx - hrx + hux, dy - hry + huy, dz - hrz + huz)
                    .setColor(color).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
        }
    }
}
