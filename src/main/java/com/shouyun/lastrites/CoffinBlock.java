package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

import java.util.Locale;

final class CoffinBlock extends DecorBlock.Multi implements EntityBlock {
    static final long HAUNTED_COOLDOWN = 1200L; // 60 seconds between nocturnal emergences

    enum Lid implements StringRepresentable {
        CLOSED, OPENING, OPEN, CLOSING;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    static final EnumProperty<Lid> LID = EnumProperty.create("lid", Lid.class);
    private static final VoxelShape BODY = box(0, 0, 0, 16, 13, 16);

    CoffinBlock(String name, int width, int height, int depth, double[] bounds) {
        super(name, width, height, depth, bounds);
        registerDefaultState(defaultBlockState().setValue(LID, Lid.CLOSED));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LID);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? new CoffinEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != LastRites.COFFIN.get() || state.getValue(PART) != 0) return null;
        return (lvl, pos, st, be) -> {
            if ((lvl.getGameTime() + pos.asLong()) % 40 == 0) {
                tickHaunted((ServerLevel) lvl, pos, st, (CoffinEntity) be);
            }
        };
    }

    // Old worlds already have the six baked sections but no block entity until first use.
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(LID) == Lid.CLOSED ? RenderShape.MODEL : RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = super.getShape(state, level, pos, context);
        return state.getValue(LID) == Lid.OPEN ? Shapes.join(shape, BODY, BooleanOp.AND) : shape;
    }

    private Vec3 center(BlockPos anchor, Direction facing) {
        return Vec3.atBottomCenterOf(anchor).lerp(Vec3.atBottomCenterOf(offset(anchor, facing, 5, 1)), .5)
                .add(0, .82, 0);
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (!next.is(this) && !level.isClientSide && state.getValue(PART)==0
                && level.getBlockEntity(pos) instanceof CoffinEntity c && !c.remains.isEmpty()) {
            popResource(level,pos,c.remains);
            c.remains=ItemStack.EMPTY;
        }
        super.onRemove(state,level,pos,next,moving);
    }

    private boolean occupied(Level level, Vec3 at) {
        return !level.getEntities((Entity) null, AABB.ofSize(at, 1, 1, 1),
                e -> e instanceof CoffinRest || e instanceof Jiangshi j && j.rising()).isEmpty();
    }

    private boolean isSelfResting(Player player, Vec3 at) {
        return player.getVehicle() instanceof CoffinRest rest && rest.position().distanceToSqr(at) < 1.0;
    }

    /** Haunted structure coffins release a Jiangshi only at night, never during daytime. */
    void tickHaunted(ServerLevel level, BlockPos anchor, BlockState state, CoffinEntity ce) {
        if (!ce.isHaunted() || ce.isSealed() || level.isDay()) return;
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;
        Vec3 at = center(anchor, state.getValue(FACING));
        if (!level.hasNearbyAlivePlayer(at.x, at.y, at.z, 14)) return;
        tryNightEmergence(level, anchor, state, ce);
    }

    boolean tryNightEmergence(ServerLevel level, BlockPos anchor, BlockState state, CoffinEntity ce) {
        if (!ce.isHaunted() || ce.isSealed() || level.isDay()) return false;
        if (level.getDifficulty() == Difficulty.PEACEFUL
                || level.getGameTime() < ce.nextEmergenceTick()) return false;
        Lid lid = state.getValue(LID);
        if (lid != Lid.CLOSED && lid != Lid.OPEN) return false;
        if (level.getEntitiesOfClass(Jiangshi.class, new AABB(anchor).inflate(18)).size() >= 2) return false;
        return emergeJiangshi(level, anchor, state, ce, false);
    }

    boolean emergeJiangshi(ServerLevel level, BlockPos anchor, BlockState state, CoffinEntity ce, boolean persistent) {
        Direction facing = state.getValue(FACING);
        Vec3 at = center(anchor, facing);
        Lid lid = state.getValue(LID);
        if ((lid != Lid.CLOSED && lid != Lid.OPEN) || occupied(level, at)
                || !level.noCollision(new AABB(at.add(-.4, .19, -.4), at.add(.4, 2.2, .4)))) {
            return false;
        }
        var mob = LastRites.JIANGSHI.get().create(level);
        if (mob == null) return false;
        boolean wasClosed = lid == Lid.CLOSED;
        if (wasClosed) {
            if (!changeLid(level, anchor, state, Lid.OPENING)) return false;
            level.scheduleTick(anchor, this, 14);
            level.gameEvent(null, GameEvent.CONTAINER_OPEN, anchor);
            level.playSound(null, anchor, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, .75f, .62f);
        }
        mob.moveTo(at.x, at.y + (wasClosed ? .19 : 0), at.z, facing.toYRot(), 0);
        mob.beginRise(wasClosed ? 14 : 0, persistent);
        if (!level.addFreshEntity(mob)) return false;
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 0.35, at.z, 14, 0.38, 0.25, 0.38, 0.02);
        level.playSound(null, anchor, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.85f, 0.7f);
        if (ce != null) {
            ce.setNextEmergenceTick(level.getGameTime() + HAUNTED_COOLDOWN);
        }
        return true;
    }

    void openOnDismount(Level level, BlockPos anyPartPos, BlockState state) {
        if (level.isClientSide) return;
        Direction facing = state.getValue(FACING);
        BlockPos anchor = offset(anyPartPos, facing, state.getValue(PART), -1);
        BlockState anchorState = level.getBlockState(anchor);
        if (!(anchorState.getBlock() instanceof CoffinBlock)) return;
        if (level.getBlockEntity(anchor) instanceof CoffinEntity ce && ce.isSealed()) return;
        Lid lid = anchorState.getValue(LID);
        if (lid == Lid.CLOSED || lid == Lid.CLOSING) {
            if (changeLid(level, anchor, anchorState, Lid.OPENING)) {
                level.scheduleTick(anchor, this, 14);
                level.playSound(null, anchor, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, .65f, .68f);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                             Player player, InteractionHand hand, BlockHitResult hit) {
        Direction facing = state.getValue(FACING);
        BlockPos anchor = offset(pos, facing, state.getValue(PART), -1);
        Vec3 at = center(anchor, facing);
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem soil
                && soil.getBlock().defaultBlockState().is(net.minecraft.tags.BlockTags.DIRT)
                && state.getValue(LID)==Lid.CLOSED && level.getBlockEntity(anchor) instanceof CoffinEntity grave
                && !grave.remains.isEmpty()) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (stack.is(LastRites.REMAINS.get())) {
            if (level instanceof ServerLevel server) Burial.insert(server,anchor,player,stack,occupied(level,at));
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.getItem() instanceof RitualProp incense && incense.name.equals("incense")) {
            if (level instanceof ServerLevel server) Procession.finish(server, anchor, player, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(BuiltInRegistries.ITEM.get(LastRites.id("bier")))) {
            if (level instanceof ServerLevel server)
                Procession.join(server, anchor, state.setValue(PART, 0), player, at, occupied(level, at));
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (isSelfResting(player, at)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (stack.getItem() instanceof RitualProp prop && prop.name.equals("nail")) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (!player.mayBuild() || !(level.getBlockEntity(anchor) instanceof CoffinEntity ce))
                return ItemInteractionResult.FAIL;
            if (state.getValue(LID) != Lid.CLOSED) {
                player.displayClientMessage(Component.translatable("lastrites.coffin.seal_closed"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (ce.isSealed()) {
                player.displayClientMessage(Component.translatable("lastrites.coffin.locked"), true);
                return ItemInteractionResult.CONSUME;
            }
            ce.setSealed(true);
            stack.consume(1, player);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CRIT, at.x, at.y + 0.15, at.z, 12, 0.45, 0.12, 0.45, 0.08);
            }
            level.playSound(null, anchor, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7f, 1.35f);
            player.displayClientMessage(Component.translatable("lastrites.coffin.sealed"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (!stack.is(LastRites.EGG.get())) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (level.getBlockEntity(anchor) instanceof CoffinEntity ce && ce.isSealed()) {
            level.playSound(null, anchor, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.7f, 0.65f);
            player.displayClientMessage(Component.translatable("lastrites.coffin.locked"), true);
            return ItemInteractionResult.FAIL;
        }
        Lid lid = state.getValue(LID);
        if ((lid != Lid.CLOSED && lid != Lid.OPEN) || level.getDifficulty() == Difficulty.PEACEFUL
                || !player.mayBuild() || occupied(level, at)
                || !level.noCollision(new AABB(at.add(-.4, .19, -.4), at.add(.4, 2.2, .4))))
            return ItemInteractionResult.FAIL;
        var mob = LastRites.JIANGSHI.get().create(level);
        if (mob == null) return ItemInteractionResult.FAIL;
        if (lid == Lid.CLOSED && useWithoutItem(state, level, pos, player, hit) == InteractionResult.FAIL)
            return ItemInteractionResult.FAIL;
        mob.moveTo(at.x, at.y + (lid == Lid.CLOSED ? .19 : 0), at.z, facing.toYRot(), 0);
        mob.beginRise(lid == Lid.CLOSED ? 14 : 0);
        if (!level.addFreshEntity(mob)) return ItemInteractionResult.FAIL;
        stack.consume(1, player);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Direction facing = state.getValue(FACING);
        BlockPos anchor = offset(pos, facing, state.getValue(PART), -1);
        if (level.isClientSide) return InteractionResult.SUCCESS;
        CoffinEntity ce = level.getBlockEntity(anchor) instanceof CoffinEntity found ? found : null;
        if (ce != null && ce.isSealed()) {
            if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty() && player.mayBuild()) {
                ce.setSealed(false);
                if (!player.hasInfiniteMaterials()) {
                    ItemStack nail = new ItemStack(BuiltInRegistries.ITEM.get(LastRites.id("nail")));
                    if (!player.getInventory().add(nail)) player.drop(nail, false);
                }
                level.playSound(null, anchor, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.75f, 1.15f);
                player.displayClientMessage(Component.translatable("lastrites.coffin.unsealed"), true);
            } else {
                level.playSound(null, anchor, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.75f, 0.65f);
                player.displayClientMessage(Component.translatable("lastrites.coffin.locked"), true);
            }
            return InteractionResult.CONSUME;
        }
        Lid lid = state.getValue(LID);
        if (lid == Lid.OPENING || lid == Lid.CLOSING) return InteractionResult.CONSUME;
        Vec3 at = center(anchor, facing);
        boolean selfResting = isSelfResting(player, at);
        if (!selfResting && occupied(level, at)) return InteractionResult.CONSUME;
        if ((ce==null || ce.remains.isEmpty()) && lid == Lid.OPEN && state.getValue(PART) >= 4 && player.getMainHandItem().isEmpty()
                && !player.isShiftKeyDown() && !player.isPassenger()) {
            var rest = LastRites.REST.get().create(level);
            if (rest == null || !level.noCollision(player, player.getBoundingBox().move(at.subtract(player.position()))))
                return InteractionResult.FAIL;
            rest.moveTo(at.x, at.y, at.z, facing.toYRot(), 0);
            if (!level.addFreshEntity(rest)) return InteractionResult.FAIL;
            if (!player.startRiding(rest, true)) {
                rest.discard();
                return InteractionResult.FAIL;
            }
            rest.positionRider(player);
            player.displayClientMessage(Component.translatable("lastrites.rest"), true);
            level.playSound(null, anchor, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, .6f, .7f);
            return InteractionResult.CONSUME;
        }
        boolean opening = lid == Lid.CLOSED;
        // If a player opens a haunted structure coffin at night, the Jiangshi stirs immediately.
        if (opening && !selfResting && ce != null && ce.isHaunted() && level instanceof ServerLevel server
                && !server.isDay() && server.getDifficulty() != Difficulty.PEACEFUL
                && server.getGameTime() >= ce.nextEmergenceTick()
                && !player.getMainHandItem().is(LastRites.EGG.get())
                && server.getEntitiesOfClass(Jiangshi.class, new AABB(anchor).inflate(18)).size() < 2
                && emergeJiangshi(server, anchor, state, ce, false)) {
            return InteractionResult.CONSUME;
        }
        if (!changeLid(level, anchor, state, opening ? Lid.OPENING : Lid.CLOSING)) return InteractionResult.FAIL;
        level.scheduleTick(anchor, this, opening ? 14 : 12);
        level.gameEvent(player, opening ? GameEvent.CONTAINER_OPEN : GameEvent.CONTAINER_CLOSE, anchor);
        if (opening && !selfResting && !player.getMainHandItem().is(LastRites.EGG.get())) {
            player.displayClientMessage(Component.translatable("lastrites.pillow"), true);
        }
        if (opening) level.playSound(null, anchor, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, .65f, .68f);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PART) != 0) return;
        if (state.getValue(LID) == Lid.OPENING) {
            changeLid(level, pos, state, Lid.OPEN);
        } else if (state.getValue(LID) == Lid.CLOSING && changeLid(level, pos, state, Lid.CLOSED)) {
            level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, .7f, .68f);
        }
    }

    private boolean changeLid(Level level, BlockPos anchor, BlockState state, Lid next) {
        // Validate every part before changing any, including across chunk boundaries.
        Direction facing = state.getValue(FACING);
        for (int i = 0; i < count; i++) {
            if (level.getBlockState(offset(anchor, facing, i, 1)) != state.setValue(PART, i)) return false;
        }
        BlockState updated = state.setValue(LID, next);
        for (int i = 0; i < count; i++) {
            level.setBlock(offset(anchor, facing, i, 1), updated.setValue(PART, i), UPDATE_CLIENTS);
        }
        return true;
    }
}
