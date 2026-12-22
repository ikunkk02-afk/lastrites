package com.shouyun.lastrites.mixin;

import com.shouyun.lastrites.CorpseSeal;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class SealMixin {
    @Inject(method = "isImmobile", at = @At("HEAD"), cancellable = true)
    private void lastrites$bound(CallbackInfoReturnable<Boolean> result) {
        if (CorpseSeal.bound((LivingEntity)(Object)this)) result.setReturnValue(true);
    }
}
