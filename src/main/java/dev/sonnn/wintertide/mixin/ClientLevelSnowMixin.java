package dev.sonnn.wintertide.mixin;

import dev.sonnn.wintertide.snow.WorldSnowCoverRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks chunk loads, unloads, and block/light section updates so WorldSnowCoverRenderer
 * covers 100% of loaded chunks across the entire world with zero radius limits and zero leaks.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelSnowMixin {

    @Inject(method = "onChunkLoaded(Lnet/minecraft/world/level/ChunkPos;)V", at = @At("TAIL"))
    private void wintertide$onChunkLoaded(ChunkPos pos, CallbackInfo ci) {
        if (pos != null) {
            WorldSnowCoverRenderer.markChunkAndNeighborsDirty(pos.x(), pos.z());
        }
    }

    @Inject(method = "unload(Lnet/minecraft/world/level/chunk/LevelChunk;)V", at = @At("HEAD"))
    private void wintertide$onChunkUnload(LevelChunk chunk, CallbackInfo ci) {
        if (chunk != null) {
            WorldSnowCoverRenderer.onChunkUnloaded(chunk.getPos().x(), chunk.getPos().z());
        }
    }

    @Inject(method = "setSectionDirtyWithNeighbors(III)V", at = @At("TAIL"))
    private void wintertide$onSectionDirty(int sectionX, int sectionY, int sectionZ, CallbackInfo ci) {
        WorldSnowCoverRenderer.markChunkAndNeighborsDirty(sectionX, sectionZ);
    }
}
