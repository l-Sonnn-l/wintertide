package dev.sonnn.wintertide.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the TitleScreen/menu panorama CubeMap with Wintertide's custom New Year
 * Minecraft-style panorama when `modEnabled && ui.customTitleScreen` is active,
 * falling back seamlessly to the vanilla panorama whenever disabled.
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererPanoramaMixin {
    @Unique
    private static final Identifier WINTERTIDE_PANORAMA_ID =
            Identifier.fromNamespaceAndPath("wintertide", "textures/gui/title/background/panorama");

    @Unique
    private CubeMap wintertide$cubeMap;

    @Inject(method = "registerPanoramaTextures(Lnet/minecraft/client/renderer/texture/TextureManager;)V", at = @At("TAIL"))
    private void wintertide$registerCustomPanorama(TextureManager textureManager, CallbackInfo ci) {
        if (this.wintertide$cubeMap == null) {
            this.wintertide$cubeMap = new CubeMap(WINTERTIDE_PANORAMA_ID);
        }
        this.wintertide$cubeMap.registerTextures(textureManager);
    }

    @WrapOperation(
            method = "render()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/CubeMap;render(FF)V"
            )
    )
    private void wintertide$renderWinterPanorama(CubeMap vanillaCubeMap, float xRot, float yRot, Operation<Void> original) {
        WintertideConfig cfg = ConfigManager.get();
        if (this.wintertide$cubeMap != null && cfg.modEnabled && cfg.ui.customTitleScreen) {
            this.wintertide$cubeMap.render(xRot, yRot);
        } else {
            original.call(vanillaCubeMap, xRot, yRot);
        }
    }

    @Inject(method = "close()V", at = @At("TAIL"))
    private void wintertide$closeCustomPanorama(CallbackInfo ci) {
        if (this.wintertide$cubeMap != null) {
            this.wintertide$cubeMap.close();
            this.wintertide$cubeMap = null;
        }
    }
}
