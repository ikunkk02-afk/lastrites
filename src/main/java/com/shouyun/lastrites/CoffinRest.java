package com.shouyun.lastrites;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class CoffinRest extends Entity {
    CoffinRest(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override public boolean shouldRiderSit() { return false; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override protected void positionRider(Entity rider, MoveFunction move) {
        move.accept(rider, getX(), getY(), getZ());
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var state = level().getBlockState(blockPosition());
        if (state.getBlock() instanceof CoffinBlock coffin) {
            var lid = state.getValue(CoffinBlock.LID);
            if (lid == CoffinBlock.Lid.CLOSED || lid == CoffinBlock.Lid.CLOSING) {
                coffin.openOnDismount(level(), blockPosition(), state);
                return position().add(0, .24, 0);
            }
        }
        return position().add(0, .02, 0);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) return;
        var state = level().getBlockState(blockPosition());
        if (!isVehicle() || !(state.getBlock() instanceof CoffinBlock)) discard();
    }
}
