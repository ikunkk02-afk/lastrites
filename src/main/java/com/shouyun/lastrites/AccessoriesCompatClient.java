package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wispforest.accessories.api.client.AccessoriesRendererRegistry;
import io.wispforest.accessories.api.client.AccessoryRenderer;
import io.wispforest.accessories.api.slot.SlotReference;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Client-side Accessories renderer bridge (loaded only when mod "accessories" is present). */
final class AccessoriesCompatClient {
    static void registerRenderers() {
        for (var entry : LastRites.CLOTHING) {
            Garment garment = entry.get();
            AccessoriesRendererRegistry.registerRenderer(garment, () -> new AccessoryRenderer() {
                @Override
                public <M extends LivingEntity> void render(
                        ItemStack stack, SlotReference reference, PoseStack pose,
                        EntityModel<M> model, MultiBufferSource buffers, int light,
                        float limbSwing, float limbSwingAmount, float partialTicks,
                        float ageInTicks, float netHeadYaw, float headPitch) {
                    LivingEntity entity = reference.entity();
                    if (entity.getItemBySlot(garment.getEquipmentSlot()).getItem() instanceof Garment) return;
                    if (!(model instanceof HumanoidModel<?> humanoid)) return;
                    var buffer = buffers.getBuffer(RenderType.armorCutoutNoCull(garment.skin));
                    CostumeMesh.draw(garment.outfit, garment.getEquipmentSlot(), humanoid, pose, buffer,
                            light, OverlayTexture.NO_OVERLAY, -1);
                }
            });
        }
    }
}
