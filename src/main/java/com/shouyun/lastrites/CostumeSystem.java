package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Unified set-bonus system for the 5 Last Rites outfits.
 * Counts worn pieces across both vanilla armor slots and optional Curios / Accessories slots.
 */
final class CostumeSystem {
    private static final String FEIGN_DEATH_CD_TAG = "lastrites_feign_death_until";
    private static final String HEMP_REPULSE_CD_TAG = "lastrites_hemp_repulse_until";
    private static final long FEIGN_DEATH_COOLDOWN = 6000L; // 5 minutes
    private static final long HEMP_REPULSE_COOLDOWN = 100L; // 5 seconds
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final List<BiConsumer<LivingEntity, Consumer<ItemStack>>> ACCESSORY_SCANNERS = new ArrayList<>();
    /** Client-only hook wired by LastRitesClient to query the local player's equipped set count in tooltips. */
    static Function<String, Integer> clientCounter = outfit -> 0;

    static void registerAccessoryScanner(BiConsumer<LivingEntity, Consumer<ItemStack>> scanner) {
        ACCESSORY_SCANNERS.add(scanner);
    }

    static boolean hasAccessoryMod() {
        return ModList.get().isLoaded("curios") || ModList.get().isLoaded("accessories");
    }

    static int count(LivingEntity entity, String outfit) {
        if (entity == null) return 0;
        EnumSet<EquipmentSlot> matched = EnumSet.noneOf(EquipmentSlot.class);
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.getItem() instanceof Garment g && g.outfit.equals(outfit)) {
                matched.add(g.getEquipmentSlot());
            }
        }
        if (!ACCESSORY_SCANNERS.isEmpty()) {
            Consumer<ItemStack> collector = stack -> {
                if (!stack.isEmpty() && stack.getItem() instanceof Garment g && g.outfit.equals(outfit)) {
                    matched.add(g.getEquipmentSlot());
                }
            };
            for (var scanner : ACCESSORY_SCANNERS) {
                scanner.accept(entity, collector);
            }
        }
        return matched.size();
    }

    static boolean has2(LivingEntity entity, String outfit) { return count(entity, outfit) >= 2; }
    static boolean has4(LivingEntity entity, String outfit) { return count(entity, outfit) >= 4; }

    /** Taoist 2pc reduces ritual sword, offering, and prop cooldowns by 20%. */
    static int scaleCooldown(Player player, int baseTicks) {
        return has2(player, "taoist") ? Math.max(4, Math.round(baseTicks * 0.8f)) : baseTicks;
    }

    /** Mourning 2pc extends ritual buff duration by 50%. */
    static int scaleRitualDuration(Player player, int baseTicks) {
        return has2(player, "mourning") ? Math.round(baseTicks * 1.5f) : baseTicks;
    }

    /** Mourning 2pc widens ritual instrument/offering area by +3 blocks. */
    static double scaleRitualRange(Player player, double baseRange) {
        return has2(player, "mourning") ? baseRange + 3.0 : baseRange;
    }

    /** Mourning 4pc extra comfort when playing instruments or performing tributes. */
    static void onRitualInstrumentUsed(ServerLevel level, Player player) {
        if (!has4(player, "mourning")) return;
        player.heal(2.0f);
        for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10),
                e -> RitualCombat.undead(e) && e.isAlive())) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(CostumeSystem::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(CostumeSystem::onVisibility);
        NeoForge.EVENT_BUS.addListener(CostumeSystem::onChangeTarget);
        NeoForge.EVENT_BUS.addListener(CostumeSystem::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(CostumeSystem::onKnockback);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, CostumeSystem::onLivingDeath);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) return;
        long now = level.getGameTime();
        if (now % 20 != 0) return;

        // Taoist 4pc: cleanse undead debuffs (weakness / poison / wither)
        if (has4(player, "taoist")) {
            player.removeEffect(MobEffects.WEAKNESS);
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WITHER);
        }

        // Official 4pc: light hopping agility
        if (has4(player, "official")) {
            player.addEffect(new MobEffectInstance(MobEffects.JUMP, 45, 0, true, false, false));
        }

        // Hemp 2pc: Haste I for tomb & mine excavation
        if (has2(player, "hemp")) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 45, 0, true, false, false));
        }

        // Hemp 4pc: Night Vision & anti-darkness/blindness in caves, mineshafts, or dark areas
        if (has4(player, "hemp")) {
            player.removeEffect(MobEffects.DARKNESS);
            player.removeEffect(MobEffects.BLINDNESS);
            BlockPos bp = player.blockPosition();
            boolean darkOrUnderground = bp.getY() < 56
                    || (level.getBrightness(LightLayer.BLOCK, bp) <= 7 && level.getBrightness(LightLayer.SKY, bp) <= 7);
            if (darkOrUnderground) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, false));
            }
        }

        // Mourning 4pc: gentle regeneration near gravestones, shrines, or altars
        if (now % 60 == 0 && has4(player, "mourning") && isNearMemorialBlock(level, player.blockPosition())) {
            if (player.getHealth() < player.getMaxHealth()) {
                player.heal(1.0f);
            }
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0, true, false, false));
        }

        // Burial 2pc: resting in a coffin rapidly restores health, cleanses debuffs, and drops undead aggro
        if (has2(player, "burial") && player.getVehicle() instanceof CoffinRest) {
            if (player.getHealth() < player.getMaxHealth()) {
                player.heal(2.0f);
            }
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WITHER);
            player.removeEffect(MobEffects.WEAKNESS);
            player.removeEffect(MobEffects.HUNGER);
            player.removeEffect(MobEffects.DARKNESS);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(12),
                    m -> m.getTarget() == player)) {
                mob.setTarget(null);
            }
        }
    }

    private static boolean isNearMemorialBlock(ServerLevel level, BlockPos center) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    var block = level.getBlockState(cursor).getBlock();
                    if (block instanceof GravestoneBlock || block instanceof GraveShrine
                            || (block instanceof DecorBlock d && (d.name.equals("altar") || d.name.equals("tablet")))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getLookingEntity() instanceof LivingEntity looker && RitualCombat.undead(looker)) {
            if (has2(event.getEntity(), "official")) {
                event.modifyVisibility(0.6);
            }
        }
    }

    private static void onChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (!(target instanceof Player player)) return;
        LivingEntity mob = event.getEntity();

        // Burial 2pc while lying inside a coffin: monsters ignore the resting player
        if (has2(player, "burial") && player.getVehicle() instanceof CoffinRest) {
            event.setCanceled(true);
            return;
        }
        // Official 4pc: undead won't proactively target the player unless provoked
        if (RitualCombat.undead(mob) && has4(player, "official") && mob.getLastHurtByMob() != player) {
            event.setCanceled(true);
        }
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        var source = event.getSource();

        // Taoist 2pc: +20% damage dealt to undead
        if (source.getEntity() instanceof Player attacker && RitualCombat.undead(victim) && has2(attacker, "taoist")) {
            event.setAmount(event.getAmount() * 1.2f);
        }

        // Taoist 4pc: -25% damage taken from undead
        if (victim instanceof Player player && source.getEntity() instanceof LivingEntity attacker && RitualCombat.undead(attacker)) {
            if (has4(player, "taoist")) {
                event.setAmount(event.getAmount() * 0.75f);
            }
        }

        // Hemp 4pc: knock back close-range undead when hurt (5s cooldown)
        if (victim instanceof Player player && player.level() instanceof ServerLevel level && has4(player, "hemp")) {
            long now = level.getGameTime();
            long until = player.getPersistentData().getLong(HEMP_REPULSE_CD_TAG);
            if (now >= until) {
                var near = level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.5),
                        e -> RitualCombat.undead(e) && e.isAlive());
                if (!near.isEmpty()) {
                    for (LivingEntity mob : near) {
                        mob.knockback(0.95, player.getX() - mob.getX(), player.getZ() - mob.getZ());
                        mob.hurtMarked = true;
                    }
                    level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.5, player.getZ(),
                            10, 0.5, 0.2, 0.5, 0.05);
                    player.getPersistentData().putLong(HEMP_REPULSE_CD_TAG, now + HEMP_REPULSE_COOLDOWN);
                }
            }
        }
    }

    private static void onKnockback(LivingKnockBackEvent event) {
        if (has2(event.getEntity(), "hemp")) {
            event.setStrength(event.getStrength() * 0.5f);
        }
    }

    private static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (!has4(player, "burial")) return;

        long now = level.getGameTime();
        long readyAt = player.getPersistentData().getLong(FEIGN_DEATH_CD_TAG);
        if (now < readyAt) return;

        // Burial 4pc: Feign Death (5-minute cooldown)
        event.setCanceled(true);
        player.setHealth(2.0f);
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 1));
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 0));
        player.getPersistentData().putLong(FEIGN_DEATH_CD_TAG, now + FEIGN_DEATH_COOLDOWN);

        for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(14),
                m -> m.getTarget() == player)) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1.0, player.getZ(),
                24, 0.45, 0.55, 0.45, 0.04);
        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 0.75f);
        player.displayClientMessage(Component.translatable("lastrites.costume.burial.feign"), true);
    }
}
