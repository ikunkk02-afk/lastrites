package com.shouyun.lastrites;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

import static com.shouyun.lastrites.DecorBlock.*;

final class Procession extends Entity {
    private static final EntityDataAccessor<String> MODEL = SynchedEntityData.defineId(Procession.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> BEARERS = SynchedEntityData.defineId(Procession.class, EntityDataSerializers.STRING);
    private final List<UUID> carriers = new ArrayList<>();
    private CompoundTag contents = new CompoundTag();
    private BlockPos origin = BlockPos.ZERO;
    private boolean music;

    Procession(net.minecraft.world.entity.EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(MODEL, "coffin_pine");
        data.define(BEARERS, "");
    }

    private void syncBearers() {
        entityData.set(BEARERS, carriers.size()<2 ? "" :
                carriers.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining(",")));
    }

    boolean carriedBy(Player p) { return entityData.get(BEARERS).contains(p.getStringUUID()); }
    String variant() { return entityData.get(MODEL); }
    @Override public boolean isPickable() { return true; }
    @Override public boolean shouldRiderSit() { return false; }
    @Override protected void positionRider(Entity rider, MoveFunction move) { move.accept(rider, getX(), getY()+.82, getZ()); }

    private static boolean ready(Player p) {
        return p != null && p.isAlive() && !p.isSpectator() && p.mayBuild() && !p.isPassenger()
                && p.isHolding(BuiltInRegistries.ITEM.get(LastRites.id("bier")));
    }
    private static void tell(Player p, String key) {
        p.displayClientMessage(Component.translatable("lastrites.bier."+key), true);
    }
    static void join(ServerLevel level, BlockPos base, BlockState state, Player p, Vec3 center, boolean occupied) {
        if (!ready(p) || !(level.getBlockEntity(base) instanceof CoffinEntity ce)) return;
        var block = (CoffinBlock)state.getBlock();
        Direction dir = state.getValue(FACING);
        if (state.getValue(CoffinBlock.LID) != CoffinBlock.Lid.CLOSED || ce.isHaunted()) {
            tell(p, "closed");
            return;
        }
        Player first = ce.waiting == null ? null : level.getPlayerByUUID(ce.waiting);
        if (!ready(first) || first.distanceToSqr(center)>16 || level.getGameTime()>ce.deadline || first == p) {
            ce.waiting = p.getUUID();
            ce.deadline = level.getGameTime()+400;
            tell(p, "wait");
            return;
        }
        if (first.distanceToSqr(p)>49) { tell(p, "near"); return; }
        for (int i=0;i<6;i++) {
            var at = block.offset(base, dir, i, 1);
            if (!level.mayInteract(p, at) || !level.mayInteract(first, at) || level.getBlockState(at)!=state.setValue(PART,i)) return;
        }
        var rests = level.getEntitiesOfClass(CoffinRest.class, AABB.ofSize(center,1,1,1));
        Entity rider = rests.isEmpty() ? null : rests.getFirst().getFirstPassenger();
        if (occupied && rider == null) return;
        var bier = LastRites.PROCESSION.get().create(level);
        if (bier == null) return;
        bier.entityData.set(MODEL, block.name);
        bier.contents = ce.saveWithoutMetadata(level.registryAccess());
        bier.origin = base;
        bier.moveTo(center.x, base.getY()+1.25, center.z, dir.toYRot(), 0);
        bier.carriers.add(first.getUUID());
        bier.carriers.add(p.getUUID());
        bier.syncBearers();
        if (!level.addFreshEntity(bier)) return;
        var remains=ce.remains;
        ce.remains=ItemStack.EMPTY; // The mobile copy owns the shroud during transport.
        if (!level.removeBlock(base, false)) { ce.remains=remains; bier.discard(); return; }
        if (rider != null) rider.startRiding(bier, true);
        tell(first, "lift");
        tell(p, "lift");
        level.playSound(null, base, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, .6f);
    }

