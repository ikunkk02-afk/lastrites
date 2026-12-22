package com.shouyun.lastrites;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.Comparator;
import java.util.Locale;

final class RitualCombat {
    enum Art {
        SWORD(7, 6, 31, 3, 0xff3617),
        CASH_SWORD(9, 8, 17, 2, 0xffad19),
        TALISMAN(6, 10, 13, 1, 0xff4524),
        PAPER(4, 8, 22, 2, 0xff9e1b),
        BANKNOTE(4, 8, 32, 3, 0x25ebbb),
        JOSS(3, 6, 48, 5, 0x68bcff),
        INGOT(7, 7, 17, 1, 0xffb81f),
        HURT(0, 0, 0, 0, 0x24e5d8),
        CLAW(0, 0, 0, 0, 0x9b56ff);

        final int damage, range, limit, color;
        final double cosine;

        Art(int damage, int range, int degrees, int limit, int color) {
            this.damage = damage;
            this.range = range;
            this.limit = limit;
            this.cosine = Math.cos(Math.toRadians(degrees));
            this.color = color;
        }

        static Art of(String name) { return valueOf(name.toUpperCase(Locale.ROOT)); }
    }

    record Technique(int player, int art, boolean offhand) implements CustomPacketPayload {
        static final Type<Technique> TYPE = new Type<>(LastRites.id("technique"));
        @Override public Type<Technique> type() { return TYPE; }
    }

    record Impact(int target, int attacker, int art) implements CustomPacketPayload {
        static final Type<Impact> TYPE = new Type<>(LastRites.id("impact"));
        @Override public Type<Impact> type() { return TYPE; }
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("2")
                .playToClient(Technique.TYPE, StreamCodec.composite(ByteBufCodecs.VAR_INT, Technique::player,
                        ByteBufCodecs.VAR_INT, Technique::art, ByteBufCodecs.BOOL, Technique::offhand, Technique::new),
                        (message, context) -> RitualEffects.receive(message))
                .playToClient(Impact.TYPE,
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Impact::target,
                        ByteBufCodecs.VAR_INT, Impact::attacker, ByteBufCodecs.VAR_INT, Impact::art, Impact::new),
                (message, context) -> CombatVisuals.receive(message)));
        NeoForge.EVENT_BUS.addListener(RitualCombat::damage);
    }

    // Local input starts immediately. Only the server announces accepted casts to observers.
    static void begin(Player player, InteractionHand hand, Art art) {
        var action = new Technique(player.getId(), art.ordinal(), hand == InteractionHand.OFF_HAND);
        if (player.level().isClientSide) RitualEffects.receive(action);
        else if (player instanceof ServerPlayer) PacketDistributor.sendToPlayersTrackingEntity(player, action);
    }

    static void describe(String name, java.util.List<net.minecraft.network.chat.Component> lines) {
        var art = Art.of(name);
        lines.add(net.minecraft.network.chat.Component.translatable("lastrites.art." + name)
                .withStyle(style -> style.withColor(art.color)));
        lines.add(net.minecraft.network.chat.Component.translatable("lastrites.art.stats", art.range, art.limit, art.damage)
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    static boolean undead(LivingEntity mob) {
        return mob instanceof Jiangshi || mob instanceof Zombie || mob.getType().is(EntityTypeTags.UNDEAD);
    }

    static boolean hurtRitual(ServerLevel level, Player player, LivingEntity target, float damage) {
        var source = player != null
                ? level.damageSources().indirectMagic(player, player)
                : level.damageSources().magic();
        return target.hurt(source, damage);
    }

    private static final class Spell extends DamageSource {
        final Art art;
        Spell(Player player, Art art) {
            super(player.damageSources().indirectMagic(player, player).typeHolder(), player, player);
            this.art = art;
        }
    }

    // Score only visible targets, favoring the crosshair over the closest edge of the cone.
    static int cast(ServerLevel world, Player player, Art art) {
        return cast(world, player, art, InteractionHand.MAIN_HAND);
    }

    static int cast(ServerLevel world, Player player, Art art, InteractionHand hand) {
        Vec3 eye = player.getEyePosition(), aim = player.getLookAngle();
        Vec3 end = eye.add(aim.scale(art.range));
        var candidates = world.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(art.range),
                mob -> undead(mob) && mob.isAlive() && !player.isAlliedTo(mob) && player.canAttack(mob)
                        && player.distanceToSqr(mob) <= art.range * art.range
                        && (mob.getBoundingBox().clip(eye, end).isPresent()
                            || mob.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim) >= art.cosine
                            || mob.getEyePosition().subtract(eye).normalize().dot(aim) >= art.cosine)
                        && player.hasLineOfSight(mob));
        candidates.sort(Comparator.comparingDouble(m -> (m.getBoundingBox().clip(eye,end).isPresent() ? -2.0
                : -m.getBoundingBox().getCenter().subtract(eye).normalize().dot(aim))
                + .0005 * player.distanceToSqr(m)));
        int hits = 0;
        for (var mob : candidates) {
            if (art == Art.TALISMAN) {
                if (CorpseSeal.launch(player, mob, hand)) return 1;
                continue;
            }
            if (mob.hurt(new Spell(player, art), art.damage) && ++hits == art.limit) break;
        }
        return hits;
    }

    static boolean hitSeal(Player player, LivingEntity mob) {
        return mob.hurt(new Spell(player, Art.TALISMAN), Art.TALISMAN.damage);
    }

    // Post-reduction damage is authoritative, including shield blocks and invulnerability frames.
    private static void damage(LivingDamageEvent.Post event) {
        var victim = event.getEntity();
        var source = event.getSource();
        if (!(victim.level() instanceof ServerLevel) || event.getNewDamage() <= 0) return;
        if (source.getDirectEntity() instanceof LivingEntity attacker && undead(attacker)
                && (victim instanceof ServerPlayer || attacker instanceof Jiangshi)) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(victim,
                    new Impact(victim.getId(), attacker.getId(), Art.CLAW.ordinal()));
            return;
        }
        if (!(source.getEntity() instanceof LivingEntity attacker)) return;
        Art art = Art.HURT;
        if (source instanceof Spell spell) {
            art = spell.art;
            switch (art) {
                case BANKNOTE -> victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), attacker);
                case PAPER -> victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50, 0), attacker);
                case INGOT, SWORD -> victim.knockback(art == Art.INGOT ? 1.12 : .65,
                        attacker.getX() - victim.getX(), attacker.getZ() - victim.getZ());
                default -> {}
            }
        } else if (source.getDirectEntity() == attacker && attacker.getMainHandItem().getItem() instanceof RitualSword sword) {
            art = Art.of(sword.name);
        } else if (!undead(victim)) return;
        PacketDistributor.sendToPlayersTrackingEntity(victim, new Impact(victim.getId(), attacker.getId(), art.ordinal()));
        var sound = switch (art) {
            case SWORD -> SoundEvents.FIRECHARGE_USE;
            case CASH_SWORD -> SoundEvents.AMETHYST_BLOCK_HIT;
            case BANKNOTE -> SoundEvents.SOUL_SAND_BREAK;
            case JOSS -> SoundEvents.AMETHYST_CLUSTER_BREAK;
            case INGOT -> SoundEvents.ANVIL_LAND;
            case PAPER -> SoundEvents.FIRE_EXTINGUISH;
            default -> SoundEvents.SOUL_SAND_HIT;
        };
        victim.playSound(sound, art == Art.INGOT ? .23f : .43f, art == Art.BANKNOTE ? .72f : 1.27f);
    }
}
