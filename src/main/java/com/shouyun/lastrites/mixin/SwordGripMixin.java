package com.shouyun.lastrites.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.shouyun.lastrites.LastRitesClient;
import com.shouyun.lastrites.RitualSword;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class SwordGripMixin {
    // The layer has placed its origin in the palm and pops the pose immediately after the item draw.
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void lastrites$turnWrist(LivingEntity wearer, ItemStack item, ItemDisplayContext view, HumanoidArm arm,
                                     PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (item.getItem() instanceof RitualSword) LastRitesClient.turnWrist(pose, wearer, arm);
    }
}
