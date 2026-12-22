package com.shouyun.lastrites.mixin;

import com.shouyun.lastrites.RitualSword;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class SwordSweepMixin {
    // In 1.21.1 sweepAttack only emits the white particle. Damage and sound run in Player.attack.
    @Inject(method = "sweepAttack", at = @At("HEAD"), cancellable = true)
    private void lastrites$sweepParticle(CallbackInfo ci) {
        if (((Player)(Object)this).getMainHandItem().getItem() instanceof RitualSword) ci.cancel();
    }
}
