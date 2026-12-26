package com.example.stalker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

public class CorpseRenderer extends EntityRenderer<Corpse> {
    private static final ResourceLocation DEAD = new ResourceLocation(StalkerMod.ID, "textures/entity/corpse.png");
    // x, y, z, turn, roll for each body in a pile
    private static final float[][] PILE = {
            {-0.5F, 0, -0.9F, 0, 0}, {0.3F, 0, -0.7F, 25, 170}, {0.7F, 0, 0.5F, 140, 10},
            {-0.8F, 0.22F, 0.1F, 80, 190}, {0.6F, 0.24F, -0.2F, 285, -15}, {0, 0.46F, -0.8F, 10, 25}};

    private final PlayerModel<LivingEntity> model;

    public CorpseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
    }

    @Override
    public ResourceLocation getTextureLocation(Corpse c) {
        return c.skin() == null ? DEAD : ClientSetup.skinOf(c.skin());
    }

    @Override
    public void render(Corpse c, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
        Corpse.Kind kind = c.kind();
        boolean upper = kind != Corpse.Kind.BOTTOM, lower = kind != Corpse.Kind.TOP;
        model.head.visible = model.hat.visible = model.body.visible = model.jacket.visible = upper;
        model.leftArm.visible = model.rightArm.visible = model.leftSleeve.visible = model.rightSleeve.visible = upper;
        model.leftLeg.visible = model.rightLeg.visible = model.leftPants.visible = model.rightPants.visible = lower;
        var vertices = buffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(c)));
        boolean half = kind == Corpse.Kind.TOP || kind == Corpse.Kind.BOTTOM;
        int count = kind == Corpse.Kind.PILE ? PILE.length : 1;
        for (int i = 0; i < count; i++) {
            float[] at = kind == Corpse.Kind.PILE ? PILE[i] : new float[]{0, 0, -0.9F, 0, 0};
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-c.getYRot()));
            if (!half) {
                // lay the body flat on the ground
                pose.translate(at[0], at[1] + 0.15F, at[2]);
                pose.mulPose(Axis.YP.rotationDegrees(at[3]));
                pose.mulPose(Axis.XP.rotationDegrees(90));
                pose.mulPose(Axis.YP.rotationDegrees(at[4]));
            }
            pose.scale(-0.94F, -0.94F, 0.94F);
            pose.translate(0, -1.5F, 0);
            model.renderToBuffer(pose, vertices, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            pose.popPose();
        }
        super.render(c, yaw, partial, pose, buffer, light);
    }
}
