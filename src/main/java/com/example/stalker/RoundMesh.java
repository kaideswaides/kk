package com.example.stalker;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.Map;

/** Draws each box of the skeleton as a rounded, tapered shape using the same texture areas. */
class RoundMesh {
    private static final int RINGS = 10, SIDES = 14;
    private static final Map<String, int[]> UV = new HashMap<>();

    static {
        UV.put("hips0", new int[]{0, 0});
        UV.put("torso0", new int[]{18, 0});
        UV.put("torso1", new int[]{32, 0});
        UV.put("hump0", new int[]{60, 0});
        UV.put("spine0", new int[]{76, 0});
        UV.put("head0", new int[]{80, 0});
        UV.put("ear_r0", new int[]{104, 0});
        UV.put("ear_l0", new int[]{108, 0});
        UV.put("arm_r0", new int[]{112, 0});
        UV.put("fore_r0", new int[]{120, 0});
        UV.put("hand_r0", new int[]{0, 14});
        UV.put("claw_r00", new int[]{10, 14});
        UV.put("claw_r10", new int[]{14, 14});
        UV.put("claw_r20", new int[]{18, 14});
        UV.put("thigh_r0", new int[]{22, 14});
        UV.put("shin_r0", new int[]{34, 14});
        UV.put("foot_r0", new int[]{42, 14});
        UV.put("arm_l0", new int[]{58, 14});
        UV.put("fore_l0", new int[]{66, 14});
        UV.put("hand_l0", new int[]{74, 14});
        UV.put("claw_l00", new int[]{84, 14});
        UV.put("claw_l10", new int[]{88, 14});
        UV.put("claw_l20", new int[]{92, 14});
        UV.put("thigh_l0", new int[]{96, 14});
        UV.put("shin_l0", new int[]{108, 14});
        UV.put("foot_l0", new int[]{0, 27});
    }

    static float jaw; // how far the mouth is open, set by the model before drawing

    private static final float[] HEAD = load();

