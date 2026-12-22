package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/** Gravestone block (`lastrites:stone`) with optional death-grave storage and haunted Jiangshi emergence. */
final class GravestoneBlock extends DecorBlock.Multi implements EntityBlock {
    GravestoneBlock(String name, int width, int height, int depth, double[] bounds) {
        super(name, width, height, depth, bounds);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == 0 ? new GravestoneEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != LastRites.GRAVESTONE.get() || state.getValue(PART) != 0) return null;
        return (lvl, pos, st, be) -> GravestoneEntity.tick((ServerLevel) lvl, pos, st, (GravestoneEntity) be);
    }

    private GravestoneEntity anchorEntity(Level level, BlockPos pos, BlockState state) {
        BlockPos anchor = offset(pos, state.getValue(FACING), state.getValue(PART), -1);
        return level.getBlockEntity(anchor) instanceof GravestoneEntity ge ? ge : null;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.WHITE_CARPET)) {
            if (level instanceof ServerLevel server) Burial.collect(server,anchorEntity(level,pos,state),player,stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        boolean ritualPacify = (stack.getItem() instanceof RitualProp p && (p.name.equals("incense") || p.name.equals("cinnabar")))
                || (stack.getItem() instanceof Offering o && (o.name.equals("joss") || o.name.equals("ingot") || o.name.equals("banknote")));
        if (ritualPacify && level instanceof ServerLevel server) {
            GravestoneEntity ge = anchorEntity(level, pos, state);
            if (ge != null && ge.isHaunted()) {
                ge.setHaunted(false);
                server.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        18, 0.35, 0.35, 0.35, 0.04);
                server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.85f, 1.2f);
                player.displayClientMessage(Component.translatable("lastrites.grave.pacified"), true);
                if (stack.getItem() instanceof Offering) {
                    stack.consume(1, player);
                    return ItemInteractionResult.CONSUME;
                }
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return player.getMainHandItem().isEmpty() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        GravestoneEntity ge = anchorEntity(level, pos, state);
        if (ge == null) return InteractionResult.PASS;
        if (ge.hasItems()) {
            ge.claimItems(player);
            server.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    12, 0.3, 0.3, 0.3, 0.03);
            server.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8f, 1.0f);
            player.displayClientMessage(Component.translatable("lastrites.grave.claimed", ge.ownerName()), true);
            return InteractionResult.CONSUME;
        }
        if (ge.isHaunted() && !player.isShiftKeyDown()) {
            if (ge.hasOwner()) {
                player.displayClientMessage(Component.translatable("lastrites.grave.haunted", ge.ownerName()), true);
                return InteractionResult.CONSUME;
            }
        }
        if (player.getMainHandItem().isEmpty() && player.mayBuild()) {
            if (player instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new GravestoneEntity.OpenEditor(ge.getBlockPos()));
            }
            return InteractionResult.CONSUME;
        }
        if (ge.hasOwner()) {
            player.displayClientMessage(Component.translatable(
                    ge.isHaunted() ? "lastrites.grave.haunted" : "lastrites.grave.resting", ge.ownerName()), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!level.isClientSide && state.getValue(PART) == 0 && !replacement.is(this)
                && level.getBlockEntity(pos) instanceof GravestoneEntity ge) {
            ge.dropAllItems(level, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}
