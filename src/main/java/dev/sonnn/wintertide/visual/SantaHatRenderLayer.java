package dev.sonnn.wintertide.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Proper multi-tier 3D Santa Hat model rigidly attached to the player's head bone via
 * PlayerModel.head.translateAndRotate(poseStack). Rotates naturally with yaw, pitch, sneaking,
 * swimming, elytra flight, emotes, and renders cleanly on the player doll in the inventory screen.
 */
public final class SantaHatRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("wintertide", "textures/entity/santa_hat.png");

    private static ModelPart hatRoot;

    public SantaHatRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
        if (hatRoot == null) {
            hatRoot = buildHatLayer().bakeRoot();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
            if (renderer.getModel() instanceof PlayerModel) {
                helper.register((RenderLayer) new SantaHatRenderLayer((RenderLayerParent<AvatarRenderState, PlayerModel>) renderer));
            }
        });
    }

    private static LayerDefinition buildHatLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // 1. Fluffy white fur brim hugging the top of the player's 8x8x8 head (head top is y = -8)
        root.addOrReplaceChild("brim",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(-4.6f, -9.2f, -4.6f, 9.2f, 2.3f, 9.2f, new CubeDeformation(0.05f)),
                PartPose.ZERO);

        // 2. Lower red velvet base sitting inside the fur brim
        root.addOrReplaceChild("tier1",
                CubeListBuilder.create()
                        .texOffs(0, 15)
                        .addBox(-3.7f, -11.7f, -3.7f, 7.4f, 2.8f, 7.4f),
                PartPose.ZERO);

        // 3. Mid red tier gently tilted back & slightly to the side
        PartDefinition tier2 = root.addOrReplaceChild("tier2",
                CubeListBuilder.create()
                        .texOffs(0, 15)
                        .addBox(-2.8f, -2.9f, -2.8f, 5.6f, 3.1f, 5.6f),
                PartPose.offsetAndRotation(0.0f, -11.3f, 0.25f, -0.28f, 0.0f, 0.14f));

        // 4. Drooping upper red tip
        PartDefinition tip = tier2.addOrReplaceChild("tip",
                CubeListBuilder.create()
                        .texOffs(0, 15)
                        .addBox(-1.7f, -2.7f, -1.7f, 3.4f, 2.9f, 3.4f),
                PartPose.offsetAndRotation(0.0f, -2.5f, 0.35f, -0.52f, 0.0f, 0.20f));

        // 5. Fluffy white pom-pom hanging at the tip
        tip.addOrReplaceChild("pompom",
                CubeListBuilder.create()
                        .texOffs(44, 0)
                        .addBox(-1.4f, -2.3f, -1.4f, 2.8f, 2.8f, 2.8f),
                PartPose.offset(0.0f, -2.4f, 0.25f));

        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
                       AvatarRenderState state, float yRot, float xRot) {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled || !cfg.events.santaHats || state.isInvisibleToPlayer) {
            return;
        }
        poseStack.pushPose();
        // Bind strictly to the animated head bone of PlayerModel
        this.getParentModel().head.translateAndRotate(poseStack);
        collector.submitModelPart(
                hatRoot,
                poseStack,
                RenderTypes.entityCutout(TEXTURE),
                light,
                OverlayTexture.NO_OVERLAY,
                null
        );
        poseStack.popPose();
    }
}
