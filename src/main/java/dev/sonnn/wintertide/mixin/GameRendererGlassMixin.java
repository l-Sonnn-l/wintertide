package dev.sonnn.wintertide.mixin;

import dev.sonnn.wintertide.ui.LiquidGlassBackdrop;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the freshly rendered 3D world into LiquidGlassBackdrop's GPU blur pyramid
 * right AFTER renderLevel()/post-effects and right BEFORE GuiRenderer.render() composites the GUI,
 * guaranteeing 100% pure live 3D world refraction behind the menu window with zero self-feedback!
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererGlassMixin {

    @Inject(
            method = "render()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"
            )
    )
    private void wintertide$captureCleanWorldForLiquidGlass(CallbackInfo ci) {
        LiquidGlassBackdrop.captureWorldBeforeGui();
    }
}
