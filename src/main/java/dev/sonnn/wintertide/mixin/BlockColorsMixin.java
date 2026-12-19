package dev.sonnn.wintertide.mixin;

import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Wraps grass and tree foliage BlockTintSources on registration (picked up automatically by both
 * Vanilla and Sodium's BlockColorsExtension!). Gives every tree canopy and grass blade across the
 * ENTIRE render distance a realistic frosty winter look when worldSnowCover is enabled — at 0 FPS cost.
 */
@Mixin(BlockColors.class)
public abstract class BlockColorsMixin {

    @ModifyVariable(
            method = "register(Ljava/util/List;[Lnet/minecraft/world/level/block/Block;)V",
            at = @At("HEAD"),
            argsOnly = true,
            index = 1
    )
    private List<BlockTintSource> wintertide$wrapWinterTints(List<BlockTintSource> sources, List<BlockTintSource> ignored, Block... blocks) {
        if (sources == null || sources.isEmpty() || blocks == null || blocks.length == 0) {
            return sources;
        }
        boolean relevant = false;
        for (Block b : blocks) {
            if (isWinterTintable(b)) {
                relevant = true;
                break;
            }
        }
        if (!relevant) return sources;

        List<BlockTintSource> wrapped = new ArrayList<>(sources.size());
        for (BlockTintSource src : sources) {
            wrapped.add(new WinterTintWrapper(src));
        }
        return wrapped;
    }

    private static boolean isWinterTintable(Block b) {
        return b instanceof LeavesBlock
                || b instanceof GrassBlock
                || b instanceof TallGrassBlock
                || b instanceof DoublePlantBlock
                || b instanceof BushBlock
                || b instanceof VineBlock
                || b == Blocks.FERN
                || b == Blocks.LARGE_FERN
                || b == Blocks.SHORT_GRASS
                || b == Blocks.TALL_GRASS;
    }

    private static final class WinterTintWrapper implements BlockTintSource {
        private final BlockTintSource delegate;

        private WinterTintWrapper(BlockTintSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public int color(BlockState state) {
            return delegate.color(state);
        }

        @Override
        public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            int base = delegate.colorInWorld(state, level, pos);
            WintertideConfig cfg = ConfigManager.get();
            if (!cfg.modEnabled || !cfg.snow.worldSnowCover || !cfg.snow.snowCoverTintFoliage) {
                return base;
            }
            Block block = state.getBlock();
            if (!isWinterTintable(block)) return base;

            // Safely read skyLight across Vanilla, Sodium LevelSlice, Polytone, Continuity & Voxy bakers
            // (some modded BlockAndTintGetters return null from getLightEngine() without overriding getBrightness)
            int sky = Math.max(
                    safeSkyBrightness(level, pos),
                    safeSkyBrightness(level, pos.above())
            );
            if (sky < 10) return base;

            float blend = Math.min(1.0f, (sky - 9) / 5.0f);
            int targetColor;
            if (block == Blocks.SPRUCE_LEAVES) {
                // Deep frosted pine-ice silver (realistic snowy spruce contrast)
                targetColor = 0xCCDCEB;
                blend *= 0.80f;
            } else if (block == Blocks.BIRCH_LEAVES) {
                // Pale frosted silver-white birch canopy
                targetColor = 0xEBF3FA;
                blend *= 0.88f;
            } else if (block instanceof LeavesBlock) {
                // Oak / dark oak / jungle / acacia snowy canopy
                targetColor = 0xDCE9F5;
                blend *= 0.84f;
            } else if (block instanceof GrassBlock) {
                // Snow-blanketed grass surface across entire render distance
                targetColor = 0xF3F7FF;
                blend *= 0.94f;
            } else {
                // Tall grass, ferns, bushes: frosty pale snow tips
                targetColor = 0xE6F0FA;
                blend *= 0.85f;
            }
            return lerpRgb(base, targetColor, blend);
        }

        @Override
        public int colorAsTerrainParticle(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return colorInWorld(state, level, pos);
        }

        @Override
        public Set<Property<?>> relevantProperties() {
            return delegate.relevantProperties();
        }

        private static int safeSkyBrightness(BlockAndTintGetter level, BlockPos pos) {
            if (level != null) {
                try {
                    if (level instanceof ClientLevel || level.getLightEngine() != null
                            || level.getClass().getSimpleName().equals("LevelSlice")) {
                        return level.getBrightness(LightLayer.SKY, pos);
                    }
                } catch (Throwable ignored) {
                }
            }
            Minecraft mc = Minecraft.getInstance();
            ClientLevel cl = mc != null ? mc.level : null;
            if (cl != null && pos != null) {
                try {
                    if (cl.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                        return cl.getBrightness(LightLayer.SKY, pos);
                    }
                } catch (Throwable ignored) {
                }
            }
            return 15;
        }

        private static int lerpRgb(int c1, int c2, float t) {
            int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
            int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
            int r = Math.round(r1 + (r2 - r1) * t);
            int g = Math.round(g1 + (g2 - g1) * t);
            int b = Math.round(b1 + (b2 - b1) * t);
            return (r << 16) | (g << 8) | b;
        }
    }
}
