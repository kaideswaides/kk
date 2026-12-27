package com.example.stalker;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Paints white eyes and a bloody grin onto a disguised animal's own head. */
public class AnimalFace extends RenderLayer<LivingEntity, EntityModel<LivingEntity>> {
    private final ResourceLocation face, eyes;

    public AnimalFace(RenderLayerParent<LivingEntity, EntityModel<LivingEntity>> parent, String animal) {
        super(parent);
        face = new ResourceLocation(StalkerMod.ID, "textures/entity/face/" + animal + ".png");
        eyes = new ResourceLocation(StalkerMod.ID, "textures/entity/face/" + animal + "_eyes.png");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, LivingEntity e, float a, float b,
                       float c, float d, float f, float g) {
        var health = e.getAttribute(Attributes.MAX_HEALTH);
        if (e.isInvisible() || health == null || health.getModifier(Animals.MARK) == null) return;
        getParentModel().renderToBuffer(pose, buffer.getBuffer(RenderType.entityCutoutNoCull(face)), light,
                OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        getParentModel().renderToBuffer(pose, buffer.getBuffer(RenderType.eyes(eyes)), light,
                OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
    }
}
