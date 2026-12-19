package dev.sonnn.wintertide.mixin.voxy;

import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import org.lwjgl.opengl.GL20C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Updates Wintertide's snow cover uniforms whenever Voxy binds its LOD quad shader.
 * Caches uniform locations once per shader object -> zero overhead per frame.
 */
@Mixin(targets = "me.cortex.voxy.client.core.gl.shader.Shader", remap = false)
public abstract class VoxyShaderBindMixin {

    @Shadow
    public abstract int id();

    @Unique
    private boolean wintertide$checkedUniforms = false;
    @Unique
    private int wintertide$snowLoc = -1;
    @Unique
    private int wintertide$foliageLoc = -1;
    @Unique
    private int wintertide$shoreIceLoc = -1;

    @Inject(method = "bind()V", at = @At("TAIL"))
    private void wintertide$updateSnowUniforms(CallbackInfo ci) {
        int progId = this.id();
        if (progId <= 0) return;

        if (!wintertide$checkedUniforms) {
            wintertide$checkedUniforms = true;
            wintertide$snowLoc = GL20C.glGetUniformLocation(progId, "u_WintertideSnow");
            wintertide$foliageLoc = GL20C.glGetUniformLocation(progId, "u_WintertideFoliage");
            wintertide$shoreIceLoc = GL20C.glGetUniformLocation(progId, "u_WintertideShoreIce");
        }

        if (wintertide$snowLoc >= 0) {
            WintertideConfig cfg = ConfigManager.get();
            Minecraft mc = Minecraft.getInstance();
            boolean overworld = mc != null && mc.level != null && mc.level.dimension() == Level.OVERWORLD;
            boolean active = overworld && cfg.modEnabled && cfg.snow.worldSnowCover;
            GL20C.glUniform1f(wintertide$snowLoc, active ? 1.0f : 0.0f);
            if (wintertide$foliageLoc >= 0) {
                GL20C.glUniform1f(wintertide$foliageLoc, (active && cfg.snow.snowCoverTintFoliage) ? 1.0f : 0.0f);
            }
            if (wintertide$shoreIceLoc >= 0) {
                GL20C.glUniform1f(wintertide$shoreIceLoc, (active && cfg.snow.snowCoverShoreIce) ? 1.0f : 0.0f);
            }
        }
    }
}
