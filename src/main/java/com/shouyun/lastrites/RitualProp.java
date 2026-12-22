package com.shouyun.lastrites;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.List;

/** Interactive funeral instruments, Taoist tools, and ritual consumables. */
final class RitualProp extends Item {
    private static final ResourceKey<Structure> GRAVEYARD_KEY =
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("graveyard"));
    private static final ResourceKey<Structure> MORTUARY_KEY =
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("mortuary"));
    private static final ResourceKey<Structure> MOURNING_HALL_KEY =
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("mourning_hall"));
    private static final DustParticleOptions BLOOD_MIST = new DustParticleOptions(new Vector3f(0.55f, 0.04f, 0.04f), 1.15f);
    private static final DustParticleOptions CINNABAR_DUST = new DustParticleOptions(new Vector3f(0.92f, 0.18f, 0.10f), 1.0f);
    private static final DustParticleOptions RICE_DUST = new DustParticleOptions(new Vector3f(0.96f, 0.94f, 0.85f), 0.85f);
    private static final DustParticleOptions GOLD_RAY = new DustParticleOptions(new Vector3f(1.0f, 0.86f, 0.25f), 1.0f);

    final String name;

    RitualProp(String name) {
        super(new Properties());
        this.name = name;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("lastrites.prop." + name).withStyle(ChatFormatting.GOLD));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        BlockPos soil=context.getClickedPos();
        if ((name.equals("bell") || name.equals("compass")) && level.getBlockState(soil).is(net.minecraft.tags.BlockTags.DIRT)
                && level.getBlockState(soil.below()).getBlock() instanceof CoffinBlock) {
            if (level instanceof ServerLevel server) Burial.ring(server,soil,player,name.equals("compass"));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (name.equals("ink_box")) {
            if (player.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;
            if (level instanceof ServerLevel server) {
                Vec3 hit = context.getClickLocation().add(Vec3.atLowerCornerOf(context.getClickedFace().getNormal()).scale(0.15));
                Vec3 start = RitualWorld.pollAnchor(player, server);
                if (start == null || player.isShiftKeyDown()) {
                    RitualWorld.setAnchor(player, server, hit);
                    server.sendParticles(CINNABAR_DUST, hit.x, hit.y, hit.z, 10, 0.08, 0.08, 0.08, 0.01);
                    server.playSound(null, context.getClickedPos(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 0.7f, 1.35f);
                    player.displayClientMessage(Component.translatable("lastrites.ink.start"), true);
                } else {
                    double dist = start.distanceTo(hit);
                    if (dist < 0.6 || dist > 12.5) {
                        RitualWorld.setAnchor(player, server, hit);
                        player.displayClientMessage(Component.translatable("lastrites.ink.range"), true);
                    } else {
                        RitualWorld.clearAnchor(player);
                        RitualWorld.addInkLine(server, start, hit, 300, player);
                        server.playSound(null, context.getClickedPos(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.65f, 1.55f);
                        player.displayClientMessage(Component.translatable("lastrites.ink.snap"), true);
                        player.getCooldowns().addCooldown(this, 30);
                    }
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (!(level instanceof ServerLevel server)) {
            return InteractionResultHolder.success(stack);
        }
        boolean used = switch (name) {
            case "suona" -> useSuona(server, player);
            case "bell" -> useBell(server, player);
            case "gong" -> useGong(server, player);
            case "cymbals" -> useCymbals(server, player);
            case "drum" -> useDrum(server, player);
            case "wooden_fish" -> useWoodenFish(server, player);
            case "compass" -> useCompass(server, player);
            case "mirror" -> useMirror(server, player);
            case "banner" -> useBanner(server, player);
            case "staff" -> useStaff(server, player);
            case "ink_box" -> useInkQuick(server, player);
            case "rice" -> useRice(server, player, stack);
            case "blood" -> useBlood(server, player, stack);
            case "cinnabar" -> useCinnabar(server, player, hand, stack);
            case "nail" -> useNailCombat(server, player, stack);
            case "incense" -> useIncenseHand(server, player, stack);
            default -> false;
        };
        if (!used) return InteractionResultHolder.fail(stack);
        return InteractionResultHolder.consume(stack);
    }

    private float pitchFromLook(Player player, float base) {
        return Math.clamp(base - player.getXRot() / 180f * 0.45f, 0.55f, 1.95f);
    }

    private boolean useSuona(ServerLevel level, Player player) {
        Procession.music(level, player);
        float pitch = pitchFromLook(player, 1.38f);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1.0f, pitch);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.65f, pitch * 1.12f);
        Vec3 front = player.getEyePosition().add(player.getLookAngle().scale(0.8));
        level.sendParticles(ParticleTypes.NOTE, front.x, front.y, front.z, 8, 0.45, 0.35, 0.45, 0.1);
        AABB area = player.getBoundingBox().inflate(CostumeSystem.scaleRitualRange(player, 8));
        int dur = CostumeSystem.scaleRitualDuration(player, 160);
        applyToSelfAndAllies(level, player, area, ally -> {
            ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, dur, 0));
            ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, dur, 0));
        });
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area, e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
        }
        CostumeSystem.onRitualInstrumentUsed(level, player);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 60));
        return true;
    }

    private boolean useBell(ServerLevel level, Player player) {
        if (Escort.ring(level, player)) return true;
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.85f, 1.65f);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.45f);
        Vec3 pos = player.getEyePosition().add(player.getLookAngle().scale(0.6));
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z, 12, 0.4, 0.25, 0.4, 0.03);
        level.sendParticles(ParticleTypes.NOTE, pos.x, pos.y + 0.2, pos.z, 4, 0.3, 0.2, 0.3, 0.05);
        AABB area = player.getBoundingBox().inflate(CostumeSystem.scaleRitualRange(player, 14));
        boolean calm = player.isShiftKeyDown();
        Vec3 lure = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(3.5));
        int affected = 0;
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area, e -> RitualCombat.undead(e) && e.isAlive())) {
            affected++;
            if (calm) {
                if (mob instanceof Mob m) {
                    m.setTarget(null);
                    m.getNavigation().stop();
                }
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getEyeY(), mob.getZ(), 4, 0.2, 0.2, 0.2, 0.02);
            } else {
                mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1));
                if (!CorpseSeal.bound(mob) && mob instanceof Mob m) {
                    m.getNavigation().moveTo(lure.x, player.getY(), lure.z, 1.05);
                }
            }
        }
        player.displayClientMessage(Component.translatable(calm ? "lastrites.bell.calm" : "lastrites.bell.lure", affected), true);
        CostumeSystem.onRitualInstrumentUsed(level, player);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 40));
        return true;
    }

    private boolean useGong(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.15f, 0.62f);
        level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 0.78f);
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16.0;
            level.sendParticles(ParticleTypes.CLOUD, player.getX() + Math.cos(a) * 1.4, player.getY() + 0.8,
                    player.getZ() + Math.sin(a) * 1.4, 1, Math.cos(a) * 0.25, 0.02, Math.sin(a) * 0.25, 0.12);
        }
        AABB area = player.getBoundingBox().inflate(CostumeSystem.scaleRitualRange(player, 6));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area, e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.knockback(1.25, player.getX() - mob.getX(), player.getZ() - mob.getZ());
            mob.hurtMarked = true;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
            if (mob instanceof Jiangshi j) j.interruptStrike();
            RitualCombat.hurtRitual(level, player, mob, 4f);
        }
        CostumeSystem.onRitualInstrumentUsed(level, player);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 50));
        return true;
    }

    private boolean useCymbals(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.85f);
        level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.35f);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getEyeY() - 0.1, player.getZ(), 16, 0.7, 0.4, 0.7, 0.06);
        AABB area = player.getBoundingBox().inflate(CostumeSystem.scaleRitualRange(player, 6));
        applyToSelfAndAllies(level, player, area, ally -> {
            ally.removeEffect(MobEffects.DARKNESS);
            ally.removeEffect(MobEffects.BLINDNESS);
            ally.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            ally.removeEffect(MobEffects.DIG_SLOWDOWN);
            ally.removeEffect(MobEffects.WEAKNESS);
        });
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area, e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, CostumeSystem.scaleRitualDuration(player, 80), 0));
        }
        CostumeSystem.onRitualInstrumentUsed(level, player);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 50));
        return true;
    }

    private boolean useDrum(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 1.2f, 0.72f);
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.25f, 1.65f);
        level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.4, player.getZ(), 18, 0.8, 0.2, 0.8, 0.05);
        AABB area = player.getBoundingBox().inflate(CostumeSystem.scaleRitualRange(player, 8));
        int dur = CostumeSystem.scaleRitualDuration(player, 160);
        applyToSelfAndAllies(level, player, area, ally ->
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, dur, 0)));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6),
                e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0));
        }
        CostumeSystem.onRitualInstrumentUsed(level, player);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 60));
        return true;
    }

    private boolean useWoodenFish(ServerLevel level, Player player) {
        float pitch = pitchFromLook(player, 1.05f);
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.85f, pitch);
        level.playSound(null, player.blockPosition(), SoundEvents.WOODEN_BUTTON_CLICK_ON, SoundSource.PLAYERS, 0.75f, pitch * 0.85f);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getEyeY(), player.getZ(), 6, 0.35, 0.25, 0.35, 0.02);
        if (player.getHealth() < player.getMaxHealth()) {
            player.heal(1.5f);
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, false, true));
        }
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8),
                e -> RitualCombat.undead(e) && e.isAlive() && (CorpseSeal.bound(e) || e.getHealth() <= 6f))) {
            RitualCombat.hurtRitual(level, player, mob, 2f);
            level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getEyeY(), mob.getZ(), 5, 0.25, 0.25, 0.25, 0.03);
        }
        player.displayClientMessage(Component.translatable("lastrites.wooden_fish.chant"), true);
        CostumeSystem.onRitualInstrumentUsed(level, player);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 25));
        return true;
    }

    private boolean useCompass(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 0.9f, 1.15f);
        if (player.isShiftKeyDown()) {
            FengShui.report(level,player);
            player.getCooldowns().addCooldown(this,15);
            return true;
        }
        // First check nearby Jiangshi within 32 blocks (cheap entity check, avoids structure scan when close).
        var nearJiangshi = level.getEntitiesOfClass(Jiangshi.class, player.getBoundingBox().inflate(32), LivingEntity::isAlive)
                .stream().min(Comparator.comparingDouble(j -> j.distanceToSqr(player))).orElse(null);
        Vec3 targetVec = null;
        if (nearJiangshi != null && nearJiangshi.distanceToSqr(player) < 20 * 20) {
            targetVec = nearJiangshi.getEyePosition();
            int dist = (int) Math.round(nearJiangshi.distanceTo(player));
            Component dir = cardinal(nearJiangshi.getX() - player.getX(), nearJiangshi.getZ() - player.getZ());
            player.displayClientMessage(Component.translatable("lastrites.compass.jiangshi", dir, dist), true);
        } else {
            // Search outward for the nearest unlooted ritual site (skipping ruins whose chests were opened).
            var pair = RuinTracker.findNearestUnlooted(level, player.blockPosition(), 64);
            if (pair != null) {
                BlockPos found = pair.getFirst();
                boolean isHall = pair.getSecond().is(MOURNING_HALL_KEY);
                targetVec = Vec3.atCenterOf(found);
                int dist = (int) Math.round(Math.hypot(found.getX() - player.getX(), found.getZ() - player.getZ()));
                Component dir = cardinal(found.getX() - player.getX(), found.getZ() - player.getZ());
                player.displayClientMessage(Component.translatable(
                        pair.getSecond().is(MORTUARY_KEY) ? "lastrites.compass.mortuary" : isHall ? "lastrites.compass.hall" : "lastrites.compass.graveyard", dir, dist), true);
            } else if (nearJiangshi != null) {
                targetVec = nearJiangshi.getEyePosition();
                int dist = (int) Math.round(nearJiangshi.distanceTo(player));
                Component dir = cardinal(nearJiangshi.getX() - player.getX(), nearJiangshi.getZ() - player.getZ());
                player.displayClientMessage(Component.translatable("lastrites.compass.jiangshi", dir, dist), true);
            } else {
                player.displayClientMessage(Component.translatable("lastrites.compass.none"), true);
            }
        }
        if (targetVec != null) {
            Vec3 eye = player.getEyePosition().add(0, -0.2, 0);
            Vec3 step = targetVec.subtract(eye).multiply(1, 0, 1);
            if (step.lengthSqr() > 1e-4) {
                Vec3 norm = step.normalize();
                for (int i = 1; i <= 8; i++) {
                    Vec3 p = eye.add(norm.scale(i * 0.65));
                    level.sendParticles(GOLD_RAY, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
                }
            }
        }
        player.getCooldowns().addCooldown(this, 40);
        return true;
    }

    private boolean useMirror(ServerLevel level, Player player) {
        boolean sunlit = level.isDay() && level.canSeeSky(player.blockPosition().above());
        boolean taoist4 = CostumeSystem.has4(player, "taoist");
        float damage = (sunlit ? 8f : 5f) + (taoist4 ? 2f : 0f);
        int fireSec = (sunlit ? 6 : 4) + (taoist4 ? 2 : 0);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6f, sunlit ? 1.6f : 1.25f);
        Vec3 eye = player.getEyePosition();
        Vec3 aim = player.getLookAngle();
        for (int i = 1; i <= 14; i++) {
            Vec3 p = eye.add(aim.scale(i * 0.65));
            level.sendParticles(GOLD_RAY, p.x, p.y, p.z, sunlit ? 2 : 1, 0.06, 0.06, 0.06, 0.0);
        }
        double cos = Math.cos(Math.toRadians(24));
        var targets = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10),
                mob -> RitualCombat.undead(mob) && mob.isAlive() && player.canAttack(mob)
                        && mob.distanceToSqr(player) <= 100
                        && mob.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= cos
                        && player.hasLineOfSight(mob));
        int hits = 0;
        for (LivingEntity mob : targets) {
            RitualCombat.hurtRitual(level, player, mob, damage);
            mob.igniteForSeconds(fireSec);
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0));
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
            level.sendParticles(ParticleTypes.FLAME, mob.getX(), mob.getEyeY(), mob.getZ(), 10, 0.25, 0.35, 0.25, 0.04);
            if (++hits >= 3) break;
        }
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 35));
        return true;
    }

    private boolean useBanner(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0f, 0.9f);
        if (player.isShiftKeyDown()) {
            AABB area = player.getBoundingBox().inflate(8);
            applyToSelfAndAllies(level, player, area, ally ->
                    ally.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false, true)));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 24, 1.2, 0.6, 1.2, 0.02);
            player.displayClientMessage(Component.translatable("lastrites.banner.sight"), true);
        } else {
            Vec3 eye = player.getEyePosition();
            Vec3 aim = player.getLookAngle();
            Vec3 pullTo = player.position().add(aim.multiply(1, 0, 1).normalize().scale(3.0));
            double cos = Math.cos(Math.toRadians(36));
            for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(12),
                    e -> RitualCombat.undead(e) && e.isAlive() && !CorpseSeal.bound(e)
                            && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= cos)) {
                Vec3 delta = pullTo.subtract(mob.position());
                double dist = delta.length();
                if (dist > 0.5) {
                    mob.setDeltaMovement(delta.scale(Math.min(0.65, dist * 0.22) / dist).add(0, 0.18, 0));
                    mob.hurtMarked = true;
                }
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getEyeY(), mob.getZ(), 8, 0.3, 0.3, 0.3, 0.03);
            }
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 120, 0));
        }
        player.getCooldowns().addCooldown(this, 60);
        return true;
    }

    private boolean useStaff(ServerLevel level, Player player) {
        level.playSound(null, player.blockPosition(), SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 0.9f, 0.72f);
        level.playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.65f, 1.2f);
        level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.2, player.getZ(), 14, 0.8, 0.1, 0.8, 0.06);
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5),
                e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.knockback(1.15, player.getX() - mob.getX(), player.getZ() - mob.getZ());
            mob.hurtMarked = true;
            RitualCombat.hurtRitual(level, player, mob, 3f);
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 0));
        player.getCooldowns().addCooldown(this, 40);
        return true;
    }

    private boolean useInkQuick(ServerLevel level, Player player) {
        Vec3 forward = player.getLookAngle().multiply(1, 0, 1);
        if (forward.lengthSqr() < 1e-4) forward = Vec3.directionFromRotation(0, player.getYRot());
        forward = forward.normalize();
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        Vec3 center = player.position().add(forward.scale(2.4)).add(0, 0.75, 0);
        RitualWorld.addInkLine(level, center.subtract(side.scale(2.5)), center.add(side.scale(2.5)), 200, player);
        level.playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.65f, 1.55f);
        player.displayClientMessage(Component.translatable("lastrites.ink.quick"), true);
        player.getCooldowns().addCooldown(this, 35);
        return true;
    }

    private boolean useRice(ServerLevel level, Player player, ItemStack stack) {
        level.playSound(null, player.blockPosition(), SoundEvents.SAND_PLACE, SoundSource.PLAYERS, 0.9f, 1.35f);
        Vec3 eye = player.getEyePosition();
        Vec3 aim = player.getLookAngle();
        for (int i = 0; i < 18; i++) {
            Vec3 p = eye.add(aim.scale(0.8 + i * 0.25));
            level.sendParticles(RICE_DUST, p.x, p.y - 0.15, p.z, 2, 0.35, 0.2, 0.35, 0.04);
        }
        applyToSelfAndAllies(level, player, player.getBoundingBox().inflate(3), ally -> {
            ally.removeEffect(MobEffects.POISON);
            ally.removeEffect(MobEffects.WITHER);
            ally.removeEffect(MobEffects.HUNGER);
            ally.removeEffect(MobEffects.CONFUSION);
        });
        double cos = Math.cos(Math.toRadians(35));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6),
                e -> RitualCombat.undead(e) && e.isAlive()
                        && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= cos
                        && player.hasLineOfSight(e))) {
            float dmg = mob instanceof Jiangshi ? 6f : 4f;
            RitualCombat.hurtRitual(level, player, mob, dmg);
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getEyeY(), mob.getZ(), 8, 0.25, 0.3, 0.25, 0.03);
        }
        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, 20);
        return true;
    }

    private boolean useBlood(ServerLevel level, Player player, ItemStack stack) {
        level.playSound(null, player.blockPosition(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.9f, 0.85f);
        Vec3 eye = player.getEyePosition();
        Vec3 aim = player.getLookAngle();
        for (int i = 1; i <= 12; i++) {
            Vec3 p = eye.add(aim.scale(i * 0.5));
            level.sendParticles(BLOOD_MIST, p.x, p.y - 0.1, p.z, 3, 0.35, 0.25, 0.35, 0.03);
        }
        double cos = Math.cos(Math.toRadians(32));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(7),
                e -> RitualCombat.undead(e) && e.isAlive()
                        && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= cos
                        && player.hasLineOfSight(e))) {
            RitualCombat.hurtRitual(level, player, mob, 6f);
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1));
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1));
            if (mob instanceof Jiangshi j) j.interruptStrike();
            level.sendParticles(BLOOD_MIST, mob.getX(), mob.getEyeY(), mob.getZ(), 10, 0.3, 0.3, 0.3, 0.03);
        }
        boolean infinite = player.hasInfiniteMaterials();
        stack.consume(1, player);
        if (!infinite) {
            ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
            if (!player.getInventory().add(bottle)) player.drop(bottle, false);
        }
        player.getCooldowns().addCooldown(this, 30);
        return true;
    }

    private boolean useCinnabar(ServerLevel level, Player player, InteractionHand hand, ItemStack stack) {
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack off = player.getItemInHand(other);
        if (off.getItem() instanceof RitualSword) {
            if (off.isDamaged()) off.setDamageValue(Math.max(0, off.getDamageValue() - 35));
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 0));
            level.sendParticles(CINNABAR_DUST, player.getX(), player.getEyeY() - 0.2, player.getZ(), 18, 0.4, 0.35, 0.4, 0.03);
            level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.85f, 1.3f);
            player.displayClientMessage(Component.translatable("lastrites.cinnabar.bless"), true);
            stack.consume(1, player);
            player.getCooldowns().addCooldown(this, 30);
            return true;
        }
        level.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.55f, 1.45f);
        Vec3 eye = player.getEyePosition();
        Vec3 aim = player.getLookAngle();
        for (int i = 1; i <= 8; i++) {
            Vec3 p = eye.add(aim.scale(i * 0.55));
            level.sendParticles(CINNABAR_DUST, p.x, p.y - 0.1, p.z, 2, 0.3, 0.2, 0.3, 0.02);
        }
        double cos = Math.cos(Math.toRadians(34));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.5),
                e -> RitualCombat.undead(e) && e.isAlive()
                        && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= cos
                        && player.hasLineOfSight(e))) {
            RitualCombat.hurtRitual(level, player, mob, 3f);
            mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
        }
        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, 20);
        return true;
    }

    private boolean useNailCombat(ServerLevel level, Player player, ItemStack stack) {
        Vec3 eye = player.getEyePosition();
        Vec3 aim = player.getLookAngle();
        double cos = Math.cos(Math.toRadians(22));
        LivingEntity target = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5),
                        e -> RitualCombat.undead(e) && e.isAlive() && player.canAttack(e)
                                && e.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= cos
                                && player.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
        if (target == null) return false;
        boolean sealed = CorpseSeal.bound(target);
        float dmg = sealed ? 10f : 5f;
        RitualCombat.hurtRitual(level, player, target, dmg);
        if (sealed && target instanceof Mob m) {
            CorpseSeal.extendSeal(m, 60);
        } else {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
        }
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getEyeY(), target.getZ(), 14, 0.25, 0.3, 0.25, 0.12);
        level.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55f, 1.55f);
        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, 25);
        return true;
    }

    private boolean useIncenseHand(ServerLevel level, Player player, ItemStack stack) {
        level.playSound(null, player.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.7f, 1.25f);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getEyeY(), player.getZ(), 10, 0.35, 0.2, 0.35, 0.02);
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 0, true, false, true));
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6),
                e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0));
        }
        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, 30);
        return true;
    }

    private static void applyToSelfAndAllies(ServerLevel level, Player self, AABB area, java.util.function.Consumer<Player> action) {
        action.accept(self);
        for (Player ally : level.getEntitiesOfClass(Player.class, area, p -> p != self && p.isAlive())) {
            action.accept(ally);
        }
    }

    private static Component cardinal(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx)); // 0 = East, 90 = South, -90 = North
        int idx = (int) Math.floor((angle + 22.5) / 45.0) & 7;
        String code = switch (idx) {
            case 0 -> "e";
            case 1 -> "se";
            case 2 -> "s";
            case 3 -> "sw";
            case 4 -> "w";
            case 5 -> "nw";
            case 6 -> "n";
            default -> "ne";
        };
        return Component.translatable("lastrites.dir." + code);
    }
}
