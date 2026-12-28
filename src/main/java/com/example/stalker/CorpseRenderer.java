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
    private static final String[] SKINS = {"steve", "alex", "ari", "efe", "kai", "makena", "noor", "sunny", "zuri"};
    // x, y, z, turn, roll for each body in a pile
    private static final float[][] PILE = {
            {-0.5F, 0, -0.9F, 0, 0}, {0.3F, 0, -0.7F, 25, 170}, {0.7F, 0, 0.5F, 140, 10},
            {-0.8F, 0.22F, 0.1F, 80, 190}, {0.6F, 0.24F, -0.2F, 285, -15}, {0, 0.46F, -0.8F, 10, 25}};

    static final ResourceLocation GORE = new ResourceLocation(StalkerMod.ID, "textures/entity/gore.png");
    private static final ResourceLocation POOL = new ResourceLocation(StalkerMod.ID, "textures/entity/pool.png");
    static final float SIZE = 0.9375F;

    private final PlayerModel<LivingEntity> model;

    public CorpseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        model = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
    }

    /** One of the game's own player skins, picked by number. */
    static ResourceLocation randomSkin(int seed) {
        return new ResourceLocation("textures/entity/player/wide/" + SKINS[Math.floorMod(seed, SKINS.length)] + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(Corpse c) {
        return c.skin() == null ? randomSkin(c.seed()) : ClientSetup.skinOf(c.skin());
    }

    /** Limbs sprawled differently for every body. */
    static void sprawl(PlayerModel<?> m, int seed) {
        var r = new java.util.Random(seed * 31L);
        m.leftArm.zRot = -r.nextFloat() * 1.1F;  m.rightArm.zRot = r.nextFloat() * 1.1F;
        m.leftLeg.zRot = -r.nextFloat() * 0.25F; m.rightLeg.zRot = r.nextFloat() * 0.25F;
        m.head.yRot = r.nextFloat() - 0.5F;      m.head.zRot = r.nextFloat() * 0.8F - 0.4F;
        m.hat.copyFrom(m.head);
        m.leftSleeve.copyFrom(m.leftArm);  m.rightSleeve.copyFrom(m.rightArm);
        m.leftPants.copyFrom(m.leftLeg);   m.rightPants.copyFrom(m.rightLeg);
    }
    /** A flat, ragged puddle on the ground. */
    private static void pool(PoseStack pose, MultiBufferSource buffer, int light, float radius, float y) {
        var v = buffer.getBuffer(RenderType.entityTranslucent(POOL));
        var last = pose.last();
        float[][] corners = {{-1, -1, 0, 0}, {-1, 1, 0, 1}, {1, 1, 1, 1}, {1, -1, 1, 0}};
        for (float[] c : corners) {
            v.vertex(last.pose(), c[0] * radius, y, c[1] * radius).color(255, 255, 255, 255).uv(c[2], c[3])
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(last.normal(), 0, 1, 0).endVertex();
        }
    }

    /** A chair that rocks on its own. */
    private static void chair(Corpse c, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
        var blocks = net.minecraft.client.Minecraft.getInstance().getBlockRenderer();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-c.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(net.minecraft.util.Mth.sin((c.tickCount + partial) * 0.07F
                + c.getId()) * 7));
        var seat = net.minecraft.world.level.block.Blocks.SPRUCE_STAIRS.defaultBlockState()
                .setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.NORTH);
        var wood = net.minecraft.world.level.block.Blocks.DARK_OAK_PLANKS.defaultBlockState();
        pose.pushPose();
        pose.translate(-0.4F, 0.12F, -0.4F);
        pose.scale(0.8F, 0.8F, 0.8F);
        blocks.renderSingleBlock(seat, pose, buffer, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        for (float x : new float[]{-0.38F, 0.28F}) { // the two rockers
            pose.pushPose();
            pose.translate(x, 0.03F, -0.6F);
            pose.scale(0.1F, 0.09F, 1.2F);
            blocks.renderSingleBlock(wood, pose, buffer, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public void render(Corpse c, float yaw, float partial, PoseStack pose, MultiBufferSource buffer, int light) {
        model.young = false; // the default draws baby proportions
        Corpse.Kind kind = c.kind();
        float lift = 0.012F + Math.floorMod(c.getId(), 8) * 0.001F;
        if (kind == Corpse.Kind.CHAIR) {
            chair(c, partial, pose, buffer, light);
            return;
        }
        if (kind == Corpse.Kind.WALL) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-c.getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pool(pose, buffer, light, 0.8F, 0);
            pose.popPose();
            return;
        }
        if (kind == Corpse.Kind.TOM) pool(pose, buffer, light, 1.8F, lift);
        if (kind == Corpse.Kind.BLOOD || kind == Corpse.Kind.STAIN) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-c.getYRot()));
            pool(pose, buffer, light, 0.45F, lift);
            pose.popPose();
            return;
        }
        if (kind == Corpse.Kind.HEAD || kind == Corpse.Kind.HEADLESS) {
            boolean only = kind == Corpse.Kind.HEAD;
            model.head.visible = model.hat.visible = only;
            model.body.visible = model.jacket.visible = !only;
            model.leftArm.visible = model.rightArm.visible = model.leftSleeve.visible = model.rightSleeve.visible = !only;
            model.leftLeg.visible = model.rightLeg.visible = model.leftPants.visible = model.rightPants.visible = !only;
            for (var part : new net.minecraft.client.model.geom.ModelPart[]{model.head, model.hat, model.leftArm,
                    model.rightArm, model.leftLeg, model.rightLeg, model.leftSleeve, model.rightSleeve,
                    model.leftPants, model.rightPants}) part.resetPose();
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-c.getYRot()));
            if (only) pose.mulPose(Axis.ZP.rotationDegrees(70)); // lies on its cheek
            pose.scale(-SIZE, -SIZE, SIZE);
            pose.translate(0, only ? 0.25F : -1.5F, 0); // a head is centred on the entity
            model.renderToBuffer(pose, buffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(c))),
                    light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            model.renderToBuffer(pose, buffer.getBuffer(RenderType.entityTranslucent(GORE)),
                    light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            pose.popPose();
            return;
        }
        if (kind == Corpse.Kind.LAID_TOP || kind == Corpse.Kind.LAID_BOTTOM) pool(pose, buffer, light, 1.2F, lift);
        if (kind == Corpse.Kind.NECK_BODY) pool(pose, buffer, light, 1.35F, lift);
        if (kind == Corpse.Kind.BODY) pool(pose, buffer, light, 1.35F, lift);
        if (kind == Corpse.Kind.PILE) pool(pose, buffer, light, 2.3F, lift);
        boolean upper = kind != Corpse.Kind.BOTTOM && kind != Corpse.Kind.LAID_BOTTOM;
        boolean lower = kind != Corpse.Kind.TOP && kind != Corpse.Kind.LAID_TOP;
        model.head.visible = model.hat.visible = model.body.visible = model.jacket.visible = upper;
        model.leftArm.visible = model.rightArm.visible = model.leftSleeve.visible = model.rightSleeve.visible = upper;
        model.leftLeg.visible = model.rightLeg.visible = model.leftPants.visible = model.rightPants.visible = lower;
        boolean half = kind == Corpse.Kind.TOP || kind == Corpse.Kind.BOTTOM;
        int count = kind == Corpse.Kind.PILE ? PILE.length : 1;
        for (int i = 0; i < count; i++) {
            float[] at = kind == Corpse.Kind.PILE ? PILE[i] : new float[]{0, 0, -1.2F, 0, 0};
            ResourceLocation skin = c.skin() == null ? randomSkin(c.seed() + i) : getTextureLocation(c);
            var vertices = buffer.getBuffer(RenderType.entityCutoutNoCull(skin));
            sprawl(model, half ? 0 : c.seed() + i);
            if (half) {
                model.leftArm.zRot = model.rightArm.zRot = model.leftLeg.zRot = model.rightLeg.zRot = 0;
                model.head.yRot = model.head.zRot = 0;
                model.hat.copyFrom(model.head);
                model.leftSleeve.copyFrom(model.leftArm); model.rightSleeve.copyFrom(model.rightArm);
                model.leftPants.copyFrom(model.leftLeg);  model.rightPants.copyFrom(model.rightLeg);
            }
            model.head.visible = model.hat.visible = upper && kind != Corpse.Kind.NECK_BODY;
            if (kind == Corpse.Kind.TOM) { // one arm is missing
                model.rightArm.visible = model.rightSleeve.visible = false;
                skin = new ResourceLocation(StalkerMod.ID, "textures/entity/tom.png");
                vertices = buffer.getBuffer(RenderType.entityCutoutNoCull(skin));
            }
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-c.getYRot()));
            if (!half) {
                // lay the body flat on the ground
                pose.translate(at[0] * SIZE, at[1] * SIZE + 0.17F, at[2] * (kind == Corpse.Kind.PILE ? SIZE : 1));
                pose.mulPose(Axis.YP.rotationDegrees(at[3]));
                pose.mulPose(Axis.XP.rotationDegrees(90));
                pose.mulPose(Axis.YP.rotationDegrees(at[4]));
            }
            float size = half ? 0.9375F : SIZE;
            pose.scale(-size, -size, size);
            pose.translate(0, -1.5F, 0);
            model.renderToBuffer(pose, vertices, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            // second coat: wounds and blood over whatever skin it wears
            model.renderToBuffer(pose, buffer.getBuffer(RenderType.entityTranslucent(GORE)), light,
                    OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            pose.popPose();
        }
        super.render(c, yaw, partial, pose, buffer, light);
    }
}
