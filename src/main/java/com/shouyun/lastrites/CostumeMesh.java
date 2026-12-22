package com.shouyun.lastrites;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.EquipmentSlot;

import java.io.IOException;
import java.util.*;

/** Bake the six independent UV rectangles of each BB cube into limb-local vertex arrays on resource reload. */
final class CostumeMesh implements ResourceManagerReloadListener {
    private static final int[][] CORNERS = {{3,2,0,1},{6,7,5,4},{2,6,4,0},{7,3,1,5},{7,6,2,3},{1,0,4,5}};
    private static final int[][] NORMAL = {{0,0,-1},{0,0,1},{1,0,0},{-1,0,0},{0,-1,0},{0,1,0}};
    private static volatile Map<String, Map<String, Vertex[]>> outfits = Map.of();

    private record Vertex(float x, float y, float z, float u, float v, int[] normal) {
        void submit(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
            buffer.addVertex(pose.pose(), x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light)
                    .setNormal(pose, normal[0], normal[1], normal[2]);
        }
    }

    private static Vertex[] bake(float[][] cubes) {
        Vertex[] vertices = new Vertex[cubes.length * 24];
        int offset = 0;
        for (float[] cube : cubes) {
            if (cube.length != 30) throw new IllegalArgumentException("Expected 6 coordinates and 24 UV values");
            for (int f = 0; f < 6; f++) {
                int uv = 6 + f * 4;
                for (int j = 3; j >= 0; --j) {
                    int c = CORNERS[f][j];
                    vertices[offset++] = new Vertex(cube[(c & 1) == 0 ? 0 : 3],
                            cube[(c & 2) == 0 ? 1 : 4], cube[(c & 4) == 0 ? 2 : 5],
                            cube[uv + (j == 1 || j == 2 ? 2 : 0)], cube[uv + (j < 2 ? 1 : 3)], NORMAL[f]);
                }
            }
        }
        return vertices;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<String, Map<String, Vertex[]>> loaded = new HashMap<>();
        Set<String> ids = new HashSet<>();
        LastRites.CLOTHING.forEach(item -> ids.add(item.get().outfit));
        Gson gson = new Gson();
        for (String id : ids) {
            try (var reader = manager.openAsReader(LastRites.id("rigs/" + id + ".json"))) {
                Map<String, float[][]> parts = gson.fromJson(reader, new TypeToken<Map<String, float[][]>>() {}.getType());
                Map<String, Vertex[]> mesh = new HashMap<>();
                parts.forEach((name, cubes) -> mesh.put(name, bake(cubes)));
                loaded.put(id, mesh);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot load clothing mesh " + id, e);
            }
        }
        outfits = Map.copyOf(loaded);
        LastRites.LOGGER.info("Loaded {} Last Rites rigs", loaded.size());
    }

    static void draw(String outfit, EquipmentSlot slot, HumanoidModel<?> model, PoseStack pose, VertexConsumer buffer,
                     int light, int overlay, int color) {
        var mesh = outfits.get(outfit);
        if (mesh == null) return;
        boolean head = slot == EquipmentSlot.HEAD;
        pose.pushPose();
        if (model.young) {
            float scale = head ? .75f : .5f;
            pose.scale(scale, scale, scale);
            pose.translate(0, head ? 1 : 1.5, 0);
        }
        if (slot == null || head) part(mesh.get("Head"), model.head, pose, buffer, light, overlay, color);
        if (slot == null || slot == EquipmentSlot.CHEST) {
            part(mesh.get("Body"), model.body, pose, buffer, light, overlay, color);
            part(mesh.get("RightArm"), model.rightArm, pose, buffer, light, overlay, color);
            part(mesh.get("LeftArm"), model.leftArm, pose, buffer, light, overlay, color);
        }
        if (slot == null || slot == EquipmentSlot.LEGS) {
            part(mesh.get("RightLeg"), model.rightLeg, pose, buffer, light, overlay, color);
            part(mesh.get("LeftLeg"), model.leftLeg, pose, buffer, light, overlay, color);
        }
        if (slot == EquipmentSlot.FEET) {
            part(mesh.get("RightBoot"), model.rightLeg, pose, buffer, light, overlay, color);
            part(mesh.get("LeftBoot"), model.leftLeg, pose, buffer, light, overlay, color);
        }
        pose.popPose();
    }

    private static void part(Vertex[] vertices, ModelPart part, PoseStack pose, VertexConsumer buffer,
                             int light, int overlay, int color) {
        pose.pushPose();
        part.translateAndRotate(pose);
        var transform = pose.last();
        for (Vertex vertex : vertices) vertex.submit(transform, buffer, light, overlay, color);
        pose.popPose();
    }
}
