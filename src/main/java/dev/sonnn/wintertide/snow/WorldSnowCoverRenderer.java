package dev.sonnn.wintertide.snow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-world, ZERO-RADIUS client-side snow cover rendered with GENUINE VANILLA `minecraft:snow`
 * BakedModel quads (`SnowLayerBlock.LAYERS` = 1..4) via `RenderTypes.solidMovingBlock()`:
 * - Zero real block modifications on server; strictly client-side visual overlay across all loaded chunks.
 * - Full resource-pack support: pulls exact BakedQuads & atlas UVs from `ModelManager.getBlockStateModelSet()`.
 * - Authentic stepped vanilla snowdrift heights:
 *   * Open ground: 1-2 layers (0.125 - 0.25 blocks)
 *   * Adjacent to solid walls/fences/logs/cliffs: 2-4 layers (0.25 - 0.5 blocks)
 * - Proper neighbor face culling (zero internal faces, zero Z-fighting) & real Minecraft lightmap coordinates.
 * - Preserves shoreline frosted water ice shelves & seamless Voxy LOD shader snow to the horizon.
 */
public final class WorldSnowCoverRenderer {
    private static final Identifier VANILLA_FROSTED_ICE = Identifier.withDefaultNamespace("textures/block/frosted_ice_0.png");

    private static final Direction[] HORIZONTAL_DIRS = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private static final Long2ObjectOpenHashMap<ChunkSnowMesh> CHUNK_CACHE = new Long2ObjectOpenHashMap<>(1024);
    private static final LongOpenHashSet DIRTY_CHUNKS = new LongOpenHashSet(512);
    private static final LongArrayList SORTED_DIRTY_BATCH = new LongArrayList(256);

    private static final List<ChunkSnowMesh> VISIBLE_SNOW = new ArrayList<>(512);
    private static final List<ChunkSnowMesh> VISIBLE_ICE = new ArrayList<>(256);

    // Cached vanilla snow BakedModel quads per layer count (1..4) — invalidated on resource pack reload!
    private static BlockStateModelSet cachedModelSet = null;
    private static final SnowLayerModel[] LAYER_MODELS = new SnowLayerModel[5]; // index 1..4

    private static final BlockPos.MutableBlockPos SCAN_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos ABOVE_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos CHECK_POS = new BlockPos.MutableBlockPos();

    private static boolean lastTintFoliage = true;
    private static boolean lastRelief = true;
    private static boolean lastShoreIce = true;
    private static int discoveryTickCounter = 0;
    private static ClientLevel trackedLevel = null;

    // Reusable per-chunk build buffers (render-thread only -> zero GC churn)
    private static final int[] GRID_Y = new int[256];
    private static final byte[] GRID_LAYERS = new byte[256];
    private static final FloatList BUILD_SNOW_FLOATS = new FloatList(4096);
    private static final IntList BUILD_SNOW_INTS = new IntList(512);
    private static final FloatList BUILD_ICE_FLOATS = new FloatList(512);
    private static final IntList BUILD_ICE_INTS = new IntList(256);

    // Scratch list for secondary layers (e.g., ground under tree canopy or under floating block)
    private static final IntList EXTRA_POS_AND_LAYER = new IntList(256); // packed: x, y, z, layers

    private static final int[] ICE_LIGHT_RGB_LUT = new int[256];

    private WorldSnowCoverRenderer() {}

    public static void invalidate() {
        CHUNK_CACHE.clear();
        DIRTY_CHUNKS.clear();
        discoveryTickCounter = 0;
    }

