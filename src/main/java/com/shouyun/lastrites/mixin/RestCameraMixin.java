package com.shouyun.lastrites.mixin;

import com.shouyun.lastrites.LastRitesClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class RestCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("RETURN"))
    private void lastrites$eye(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial,
                               CallbackInfo ci) {
        if (detached || !entity.isPassenger()) return;
        Vec3 eye = getPosition();
        Vec3 adjusted = LastRitesClient.restCamera(entity, partial, eye);
        if (adjusted != eye) setPosition(adjusted);
    }
}
