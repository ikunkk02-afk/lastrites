package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3f;

import java.util.*;

/** Manages temporary world-space ritual effects such as ink lines and lit incense. */
final class RitualWorld {
    private static final DustParticleOptions INK_RED = new DustParticleOptions(new Vector3f(0.86f, 0.14f, 0.08f), 0.9f);
    private static final DustParticleOptions INK_GOLD = new DustParticleOptions(new Vector3f(0.98f, 0.78f, 0.22f), 0.7f);

    private record InkLine(ResourceKey<Level> dim, Vec3 a, Vec3 b, long expire, UUID caster) {}
    private record PendingAnchor(ResourceKey<Level> dim, Vec3 pos, long expire) {}
    private record LitIncense(ResourceKey<Level> dim, BlockPos pos, long expire) {}

    private static final List<InkLine> LINES = new ArrayList<>();
    private static final Map<UUID, PendingAnchor> ANCHORS = new HashMap<>();
    private static final Map<String, LitIncense> INCENSES = new HashMap<>();
    private static final Map<UUID, Long> LINE_COOLDOWN = new HashMap<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(RitualWorld::tick);
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                var key = level.dimension();
                LINES.removeIf(l -> l.dim.equals(key));
                INCENSES.values().removeIf(i -> i.dim.equals(key));
                ANCHORS.values().removeIf(a -> a.dim.equals(key));
            }
        });
    }

    static Vec3 pollAnchor(Player player, ServerLevel level) {
        PendingAnchor anchor = ANCHORS.get(player.getUUID());
        if (anchor == null || !anchor.dim.equals(level.dimension()) || level.getGameTime() > anchor.expire) {
            ANCHORS.remove(player.getUUID());
            return null;
        }
        return anchor.pos;
    }

    static void setAnchor(Player player, ServerLevel level, Vec3 pos) {
        ANCHORS.put(player.getUUID(), new PendingAnchor(level.dimension(), pos, level.getGameTime() + 400));
    }

    static void clearAnchor(Player player) {
        ANCHORS.remove(player.getUUID());
    }

    static void addInkLine(ServerLevel level, Vec3 a, Vec3 b, int durationTicks, Player caster) {
        if (LINES.size() >= 64) LINES.removeFirst();
        LINES.add(new InkLine(level.dimension(), a, b, level.getGameTime() + durationTicks, caster.getUUID()));
        spawnLineParticles(level, a, b, true);
    }

    static void lightIncense(ServerLevel level, BlockPos pos, int durationTicks) {
        String key = level.dimension().location() + "@" + pos.asLong();
        INCENSES.put(key, new LitIncense(level.dimension(), pos.immutable(), level.getGameTime() + durationTicks));
    }

    static boolean isIncenseLit(ServerLevel level, BlockPos pos) {
        String key = level.dimension().location() + "@" + pos.asLong();
        LitIncense lit = INCENSES.get(key);
        return lit != null && level.getGameTime() < lit.expire;
    }

    static int activeLineCount(ServerLevel level) {
        long now = level.getGameTime();
        return (int) LINES.stream().filter(l -> l.dim.equals(level.dimension()) && now < l.expire).count();
    }

    private static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        long time = server.overworld().getGameTime();
        if (time % 200 == 0) {
            LINE_COOLDOWN.values().removeIf(t -> time - t > 200);
        }

        // Tick ink lines
        var lineIt = LINES.iterator();
        while (lineIt.hasNext()) {
            InkLine line = lineIt.next();
            ServerLevel level = server.getLevel(line.dim);
            if (level == null || level.getGameTime() >= line.expire) {
                lineIt.remove();
                continue;
            }
            if (level.getGameTime() % 3 == 0) {
                spawnLineParticles(level, line.a, line.b, false);
            }
            AABB box = new AABB(line.a, line.b).inflate(0.85, 1.1, 0.85);
            Player caster = server.getPlayerList().getPlayer(line.caster);
            for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> RitualCombat.undead(e) && e.isAlive())) {
                Vec3 center = mob.position().add(0, mob.getBbHeight() * 0.4, 0);
                Vec3 closest = closestPointOnSegment(center, line.a, line.b);
                if (center.distanceToSqr(closest) > 0.72 * 0.72) continue;
                Long last = LINE_COOLDOWN.get(mob.getUUID());
                if (last != null && time - last < 12) continue;
                LINE_COOLDOWN.put(mob.getUUID(), time);
                Vec3 push = center.subtract(closest);
                double len = Math.hypot(push.x, push.z);
                if (len < 1e-4) {
                    Vec3 dir = line.b.subtract(line.a);
                    push = new Vec3(-dir.z, 0, dir.x);
                    len = Math.hypot(push.x, push.z);
                }
                if (len > 1e-4) {
                    mob.setDeltaMovement(push.x / len * 0.55, 0.24, push.z / len * 0.55);
                    mob.hurtMarked = true;
                }
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
                if (mob instanceof Jiangshi j) j.interruptStrike();
                RitualCombat.hurtRitual(level, caster, mob, 3f);
                level.sendParticles(INK_RED, closest.x, closest.y + 0.2, closest.z, 8, 0.15, 0.15, 0.15, 0.04);
                level.playSound(null, mob.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.55f, 1.45f);
            }
        }

        // Tick lit incense blocks
        var incIt = INCENSES.values().iterator();
        while (incIt.hasNext()) {
            LitIncense inc = incIt.next();
            ServerLevel level = server.getLevel(inc.dim);
            if (level == null || level.getGameTime() >= inc.expire || level.isEmptyBlock(inc.pos)) {
                incIt.remove();
                continue;
            }
            long lt = level.getGameTime();
            if (lt % 5 == 0) {
                double cx = inc.pos.getX() + 0.5;
                double cy = inc.pos.getY() + 1.05;
                double cz = inc.pos.getZ() + 0.5;
                level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, cx, cy, cz, 1, 0.06, 0.04, 0.06, 0.015);
                if (lt % 15 == 0) {
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cx, cy - 0.1, cz, 1, 0.08, 0.02, 0.08, 0.005);
                }
            }
            if (lt % 20 == 0) {
                AABB area = new AABB(inc.pos).inflate(10);
                for (Player p : level.getEntitiesOfClass(Player.class, area, LivingEntity::isAlive)) {
                    if (!p.hasEffect(MobEffects.REGENERATION)) {
                        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false, true));
                    }
                }
                for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area,
                        e -> RitualCombat.undead(e) && e.isAlive())) {
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 35, 0));
                    if (mob instanceof Mob m && m.getTarget() instanceof Player && m.distanceToSqr(inc.pos.getCenter()) < 25) {
                        Vec3 away = m.position().subtract(inc.pos.getCenter());
                        double d = Math.hypot(away.x, away.z);
                        if (d > 1e-4) {
                            m.setDeltaMovement(m.getDeltaMovement().add(away.x / d * 0.12, 0, away.z / d * 0.12));
                            m.hurtMarked = true;
                        }
                    }
                }
            }
        }
    }

    private static void spawnLineParticles(ServerLevel level, Vec3 a, Vec3 b, boolean burst) {
        double dist = a.distanceTo(b);
        int steps = Math.max(4, (int) Math.ceil(dist * (burst ? 5.0 : 3.0)));
        for (int i = 0; i <= steps; i++) {
            double u = (double) i / steps;
            double x = a.x + (b.x - a.x) * u;
            double y = a.y + (b.y - a.y) * u;
            double z = a.z + (b.z - a.z) * u;
            level.sendParticles(i % 4 == 0 ? INK_GOLD : INK_RED, x, y, z, 1, 0.01, 0.01, 0.01, 0.0);
        }
    }

    private static Vec3 closestPointOnSegment(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1e-6) return a;
        double t = Math.clamp(p.subtract(a).dot(ab) / len2, 0.0, 1.0);
        return a.add(ab.scale(t));
    }
}
