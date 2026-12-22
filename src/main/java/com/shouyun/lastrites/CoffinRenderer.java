package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

final class CoffinRenderer extends GeoBlockRenderer<CoffinEntity> {
    CoffinRenderer() {
        super(new DefaultedBlockGeoModel<CoffinEntity>(LastRites.id("coffin")) {
            @Override
            public ResourceLocation getModelResource(CoffinEntity coffin) {
                return LastRites.id("geo/block/" + coffin.variant() + ".geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(CoffinEntity coffin) {
                return LastRites.id("textures/props/" + coffin.variant() + ".png");
            }
        });
    }

    @Override
    public void render(CoffinEntity coffin, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (coffin.getBlockState().getValue(CoffinBlock.LID) != CoffinBlock.Lid.CLOSED)
            super.render(coffin, partialTick, pose, buffers, light, overlay);
        if (!coffin.remains.isEmpty() && coffin.getBlockState().getValue(CoffinBlock.LID)==CoffinBlock.Lid.OPEN) {
            Direction dir=getFacing(coffin);
            pose.pushPose();
            pose.translate(.5-dir.getStepX()+.5*dir.getClockWise().getStepX(),.54,
                    .5-dir.getStepZ()+.5*dir.getClockWise().getStepZ());
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-dir.toYRot()));
            pose.scale(2.5f,2.5f,2.5f);
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(coffin.remains,
                    net.minecraft.world.item.ItemDisplayContext.NONE,light,overlay,pose,buffers,coffin.getLevel(),0);
            pose.popPose();
        }
    }

    @Override
    protected void rotateBlock(Direction facing, PoseStack pose) {
        super.rotateBlock(facing, pose);
        // The block entity sits in the front corner of the 2 x 3 footprint.
        pose.translate(.5, 0, 1);
    }

    @Override
    public AABB getRenderBoundingBox(CoffinEntity coffin) {
        var pos = coffin.getBlockPos();
        var facing = getFacing(coffin);
        var opposite = pos.relative(facing.getClockWise()).relative(facing.getOpposite(), 2);
        return new AABB(pos).minmax(new AABB(opposite)).inflate(.4, 0, .4).expandTowards(0, 1.4, 0);
    }
}
