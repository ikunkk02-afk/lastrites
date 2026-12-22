package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

final class RitualRenderer<T extends Entity> extends EntityRenderer<T> {
    private final BlockRenderDispatcher blocks;

    RitualRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks = context.getBlockRenderDispatcher();
        shadowRadius = .45f;
    }

    @Override public ResourceLocation getTextureLocation(T e) {
        return net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS;
    }

    @Override public void render(T e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        float time = (e.tickCount+partial)*.48f;
        if (e instanceof Effigy doll) {
            pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,doll.yBodyRotO,doll.yBodyRot)));
            float stride = doll.walkAnimation.speed(partial);
            pose.translate(0,.025+.02*Math.sin(time)+stride*.1*Math.abs(Math.sin(time)),0);
            pose.mulPose(Axis.ZP.rotationDegrees(stride*6*Mth.sin(time)));
            draw(doll.variant(),pose,buffers,light);
        } else if (e instanceof Procession bier) {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.translate(0,.02*Math.sin(time)-.25,0);
            pose.scale(1,1,1.28f);
            draw("bier",pose,buffers,light);
            pose.scale(1,1,1/1.28f);
            pose.translate(0,.35,0);
            draw(bier.variant(),pose,buffers,light);
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }

    private void draw(String id, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(BuiltInRegistries.BLOCK.get(LastRites.id(id)) instanceof DecorBlock b)) return;
        for (int i=0;i<b.count;i++) {
            var offset = b.offset(net.minecraft.core.BlockPos.ZERO,Direction.NORTH,i,1);
            pose.pushPose();
            pose.translate(offset.getX()-b.width*.5,offset.getY(),offset.getZ()-b.depth*.5);
            blocks.renderSingleBlock(b.defaultBlockState().setValue(DecorBlock.PART,i),pose,buffers,light,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
}