    public static void markChunkAndNeighborsDirty(int cx, int cz) {
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                DIRTY_CHUNKS.add(ChunkPos.pack(cx + dx, cz + dz));
            }
        }
    }

    public static void onChunkUnloaded(int cx, int cz) {
        long key = ChunkPos.pack(cx, cz);
        CHUNK_CACHE.remove(key);
        DIRTY_CHUNKS.remove(key);
    }

    public static void onSnowCoverSettingChanged() {
        invalidate();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null && mc.levelRenderer != null) {
            mc.execute(() -> {
                if (mc.level != null && mc.levelRenderer != null) {
                    mc.levelRenderer.invalidateCompiledGeometry(
                            mc.level, mc.options, mc.gameRenderer.mainCamera(), mc.getBlockColors()
                    );
                }
            });
        }
    }

    /**
     * Exact discrete vanilla snow layer count (1..4) for a sky-exposed surface block with air above at (bx, airY, bz).
     * Shared 1:1 between the chunk mesher, neighbor face culling, and footprint Y placement!
     */
    public static int computeVanillaSnowLayers(ClientLevel level, int bx, int airY, int bz, boolean isLeaves, boolean useRelief) {
        if (!useRelief || isLeaves) {
            return 1;
        }
        // Smooth deterministic 2D noise mapped to discrete vanilla layers:
        // Open ground: 1..2 layers (0.125..0.25 blocks)
        float n = smoothNoise2D(bx * 0.14f + 7.1f, bz * 0.14f - 13.3f) * 0.72f
                + smoothNoise2D(bx * 0.37f - 19.4f, bz * 0.37f + 27.9f) * 0.28f;
        int layers = (n > 0.56f) ? 2 : 1;

        // Near solid vertical walls/fences/logs/cliffs: build stepped 2..4 layer snowdrifts (0.25..0.5 blocks)
        int wallNeighbors = 0;
        for (Direction d : HORIZONTAL_DIRS) {
            if (isDriftWallObstacle(level, bx + d.getStepX(), airY, bz + d.getStepZ())) {
                wallNeighbors++;
            }
        }
        if (wallNeighbors > 0) {
            float driftVar = smoothNoise2D(bx * 0.21f + 33.7f, bz * 0.21f - 41.2f);
            if (wallNeighbors >= 3) {
                layers = driftVar > 0.32f ? 4 : 3;
            } else if (wallNeighbors == 2) {
                layers = driftVar > 0.52f ? 4 : (driftVar > 0.18f ? 3 : 2);
            } else {
                layers = driftVar > 0.62f ? 3 : 2;
            }
        }
        return Math.max(1, Math.min(4, layers));
    }

    /**
     * Exact discrete height in blocks above airY (layers * 0.125f) for footprints and collisions.
     */
    public static float sampleSnowHeightAt(ClientLevel level, int bx, int airY, int bz, boolean isLeaves) {
        WintertideConfig cfg = ConfigManager.get();
        int layers = computeVanillaSnowLayers(level, bx, airY, bz, isLeaves, cfg.snow.snowCoverRelief);
        return layers * 0.125f;
    }

    public static void collectSubmits(LevelRenderContext context) {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled || !cfg.snow.worldSnowCover) {
            if (!CHUNK_CACHE.isEmpty()) {
                invalidate();
            }
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level.dimension() != Level.OVERWORLD) return;

        if (!ensureVanillaSnowModels(mc)) return;

        if (trackedLevel != level) {
            trackedLevel = level;
            invalidate();
        }

        if (cfg.snow.snowCoverTintFoliage != lastTintFoliage
                || cfg.snow.snowCoverRelief != lastRelief
                || cfg.snow.snowCoverShoreIce != lastShoreIce) {
            lastTintFoliage = cfg.snow.snowCoverTintFoliage;
            lastRelief = cfg.snow.snowCoverRelief;
            lastShoreIce = cfg.snow.snowCoverShoreIce;
            invalidate();
        }

        CameraRenderState camState = context.levelState().cameraRenderState;
        if (camState == null || camState.pos == null) return;

        Vec3 camPos = camState.pos;
        int camChunkX = ((int) Math.floor(camPos.x)) >> 4;
        int camChunkZ = ((int) Math.floor(camPos.z)) >> 4;

        // Discover ALL loaded chunks across the entire render distance (zero radius limit!)
        if (CHUNK_CACHE.isEmpty() || (++discoveryTickCounter >= 25)) {
            discoveryTickCounter = 0;
            discoverLoadedChunks(mc, level, camChunkX, camChunkZ);
        }

        if (!DIRTY_CHUNKS.isEmpty()) {
            processDirtyChunks(level, camChunkX, camChunkZ, cfg.snow, CHUNK_CACHE.isEmpty());
        }

        if (CHUNK_CACHE.isEmpty()) return;

        Frustum frustum = mc.gameRenderer.mainCamera().getCullFrustum();
        VISIBLE_SNOW.clear();
        VISIBLE_ICE.clear();

        var cacheIter = CHUNK_CACHE.long2ObjectEntrySet().fastIterator();
        while (cacheIter.hasNext()) {
            Long2ObjectMap.Entry<ChunkSnowMesh> entry = cacheIter.next();
            ChunkSnowMesh mesh = entry.getValue();
            if (!level.hasChunk(mesh.chunkX, mesh.chunkZ)) {
                cacheIter.remove();
                continue;
            }
            if (mesh.isEmpty()) continue;
            if (frustum != null && !frustum.isVisible(mesh.bounds)) {
                continue;
            }
            if (mesh.snowQuadCount > 0) VISIBLE_SNOW.add(mesh);
            if (cfg.snow.snowCoverShoreIce && mesh.iceQuadCount > 0) VISIBLE_ICE.add(mesh);
        }

        final double cx = camPos.x, cy = camPos.y, cz = camPos.z;

        if (!VISIBLE_SNOW.isEmpty()) {
            final List<ChunkSnowMesh> snowCopy = new ArrayList<>(VISIBLE_SNOW);
            context.submitNodeCollector().submitCustomGeometry(
                    context.poseStack(),
                    RenderTypes.solidMovingBlock(),
                    (pose, consumer) -> renderVanillaSnowMeshes(pose, consumer, snowCopy, cx, cy, cz)
            );
        }

        if (!VISIBLE_ICE.isEmpty()) {
            updateIceLightLut(level);
            final List<ChunkSnowMesh> iceCopy = new ArrayList<>(VISIBLE_ICE);
            context.submitNodeCollector().submitCustomGeometry(
                    context.poseStack(),
                    RenderTypes.entityTranslucentEmissive(VANILLA_FROSTED_ICE),
                    (pose, consumer) -> renderIceMeshes(pose, consumer, iceCopy, cx, cy, cz)
            );
        }
    }

    /**
     * Extracts exact BakedQuads & resource-pack atlas UVs for vanilla `Blocks.SNOW` layers 1..4.
     * Automatically refreshes on F3+T / resource pack changes!
     */
    private static boolean ensureVanillaSnowModels(Minecraft mc) {
        if (mc.getModelManager() == null) return false;
        BlockStateModelSet set = mc.getModelManager().getBlockStateModelSet();
        if (set == null) return false;
        if (set == cachedModelSet && LAYER_MODELS[1] != null) {
            return true;
        }
        cachedModelSet = set;
        invalidate(); // rebuild cached chunk UVs with new resource pack atlas!

        List<BlockStateModelPart> parts = new ArrayList<>(4);
        RandomSource rng = RandomSource.create(42L);
        for (int layers = 1; layers <= 4; layers++) {
            BlockState snowState = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
            BlockStateModel model = set.get(snowState);
            if (model == null) return false;

            parts.clear();
            model.collectParts(rng, parts);

            List<BakedQuad> up = new ArrayList<>(2);
            List<BakedQuad> north = new ArrayList<>(2);
            List<BakedQuad> south = new ArrayList<>(2);
            List<BakedQuad> west = new ArrayList<>(2);
            List<BakedQuad> east = new ArrayList<>(2);

            for (BlockStateModelPart part : parts) {
                if (part == null) continue;
                collectDirQuads(part.getQuads(Direction.UP), Direction.UP, up);
                collectDirQuads(part.getQuads(Direction.NORTH), Direction.NORTH, north);
                collectDirQuads(part.getQuads(Direction.SOUTH), Direction.SOUTH, south);
                collectDirQuads(part.getQuads(Direction.WEST), Direction.WEST, west);
                collectDirQuads(part.getQuads(Direction.EAST), Direction.EAST, east);
                // Also inspect unculled quads bucketed by facing direction
                List<BakedQuad> unculled = part.getQuads(null);
                if (unculled != null) {
                    for (BakedQuad q : unculled) {
                        if (q == null || q.direction() == null) continue;
                        switch (q.direction()) {
                            case UP -> up.add(q);
                            case NORTH -> north.add(q);
                            case SOUTH -> south.add(q);
                            case WEST -> west.add(q);
                            case EAST -> east.add(q);
                            default -> {}
                        }
                    }
                }
            }
            LAYER_MODELS[layers] = new SnowLayerModel(
                    packQuads(up), packQuads(north), packQuads(south), packQuads(west), packQuads(east)
            );
        }
        return LAYER_MODELS[1] != null;
    }

    private static void collectDirQuads(List<BakedQuad> src, Direction fallback, List<BakedQuad> out) {
        if (src == null) return;
        for (BakedQuad q : src) {
            if (q != null) out.add(q);
        }
    }

    private static float[] packQuads(List<BakedQuad> quads) {
        // 20 floats per quad: 4 vertices * (px, py, pz, u, v)
        float[] arr = new float[quads.size() * 20];
        int p = 0;
        for (BakedQuad q : quads) {
            for (int v = 0; v < 4; v++) {
                Vector3fc pos = q.position(v);
                long uv = q.packedUV(v);
                arr[p++] = pos.x();
                arr[p++] = pos.y();
                arr[p++] = pos.z();
                arr[p++] = UVPair.unpackU(uv);
                arr[p++] = UVPair.unpackV(uv);
            }
        }
        return arr;
    }

    private static void discoverLoadedChunks(Minecraft mc, ClientLevel level, int camChunkX, int camChunkZ) {
        int viewDist = 16;
        if (mc.options != null) {
            try {
                viewDist = Math.max(12, mc.options.getEffectiveRenderDistance());
            } catch (Throwable ignored) {
                viewDist = 24;
            }
        }
        int scanR = Math.min(72, viewDist + 8);
        for (int dz = -scanR; dz <= scanR; dz++) {
            for (int dx = -scanR; dx <= scanR; dx++) {
                int cx = camChunkX + dx;
                int cz = camChunkZ + dz;
                if (!level.hasChunk(cx, cz)) continue;
                long key = ChunkPos.pack(cx, cz);
                if (!CHUNK_CACHE.containsKey(key)) {
                    DIRTY_CHUNKS.add(key);
                }
            }
        }
    }

    private static void processDirtyChunks(ClientLevel level, int camChunkX, int camChunkZ,
                                           WintertideConfig.SnowSettings snowCfg, boolean initialBurst) {
        SORTED_DIRTY_BATCH.clear();
        var iter = DIRTY_CHUNKS.iterator();
        while (iter.hasNext()) {
            long key = iter.nextLong();
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            if (!level.hasChunk(cx, cz)) {
                iter.remove();
                CHUNK_CACHE.remove(key);
                continue;
            }
            SORTED_DIRTY_BATCH.add(key);
        }

        if (SORTED_DIRTY_BATCH.isEmpty()) return;

        SORTED_DIRTY_BATCH.sort((k1, k2) -> {
            int dx1 = ChunkPos.getX(k1) - camChunkX, dz1 = ChunkPos.getZ(k1) - camChunkZ;
            int dx2 = ChunkPos.getX(k2) - camChunkX, dz2 = ChunkPos.getZ(k2) - camChunkZ;
            return Integer.compare(dx1 * dx1 + dz1 * dz1, dx2 * dx2 + dz2 * dz2);
        });

        int maxChunksThisFrame = initialBurst ? 48 : 16;
        long maxNanos = initialBurst ? 5_500_000L : 1_800_000L;
        long startNanos = System.nanoTime();

        int built = 0;
        for (int i = 0; i < SORTED_DIRTY_BATCH.size(); i++) {
            long key = SORTED_DIRTY_BATCH.getLong(i);
            int cx = ChunkPos.getX(key);
            int cz = ChunkPos.getZ(key);
            DIRTY_CHUNKS.remove(key);

            if (!level.hasChunk(cx, cz)) continue;
            ChunkSnowMesh mesh = bakeChunkMesh(level, cx, cz, snowCfg);
            CHUNK_CACHE.put(key, mesh);
            built++;

            if (built >= maxChunksThisFrame || (built >= 4 && (System.nanoTime() - startNanos) > maxNanos)) {
                break;
            }
        }
    }

    /**
     * Bakes a 16x16 chunk of genuine vanilla `Blocks.SNOW` BakedQuads with neighbor face culling,
     * authentic directional shading, real lightmap UV2, and optional shoreline frost ice.
     */
    private static ChunkSnowMesh bakeChunkMesh(ClientLevel level, int chunkX, int chunkZ,
                                               WintertideConfig.SnowSettings snowCfg) {
        BUILD_SNOW_FLOATS.clear();
        BUILD_SNOW_INTS.clear();
        BUILD_ICE_FLOATS.clear();
        BUILD_ICE_INTS.clear();
        EXTRA_POS_AND_LAYER.clear();

        for (int i = 0; i < 256; i++) {
            GRID_Y[i] = Integer.MIN_VALUE;
            GRID_LAYERS[i] = 0;
        }

        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        int minBuildY = level.getMinY();
        int minSnowY = Integer.MAX_VALUE;
        int maxSnowY = Integer.MIN_VALUE;

        boolean coverLeaves = snowCfg.snowCoverTintFoliage;
        boolean useRelief = snowCfg.snowCoverRelief;
        boolean useShoreIce = snowCfg.snowCoverShoreIce;

        // Pass 1: Scan all 16x16 columns & record primary + secondary snow layers
        for (int lz = 0; lz < 16; lz++) {
            int bz = baseZ + lz;
            for (int lx = 0; lx < 16; lx++) {
                int bx = baseX + lx;
                int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) - 1;
                if (topY < minBuildY) continue;

                int layersAdded = 0;
                int maxScanDepth = Math.max(minBuildY, topY - 28);
                int y = topY;

                while (y >= maxScanDepth && layersAdded < 3) {
                    SCAN_POS.set(bx, y, bz);
                    BlockState state = level.getBlockState(SCAN_POS);

                    if (state.isAir()) {
                        y--;
                        continue;
                    }

                    FluidState fluid = state.getFluidState();
                    if (!fluid.isEmpty()) {
                        if (useShoreIce && layersAdded == 0 && fluid.is(FluidTags.WATER)) {
                            ABOVE_POS.set(bx, y + 1, bz);
                            if (level.getBlockState(ABOVE_POS).isAir()
                                    && level.getBrightness(LightLayer.SKY, ABOVE_POS) >= 11) {
                                float fh = fluid.getHeight(level, SCAN_POS);
                                if (fh >= 0.72f) {
                                    float s00 = computeCornerShoreIce(level, bx, y, bz);
                                    float s01 = computeCornerShoreIce(level, bx, y, bz + 1);
                                    float s11 = computeCornerShoreIce(level, bx + 1, y, bz + 1);
                                    float s10 = computeCornerShoreIce(level, bx + 1, y, bz);
                                    if (Math.max(Math.max(s00, s01), Math.max(s11, s10)) > 0.05f) {
                                        int sky = level.getBrightness(LightLayer.SKY, ABOVE_POS);
                                        int blk = level.getBrightness(LightLayer.BLOCK, ABOVE_POS);
                                        emitIceQuad(bx, y + fh + 0.010f, bz, s00, s01, s11, s10,
                                                ((sky & 15) << 4) | (blk & 15));
                                        if (y < minSnowY) minSnowY = y;
                                        if (y + 1 > maxSnowY) maxSnowY = y + 1;
                                    }
                                }
                            }
                        }
                        break;
                    }

                    ABOVE_POS.set(bx, y + 1, bz);
                    BlockState above = level.getBlockState(ABOVE_POS);
                    int skyAbove = level.getBrightness(LightLayer.SKY, ABOVE_POS);
                    if (skyAbove < 11) {
                        // Enclosed indoor area or cave -> keep dry!
                        break;
                    }

                    boolean isLeaves = state.getBlock() instanceof LeavesBlock;
                    boolean alreadySnowOrIce = state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK)
                            || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.ICE)
                            || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
                            || state.is(Blocks.FROSTED_ICE);

                    if (!alreadySnowOrIce && !above.is(Blocks.SNOW) && above.isAir()) {
                        boolean valid = (isLeaves && coverLeaves)
                                || (!isLeaves && Block.isFaceFull(state.getCollisionShape(level, SCAN_POS), Direction.UP));

                        if (valid) {
                            int airY = y + 1;
                            int layers = computeVanillaSnowLayers(level, bx, airY, bz, isLeaves, useRelief);

                            int gridIdx = (lz << 4) | lx;
                            if (GRID_Y[gridIdx] == Integer.MIN_VALUE) {
                                GRID_Y[gridIdx] = airY;
                                GRID_LAYERS[gridIdx] = (byte) layers;
                            } else {
                                EXTRA_POS_AND_LAYER.add4(bx, airY, bz, layers);
                            }

                            if (airY < minSnowY) minSnowY = airY;
                            if (airY + 1 > maxSnowY) maxSnowY = airY + 1;
                            layersAdded++;
                        }
                    }

                    if (!isLeaves) {
                        SCAN_POS.set(bx, y - 1, bz);
                        BlockState below = level.getBlockState(SCAN_POS);
                        if (!below.isAir() && !(below.getBlock() instanceof LeavesBlock)
                                && Block.isFaceFull(below.getCollisionShape(level, SCAN_POS), Direction.UP)) {
                            break;
                        }
                        y -= 2;
                    } else {
                        y--;
                    }
                }
            }
        }

        // Pass 2: Emit culled vanilla snow BakedQuads for primary chunk grid
        for (int lz = 0; lz < 16; lz++) {
            int bz = baseZ + lz;
            for (int lx = 0; lx < 16; lx++) {
                int idx = (lz << 4) | lx;
                int airY = GRID_Y[idx];
                if (airY == Integer.MIN_VALUE) continue;
                int layers = GRID_LAYERS[idx] & 0xFF;
                emitSnowBlockQuads(level, baseX + lx, airY, bz, lx, lz, layers, coverLeaves, useRelief);
            }
        }

        // Pass 3: Emit secondary layers (under tree canopies / floating overhangs)
        for (int i = 0; i < EXTRA_POS_AND_LAYER.size(); i += 4) {
            int bx = EXTRA_POS_AND_LAYER.get(i);
            int airY = EXTRA_POS_AND_LAYER.get(i + 1);
            int bz = EXTRA_POS_AND_LAYER.get(i + 2);
            int layers = EXTRA_POS_AND_LAYER.get(i + 3);
            emitSnowBlockQuads(level, bx, airY, bz, bx - baseX, bz - baseZ, layers, coverLeaves, useRelief);
        }

        if (minSnowY == Integer.MAX_VALUE) {
            minSnowY = minBuildY;
            maxSnowY = minBuildY + 1;
        }

        AABB bounds = new AABB(
                baseX - 0.5, minSnowY - 0.5, baseZ - 0.5,
                baseX + 16.5, maxSnowY + 0.5, baseZ + 16.5
        );

        return new ChunkSnowMesh(
                chunkX, chunkZ, bounds,
                BUILD_SNOW_FLOATS.toArray(), BUILD_SNOW_INTS.toArray(), BUILD_SNOW_INTS.size() / 2,
                BUILD_ICE_FLOATS.toArray(), BUILD_ICE_INTS.toArray(), BUILD_ICE_INTS.size() / 2
        );
    }

    private static void emitSnowBlockQuads(ClientLevel level, int bx, int airY, int bz, int lx, int lz,
                                           int layers, boolean coverLeaves, boolean useRelief) {
        SnowLayerModel model = LAYER_MODELS[Math.max(1, Math.min(4, layers))];
        if (model == null) return;

        // Top face: UP directional shade = 1.0 (0xFFFFFFFF), real Minecraft lightmap at airY
        ABOVE_POS.set(bx, airY, bz);
        int topLight = packBlockLight(level, ABOVE_POS);
        emitModelQuads(model.up, bx, airY, bz, 0xFFFFFFFF, topLight);

        // Horizontal side faces with strict neighbor face culling & vanilla directional shading!
        // NORTH/SOUTH = 0.8 (204), EAST/WEST = 0.6 (153)
        emitCulledSide(level, model.north, bx, airY, bz, lx, lz, Direction.NORTH, layers, 0xFFCCCCCC, coverLeaves, useRelief);
        emitCulledSide(level, model.south, bx, airY, bz, lx, lz, Direction.SOUTH, layers, 0xFFCCCCCC, coverLeaves, useRelief);
        emitCulledSide(level, model.west, bx, airY, bz, lx, lz, Direction.WEST, layers, 0xFF999999, coverLeaves, useRelief);
        emitCulledSide(level, model.east, bx, airY, bz, lx, lz, Direction.EAST, layers, 0xFF999999, coverLeaves, useRelief);
    }

    private static void emitCulledSide(ClientLevel level, float[] faceQuads,
                                       int bx, int airY, int bz, int lx, int lz,
                                       Direction dir, int selfLayers, int shadeColor,
                                       boolean coverLeaves, boolean useRelief) {
        if (faceQuads.length == 0) return;

        int nx = bx + dir.getStepX();
        int nz = bz + dir.getStepZ();
        if (!level.hasChunk(nx >> 4, nz >> 4)) return;

        CHECK_POS.set(nx, airY, nz);
        BlockState neighbor = level.getBlockState(CHECK_POS);

        // Cull if neighbor has a real full opaque block hiding our side face
        if (neighbor.isSolidRender() || Block.isFaceFull(neighbor.getCollisionShape(level, CHECK_POS), dir.getOpposite())) {
            return;
        }
        // Cull if neighbor has real vanilla Blocks.SNOW at >= our layer height
        if (neighbor.is(Blocks.SNOW) && neighbor.hasProperty(SnowLayerBlock.LAYERS)) {
            if (neighbor.getValue(SnowLayerBlock.LAYERS) >= selfLayers) {
                return;
            }
        } else if (neighbor.isAir()) {
            // Cull if neighbor has fake client snow at same airY with >= our layer height!
            int nlx = lx + dir.getStepX();
            int nlz = lz + dir.getStepZ();
            int neighborLayers = 0;
            if (nlx >= 0 && nlx < 16 && nlz >= 0 && nlz < 16) {
                int nIdx = (nlz << 4) | nlx;
                if (GRID_Y[nIdx] == airY) {
                    neighborLayers = GRID_LAYERS[nIdx] & 0xFF;
                }
            } else {
                // Cross-chunk neighbor: compute deterministically (guaranteed seamless chunk borders!)
                CHECK_POS.set(nx, airY - 1, nz);
                BlockState belowN = level.getBlockState(CHECK_POS);
                boolean isLeavesN = belowN.getBlock() instanceof LeavesBlock;
                boolean alreadyN = belowN.is(Blocks.SNOW) || belowN.is(Blocks.SNOW_BLOCK)
                        || belowN.is(Blocks.POWDER_SNOW) || belowN.is(Blocks.ICE)
                        || belowN.is(Blocks.PACKED_ICE) || belowN.is(Blocks.BLUE_ICE)
                        || belowN.is(Blocks.FROSTED_ICE);
                if (!alreadyN && belowN.getFluidState().isEmpty()
                        && ((isLeavesN && coverLeaves) || (!isLeavesN && Block.isFaceFull(belowN.getCollisionShape(level, CHECK_POS), Direction.UP)))) {
                    CHECK_POS.set(nx, airY, nz);
                    if (level.getBrightness(LightLayer.SKY, CHECK_POS) >= 11) {
                        neighborLayers = computeVanillaSnowLayers(level, nx, airY, nz, isLeavesN, useRelief);
                    }
                }
            }
            if (neighborLayers >= selfLayers) {
                return;
            }
        }

        CHECK_POS.set(nx, airY, nz);
        int sideLight = packBlockLight(level, CHECK_POS);
        emitModelQuads(faceQuads, bx, airY, bz, shadeColor, sideLight);
    }

    private static void emitModelQuads(float[] modelQuads, int bx, int by, int bz, int argbColor, int packedLight) {
        // 20 floats per quad: 4 vertices * (px, py, pz, u, v)
        for (int i = 0; i < modelQuads.length; i += 20) {
            BUILD_SNOW_FLOATS.add20(
                    bx + modelQuads[i],      by + modelQuads[i + 1],  bz + modelQuads[i + 2],  modelQuads[i + 3],  modelQuads[i + 4],
                    bx + modelQuads[i + 5],  by + modelQuads[i + 6],  bz + modelQuads[i + 7],  modelQuads[i + 8],  modelQuads[i + 9],
                    bx + modelQuads[i + 10], by + modelQuads[i + 11], bz + modelQuads[i + 12], modelQuads[i + 13], modelQuads[i + 14],
                    bx + modelQuads[i + 15], by + modelQuads[i + 16], bz + modelQuads[i + 17], modelQuads[i + 18], modelQuads[i + 19]
            );
            BUILD_SNOW_INTS.add(argbColor);
            BUILD_SNOW_INTS.add(packedLight);
        }
    }

    private static int packBlockLight(ClientLevel level, BlockPos pos) {
        int block = level.getBrightness(LightLayer.BLOCK, pos);
        int sky = level.getBrightness(LightLayer.SKY, pos);
        return LightCoordsUtil.pack(block, sky);
    }

    private static boolean isDriftWallObstacle(ClientLevel level, int bx, int by, int bz) {
        if (!level.hasChunk(bx >> 4, bz >> 4)) return false;
        CHECK_POS.set(bx, by, bz);
        BlockState st = level.getBlockState(CHECK_POS);
        if (st.isAir() || !st.getFluidState().isEmpty() || st.is(Blocks.SNOW) || st.canBeReplaced()) {
            return false;
        }
        if (st.getBlock() instanceof LeavesBlock) {
            return false;
        }
        VoxelShape shape = st.getCollisionShape(level, CHECK_POS);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) >= 0.5;
    }

    private static float computeCornerShoreIce(ClientLevel level, int vx, int waterY, int vz) {
        boolean directShore = isShoreBlock(level, vx - 1, waterY, vz - 1)
                || isShoreBlock(level, vx, waterY, vz - 1)
                || isShoreBlock(level, vx - 1, waterY, vz)
                || isShoreBlock(level, vx, waterY, vz);

        float iceNoise = smoothNoise2D(vx * 0.33f - 11.7f, vz * 0.33f + 17.3f);
        if (directShore) {
            return 0.72f + 0.26f * iceNoise;
        }
        if (iceNoise > 0.30f) {
            boolean nearShore = false;
            outer:
            for (int dz = -2; dz <= 1; dz++) {
                for (int dx = -2; dx <= 1; dx++) {
                    if (dx >= -1 && dx <= 0 && dz >= -1 && dz <= 0) continue;
                    if (isShoreBlock(level, vx + dx, waterY, vz + dz)) {
                        nearShore = true;
                        break outer;
                    }
                }
            }
            if (nearShore) {
                return Math.min(0.68f, (iceNoise - 0.30f) * 0.95f);
            }
        }
        return 0.0f;
    }

    private static boolean isShoreBlock(ClientLevel level, int bx, int by, int bz) {
        if (!level.hasChunk(bx >> 4, bz >> 4)) return false;
        CHECK_POS.set(bx, by, bz);
        BlockState st = level.getBlockState(CHECK_POS);
        if (st.isAir() || st.getFluidState().is(FluidTags.WATER)) return false;
        return st.is(Blocks.ICE) || st.is(Blocks.PACKED_ICE) || st.is(Blocks.BLUE_ICE)
                || st.is(Blocks.FROSTED_ICE) || !st.getCollisionShape(level, CHECK_POS).isEmpty();
    }

    private static void emitIceQuad(float x0, float y, float z0,
                                    float s00, float s01, float s11, float s10, int lightIdx) {
        int a00 = Math.min(212, Math.max(0, Math.round(s00 * 218f)));
        int a01 = Math.min(212, Math.max(0, Math.round(s01 * 218f)));
        int a11 = Math.min(212, Math.max(0, Math.round(s11 * 218f)));
        int a10 = Math.min(212, Math.max(0, Math.round(s10 * 218f)));
        BUILD_ICE_FLOATS.add3(x0, y, z0);
        BUILD_ICE_INTS.add((a00 << 24) | (a01 << 16) | (a11 << 8) | a10);
        BUILD_ICE_INTS.add(lightIdx & 0xFF);
    }

    /**
     * Renders pre-baked vanilla `Blocks.SNOW` BakedQuads directly into `RenderTypes.solidMovingBlock()`
     * (`DefaultVertexFormat.BLOCK`: Position, Color, UV0, UV2).
     */
    private static void renderVanillaSnowMeshes(PoseStack.Pose pose, VertexConsumer vc,
                                                List<ChunkSnowMesh> meshes,
                                                double cx, double cy, double cz) {
        Matrix4f mat = pose.pose();
        final float fcx = (float) cx, fcy = (float) cy, fcz = (float) cz;

        for (int m = 0; m < meshes.size(); m++) {
            ChunkSnowMesh mesh = meshes.get(m);
            float[] f = mesh.snowFloats;
            int[] meta = mesh.snowMeta;
            int count = mesh.snowQuadCount;
            for (int i = 0, fi = 0, mi = 0; i < count; i++, fi += 20, mi += 2) {
                int color = meta[mi];
                int light = meta[mi + 1];

                float x0 = f[fi] - fcx, y0 = f[fi + 1] - fcy, z0 = f[fi + 2] - fcz;
                float x1 = f[fi + 5] - fcx, y1 = f[fi + 6] - fcy, z1 = f[fi + 7] - fcz;
                float x2 = f[fi + 10] - fcx, y2 = f[fi + 11] - fcy, z2 = f[fi + 12] - fcz;
                float x3 = f[fi + 15] - fcx, y3 = f[fi + 16] - fcy, z3 = f[fi + 17] - fcz;

                // Compute outward face normal so Iris extended TERRAIN format receives valid Normal
                // (prevents Missing elements in vertex crash when shaders are enabled and improves PBR/lighting).
                float ex1 = x1 - x0, ey1 = y1 - y0, ez1 = z1 - z0;
                float ex2 = x2 - x0, ey2 = y2 - y0, ez2 = z2 - z0;
                float nx = ey1 * ez2 - ez1 * ey2;
                float ny = ez1 * ex2 - ex1 * ez2;
                float nz = ex1 * ey2 - ey1 * ex2;
                float nLenSq = nx * nx + ny * ny + nz * nz;
                if (nLenSq > 1.0e-8f) {
                    float inv = 1.0f / (float) Math.sqrt(nLenSq);
                    nx *= inv;
                    ny *= inv;
                    nz *= inv;
                } else {
                    nx = 0f;
                    ny = 1f;
                    nz = 0f;
                }

                vc.addVertex(mat, x0, y0, z0)
                        .setColor(color).setUv(f[fi + 3], f[fi + 4]).setLight(light).setNormal(pose, nx, ny, nz);
                vc.addVertex(mat, x1, y1, z1)
                        .setColor(color).setUv(f[fi + 8], f[fi + 9]).setLight(light).setNormal(pose, nx, ny, nz);
                vc.addVertex(mat, x2, y2, z2)
                        .setColor(color).setUv(f[fi + 13], f[fi + 14]).setLight(light).setNormal(pose, nx, ny, nz);
                vc.addVertex(mat, x3, y3, z3)
                        .setColor(color).setUv(f[fi + 18], f[fi + 19]).setLight(light).setNormal(pose, nx, ny, nz);
            }
        }
    }

    private static void updateIceLightLut(ClientLevel level) {
        float daylight = WorldLightHelper.getDaylightFactor(level);
        float nightBoost = 0.08f;
        for (int sky = 0; sky < 16; sky++) {
            float skyNorm = sky / 15.0f;
            float dayR = skyNorm * (0.28f + nightBoost + (0.72f - nightBoost) * daylight);
            float dayG = skyNorm * (0.33f + nightBoost + (0.67f - nightBoost) * daylight);
            float dayB = skyNorm * (0.44f + nightBoost + (0.56f - nightBoost) * daylight);
            for (int blk = 0; blk < 16; blk++) {
                float blkNorm = blk / 15.0f;
                float r = Math.min(1.0f, Math.max(dayR, blkNorm * 1.00f));
                float g = Math.min(1.0f, Math.max(dayG, blkNorm * 0.93f));
                float b = Math.min(1.0f, Math.max(dayB, blkNorm * 0.80f));
                int ri = Math.min(255, Math.max(0, Math.round(r * 255f)));
                int gi = Math.min(255, Math.max(0, Math.round(g * 255f)));
                int bi = Math.min(255, Math.max(0, Math.round(b * 255f)));
                ICE_LIGHT_RGB_LUT[(sky << 4) | blk] = (ri << 16) | (gi << 8) | bi;
            }
        }
    }

    private static void renderIceMeshes(PoseStack.Pose pose, VertexConsumer vc,
                                        List<ChunkSnowMesh> iceMeshes,
                                        double cx, double cy, double cz) {
        Matrix4f mat = pose.pose();
        final int fullBright = LightCoordsUtil.FULL_BRIGHT;
        final float fcx = (float) cx, fcy = (float) cy, fcz = (float) cz;

        for (int m = 0; m < iceMeshes.size(); m++) {
            ChunkSnowMesh mesh = iceMeshes.get(m);
            float[] f = mesh.iceFloats;
            int[] meta = mesh.iceMeta;
            int count = mesh.iceQuadCount;
            for (int i = 0, fi = 0, mi = 0; i < count; i++, fi += 3, mi += 2) {
                int alphas = meta[mi];
                int lightRgb = ICE_LIGHT_RGB_LUT[meta[mi + 1] & 0xFF];
                int r = Math.min(255, (((lightRgb >> 16) & 0xFF) * 232) >> 8);
                int g = Math.min(255, (((lightRgb >> 8) & 0xFF) * 246) >> 8);
                int b = Math.min(255, ((lightRgb & 0xFF) * 255) >> 8);
                int baseRgb = (r << 16) | (g << 8) | b;

                float x0 = f[fi] - fcx;
                float y = f[fi + 1] - fcy;
                float z0 = f[fi + 2] - fcz;

                vc.addVertex(mat, x0, y, z0)
                        .setColor(((alphas >>> 24) << 24) | baseRgb).setUv(0f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(mat, x0, y, z0 + 1f)
                        .setColor((((alphas >>> 16) & 0xFF) << 24) | baseRgb).setUv(0f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(mat, x0 + 1f, y, z0 + 1f)
                        .setColor((((alphas >>> 8) & 0xFF) << 24) | baseRgb).setUv(1f, 1f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
                vc.addVertex(mat, x0 + 1f, y, z0)
                        .setColor(((alphas & 0xFF) << 24) | baseRgb).setUv(1f, 0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0f, 1f, 0f);
            }
        }
    }

    private static float smoothNoise2D(float x, float z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        float fx = x - xi;
        float fz = z - zi;
        float u = fx * fx * (3.0f - 2.0f * fx);
        float v = fz * fz * (3.0f - 2.0f * fz);

        float n00 = hash2D(xi, zi);
        float n10 = hash2D(xi + 1, zi);
        float n01 = hash2D(xi, zi + 1);
        float n11 = hash2D(xi + 1, zi + 1);

        float nx0 = n00 + (n10 - n00) * u;
        float nx1 = n01 + (n11 - n01) * u;
        return nx0 + (nx1 - nx0) * v;
    }

    private static float hash2D(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0x7FFFFF) / (float) 0x7FFFFF;
    }

    private record SnowLayerModel(float[] up, float[] north, float[] south, float[] west, float[] east) {}

    private record ChunkSnowMesh(
            int chunkX, int chunkZ, AABB bounds,
            float[] snowFloats, int[] snowMeta, int snowQuadCount,
            float[] iceFloats, int[] iceMeta, int iceQuadCount
    ) {
        boolean isEmpty() {
            return snowQuadCount == 0 && iceQuadCount == 0;
        }
    }

    private static final class FloatList {
        private float[] data;
        private int size;

        FloatList(int cap) {
            this.data = new float[cap];
        }

        void clear() {
            this.size = 0;
        }

        private void ensure(int extra) {
            if (size + extra > data.length) {
                float[] next = new float[Math.max(data.length * 2, size + extra)];
                System.arraycopy(data, 0, next, 0, size);
                data = next;
            }
        }

        void add3(float a, float b, float c) {
            ensure(3);
            data[size++] = a;
            data[size++] = b;
            data[size++] = c;
        }

        void add20(float v0, float v1, float v2, float v3, float v4,
                   float v5, float v6, float v7, float v8, float v9,
                   float v10, float v11, float v12, float v13, float v14,
                   float v15, float v16, float v17, float v18, float v19) {
            ensure(20);
            int s = size;
            data[s] = v0; data[s + 1] = v1; data[s + 2] = v2; data[s + 3] = v3; data[s + 4] = v4;
            data[s + 5] = v5; data[s + 6] = v6; data[s + 7] = v7; data[s + 8] = v8; data[s + 9] = v9;
            data[s + 10] = v10; data[s + 11] = v11; data[s + 12] = v12; data[s + 13] = v13; data[s + 14] = v14;
            data[s + 15] = v15; data[s + 16] = v16; data[s + 17] = v17; data[s + 18] = v18; data[s + 19] = v19;
            size = s + 20;
        }

        float[] toArray() {
            if (size == 0) return new float[0];
            float[] out = new float[size];
            System.arraycopy(data, 0, out, 0, size);
            return out;
        }
    }

    private static final class IntList {
        private int[] data;
        private int size;

        IntList(int cap) {
            this.data = new int[cap];
        }

        void clear() {
            this.size = 0;
        }

        int size() {
            return size;
        }

        int get(int idx) {
            return data[idx];
        }

        void add(int v) {
            if (size + 1 > data.length) {
                int[] next = new int[data.length * 2];
                System.arraycopy(data, 0, next, 0, size);
                data = next;
            }
            data[size++] = v;
        }

        void add4(int a, int b, int c, int d) {
            if (size + 4 > data.length) {
                int[] next = new int[Math.max(data.length * 2, size + 4)];
                System.arraycopy(data, 0, next, 0, size);
                data = next;
            }
            data[size++] = a;
            data[size++] = b;
            data[size++] = c;
            data[size++] = d;
        }

        int[] toArray() {
            if (size == 0) return new int[0];
            int[] out = new int[size];
            System.arraycopy(data, 0, out, 0, size);
            return out;
        }
    }
}
