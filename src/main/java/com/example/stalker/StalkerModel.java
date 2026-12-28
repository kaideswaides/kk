package com.example.stalker;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;

public class StalkerModel extends HierarchicalModel<StalkerEntity> {
    private final ModelPart root, head, armR, armL, foreR, foreL, thighR, thighL, torso;

    public StalkerModel(ModelPart root) {
        this.root = root;
        head = root.getChild("hips").getChild("torso").getChild("head");
        armR = root.getChild("hips").getChild("torso").getChild("arm_r");
        armL = root.getChild("hips").getChild("torso").getChild("arm_l");
        foreR = root.getChild("hips").getChild("torso").getChild("arm_r").getChild("fore_r");
        foreL = root.getChild("hips").getChild("torso").getChild("arm_l").getChild("fore_l");
        thighR = root.getChild("hips").getChild("thigh_r");
        thighL = root.getChild("hips").getChild("thigh_l");
        torso = root.getChild("hips").getChild("torso");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition hips = root.addOrReplaceChild("hips", CubeListBuilder.create().texOffs(0, 0).addBox(-3.000F,-1.500F,-1.500F, 6.000F,3.000F,3.000F),
                PartPose.offsetAndRotation(0.000F,9.100F,1.000F,0.000F,0.000F,0.000F));
        PartDefinition torso = hips.addOrReplaceChild("torso", CubeListBuilder.create().texOffs(18, 0).addBox(-2.000F,-5.000F,-1.000F, 4.000F,5.000F,3.000F).texOffs(32, 0).addBox(-4.500F,-11.000F,-2.000F, 9.000F,6.000F,5.000F),
                PartPose.offsetAndRotation(0.000F,-1.000F,0.000F,0.450F,0.000F,0.000F));
        PartDefinition hump = torso.addOrReplaceChild("hump", CubeListBuilder.create().texOffs(60, 0).addBox(0.000F,-2.000F,-1.000F, 5.000F,3.000F,3.000F),
                PartPose.offsetAndRotation(1.000F,-10.000F,1.000F,0.200F,0.000F,0.150F));
        PartDefinition spine = torso.addOrReplaceChild("spine", CubeListBuilder.create().texOffs(76, 0).addBox(-0.500F,0.000F,0.000F, 1.000F,8.000F,1.000F),
                PartPose.offsetAndRotation(0.000F,-9.000F,3.000F,0.000F,0.000F,0.000F));
        PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create().texOffs(80, 0).addBox(-3.000F,-7.000F,-3.500F, 6.000F,8.000F,6.000F),
                PartPose.offsetAndRotation(0.000F,-11.000F,-1.000F,-0.450F,0.000F,0.000F));
        PartDefinition ear_r = head.addOrReplaceChild("ear_r", CubeListBuilder.create().texOffs(104, 0).addBox(-1.000F,-2.000F,0.000F, 1.000F,3.000F,1.000F),
                PartPose.offsetAndRotation(-3.000F,-4.000F,0.000F,0.000F,-0.400F,0.000F));
        PartDefinition ear_l = head.addOrReplaceChild("ear_l", CubeListBuilder.create().texOffs(108, 0).addBox(0.000F,-2.000F,0.000F, 1.000F,3.000F,1.000F),
                PartPose.offsetAndRotation(3.000F,-4.000F,0.000F,0.000F,0.400F,0.000F));
        PartDefinition arm_r = torso.addOrReplaceChild("arm_r", CubeListBuilder.create().texOffs(112, 0).addBox(-1.000F,-1.000F,-1.000F, 2.000F,10.000F,2.000F),
                PartPose.offsetAndRotation(-5.500F,-9.500F,0.000F,-0.500F,0.000F,0.750F));
        PartDefinition fore_r = arm_r.addOrReplaceChild("fore_r", CubeListBuilder.create().texOffs(120, 0).addBox(-1.000F,0.000F,-1.000F, 2.000F,10.000F,2.000F),
                PartPose.offsetAndRotation(0.000F,9.000F,0.000F,-0.700F,0.000F,-0.350F));
        PartDefinition hand_r = fore_r.addOrReplaceChild("hand_r", CubeListBuilder.create().texOffs(0, 14).addBox(-1.500F,0.000F,-1.000F, 3.000F,2.000F,2.000F),
                PartPose.offsetAndRotation(0.000F,10.000F,0.000F,-0.200F,0.000F,0.000F));
        PartDefinition claw_r0 = hand_r.addOrReplaceChild("claw_r0", CubeListBuilder.create().texOffs(10, 14).addBox(-0.500F,0.000F,-0.500F, 1.000F,4.000F,1.000F),
                PartPose.offsetAndRotation(-1.000F,2.000F,0.000F,-0.450F,0.000F,0.300F));
        PartDefinition claw_r1 = hand_r.addOrReplaceChild("claw_r1", CubeListBuilder.create().texOffs(14, 14).addBox(-0.500F,0.000F,-0.500F, 1.000F,4.000F,1.000F),
                PartPose.offsetAndRotation(0.000F,2.000F,0.000F,-0.450F,0.000F,-0.000F));
        PartDefinition claw_r2 = hand_r.addOrReplaceChild("claw_r2", CubeListBuilder.create().texOffs(18, 14).addBox(-0.500F,0.000F,-0.500F, 1.000F,4.000F,1.000F),
                PartPose.offsetAndRotation(1.000F,2.000F,0.000F,-0.450F,0.000F,-0.300F));
        PartDefinition thigh_r = hips.addOrReplaceChild("thigh_r", CubeListBuilder.create().texOffs(22, 14).addBox(-1.500F,-1.000F,-1.500F, 3.000F,10.000F,3.000F),
                PartPose.offsetAndRotation(-2.500F,0.000F,0.000F,-0.900F,0.000F,0.380F));
        PartDefinition shin_r = thigh_r.addOrReplaceChild("shin_r", CubeListBuilder.create().texOffs(34, 14).addBox(-1.000F,0.000F,-1.000F, 2.000F,10.000F,2.000F),
                PartPose.offsetAndRotation(0.000F,9.000F,0.000F,1.450F,0.000F,-0.100F));
        PartDefinition foot_r = shin_r.addOrReplaceChild("foot_r", CubeListBuilder.create().texOffs(42, 14).addBox(-1.500F,-1.000F,-4.000F, 3.000F,2.000F,5.000F),
                PartPose.offsetAndRotation(0.000F,10.000F,0.000F,-0.550F,0.000F,-0.200F));
        PartDefinition arm_l = torso.addOrReplaceChild("arm_l", CubeListBuilder.create().texOffs(58, 14).addBox(-1.000F,-1.000F,-1.000F, 2.000F,10.000F,2.000F),
                PartPose.offsetAndRotation(5.500F,-9.500F,0.000F,-0.500F,0.000F,-0.750F));
        PartDefinition fore_l = arm_l.addOrReplaceChild("fore_l", CubeListBuilder.create().texOffs(66, 14).addBox(-1.000F,0.000F,-1.000F, 2.000F,10.000F,2.000F),
                PartPose.offsetAndRotation(0.000F,9.000F,0.000F,-0.700F,0.000F,0.350F));
        PartDefinition hand_l = fore_l.addOrReplaceChild("hand_l", CubeListBuilder.create().texOffs(74, 14).addBox(-1.500F,0.000F,-1.000F, 3.000F,2.000F,2.000F),
                PartPose.offsetAndRotation(0.000F,10.000F,0.000F,-0.200F,0.000F,0.000F));
        PartDefinition claw_l0 = hand_l.addOrReplaceChild("claw_l0", CubeListBuilder.create().texOffs(84, 14).addBox(-0.500F,0.000F,-0.500F, 1.000F,4.000F,1.000F),
                PartPose.offsetAndRotation(-1.000F,2.000F,0.000F,-0.450F,0.000F,0.300F));
        PartDefinition claw_l1 = hand_l.addOrReplaceChild("claw_l1", CubeListBuilder.create().texOffs(88, 14).addBox(-0.500F,0.000F,-0.500F, 1.000F,4.000F,1.000F),
                PartPose.offsetAndRotation(0.000F,2.000F,0.000F,-0.450F,0.000F,-0.000F));
        PartDefinition claw_l2 = hand_l.addOrReplaceChild("claw_l2", CubeListBuilder.create().texOffs(92, 14).addBox(-0.500F,0.000F,-0.500F, 1.000F,4.000F,1.000F),
                PartPose.offsetAndRotation(1.000F,2.000F,0.000F,-0.450F,0.000F,-0.300F));
        PartDefinition thigh_l = hips.addOrReplaceChild("thigh_l", CubeListBuilder.create().texOffs(96, 14).addBox(-1.500F,-1.000F,-1.500F, 3.000F,10.000F,3.000F),
                PartPose.offsetAndRotation(2.500F,0.000F,0.000F,-0.550F,0.000F,-0.380F));
        PartDefinition shin_l = thigh_l.addOrReplaceChild("shin_l", CubeListBuilder.create().texOffs(108, 14).addBox(-1.000F,0.000F,-1.000F, 2.000F,10.000F,2.000F),
                PartPose.offsetAndRotation(0.000F,9.000F,0.000F,1.350F,0.000F,0.100F));
        PartDefinition foot_l = shin_l.addOrReplaceChild("foot_l", CubeListBuilder.create().texOffs(0, 27).addBox(-1.500F,-1.000F,-4.000F, 3.000F,2.000F,5.000F),
                PartPose.offsetAndRotation(0.000F,10.000F,0.000F,-0.800F,0.000F,0.200F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() { return root; }

    @Override
    public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer out,
                               int light, int overlay, float r, float g, float b, float a) {
        if (Config.ROUNDED.get()) RoundMesh.render(root, pose, out, light, overlay, r, g, b, a);
        else super.renderToBuffer(pose, out, light, overlay, r, g, b, a);
    }

    @Override
    public void setupAnim(StalkerEntity e, float swing, float amount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot += yaw * Mth.DEG_TO_RAD;
        head.xRot += pitch * Mth.DEG_TO_RAD;
        head.zRot += Mth.sin(age * 0.07F) * 0.12F + (age % 90 < 4 ? 0.35F : 0); // twitch
        torso.xRot += Mth.sin(age * 0.09F) * 0.03F;
        ModelPart hips = root.getChild("hips");
        ModelPart footR = thighR.getChild("shin_r").getChild("foot_r");
        ModelPart footL = thighL.getChild("shin_l").getChild("foot_l");
        ModelPart shinR = thighR.getChild("shin_r"), shinL = thighL.getChild("shin_l");
        float gait = Math.min(1, amount * 2.5F);
        float walk = Mth.cos(swing * 0.9F) * gait;
        StalkerEntity.Mode mode = e.mode();
        thighR.xRot += walk * 0.8F;
        thighL.xRot -= walk * 0.8F;
        shinR.xRot += Math.max(0, -walk) * 0.7F;
        shinL.xRot += Math.max(0, walk) * 0.7F;
        armR.xRot -= walk * 0.6F;
        armL.xRot += walk * 0.6F;

        if (mode == StalkerEntity.Mode.EAT || mode == StalkerEntity.Mode.PRAISE) {
            float chew = Mth.sin(age * 0.45F);
            float tear = age % 60 < 14 ? Mth.sin((age % 60) / 14F * Mth.PI) : 0; // yanks its head up
            hips.y += 0.25F;
            thighR.xRot = thighL.xRot = -1.05F;
            shinR.xRot = shinL.xRot = 0.97F;
            footR.xRot = footL.xRot = 0.08F;
            if (mode == StalkerEntity.Mode.EAT) {
                torso.xRot = 2.05F - tear * 0.5F + chew * 0.03F;
                head.xRot = -0.51F - tear * 0.5F + chew * 0.12F;
                head.zRot = chew * 0.15F;
                armR.xRot = -1.57F; armL.xRot = -1.57F + tear * 0.3F;
                armR.zRot = 0.43F; armL.zRot = -0.43F;
                foreR.xRot = -2.0F; foreL.xRot = -2.0F - chew * 0.1F;
            } else {
                float bow = (Mth.sin(age * 0.07F) + 1) / 2;
                torso.xRot = 0.1F + bow * 1.6F;
                head.xRot = -0.3F;
                armR.xRot = armL.xRot = -2.9F + bow * 1.4F;
                armR.zRot = 0.25F; armL.zRot = -0.25F;
                foreR.xRot = foreL.xRot = -0.3F;
            }
        } else if (mode == StalkerEntity.Mode.DRAG) {
            // fixed arms, so the hands stay locked on the ankles the renderer draws
            hips.y += 1;
            torso.xRot = 0.55F; torso.yRot = 0; torso.zRot = 0;
            head.xRot = -0.55F;
            armR.xRot = armL.xRot = 0.212F;
            armR.yRot = armL.yRot = 0;
            armR.zRot = -0.137F; armL.zRot = 0.137F;
            foreR.xRot = foreL.xRot = 0.026F;
            foreR.zRot = -0.000F; foreL.zRot = 0.000F;
            foreR.getChild("hand_r").xRot = foreL.getChild("hand_l").xRot = -0.2F;
        } else if (mode == StalkerEntity.Mode.CHASE) {
            torso.xRot += 0.35F;
            head.xRot -= 0.3F;
            armR.xRot -= 0.9F; armL.xRot -= 0.9F;
        } else if (mode == StalkerEntity.Mode.MINE) {
            float punch = Mth.sin(age * 0.9F);
            armR.xRot = -1.5F - punch * 0.8F; armL.xRot = -1.5F + punch * 0.8F;
            armR.zRot = 0; armL.zRot = 0;
            torso.xRot += 0.1F + punch * 0.08F;
        } else if (mode == StalkerEntity.Mode.WINDOW || mode == StalkerEntity.Mode.DOOR) {
            float knock = Mth.sin(attackTime * Mth.PI);
            armR.xRot = -1.9F + knock * 0.5F; armR.zRot = 0.2F;
            foreR.xRot = -1.0F - knock * 0.6F;
        } else if (mode == StalkerEntity.Mode.REACH) {
            armR.xRot = -1.55F + Mth.sin(age * 0.4F) * 0.08F; armR.zRot = 0.05F;
            foreR.xRot = 0;
            torso.xRot += 0.25F;
            head.zRot += 0.35F;
        }
        float since = age - e.modeStart;
        if (mode == StalkerEntity.Mode.STALK) {
            // low, lopsided creep with a dragging leg
            hips.y += 0.9F;
            torso.xRot += 0.3F;
            torso.zRot += walk * 0.1F;
            head.xRot -= 0.3F;
            thighL.xRot += walk * 0.35F;
            armR.xRot -= 0.25F; armL.zRot -= 0.15F * gait;
        } else if (mode == StalkerEntity.Mode.TREE) {
            float peek = (Mth.sin(age * 0.05F) + 1) / 2;
            torso.zRot += 0.2F + peek * 0.2F;
            head.zRot += 0.3F + peek * 0.25F;
            armR.xRot -= 1.1F; foreR.xRot -= 0.5F; // hand on the trunk
        } else if (mode == StalkerEntity.Mode.CHASE) {
            head.zRot += 0.45F + Mth.sin(age * 1.7F) * 0.1F;
            armR.xRot += Mth.sin(swing * 0.9F) * 0.6F;
            armL.xRot -= Mth.sin(swing * 0.9F) * 0.6F;
            torso.yRot += walk * 0.2F;
            if (since < 30) { // convulsing out of the stolen skin
                float fit = 1 - since / 30F;
                head.zRot += Mth.sin(age * 4.1F) * 0.9F * fit;
                torso.zRot += Mth.sin(age * 3.3F) * 0.45F * fit;
                armR.zRot += (1.2F + Mth.sin(age * 5.0F) * 0.7F) * fit;
                armL.zRot -= (1.2F + Mth.cos(age * 4.4F) * 0.7F) * fit;
                torso.xRot -= 0.6F * fit;
            }
        }
        // sudden neck snaps, and claws that never stop flexing
        if (age % 73 < 5 && mode != StalkerEntity.Mode.EAT) head.zRot += (age % 146 < 73 ? 0.7F : -0.7F);
        for (String side : new String[]{"r", "l"}) {
            ModelPart hand = side.equals("r") ? foreR.getChild("hand_r") : foreL.getChild("hand_l");
            for (int i = 0; i < 3; i++) {
                hand.getChild("claw_" + side + i).xRot += Mth.sin(age * 0.3F + i * 1.3F) * 0.3F;
            }
        }
        RoundMesh.jaw = mode == StalkerEntity.Mode.CHASE ? 0.45F + Mth.sin(age * 0.9F) * 0.15F
                : mode == StalkerEntity.Mode.EAT ? Math.abs(Mth.sin(age * 0.45F)) * 0.5F : 0.04F;
        if (mode == StalkerEntity.Mode.POINT) {
            armR.xRot = -1.57F; armR.zRot = 0; armR.yRot = 0; foreR.xRot = 0; foreR.zRot = 0;
            head.zRot = 0.4F;
        } else if (mode == StalkerEntity.Mode.HALL) {
            head.zRot = 0.55F; armR.xRot = armL.xRot = -0.15F;
        }
        if (mode == StalkerEntity.Mode.OBSERVE || mode == StalkerEntity.Mode.WATCH) {
            head.zRot = 0.3F; armR.xRot = armL.xRot = -0.1F;
        }
        if (mode == StalkerEntity.Mode.CONTACT) {
            RoundMesh.jaw = 1.1F; head.zRot = 0.3F + Mth.sin(age * 4F) * 0.2F;
        }
        if (e.isSnapped()) {
            // still kneeling, but the neck wrenches round to you
            var me = net.minecraft.client.Minecraft.getInstance().player;
            float toMe = (float) Math.toDegrees(Math.atan2(me.getZ() - e.getZ(), me.getX() - e.getX())) - 90;
            torso.xRot = 0.3F; torso.zRot = 0;
            head.xRot = -0.3F;
            head.yRot = Mth.wrapDegrees(toMe - e.yBodyRot) * Mth.DEG_TO_RAD;
            head.zRot = 0.6F;
            RoundMesh.jaw = 0.5F;
        }
        if (mode == StalkerEntity.Mode.WRONG) { // body still, head turning on its own
            head.yRot = age * 0.045F;
            head.zRot = Mth.sin(age * 0.06F) * 1.2F;
            head.xRot = 0;
        }
        if (e.isStunned()) {
            hips.y = 14;
            thighR.xRot = thighL.xRot = -1.2F; shinR.xRot = shinL.xRot = 2.3F;
            torso.xRot = 0.7F; head.xRot = 0.5F; head.zRot = 0.3F;
            armR.xRot = armL.xRot = -0.7F; foreR.xRot = foreL.xRot = -0.2F;
        }
        if (e.isClimbing()) {
            float claw = Mth.sin(age * 0.9F);
            armR.xRot = -2.8F + claw * 0.6F; armL.xRot = -2.8F - claw * 0.6F;
            thighR.xRot = -1.0F - claw * 0.5F; thighL.xRot = -1.0F + claw * 0.5F;
            torso.xRot = 0.1F; head.xRot = -0.7F;
        }
        if (e.isGrabbing() && !e.isCarrying()) {
            // stands tall, lifts the victim's head to its mouth, rears back, chomps, then spits
            float t = age - e.grabStart;
            hips.y = 9.1F; torso.zRot = 0; torso.yRot = 0; head.zRot = 0; head.yRot = 0;
            thighR.xRot = -0.9F; thighL.xRot = -0.55F; shinR.xRot = 1.45F; shinL.xRot = 1.35F;
            float rear = Mth.clamp((t - 18) / 14F, 0, 1) - Mth.clamp((t - 33) / 3F, 0, 1);
            float toss = Mth.clamp((t - 40) / 8F, 0, 1) - Mth.clamp((t - 58) / 3F, 0, 1);
            torso.xRot = 0.2F - rear * 0.2F - toss * 0.25F;
            head.xRot = -0.2F - rear * 0.45F - toss * 0.55F + (t > 58 && t < 68 ? 0.6F : 0);
            head.zRot = t > 36 && t < 58 ? Mth.sin(age * 1.6F) * 0.35F : 0; // worries it loose
            armR.xRot = armL.xRot = -1.5F; armR.zRot = -0.05F; armL.zRot = 0.05F;
            foreR.xRot = foreL.xRot = -0.5F;
            RoundMesh.jaw = t < 18 ? 0.1F : t < 34 ? Math.min(1.1F, (t - 18) * 0.09F)
                    : t < 37 ? 0.15F : t < 58 ? 0.4F : t < 68 ? 1.0F : 0.1F;
        } else if (e.isCarrying()) {
            armR.xRot = armL.xRot = -1.35F; armR.zRot = -0.1F; armL.zRot = 0.1F;
            foreR.xRot = foreL.xRot = -0.4F;
            RoundMesh.jaw = 0.5F;
        }
    }
}
