package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.model.DefaultedItemGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;
import software.bernie.geckolib.renderer.GeoItemRenderer;

final class SwordRenderer extends GeoItemRenderer<RitualSword> {
    // Punchy renders the visible first-person hand with a third-person item transform.
    // Its capture flag distinguishes this draw from world players and shadow passes.
    private static final java.lang.reflect.Method PUNCHY_CAPTURE = findPunchyCapture();

    private static java.lang.reflect.Method findPunchyCapture() {
        if (!net.neoforged.fml.ModList.get().isLoaded("punchy")) return null;
        try {
            return Class.forName("punchy.client.render.PunchyArmRenderer", false, SwordRenderer.class.getClassLoader())
                    .getMethod("isCapturingItemRenderer");
        } catch (ReflectiveOperationException | LinkageError e) {
            LastRites.LOGGER.warn("Punchy hand capture unavailable, using standard sword grip", e);
            return null;
        }
    }

    private static boolean punchyHand() {
        if (PUNCHY_CAPTURE == null) return false;
        try {
            return Boolean.TRUE.equals(PUNCHY_CAPTURE.invoke(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    private SwordRenderer(String name, ResourceLocation texture) {
        super(new DefaultedItemGeoModel<RitualSword>(LastRites.id(name)) {
            @Override
            public ResourceLocation getTextureResource(RitualSword sword) {
                return texture;
            }
        }.withAltAnimations(LastRites.id("blade")));
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext view, PoseStack pose,
                             MultiBufferSource buffers, int light, int overlay) {
        boolean right = view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if ((!right && view != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) || !punchyHand()) {
            super.renderByItem(stack, view, pose, buffers, light, overlay);
            return;
        }
        pose.pushPose();
        try {
            var mc = Minecraft.getInstance();
            var tp = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0)
                    .getTransforms().getTransform(view);
            // Undo ItemRenderer's centering and the third-person model display transform back to Punchy's hand frame.
            pose.translate(.5f, .5f, .5f);
            if (tp != net.minecraft.client.renderer.block.model.ItemTransform.NO_TRANSFORM) {
                float sx = tp.scale.x(), sy = tp.scale.y(), sz = tp.scale.z();
                if (sx != 0 && sy != 0 && sz != 0) pose.scale(1f / sx, 1f / sy, 1f / sz);
                int side = right ? 1 : -1;
                float rad = (float) (Math.PI / 180.0);
                pose.mulPose(new org.joml.Quaternionf().rotationXYZ(
                        tp.rotation.x() * rad, side * tp.rotation.y() * rad, side * tp.rotation.z() * rad).conjugate());
                pose.translate(-side * tp.translation.x(), -tp.translation.y(), -tp.translation.z());
            }
            // Align the vertical Geo blade to the vanilla handheld third-person frame Punchy expects.
            pose.translate(0f, .160f, .047f);
            pose.mulPose(Axis.XP.rotationDegrees(-10f));
            pose.mulPose(Axis.YP.rotationDegrees(right ? -90f : 90f));
            pose.scale(1.25f, 1.25f, 1.25f);
            pose.translate(-.5f, -.5f, -.5f);
            super.renderByItem(stack, view, pose, buffers, light, overlay);
        } finally {
            pose.popPose();
        }
    }

    // First-person swings belong to a hand. GUI, frames and other players must never inherit them.
    @Override
    public long getInstanceId(RitualSword sword) {
        return renderPerspective.ordinal();
    }

    @Override
    public void renderRecursively(PoseStack p, RitualSword sword, GeoBone bone, RenderType type, MultiBufferSource buffers,
                                  VertexConsumer out, boolean again, float partial, int light, int overlay, int color) {
        boolean third = renderPerspective == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || renderPerspective == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        int side = renderPerspective == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || renderPerspective == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND ? 1 : -1;
        if (third && bone.getName().startsWith("cash_")) {
            double t = RitualEffects.heldBlade(currentItemStack,side,partial,true);
            if (t>0) {
                double delay = .014 * (bone.getName().charAt(5)-'0');
                double away = SoulFire.ease((t-delay)/.12) * (1-SoulFire.ease((t-.605-delay)/.10));
                if (away>=.999) return;
                p.pushPose();
                RenderUtil.translateToPivotPoint(p,bone);
                float s=(float)(1-away);
                p.scale(s,s,s);
                RenderUtil.translateAwayFromPivotPoint(p,bone);
                super.renderRecursively(p,sword,bone,type,buffers,out,again,partial,light,overlay,color);
                p.popPose();
                return;
            }
        }
        super.renderRecursively(p,sword,bone,type,buffers,out,again,partial,light,overlay,color);
        if (again || !(third || renderPerspective.firstPerson()) || !bone.getName().equals("root")) return;
        double t = third ? RitualEffects.heldBlade(currentItemStack,side,partial,false)
                : RitualEffects.bladeProgress(Minecraft.getInstance().player,sword,side,partial);
        if (t<=0 || t>=1) return;
        boolean gold = sword.name.equals("cash_sword");
        double f = SoulFire.ease(t*5) * SoulFire.ease((1-t)*4);
        var glow = buffers.getBuffer(SoulFire.FLAME);
        p.pushPose();
        RenderUtil.prepMatrixForBone(p,bone);
        int hue = gold ? SoulFire.GOLD : SoulFire.RED;
        // Crossed planes inside the hilt's local space stay aligned when the blade turns edge on.
        for (int i=0;i<2;i++) {
            p.mulPose(Axis.YP.rotationDegrees(90));
            p.pushPose();
            p.translate(0,.21,0);
            p.mulPose(Axis.ZP.rotationDegrees(90));
            SoulFire.sprite(p,glow,SoulFire.STAR,hue,t,f,0,0,0,.64,.10);
            p.popPose();
            SoulFire.sprite(p,glow,SoulFire.PLUME,hue,t,f*(gold ? .86 : .52),0,.218,0,.083,.37);
            SoulFire.sprite(p,glow,SoulFire.STAR,hue,t,f,0,.48,0,.14,.13);
        }
        p.popPose();
    }

    static final class Extension implements IClientItemExtensions {
        private final RitualSword sword;
        private SwordRenderer renderer;

        Extension(RitualSword sword) {
            this.sword = sword;
        }

        @Override
        public SwordRenderer getCustomRenderer() {
            if (renderer == null) renderer = new SwordRenderer(sword.name, BladeTexture.register(sword));
            return renderer;
        }

        @Override
        public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                               float partialTick, float equip, float swing) {
            return RitualEffects.transform(pose, player, arm, stack, partialTick, equip);
        }
    }
}
