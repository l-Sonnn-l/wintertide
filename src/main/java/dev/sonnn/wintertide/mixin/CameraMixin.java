package dev.sonnn.wintertide.mixin;

import dev.sonnn.wintertide.events.FireworkShowcaseController;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Smoothly flies the camera out of the player's eyes during the Test Firework Showcase
 * (right after alignWithEntity and right before frustum & view matrix computation).
 * Anchors directly from the entity's interpolated eye position so it works identically from
 * 1st-person and F5 3rd-person modes, and scales vertical/side offsets by wall clearance!
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    private Entity entity;

    @Shadow
    private boolean detached;

    @Shadow
    private float eyeHeight;

    @Shadow
    private float eyeHeightOld;

    @Shadow
    private float xRot;

    @Shadow
    private float yRot;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void move(float zoomOffset, float verticalOffset, float horizontalOffset);

    @Shadow
    protected abstract float getMaxZoom(float maxZoom);

    @Inject(method = "alignWithEntity(F)V", at = @At("TAIL"))
    private void wintertide$applyFireworkShowcaseCamera(float partialTicks, CallbackInfo ci) {
        if (!FireworkShowcaseController.isActive() || this.entity == null) {
            return;
        }
        float blend = FireworkShowcaseController.getCameraBlend();
        if (blend <= 0.002f) {
            return;
        }

        // Anchor cleanly at entity eye position (eliminates double-zoom or inverted yaw if started in F5!)
        double eyeX = Mth.lerp(partialTicks, this.entity.xo, this.entity.getX());
        double eyeY = Mth.lerp(partialTicks, this.entity.yo, this.entity.getY())
                + Mth.lerp(partialTicks, this.eyeHeightOld, this.eyeHeight);
        double eyeZ = Mth.lerp(partialTicks, this.entity.zo, this.entity.getZ());
        this.setPosition(eyeX, eyeY, eyeZ);

        float baseEntityYaw = this.entity.getViewYRot(partialTicks);
        float baseEntityPitch = this.entity.getViewXRot(partialTicks);

        if (blend > 0.06f) {
            this.detached = true;
        }

        float newYaw = Mth.rotLerp(blend, baseEntityYaw, FireworkShowcaseController.getTargetYaw());
        float newPitch = Mth.lerp(blend, baseEntityPitch, FireworkShowcaseController.getTargetPitch());
        this.setRotation(newYaw, newPitch);

        float desiredBack = 8.4f * blend;
        float safeBack = this.getMaxZoom(desiredBack);
        float clearance = desiredBack > 0.01f ? Mth.clamp(safeBack / desiredBack, 0f, 1f) : 0f;

        float upShift = 1.25f * blend * clearance;
        float sideShift = FireworkShowcaseController.getSideOrbitOffset() * blend * clearance;
        this.move(-safeBack, upShift, sideShift);
    }
}
