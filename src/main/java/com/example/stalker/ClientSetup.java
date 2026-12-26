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
            thin = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }

        @Override
        public void render(StalkerEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
            model = slim(e.disguise()) ? thin : wide;
            model.crouching = e.isCrouching();
            super.render(e, yaw, partial, pose, buffer, light);
        }

        @Override
        public ResourceLocation getTextureLocation(StalkerEntity e) { return skinOf(e.disguise()); }
    }

    static class Renderer extends MobRenderer<StalkerEntity, StalkerModel> {
        private final Disguise disguise;
        private static final ResourceLocation SKIN = new ResourceLocation(StalkerMod.ID, "textures/entity/stalker.png");
        private static final RenderType EYES = RenderType.eyes(new ResourceLocation(StalkerMod.ID, "textures/entity/stalker_eyes.png"));

        Renderer(EntityRendererProvider.Context ctx) {
            super(ctx, new StalkerModel(ctx.bakeLayer(LAYER)), 0.5F);
            disguise = new Disguise(ctx);
            addLayer(new EyesLayer<StalkerEntity, StalkerModel>(this) {
                @Override
                public RenderType renderType() { return EYES; }
            });
        }

        @Override
        public void render(StalkerEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
            if (e.disguise() != null) disguise.render(e, yaw, partial, pose, buffer, light);
            else super.render(e, yaw, partial, pose, buffer, light);
        }

        @Override
        public ResourceLocation getTextureLocation(StalkerEntity e) { return SKIN; }
    }
}
