package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/** Client-side Curios renderer bridge (loaded only when mod "curios" is present). */
final class CuriosCompatClient {
    static void registerRenderers() {
        for (var entry : LastRites.CLOTHING) {
            Garment garment = entry.get();
            CuriosRendererRegistry.register(garment, () -> new ICurioRenderer() {
                @Override
                public <T extends LivingEntity, M extends EntityModel<T>> void render(
                        ItemStack stack, SlotContext slotContext, PoseStack pose,
                        RenderLayerParent<T, M> renderLayerParent, MultiBufferSource buffers,
                        int light, float limbSwing, float limbSwingAmount, float partialTicks,
                        float ageInTicks, float netHeadYaw, float headPitch) {
                    if (!slotContext.visible()) return;
                    LivingEntity entity = slotContext.entity();
                    if (entity.getItemBySlot(garment.getEquipmentSlot()).getItem() instanceof Garment) return;
                    if (!(renderLayerParent.getModel() instanceof HumanoidModel<?> humanoid)) return;
                    var buffer = buffers.getBuffer(RenderType.armorCutoutNoCull(garment.skin));
                    CostumeMesh.draw(garment.outfit, garment.getEquipmentSlot(), humanoid, pose, buffer,
                            light, OverlayTexture.NO_OVERLAY, -1);
                }
            });
        }
    }
}
