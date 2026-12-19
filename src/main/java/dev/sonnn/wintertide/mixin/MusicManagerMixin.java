package dev.sonnn.wintertide.mixin;

import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cleanly yields vanilla background music while Wintertide festive music replacement is enabled.
 */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {

    @Shadow
    public abstract void stopPlaying();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void wintertide$suppressVanillaMusic(CallbackInfo ci) {
        WintertideConfig cfg = ConfigManager.get();
        if (cfg.modEnabled && cfg.music.enabled && cfg.music.replaceVanillaMusic) {
            this.stopPlaying();
            ci.cancel();
        }
    }
}
