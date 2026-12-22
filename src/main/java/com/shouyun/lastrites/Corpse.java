package com.shouyun.lastrites;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

final class Corpse extends Entity {
    private static final EntityDataAccessor<CompoundTag> IDENTITY=SynchedEntityData.defineId(Corpse.class,EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<CompoundTag> POSE=SynchedEntityData.defineId(Corpse.class,EntityDataSerializers.COMPOUND_TAG);
    BodyPhysics physics;
    Vec3[] previous;
    ResolvableProfile profile;
    private BlockPos grave;
    private int changedAt;
    private boolean wrapped;

    Corpse(EntityType<?> type,Level level) {
        super(type,level);
        noPhysics=true;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(IDENTITY,new CompoundTag());
        b.define(POSE,new CompoundTag());
    }

    static Corpse leave(ServerLevel level,LivingEntity victim) {
        if (victim.getY()<level.getMinBuildHeight()-8) return null;
        var body=LastRites.CORPSE.get().create(level);
        if (body==null) return null;
        var tag=new CompoundTag();
        tag.putBoolean("Villager",victim instanceof Villager);
        tag.putBoolean("Baby",victim.isBaby());
        tag.putString("Name",victim.getDisplayName().getString());
        tag.putUUID("Owner",victim.getUUID());
        if (victim instanceof Player player) {
            ResolvableProfile.CODEC.encodeStart(NbtOps.INSTANCE,new ResolvableProfile(player.getGameProfile()))
                    .result().ifPresent(t->tag.put("Profile",t));
        }
        body.entityData.set(IDENTITY,tag);
        body.physics.start(victim.position(),victim.yBodyRot,victim.getDeltaMovement());
        body.publish();
        return level.addFreshEntity(body)?body:null;
    }

    String owner() { return entityData.get(IDENTITY).getString("Name"); }
    UUID ownerId() { return entityData.get(IDENTITY).getUUID("Owner"); }

    void bind(GravestoneEntity g) {
        grave=g.getBlockPos().immutable();
        g.bodyId=getUUID();
        g.setChanged();
    }

    private void publish() {
        AABB bounds=physics.bounds();
        setPos(bounds.getCenter().x,bounds.minY,bounds.getCenter().z);
        setBoundingBox(bounds);
        entityData.set(POSE,physics.snapshot());
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (IDENTITY.equals(key)) {
            var tag=entityData.get(IDENTITY);
            physics=new BodyPhysics(tag.getBoolean("Villager"),tag.getBoolean("Baby"));
            if (tag.contains("Profile")) profile=ResolvableProfile.CODEC.parse(NbtOps.INSTANCE,tag.get("Profile")).result().orElse(null);
        }
        if (level().isClientSide && physics!=null && (POSE.equals(key) || IDENTITY.equals(key))) {
            if (physics.x[0]!=null) previous=physics.x.clone();
            if (physics.restore(entityData.get(POSE))) {
                changedAt=tickCount;
                setBoundingBox(physics.bounds());
            }
        }
    }

    Vec3 point(int i,float partial) {
        return previous==null ? physics.x[i] : previous[i].lerp(physics.x[i],Math.clamp(tickCount-changedAt+partial,0,1));
    }

    @Override protected AABB makeBoundingBox() {
        return physics!=null && physics.x[0]!=null?physics.bounds():super.makeBoundingBox();
    }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || physics==null || isRemoved()) return;
        if (tickCount%2==0) {
            for (var e:level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(.07),
                    e->e.isAlive() && !e.isSpectator())) {
                Vec3 v=e.position().subtract(e.xOld,e.yOld,e.zOld).multiply(1,0,1);
                if (v.horizontalDistanceSqr()<.0001) v=e.getDeltaMovement().multiply(1,0,1);
                if (v.horizontalDistanceSqr()<.0001 || v.horizontalDistanceSqr()>4) continue;
                for (var joint:physics.x) {
                    if (e.getBoundingBox().inflate(.19).contains(joint)) {
                        physics.impulse(v.normalize().scale(Math.min(.11,v.length()*.55)));
                        break;
                    }
                }
            }
        }
        if (physics.sleeping() && tickCount%10!=0) return;
        if (physics.step(level,this)) publish();
    }

    @Override public InteractionResult interact(Player p, InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if (!stack.is(Items.WHITE_CARPET) && !stack.isEmpty()) return InteractionResult.PASS;
        if (level() instanceof ServerLevel level && !wrapped && !isRemoved() && p.mayBuild()
                && !p.isSpectator() && level.mayInteract(p,blockPosition())) {
            if (stack.is(Items.WHITE_CARPET)) {
                wrapped=true;
                if (grave!=null && level.hasChunkAt(grave) && level.getBlockEntity(grave) instanceof GravestoneEntity g
                        && getUUID().equals(g.bodyId)) {
                    g.collected=true;
                    g.setHaunted(false);
                    g.setChanged();
                }
                Burial.wrap(p,stack,owner(),!physics.villager,ownerId());
                for (var pt:physics.x) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                        net.minecraft.core.particles.ParticleTypes.BLOCK,net.minecraft.world.level.block.Blocks.WHITE_WOOL.defaultBlockState()),
                        pt.x,pt.y+.09,pt.z,4,.09,.06,.09,.025);
                level.playSound(null,blockPosition(),SoundEvents.WOOL_PLACE,SoundSource.PLAYERS,.9f,.72f);
                discard();
            } else {
                Vec3 dir=position().subtract(p.position()).multiply(1,0,1).normalize();
                physics.impulse(dir.scale(p.isShiftKeyDown()?-.25:.22).add(0,.085,0));
                p.displayClientMessage(Component.translatable("lastrites.body.hint",owner()),true);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Identity",entityData.get(IDENTITY).copy());
        tag.put("Pose",entityData.get(POSE).copy());
        if (grave!=null) tag.putLong("Grave",grave.asLong());
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(IDENTITY,tag.getCompound("Identity"));
        if (tag.contains("Grave")) grave=BlockPos.of(tag.getLong("Grave"));
        if (physics==null || !physics.restore(tag.getCompound("Pose"))) {discard();return;}
        publish();
    }
}
