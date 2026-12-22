package com.shouyun.lastrites;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

final class Effigy extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> GIRL = SynchedEntityData.defineId(Effigy.class, EntityDataSerializers.BOOLEAN);
    private UUID owner;
    private boolean stay;

    Effigy(EntityType<? extends Effigy> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }
    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 12).add(Attributes.MOVEMENT_SPEED, .31);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(GIRL, false);
    }
    String variant() { return entityData.get(GIRL) ? "paper_girl" : "paper_boy"; }
    @Override protected void registerGoals() { goalSelector.addGoal(0, new FloatGoal(this)); }

    static void awaken(ServerLevel level, BlockPos base, BlockState state, Player p, ItemStack stack) {
        if (!p.mayBuild() || !level.mayInteract(p, base) || !level.mayInteract(p, base.above())
                || level.getBlockState(base) != state || level.getBlockState(base.above()) != state.setValue(DecorBlock.PART, 1)) return;
        Effigy doll = LastRites.EFFIGY.get().create(level);
        if (doll == null) return;
        doll.owner = p.getUUID();
        doll.entityData.set(GIRL, ((DecorBlock)state.getBlock()).name.equals("paper_girl"));
        doll.moveTo(base.getX()+.5, base.getY(), base.getZ()+.5, state.getValue(DecorBlock.FACING).toYRot(), 0);
        if (!level.addFreshEntity(doll)) return;
        if (!level.removeBlock(base, false)) { doll.discard(); return; }
        stack.consume(1, p);
        doll.burst(level);
        p.displayClientMessage(Component.translatable("lastrites.doll.follow"), true);
    }

    private void burst(ServerLevel level) {
        level.sendParticles(ParticleTypes.ENCHANT, getX(), getY()+1, getZ(), 35, .3, .6, .3, .35);
        level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1, .8f);
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        Player p = owner == null ? null : level().getPlayerByUUID(owner);
        if (p == null || stay || !p.isAlive()) { getNavigation().stop(); return; }
        getLookControl().setLookAt(p, 30, 30);
        if (distanceToSqr(p) < 7) getNavigation().stop();
        else if (tickCount % 8 == 0) getNavigation().moveTo(p, 1.2);
    }

    @Override protected InteractionResult mobInteract(Player p, InteractionHand hand) {
        if (!p.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (level() instanceof ServerLevel server && p.getUUID().equals(owner)) {
            if (p.isShiftKeyDown()) {
                spawnAtLocation(BuiltInRegistries.ITEM.get(LastRites.id(variant())));
                discard();
            } else {
                stay = !stay;
                p.displayClientMessage(Component.translatable(stay ? "lastrites.doll.stay" : "lastrites.doll.follow"), true);
                burst(server);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    static void sacrifice(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof Player p) || !(p.level() instanceof ServerLevel level)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        level.getEntitiesOfClass(Effigy.class, p.getBoundingBox().inflate(8),
                d -> d.isAlive() && p.getUUID().equals(d.owner) && d.distanceToSqr(p) <= 64)
                .stream().min(Comparator.comparingDouble(d -> d.distanceToSqr(p))).ifPresent(d -> {
                    event.setCanceled(true);
                    d.burst(level);
                    level.sendParticles(ParticleTypes.ASH, d.getX(), d.getY()+1, d.getZ(), 50, .4, .6, .4, .05);
                    d.discard();
                    p.setHealth(Math.min(6, p.getMaxHealth()));
                    p.clearFire();
                    p.fallDistance = 0;
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 1));
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4));
                    level.broadcastEntityEvent(p, (byte)35);
                    p.displayClientMessage(Component.translatable("lastrites.doll.save"), true);
                });
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putBoolean("Stay", stay);
        tag.putBoolean("Girl", entityData.get(GIRL));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
        stay = tag.getBoolean("Stay");
        entityData.set(GIRL, tag.getBoolean("Girl"));
    }
}
