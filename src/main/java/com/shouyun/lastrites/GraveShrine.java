package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

final class GraveShrine extends Block implements EntityBlock {
    GraveShrine() {
        super(Properties.of().strength(4, 12).lightLevel(s -> 6).noOcclusion()
                .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    }

    static final class Heart extends BlockEntity {
        long next;
        Heart(BlockPos p, BlockState state) { super(LastRites.HEART.get(), p, state); }
    }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState state) { return new Heart(p,state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        if (world.isClientSide || type != LastRites.HEART.get()) return null;
        return (level,p,s,be) -> {
            if ((level.getGameTime() + p.asLong()) % 40 == 0) awaken((ServerLevel)level,p,(Heart)be);
        };
    }

    static void awaken(ServerLevel level, BlockPos p, Heart heart) {
        if (level.isDay() || level.getDifficulty() == Difficulty.PEACEFUL || level.getGameTime() < heart.next
                || !level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)
                || !level.hasNearbyAlivePlayer(p.getX()+.5,p.getY(),p.getZ()+.5,12)
                || !level.hasChunksAt(p.offset(-5,0,-5),p.offset(5,0,5))) return;
        summon(level,p,heart);
    }

    static void summon(ServerLevel level, BlockPos p, Heart heart) {
        int count = level.getEntitiesOfClass(Jiangshi.class, new AABB(p).inflate(20)).size();
        for (var dir : new Direction[]{Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH}) {
            if (count >= 2) break;
            var at = p.relative(dir,3);
            if (!level.getBlockState(at.below()).isFaceSturdy(level,at.below(),net.minecraft.core.Direction.UP)
                    || !level.getFluidState(at).isEmpty()) continue;
            var mob = LastRites.JIANGSHI.get().create(level);
            mob.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,dir.getOpposite().toYRot(),0);
            if (!level.noCollision(mob) || !level.isUnobstructed(mob)) continue;
            mob.beginRise(count*9,false);
            if (level.addFreshEntity(mob)) {
                heart.next = level.getGameTime()+600;
                count++;
            }
        }
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            if (stack.getItem() instanceof Offering item && item.name.equals("ingot")
                    && stack.getCount() >= 2 && player.mayBuild() && level.mayInteract(player,p)) {
                if (level.setBlockAndUpdate(p,Blocks.SEA_LANTERN.defaultBlockState())) {
                    stack.consume(2,player);
                    RuinTracker.markRuinAt(server, p);
                    popResource(level,p.above(),new ItemStack(LastRites.HANDHELD.stream()
                            .filter(i -> i.getId().getPath().equals("cash_sword")).findFirst().orElseThrow().get()));
                    server.sendParticles(ParticleTypes.END_ROD,p.getX()+.5,p.getY()+1,p.getZ()+.5,48,.55,.35,.55,.08);
                    level.playSound(null,p,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,.8f,1.25f);
                    player.displayClientMessage(Component.translatable("lastrites.peace"),true);
                }
            } else player.displayClientMessage(Component.translatable("lastrites.ritual"),true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
