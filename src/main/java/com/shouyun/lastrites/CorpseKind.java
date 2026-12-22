package com.shouyun.lastrites;

import java.util.Locale;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.DeferredHolder;

enum CorpseKind {
    WHITE(26, .22, 4, 1, 0xf2e6cc),
    BLACK(38, .20, 6, 8, 0x242028),
    LEAPER(48, .28, 7, 4, 0x64af91),
    KING(100, .23, 10, 12, 0xa61f25);

    final String id = name().toLowerCase(Locale.ROOT)+"_jiangshi";
    final double health, speed, damage, armor;
    final int color;
    DeferredHolder<EntityType<?>,EntityType<Jiangshi>> type;

    CorpseKind(double health, double speed, double damage, double armor, int color) {
        this.health=health;
        this.speed=speed;
        this.damage=damage;
        this.armor=armor;
        this.color=color;
    }

    static void register(IEventBus bus) {
        for (var k : values()) {
            k.type = LastRites.ENTITIES.register(k.id, () -> EntityType.Builder.of(Jiangshi::new,MobCategory.MONSTER)
                    .sized(.78f,2.08f).eyeHeight(1.72f).build("lastrites:"+k.id));
            LastRites.EXTRA_EGGS.add(LastRites.ITEMS.register(k.id+"_spawn_egg",
                    () -> new DeferredSpawnEggItem(k.type,k.color,0xe6b451,new Item.Properties())));
        }
        bus.addListener((EntityAttributeCreationEvent e) -> {
            for (var k : values()) e.put(k.type.get(),Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH,k.health).add(Attributes.MOVEMENT_SPEED,k.speed)
                    .add(Attributes.ATTACK_DAMAGE,k.damage).add(Attributes.ARMOR,k.armor)
                    .add(Attributes.KNOCKBACK_RESISTANCE,k==KING ? .8 : k==BLACK ? .5 : .1).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent e) -> {
            for (var k:values()) e.register(k.type.get(),SpawnPlacementTypes.ON_GROUND,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,Monster::checkMonsterSpawnRules,
                    RegisterSpawnPlacementsEvent.Operation.REPLACE);
        });
    }

    static CorpseKind of(Jiangshi j) {
        for (var k : values()) if (j.getType()==k.type.get()) return k;
        return null;
    }

    static void combat(Jiangshi j, ServerLevel level) {
        var target=j.getTarget();
        if (target==null || !j.isAlive() || !target.isAlive() || j.isNoAi() || j.escort.canUse()
                || CorpseSeal.bound(j) || !j.hasLineOfSight(target)) return;
        var k=of(j);
        double d=j.distanceToSqr(target);
        if (k==LEAPER && j.tickCount%50==0 && j.onGround() && d>9 && d<64) {
            var v=target.position().subtract(j.position()).multiply(1,0,1).normalize();
            j.setDeltaMovement(v.scale(.77).add(0,.45,0));
            j.hasImpulse=true;
            j.playSound(SoundEvents.SLIME_JUMP,1,.65f);
        }
        if (k==KING && j.tickCount%120==0 && d<81) {
            j.playSound(SoundEvents.RAVAGER_ROAR,.65f,.75f);
            for (int i=0;i<40;i++) {
                double a=i*Math.PI/20;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,j.getX()+4*Math.sin(a),j.getY()+.3,
                        j.getZ()+4*Math.cos(a),2,.08,.18,.08,0);
            }
            for (Player p:level.getEntitiesOfClass(Player.class,j.getBoundingBox().inflate(4),
                    p -> p.distanceToSqr(j)<=16 && j.canAttack(p) && j.hasLineOfSight(p))) {
                p.knockback(1.1,j.getX()-p.getX(),j.getZ()-p.getZ());
                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,80));
            }
        }
    }
}
