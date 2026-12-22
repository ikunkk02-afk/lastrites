package com.shouyun.lastrites;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Renders a monochrome (black-and-white) player face over the memorial portrait frame when configured. */
final class PhotoRenderer implements BlockEntityRenderer<PhotoEntity> {
    // Inner portrait bounds from models/block/photo.json element[3]: from [3.75, 3.4, 6.7] to [12.25, 11.8, 7.1]
    private static final float HALF_W = 4.25f / 16f;
    private static final float MIN_Y = 3.4f / 16f;
    private static final float MAX_Y = 11.8f / 16f;
    private static final float FACE_Z = (8.0f - 6.7f) / 16f + 0.0022f;

    private static final Map<ResourceLocation, ResourceLocation> BW_CACHE = new HashMap<>();

    PhotoRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PhotoEntity pe, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        var profileComp = pe.owner();
        if (profileComp == null) return;
        var state = pe.getBlockState();
        if (!state.hasProperty(DecorBlock.FACING)) return;
        Direction facing = state.getValue(DecorBlock.FACING);

        ResourceLocation bwTex = getMonochromePortrait(profileComp.gameProfile());
        if (bwTex == null) return;

        pose.pushPose();
        pose.translate(0.5, 0.0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(bwTex));
        PoseStack.Pose last = pose.last();
        vc.addVertex(last, -HALF_W, MIN_Y, FACE_Z).setColor(255, 255, 255, 255).setUv(0f, 1f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(last, 0, 0, 1);
        vc.addVertex(last, HALF_W, MIN_Y, FACE_Z).setColor(255, 255, 255, 255).setUv(1f, 1f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(last, 0, 0, 1);
        vc.addVertex(last, HALF_W, MAX_Y, FACE_Z).setColor(255, 255, 255, 255).setUv(1f, 0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(last, 0, 0, 1);
        vc.addVertex(last, -HALF_W, MAX_Y, FACE_Z).setColor(255, 255, 255, 255).setUv(0f, 0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(last, 0, 0, 1);

        pose.popPose();
    }

    private static ResourceLocation getMonochromePortrait(GameProfile profile) {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture<PlayerSkin> fut = mc.getSkinManager().getOrLoad(profile);
        PlayerSkin skin = fut.isDone() ? fut.getNow(DefaultPlayerSkin.get(profile)) : DefaultPlayerSkin.get(profile);
        ResourceLocation skinLoc = skin.texture();

        ResourceLocation cached = BW_CACHE.get(skinLoc);
        if (cached != null) return cached;

        AbstractTexture tex = mc.getTextureManager().getTexture(skinLoc);
        if (tex == null) return null;
        int glId = tex.getId();
        if (glId <= 0) return null;

        RenderSystem.bindTexture(glId);
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (w < 64 || h < 32) return null;

        try (NativeImage src = new NativeImage(w, h, false)) {
            src.downloadTexture(0, false);
            int scale = Math.max(1, w / 64);
            int faceSize = 8 * scale;
            boolean hasHat = w >= 48 * scale && h >= 16 * scale;
            NativeImage out = new NativeImage(faceSize, faceSize, true);

            float half = (faceSize - 1) * 0.5f;
            float maxDist = Math.max(1f, half * 1.414f);

            for (int y = 0; y < faceSize; y++) {
                for (int x = 0; x < faceSize; x++) {
                    int baseAbgr = src.getPixelRGBA(8 * scale + x, 8 * scale + y);
                    int r = baseAbgr & 0xFF;
                    int g = (baseAbgr >> 8) & 0xFF;
                    int b = (baseAbgr >> 16) & 0xFF;

                    if (hasHat) {
                        int hatAbgr = src.getPixelRGBA(40 * scale + x, 8 * scale + y);
                        int ha = (hatAbgr >>> 24) & 0xFF;
                        if (ha > 0) {
                            int hr = hatAbgr & 0xFF;
                            int hg = (hatAbgr >> 8) & 0xFF;
                            int hb = (hatAbgr >> 16) & 0xFF;
                            float alpha = ha / 255f;
                            r = Math.round(hr * alpha + r * (1f - alpha));
                            g = Math.round(hg * alpha + g * (1f - alpha));
                            b = Math.round(hb * alpha + b * (1f - alpha));
                        }
                    }

                    // Convert to authentic silver-gelatin monochrome with subtle vintage contrast & corner vignette
                    float lum = 0.299f * r + 0.587f * g + 0.114f * b;
                    lum = (lum - 128f) * 1.12f + 124f;
                    float dx = x - half;
                    float dy = y - half;
                    float dist = (float) Math.sqrt(dx * dx + dy * dy) / maxDist;
                    float vignette = 1.0f - 0.22f * dist * dist;
                    int gray = Mth.clamp(Math.round(lum * vignette), 16, 238);
                    int outAbgr = (0xFF << 24) | (gray << 16) | (gray << 8) | gray;
                    out.setPixelRGBA(x, y, outAbgr);
                }
            }

            ResourceLocation registered = mc.getTextureManager().register("lastrites_bw_portrait", new DynamicTexture(out));
            BW_CACHE.put(skinLoc, registered);
            return registered;
        } catch (Exception e) {
            LastRites.LOGGER.warn("Failed to build monochrome portrait for {}", skinLoc, e);
            return null;
        }
    }
}
