package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import java.util.Set;

/** Part zero is the front corner. Local X runs east and Z south when facing north. */
class DecorBlock extends Block {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty PART = IntegerProperty.create("part", 0, 11);
    final int width, height, depth, count;
    final String name;
    private final VoxelShape[][] boxes;

    DecorBlock(String name, int width, int height, int depth, double[] bounds) {
        super(Properties.of().strength(.7f).noOcclusion().sound(SoundType.WOOD)
                .pushReaction(PushReaction.BLOCK)
                .lightLevel(s -> switch (name) {
                    case "votive", "brazier", "lantern", "soul_lamp" -> 12;
                    case "candle", "paper_lotus" -> 9;
                    default -> 0;
                }));
        this.name = name;
        this.width = width;
        this.height = height;
        this.depth = depth;
        this.count = width * height * depth;
        boxes = new VoxelShape[count][4];
        for (int p = 0; p < count; ++p) {
            int i = p * 6;
            double x = bounds[i], z = bounds[i+2], X = bounds[i+3], Z = bounds[i+5];
            Direction d = Direction.NORTH;
            for (int j = 0; j < 4; j++, d = d.getClockWise()) {
                boxes[p][d.get2DDataValue()] = box(x, bounds[i+1], z, X, bounds[i+4], Z);
                double oldX = X, oldx = x;
                x = 16 - Z;
                X = 16 - z;
                z = oldx;
                Z = oldX;
            }
        }
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    static class Multi extends DecorBlock {
        Multi(String name, int width, int height, int depth, double[] bounds) {
            super(name, width, height, depth, bounds);
            registerDefaultState(defaultBlockState().setValue(PART, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PART);
        }
    }

    @Override protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    private int part(BlockState state) {
        return count == 1 ? 0 : state.getValue(PART);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return boxes[part(state) % count][state.getValue(FACING).get2DDataValue()];
    }

    BlockPos offset(BlockPos pos, Direction dir, int part, int sign) {
        return pos.relative(dir.getClockWise(), sign * (part % width))
                .relative(dir.getOpposite(), sign * (part / width % depth))
                .above(sign * (part / (width * depth)));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        Direction dir = context.getHorizontalDirection().getOpposite();
        BlockState anchor = defaultBlockState().setValue(FACING, dir);
        for (int i = 1; i < count; i++) {
            BlockPos target = offset(context.getClickedPos(), dir, i, 1);
            if (!level.isInWorldBounds(target) || !level.getWorldBorder().isWithinBounds(target)
                    || !level.getBlockState(target).isAir()
                    || (context.getPlayer() != null && !context.getPlayer().mayUseItemAt(target, context.getClickedFace(), context.getItemInHand()))
                    || !level.isUnobstructed(anchor.setValue(PART, i), target, CollisionContext.empty())) return null;
        }
        return anchor;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (level.isClientSide || part(state) != 0) return;
        for (int i = 1; i < count; ++i) {
            BlockPos at = offset(pos, state.getValue(FACING), i, 1);
            if (!level.getBlockState(at).isAir() || !level.setBlock(at, state.setValue(PART, i), UPDATE_ALL)) {
                level.removeBlock(pos, false);
                return;
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if ((name.equals("paper_boy") || name.equals("paper_girl")) &&
                stack.getItem() instanceof RitualProp pigment && pigment.name.equals("cinnabar")) {
            BlockPos base = offset(pos, state.getValue(FACING), part(state), -1);
            if (level instanceof ServerLevel server)
                Effigy.awaken(server, base, state.setValue(PART, 0), player, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (name.equals("brazier")) {
            String offer = null;
            if (stack.getItem() instanceof Offering o) offer = o.name;
            else if (stack.getItem() instanceof BlockItem bi && bi.getBlock() instanceof DecorBlock db && db.name.startsWith("paper_"))
                offer = db.name;
            if (offer != null) {
                if (level instanceof ServerLevel server) {
                    stack.consume(1, player);
                    server.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5, 18, 0.25, 0.18, 0.25, 0.04);
                    server.sendParticles(ParticleTypes.ASH, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 16, 0.3, 0.25, 0.3, 0.03);
                    server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 6, 0.15, 0.1, 0.15, 0.02);
                    server.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.75f, 1.05f);
                    if (offer.equals("ingot") || offer.equals("paper_house") || offer.equals("paper_chair") || offer.equals("paper_horse")) {
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, CostumeSystem.scaleRitualDuration(player, 200), 1));
                        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CostumeSystem.scaleRitualDuration(player, 400), 0));
                        player.addEffect(new MobEffectInstance(MobEffects.LUCK, CostumeSystem.scaleRitualDuration(player, 600), 0));
                    } else if (offer.equals("banknote") || offer.startsWith("paper_")) {
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, CostumeSystem.scaleRitualDuration(player, 240), 0));
                        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CostumeSystem.scaleRitualDuration(player, 240), 0));
                    } else {
                        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, CostumeSystem.scaleRitualDuration(player, 200), 0));
                    }
                    for (LivingEntity mob : server.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(10),
                            e -> RitualCombat.undead(e) && e.isAlive())) {
                        if (mob instanceof Mob m) {
                            m.setTarget(null);
                            m.getNavigation().stop();
                        }
                        mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                    }
                    player.displayClientMessage(Component.translatable("lastrites.brazier.burn"), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        if (stack.getItem() instanceof RitualProp prop) {
            if (prop.name.equals("incense") && Set.of("incense_burner", "altar", "tablet", "stone", "grave").contains(name)) {
                if (level instanceof ServerLevel server) {
                    RitualWorld.lightIncense(server, pos, CostumeSystem.scaleRitualDuration(player, 600));
                    stack.consume(1, player);
                    server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 8, 0.1, 0.1, 0.1, 0.02);
                    server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 6, 0.12, 0.06, 0.12, 0.01);
                    server.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8f, 1.15f);
                    player.displayClientMessage(Component.translatable("lastrites.incense.lit"), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (prop.name.equals("staff") && Set.of("grave", "stone", "tablet").contains(name)) {
                if (player.getCooldowns().isOnCooldown(prop)) return ItemInteractionResult.CONSUME;
                if (level instanceof ServerLevel server) {
                    server.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 10, 0.25, 0.2, 0.25, 0.02);
                    server.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 8, 0.3, 0.2, 0.3, 0.02);
                    server.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.85f, 0.72f);
                    server.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 0.7f, 1.1f);
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, CostumeSystem.scaleRitualDuration(player, 300), 0, true, false, true));
                    player.getCooldowns().addCooldown(prop, 40);
                    player.displayClientMessage(Component.translatable("lastrites.staff.tribute"), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (prop.name.equals("cinnabar") && (Set.of("stone", "tablet", "altar", "grave").contains(name) || name.startsWith("coffin_"))) {
                if (level instanceof ServerLevel server) {
                    stack.consume(1, player);
                    var red = new DustParticleOptions(new Vector3f(0.92f, 0.18f, 0.10f), 1.1f);
                    server.sendParticles(red, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 20, 0.35, 0.25, 0.35, 0.03);
                    server.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.75f, 1.35f);
                    for (LivingEntity mob : server.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(8),
                            e -> RitualCombat.undead(e) && e.isAlive())) {
                        if (mob instanceof Mob m) {
                            m.setTarget(null);
                            m.getNavigation().stop();
                        }
                        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
                    }
                    player.displayClientMessage(Component.translatable("lastrites.cinnabar.ward"), true);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        super.onRemove(state, level, pos, replacement, moving);
        if (level.isClientSide || count == 1 || replacement.is(this) || part(state) >= count) return;
        Direction dir = state.getValue(FACING);
        BlockPos anchor = offset(pos, dir, part(state), -1);
        // Non-anchor parts only notify the anchor. Its removal clears the other cells without duplicate drops.
        int start = part(state) == 0 ? 1 : 0;
        int end = start == 0 ? 1 : count;
        for (int p = start; p < end; ++p) {
            BlockPos at = offset(anchor, dir, p, 1);
            if (level.getBlockState(at) == state.setValue(PART, p)) level.removeBlock(at, false);
        }
    }
}
