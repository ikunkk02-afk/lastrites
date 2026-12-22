package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.network.PacketDistributor;

/** Memorial portrait block (`lastrites:photo`) supporting default art or monochrome player avatars. */
final class PhotoBlock extends DecorBlock implements EntityBlock {
    PhotoBlock(String name, int width, int height, int depth, double[] bounds) {
        super(name, width, height, depth, bounds);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PhotoEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Items.PLAYER_HEAD)) {
            if (!level.isClientSide && player.mayBuild() && level.getBlockEntity(pos) instanceof PhotoEntity pe) {
                ResolvableProfile profile = stack.get(DataComponents.PROFILE);
                if (profile != null) {
                    pe.setOwner(profile);
                    level.playSound(null, pos, SoundEvents.PAINTING_PLACE, SoundSource.BLOCKS, 0.75f, 1.0f);
                    String display = pe.ownerName().isEmpty() ? "?" : pe.ownerName();
                    player.displayClientMessage(Component.translatable("lastrites.photo.applied", display), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!player.mayBuild() || !(level.getBlockEntity(pos) instanceof PhotoEntity)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new PhotoEntity.OpenEditor(pos));
        }
        return InteractionResult.CONSUME;
    }
}