    @Override public InteractionResult interact(Player p, InteractionHand hand) {
        if (p.isShiftKeyDown() && p.getItemInHand(hand).isEmpty() && p.mayBuild()) {
            if (level() instanceof ServerLevel server && carriers.isEmpty() && !land(server,p)) tell(p,"blocked");
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!ready(p)) return InteractionResult.PASS;
        if (!level().isClientSide && carriers.size()<4 && !carriers.contains(p.getUUID())) {
            carriers.add(p.getUUID());
            syncBearers();
            tell(p, carriers.size()==1 ? "wait" : "lift");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    static void music(ServerLevel level, Player p) {
        for (var bier : level.getEntitiesOfClass(Procession.class, p.getBoundingBox().inflate(10))) {
            if (bier.carriers.size()>=2) {
                bier.music = true;
                tell(p, "music");
            }
        }
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || carriers.isEmpty()) return;
        List<Player> group = carriers.stream().map(level::getPlayerByUUID).filter(Procession::ready)
                .filter(p -> p.distanceToSqr(this)<49).toList();
        if (group.size()!=carriers.size() || group.stream().anyMatch(Player::isShiftKeyDown)
                || group.stream().anyMatch(p -> p.distanceToSqr(group.getFirst())>49)) {
            if (!group.isEmpty() && land(level, group.getFirst())) return;
            carriers.clear();
            syncBearers();
            group.forEach(p -> tell(p,"blocked"));
            return;
        }
        if (group.size()<2) return;
        Vec3 middle = Vec3.ZERO;
        for (var p : group) middle = middle.add(p.position());
        middle = middle.scale(1.0/group.size());
        Vec3 axis = group.get(1).position().subtract(group.getFirst().position());
        if (axis.horizontalDistanceSqr()>.25) setYRot((float)Math.toDegrees(Math.atan2(-axis.x, axis.z)));
        setPos(middle.x, middle.y+1.22, middle.z);
        if (tickCount%8==0) level.sendParticles(music ? ParticleTypes.CHERRY_LEAVES : ParticleTypes.ASH,
                getX(), getY()+.6, getZ(), 3, .6, .2, .6, .02);
    }

    boolean land(ServerLevel level, Player p) {
        if (!(BuiltInRegistries.BLOCK.get(LastRites.id(variant())) instanceof CoffinBlock block)) return false;
        Direction dir = getDirection();
        BlockState state = block.defaultBlockState().setValue(FACING,dir);
        Vec3 corner = position().add(Vec3.atLowerCornerOf(dir.getNormal()))
                .subtract(Vec3.atLowerCornerOf(dir.getClockWise().getNormal()).scale(.5));
        BlockPos base = BlockPos.containing(corner.x, getY()-1.1, corner.z);
        for (int depth=0;depth<=3;depth++) {
            BlockPos at = base.below(depth);
            if (level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)) {
                if (place(level,p,block,state,at,dir)) return true;
                break;
            }
        }
        return false;
    }

    private boolean place(ServerLevel level, Player p, CoffinBlock block, BlockState state, BlockPos base, Direction dir) {
        for (int i=0;i<6;i++) {
            var at = block.offset(base,dir,i,1);
            if (!level.isInWorldBounds(at) || !level.getWorldBorder().isWithinBounds(at) || !level.mayInteract(p,at)
                    || !level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)
                    || !level.isUnobstructed(state.setValue(PART,i),at,CollisionContext.empty())) return false;
        }
        for (int i=0;i<6;i++) {
            var at = block.offset(base,dir,i,1);
            if (!level.getBlockState(at).isAir() || !level.setBlock(at,state.setValue(PART,i),3)) {
                if (i>0) level.removeBlock(base,false);
                return false;
            }
        }
        if (!(level.getBlockEntity(base) instanceof CoffinEntity ce)) {
            level.removeBlock(base,false);
            return false;
        }
        ce.loadWithComponents(contents,level.registryAccess());
        ce.delivered |= music && base.distSqr(origin)>=36;
        ce.syncContents();
        tell(p, ce.delivered ? "incense" : "land");
        Entity rider = getFirstPassenger();
        if (rider != null) {
            var rest = LastRites.REST.get().create(level);
            if (rest != null) {
                Vec3 center = Vec3.atBottomCenterOf(base).lerp(Vec3.atBottomCenterOf(block.offset(base,dir,5,1)),.5);
                rest.moveTo(center.x,center.y+.82,center.z,dir.toYRot(),0);
                if (level.addFreshEntity(rest) && !rider.startRiding(rest,true)) rest.discard();
            }
        }
        ejectPassengers();
        discard();
        level.playSound(null,base,SoundEvents.WOOD_PLACE,SoundSource.BLOCKS,1,.7f);
        return true;
    }

    static void finish(ServerLevel level, BlockPos base, Player p, ItemStack stack) {
        if (!(level.getBlockEntity(base) instanceof CoffinEntity ce) || !p.mayBuild() || !level.mayInteract(p,base)) return;
        if (!ce.delivered || ce.getBlockState().getValue(CoffinBlock.LID)!=CoffinBlock.Lid.CLOSED) {
            tell(p,"route");
            return;
        }
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-4,-2,-4),base.offset(4,3,4))) {
            if (level.getBlockEntity(pos) instanceof GravestoneEntity grave && level.mayInteract(p,pos)) {
                grave.setHaunted(false);
                ce.delivered = false;
                ce.setChanged();
                stack.consume(1,p);
                RitualWorld.lightIncense(level,base,600);
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,base.getX()+.5,base.getY()+1,base.getZ()+.5,40,.8,.4,.8,.03);
                for (var nearby : level.getEntitiesOfClass(Player.class,new AABB(base).inflate(10))) {
                    nearby.addEffect(new MobEffectInstance(MobEffects.REGENERATION,300,0));
                    tell(nearby,"done");
                }
                return;
            }
        }
        tell(p,"incense");
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Model", variant());
        tag.put("Contents", contents);
        tag.putLong("Origin", origin.asLong());
        tag.putBoolean("Music",music);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(MODEL,tag.getString("Model"));
        contents = tag.getCompound("Contents");
        origin = BlockPos.of(tag.getLong("Origin"));
        music = tag.getBoolean("Music");
    }
}
