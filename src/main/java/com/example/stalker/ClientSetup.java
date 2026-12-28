package com.example.stalker;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.DefaultPlayerSkin;
import java.util.UUID;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = StalkerMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(StalkerMod.ID, "stalker"), "main");

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(LAYER, StalkerModel::createLayer);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(StalkerMod.STALKER.get(), Renderer::new);
        e.registerEntityRenderer(StalkerMod.CORPSE.get(), CorpseRenderer::new);
    }

    static ResourceLocation skinOf(UUID id) {
        var info = Minecraft.getInstance().getConnection().getPlayerInfo(id);
        return info != null ? info.getSkinLocation() : DefaultPlayerSkin.getDefaultSkin(id);
    }

    static boolean slim(UUID id) {
        var info = Minecraft.getInstance().getConnection().getPlayerInfo(id);
        return "slim".equals(info != null ? info.getModelName() : DefaultPlayerSkin.getSkinModelName(id));
    }

    /** Draws the stalker while it wears someone else. */
    static class Disguise extends MobRenderer<StalkerEntity, PlayerModel<StalkerEntity>> {
        private final PlayerModel<StalkerEntity> wide, thin;

        Disguise(EntityRendererProvider.Context ctx) {
            super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
            wide = model;
            addLayer(new net.minecraft.client.renderer.entity.layers.ItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
            thin = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }

        @Override
        public void render(StalkerEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
            model = slim(e.disguise()) ? thin : wide;
            model.crouching = e.isCrouching();
            model.rightArmPose = e.getMainHandItem().isEmpty()
                    ? net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY
                    : net.minecraft.client.model.HumanoidModel.ArmPose.ITEM;
            super.render(e, yaw, partial, pose, buffer, light);
        }

        @Override
        public ResourceLocation getTextureLocation(StalkerEntity e) { return skinOf(e.disguise()); }
    }

    static class Renderer extends MobRenderer<StalkerEntity, StalkerModel> {
        private final Disguise disguise;
        private final PlayerModel<net.minecraft.world.entity.LivingEntity> dragged;
        private static final ResourceLocation SKIN = new ResourceLocation(StalkerMod.ID, "textures/entity/stalker.png");
        private static final RenderType EYES = RenderType.eyes(new ResourceLocation(StalkerMod.ID, "textures/entity/stalker_eyes.png"));

        Renderer(EntityRendererProvider.Context ctx) {
            super(ctx, new StalkerModel(ctx.bakeLayer(LAYER)), 0.5F);
            disguise = new Disguise(ctx);
            dragged = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
            addLayer(new EyesLayer<StalkerEntity, StalkerModel>(this) {
                @Override
                public RenderType renderType() { return EYES; }
            });
        }

        @Override
        public void render(StalkerEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
            if (e.disguise() != null) disguise.render(e, yaw, partial, pose, buffer, light);
            else super.render(e, yaw, partial, pose, buffer, light);
            if (e.mode() != StalkerEntity.Mode.DRAG) return;
            dragged.young = false;
            CorpseRenderer.sprawl(dragged, e.getId());
            dragged.leftLeg.zRot = dragged.rightLeg.zRot = 0;
            dragged.leftPants.copyFrom(dragged.leftLeg); dragged.rightPants.copyFrom(dragged.rightLeg);
            float bodyYaw = net.minecraft.util.Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
            pose.pushPose();
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - bodyYaw));
            pose.translate(0, 0.522F, 0.630F);                              // ankles in its hands
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(105));   // head trails on the ground
            pose.scale(-CorpseRenderer.SIZE, -CorpseRenderer.SIZE, CorpseRenderer.SIZE);
            pose.translate(0, -1.5F, 0);
            dragged.renderToBuffer(pose, buffer.getBuffer(RenderType.entityCutoutNoCull(CorpseRenderer.randomSkin(e.getId()))),
                    light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            dragged.renderToBuffer(pose, buffer.getBuffer(RenderType.entityTranslucent(CorpseRenderer.GORE)),
                    light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            pose.popPose();
        }

        @Override
        protected void setupRotations(StalkerEntity e, PoseStack pose, float age, float yaw, float partial) {
            super.setupRotations(e, pose, age, yaw, partial);
            float flat = e.mode() == StalkerEntity.Mode.DEAD ? 1
                    : e.mode() == StalkerEntity.Mode.RISE ? Math.max(0, 1 - (e.tickCount + partial - e.modeStart) / 14F) : 0;
            if (flat > 0) {
                pose.translate(0, 0.2F * flat, 0);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90 * flat));
            }
        }

        @Override
        protected RenderType getRenderType(StalkerEntity e, boolean visible, boolean translucent, boolean glowing) {
            // peeking round a corner: nothing but the eyes
            return e.mode() == StalkerEntity.Mode.PEEK ? null : super.getRenderType(e, visible, translucent, glowing);
        }

        @Override
        public ResourceLocation getTextureLocation(StalkerEntity e) { return SKIN; }
    }
}
