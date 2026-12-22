package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Places a gravestone when a player or villager dies, storing player drops and stirring Jiangshi if left uncleared. */
final class DeathGraveHandler {
    private static final Map<UUID, BlockPos> PENDING_PLAYER_GRAVES = new HashMap<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DeathGraveHandler::onDeath);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, DeathGraveHandler::onDrops);
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) return;
        boolean isPlayer = entity instanceof ServerPlayer;
        boolean isVillager = entity instanceof Villager;
        if (!isPlayer && !isVillager) return;

        if (isPlayer) PENDING_PLAYER_GRAVES.remove(entity.getUUID());
        Corpse body=Corpse.leave(level,entity);
        var source=event.getSource().getSourcePosition();
        if (body!=null && source!=null) {
            var away=entity.position().subtract(source).multiply(1,0,1).normalize();
            body.physics.impulse(away.scale(.17).add(0,.07,0));
        }
        BlockPos place = findGravePos(level, entity.blockPosition());
        if (place == null) return;

        GravestoneBlock stone = (GravestoneBlock) LastRites.DECOR.stream()
                .map(b -> b.get())
                .filter(GravestoneBlock.class::isInstance)
                .findFirst().orElse(null);
        if (stone == null) return;

        Direction facing = entity.getDirection().getOpposite();
        if (facing.getAxis().isVertical()) facing = Direction.NORTH;

        BlockState bottom = stone.defaultBlockState().setValue(DecorBlock.FACING, facing).setValue(DecorBlock.PART, 0);
        BlockState top = bottom.setValue(DecorBlock.PART, 1);
        if (!level.setBlock(place, bottom, 3)) return;
        if (!level.setBlock(place.above(), top, 3)) {
            level.removeBlock(place, false);
            return;
        }
        if (level.getBlockEntity(place) instanceof GravestoneEntity ge) {
            String ownerName = entity.getDisplayName().getString();
            ge.setupDeath(ownerName, isPlayer ? entity.getUUID() : null, level.getGameTime(), GravestoneEntity.DEFAULT_HAUNT_DELAY);
            if (body!=null) body.bind(ge);
            // Burial 4pc guarantees the fallen player's gravestone starts peacefully at rest
            if (isPlayer && CostumeSystem.has4(entity, "burial")) {
                ge.setHaunted(false);
            }
        }
        level.sendParticles(ParticleTypes.SOUL, place.getX() + 0.5, place.getY() + 1.0, place.getZ() + 0.5,
                14, 0.3, 0.4, 0.3, 0.02);
        if (entity instanceof ServerPlayer sp) {
            PENDING_PLAYER_GRAVES.put(sp.getUUID(), place.immutable());
            sp.sendSystemMessage(Component.translatable("lastrites.grave.created", place.getX(), place.getY(), place.getZ()));
        }
    }

    private static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        BlockPos gravePos = PENDING_PLAYER_GRAVES.remove(sp.getUUID());
        if (gravePos == null || !(sp.level() instanceof ServerLevel level)) return;
        if (!(level.getBlockEntity(gravePos) instanceof GravestoneEntity ge)) return;
        if (event.getDrops().isEmpty()) return;
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            if (!stack.isEmpty()) ge.addItem(stack);
        }
        event.getDrops().clear();
    }

    private static BlockPos findGravePos(ServerLevel level, BlockPos origin) {
        int minY = level.getMinBuildHeight() + 1;
        int maxY = level.getMaxBuildHeight() - 3;
        if (origin.getY() < minY || origin.getY() > maxY) return null;
        // Keep the death spot clear so the falling body does not start inside the stone.
        for (int r : new int[]{2,1}) {
            for (int dy : new int[]{0, 1, -1}) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        BlockPos cand = origin.offset(dx, dy, dz);
                        if (cand.getY() < minY || cand.getY() > maxY) continue;
                        if (canPlaceAt(level, cand)) return cand;
                    }
                }
            }
        }
        return null;
    }

    private static boolean canPlaceAt(ServerLevel level, BlockPos pos) {
        BlockState b0 = level.getBlockState(pos);
        BlockState b1 = level.getBlockState(pos.above());
        if (!(b0.isAir() || b0.canBeReplaced()) || !(b1.isAir() || b1.canBeReplaced())) return false;
        if (!level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty()) return false;
        BlockState below = level.getBlockState(pos.below());
        return !below.isAir() && below.isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
