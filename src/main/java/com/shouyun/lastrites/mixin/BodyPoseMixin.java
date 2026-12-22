package com.shouyun.lastrites.mixin;

import com.shouyun.lastrites.LastRitesClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class BodyPoseMixin {
    @Inject(method = "setupAttackAnimation", at = @At("HEAD"), cancellable = true)
    private void lastrites$attack(LivingEntity entity, float age, CallbackInfo ci) {
        if (LastRitesClient.attackPose((HumanoidModel<?>)(Object)this, entity, age)) ci.cancel();
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("RETURN"))
    private void lastrites$pose(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch,
                                CallbackInfo ci) {
        LastRitesClient.animateBody((HumanoidModel<?>)(Object)this, entity);
    }
}
