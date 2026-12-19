package dev.sonnn.wintertide.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.sonnn.wintertide.visual.WinterHudRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures Wintertide's custom HUD hotbar renders ON TOP OF / INSTEAD OF any opaque resource-pack
 * hotbar sprites (such as Unique Dark or Pepeland Pack), while keeping all 3D item icons,
 * stack counts, cooldowns, and durability bars crisp on top of the hotbar slots, and layering
 * snowy overhang caps & holiday trim over the top rim.
 */
@Mixin(Hud.class)
public abstract class HudHotbarMixin {

    @WrapOperation(
            method = "extractItemHotbar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"
            )
    )
    private void wintertide$wrapHotbarSprites(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite,
                                              int x, int y, int w, int h, Operation<Void> original) {
        if (!WinterHudRenderer.shouldOverrideHotbar()) {
            original.call(g, pipeline, sprite, x, y, w, h);
            return;
        }
        String path = sprite != null ? sprite.getPath() : "";
        switch (path) {
            case "hud/hotbar" -> WinterHudRenderer.renderHotbarMainFrame(g, x, y, w, h);
            case "hud/hotbar_selection" -> {
                // Drawn smoothly animated inside renderHotbarMainFrame & renderHotbarTopCrown
            }
            case "hud/hotbar_offhand_left" -> WinterHudRenderer.renderHotbarOffhandFrame(g, x, y, w, h, true);
            case "hud/hotbar_offhand_right" -> WinterHudRenderer.renderHotbarOffhandFrame(g, x, y, w, h, false);
            default -> original.call(g, pipeline, sprite, x, y, w, h);
        }
    }

    @Inject(
            method = "extractItemHotbar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At("TAIL")
    )
    private void wintertide$drawHotbarSnowAndHolidayCrown(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
        if (WinterHudRenderer.shouldOverrideHotbar()) {
            WinterHudRenderer.renderHotbarTopCrown(g);
        }
    }
}
