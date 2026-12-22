package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/** Renders custom carved inscriptions on the front face of a gravestone (`lastrites:stone`). */
final class GravestoneRenderer implements BlockEntityRenderer<GravestoneEntity> {
    private static final ResourceLocation STONE_TEX = LastRites.id("textures/props/stone.png");

    // Front tablet panel bounds in block units (from stone_0.json & stone_1.json).
    private static final float HALF_W = 5.25f / 16f;
    private static final float MIN_Y = 3.4f / 16f;
    private static final float MAX_Y = 23.8f / 16f;
    private static final float FACE_Z = (8.0f - 6.7f) / 16f; // 0.08125 outward from block center
    private static final float TEXT_MAX_W = 9.0f / 16f;
    private static final float TEXT_MAX_H = 18.0f / 16f;
    private static final float CENTER_Y = (MIN_Y + MAX_Y) * 0.5f;

    // Clean blank grey stone region on stone.png (uv [2.4375..3.9375, 0.0625..2.8125] out of 16).
    private static final float U0 = 2.50f / 16f;
    private static final float U1 = 3.875f / 16f;
    private static final float V0 = 0.125f / 16f;
    private static final float V1 = 2.75f / 16f;

    private final Font font;

    GravestoneRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public void render(GravestoneEntity ge, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        if (!ge.hasInscription()) return;
        var state = ge.getBlockState();
        if (!state.hasProperty(DecorBlock.FACING)) return;
        Direction facing = state.getValue(DecorBlock.FACING);

        pose.pushPose();
        pose.translate(0.5, 0.0, 0.5);
        // Orient local +Z outward from the gravestone's front face, +X to viewer's right, +Y up.
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        // Cover the baked default calligraphy with matching blank stone texture.
        drawBlankStonePanel(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(STONE_TEX)), packedLight);

        // Render carved text slightly in front of the stone panel.
        String[] raw = ge.inscription();
        int rgb = GravestoneEntity.INK_COLORS[ge.inkColor()];
        int argb = 0xFF000000 | rgb;
        int shadowArgb = (ge.inkColor() == 0) ? 0x66B8B4AC : 0x88141418;

        pose.translate(0.0, CENTER_Y, FACE_Z + 0.0045f);
        if (ge.isVertical()) {
            drawVertical(raw, pose, buffers, packedLight, argb, shadowArgb);
        } else {
            drawHorizontal(raw, pose, buffers, packedLight, argb, shadowArgb);
        }
        pose.popPose();
    }

    private void drawBlankStonePanel(PoseStack pose, VertexConsumer vc, int light) {
        PoseStack.Pose last = pose.last();
        float z = FACE_Z + 0.0018f;
        vc.addVertex(last, -HALF_W, MIN_Y, z).setColor(255, 255, 255, 255).setUv(U0, V1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(last, HALF_W, MIN_Y, z).setColor(255, 255, 255, 255).setUv(U1, V1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(last, HALF_W, MAX_Y, z).setColor(255, 255, 255, 255).setUv(U1, V0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, 0, 1);
        vc.addVertex(last, -HALF_W, MAX_Y, z).setColor(255, 255, 255, 255).setUv(U0, V0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, 0, 1);
    }

    private void drawHorizontal(String[] raw, PoseStack pose, MultiBufferSource buffers,
                                int light, int color, int shadowColor) {
        List<String> lines = trimOuterBlank(raw);
        if (lines.isEmpty()) return;

        int maxWidthPx = 1;
        for (String line : lines) {
            maxWidthPx = Math.max(maxWidthPx, font.width(line));
        }
        int lineStepPx = 12;
        int totalHeightPx = lines.size() * lineStepPx - 3;

        float scale = Math.min(0.0115f, Math.min(TEXT_MAX_W / maxWidthPx, TEXT_MAX_H / Math.max(1, totalHeightPx)));
        pose.scale(scale, -scale, scale);

        float startY = -totalHeightPx * 0.5f;
        var matrix = pose.last().pose();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) continue;
            float x = -font.width(line) * 0.5f;
            float y = startY + i * lineStepPx;
            font.drawInBatch(line, x + 0.6f, y + 0.6f, shadowColor, false, matrix, buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
            font.drawInBatch(line, x, y, color, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, light);
        }
    }

    private void drawVertical(String[] raw, PoseStack pose, MultiBufferSource buffers,
                              int light, int color, int shadowColor) {
        List<List<String>> cols = new ArrayList<>();
        for (String line : raw) {
            if (line == null || line.isBlank()) continue;
            List<String> chars = new ArrayList<>();
            line.codePoints().forEach(cp -> chars.add(new String(Character.toChars(cp))));
            if (!chars.isEmpty()) cols.add(chars);
        }
        if (cols.isEmpty()) return;

        int maxChars = 1;
        int maxCharWidthPx = 8;
        for (var col : cols) {
            maxChars = Math.max(maxChars, col.size());
            for (String ch : col) {
                maxCharWidthPx = Math.max(maxCharWidthPx, font.width(ch));
            }
        }
        int colStepPx = maxCharWidthPx + 4;
        int charStepPx = 11;
        int totalWidthPx = cols.size() * colStepPx - 4;
        int totalHeightPx = maxChars * charStepPx - 2;

        float scale = Math.min(0.0145f, Math.min(TEXT_MAX_W / Math.max(1, totalWidthPx), TEXT_MAX_H / Math.max(1, totalHeightPx)));
        pose.scale(scale, -scale, scale);

        // Traditional right-to-left column order: column 0 is rightmost.
        float rightCenterX = (cols.size() - 1) * colStepPx * 0.5f;
        var matrix = pose.last().pose();
        for (int c = 0; c < cols.size(); c++) {
            var col = cols.get(c);
            float colCenterX = rightCenterX - c * colStepPx;
            float colHeight = col.size() * charStepPx - 2;
            float startY = -colHeight * 0.5f;
            for (int r = 0; r < col.size(); r++) {
                String ch = col.get(r);
                float x = colCenterX - font.width(ch) * 0.5f;
                float y = startY + r * charStepPx;
                font.drawInBatch(ch, x + 0.5f, y + 0.5f, shadowColor, false, matrix, buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
                font.drawInBatch(ch, x, y, color, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, light);
            }
        }
    }

    private static List<String> trimOuterBlank(String[] raw) {
        int first = 0;
        int last = raw.length - 1;
        while (first <= last && (raw[first] == null || raw[first].isBlank())) first++;
        while (last >= first && (raw[last] == null || raw[last].isBlank())) last--;
        List<String> out = new ArrayList<>();
        for (int i = first; i <= last; i++) out.add(raw[i] == null ? "" : raw[i]);
        return out;
    }

    @Override
    public AABB getRenderBoundingBox(GravestoneEntity ge) {
        return new AABB(ge.getBlockPos()).expandTowards(0, 1, 0);
    }
}
