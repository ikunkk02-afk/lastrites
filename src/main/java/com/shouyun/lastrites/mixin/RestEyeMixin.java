package com.shouyun.lastrites.mixin;

import com.shouyun.lastrites.LastRitesClient;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class RestEyeMixin {
    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"), cancellable = true)
    private void lastrites$restEye(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity)(Object)this;
        if (self.level().isClientSide && self.isPassenger()) {
            Vec3 eye = cir.getReturnValue();
            Vec3 adjusted = LastRitesClient.restCamera(self, partialTick, eye);
            if (adjusted != eye) cir.setReturnValue(adjusted);
        }
    }
}