    private static float[] load() {
        try (var in = new java.io.DataInputStream(RoundMesh.class.getResourceAsStream("/assets/stalker/head.bin"))) {
            float[] data = new float[in.readInt() * 9];
            for (int i = 0; i < data.length; i++) data[i] = in.readFloat();
            return data;
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** x, y, z, u, v, normal, jaw weight per vertex; jaw vertices swing about a hinge under the cheeks. */
    private static void head(PoseStack.Pose pose, VertexConsumer out, int light, int overlay,
                             float r, float g, float b, float a) {
        for (int i = 0; i < HEAD.length; i += 9) {
            float x = HEAD[i], y = HEAD[i + 1], z = HEAD[i + 2];
            float open = jaw * HEAD[i + 8];
            if (open != 0) {
                float cos = (float) Math.cos(open), sin = (float) Math.sin(open);
                float dy = y + 2, dz = z + 0.5F;
                y = -2 + cos * dy - sin * dz;
                z = -0.5F + sin * dy + cos * dz;
            }
            Vector4f at = pose.pose().transform(new Vector4f(x / 16, y / 16, z / 16, 1));
            Vector3f n = pose.normal().transform(new Vector3f(HEAD[i + 5], HEAD[i + 6], HEAD[i + 7]));
            out.vertex(at.x(), at.y(), at.z(), r, g, b, a, HEAD[i + 3], HEAD[i + 4], overlay, light, n.x(), n.y(), n.z());
        }
    }

    static void render(ModelPart root, PoseStack stack, VertexConsumer out, int light, int overlay,
                       float r, float g, float b, float a) {
        root.visit(stack, (pose, path, index, cube) -> {
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (name.startsWith("ear")) return;
            if (name.equals("head")) { head(pose, out, light, overlay, r, g, b, a); return; }
            int[] uv = UV.get(name + index);
            if (uv == null) return;
            float w = cube.maxX - cube.minX, h = cube.maxY - cube.minY, d = cube.maxZ - cube.minZ;
            float cx = cube.minX + w / 2, cy = cube.minY + h / 2, cz = cube.minZ + d / 2;
            boolean head = name.equals("head"), claw = name.startsWith("claw");
            boolean chest = name.equals("torso") && index == 1;
            float[][][] points = new float[RINGS + 1][SIDES + 1][];
            for (int i = 0; i <= RINGS; i++) {
                float t = (float) i / RINGS, end = Math.abs(2 * t - 1);
                float radius;
                if (head) radius = (float) Math.pow(Math.max(0, 1 - Math.pow(end, 2.6)), 1 / 2.6);
                else if (claw) radius = 1 - t;
                else if (i == 0 || i == RINGS) radius = 0;
                else if (chest) radius = 0.95F + (float) Math.sin(t * 31) * 0.07F;
                else radius = 0.72F + 0.4F * end * end * end; // thin middles, knobby joints
                float wide = chest ? 1.15F - 0.4F * t : 1;
                float y = cube.minY + h * t + (head || claw ? 0 : (t - 0.5F) * 0.8F);
                for (int j = 0; j <= SIDES; j++) {
                    double angle = Math.PI * 2 * j / SIDES;
                    float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
                    float px = Math.signum(cos) * (float) Math.pow(Math.abs(cos), 0.8);
                    float pz = Math.signum(sin) * (float) Math.pow(Math.abs(sin), 0.8);
                    points[i][j] = new float[]{cx + px * w / 2 * radius * wide, y, cz + pz * d / 2 * radius};
                }
            }
            for (int i = 0; i < RINGS; i++) {
                for (int j = 0; j < SIDES; j++) {
                    float[][] quad = {points[i][j], points[i][j + 1], points[i + 1][j + 1], points[i + 1][j]};
                    float mx = 0, my = 0, mz = 0;
                    for (float[] p : quad) {
                        mx += (p[0] - cx) / w / 2;
                        my += (p[1] - cy) / h / 2;
                        mz += (p[2] - cz) / d / 2;
                    }
                    // which side of the original box this patch belongs to
                    int side;
                    if (mz < 0 && -mz * 1.2F >= Math.abs(mx) && -mz >= Math.abs(my)) side = 0;
                    else if (Math.abs(my) > Math.abs(mx) && Math.abs(my) > Math.abs(mz)) side = my < 0 ? 4 : 5;
                    else if (Math.abs(mz) > Math.abs(mx)) side = 1;
                    else side = mx < 0 ? 2 : 3;
                    for (float[] p : quad) {
                        float s = clamp((p[0] - cube.minX) / w), v = clamp((p[1] - cube.minY) / h);
                        float z = clamp((p[2] - cube.minZ) / d);
                        float tu, tv;
                        switch (side) {
                            case 0 -> { tu = uv[0] + d + s * w; tv = uv[1] + d + v * h; }
                            case 1 -> { tu = uv[0] + 2 * d + w + (1 - s) * w; tv = uv[1] + d + v * h; }
                            case 2 -> { tu = uv[0] + z * d; tv = uv[1] + d + v * h; }
                            case 3 -> { tu = uv[0] + d + w + (1 - z) * d; tv = uv[1] + d + v * h; }
                            case 4 -> { tu = uv[0] + d + s * w; tv = uv[1] + z * d; }
                            default -> { tu = uv[0] + d + w + s * w; tv = uv[1] + z * d; }
                        }
                        Vector4f at = pose.pose().transform(new Vector4f(p[0] / 16, p[1] / 16, p[2] / 16, 1));
                        Vector3f n = pose.normal().transform(new Vector3f((p[0] - cx) / (w * w),
                                (p[1] - cy) / (h * h), (p[2] - cz) / (d * d)));
                        if (n.lengthSquared() > 0) n.normalize();
                        out.vertex(at.x(), at.y(), at.z(), r, g, b, a, tu / 128, tv / 128, overlay, light,
                                n.x(), n.y(), n.z());
                    }
                }
            }
        });
    }

    private static float clamp(float f) { return Math.max(0, Math.min(1, f)); }
}
