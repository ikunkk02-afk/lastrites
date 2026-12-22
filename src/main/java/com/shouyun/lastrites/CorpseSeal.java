package com.shouyun.lastrites;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;

public final class CorpseSeal {
    static final int HOLD = 100, BURN = 20;
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, LastRites.MODID);
    private static final Supplier<AttachmentType<State>> STATE = TYPES.register("corpse_seal",
            () -> AttachmentType.builder(() -> new State(null, Vec3.ZERO, 0, 0, 0)).build());

    // Keep the caster only while the paper is in flight. Never persist NoAI or change a mob's target.
    record State(Player caster, Vec3 origin, int flight, long end, float yaw) {
        boolean attached() { return flight == 0; }
        int left(LivingEntity mob) { return (int)(end - mob.level().getGameTime()); }
    }

    record Sync(int id, int casterId, int ticks, float yaw, boolean offhand) implements CustomPacketPayload {
        Sync(int id, int casterId, int ticks, float yaw) { this(id,casterId,ticks,yaw,false); }
        static final Type<Sync> TYPE = new Type<>(LastRites.id("seal"));
        @Override public Type<Sync> type() { return TYPE; }
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("2").playToClient(Sync.TYPE,
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Sync::id, ByteBufCodecs.VAR_INT, Sync::casterId,
                        ByteBufCodecs.VAR_INT, Sync::ticks, ByteBufCodecs.FLOAT, Sync::yaw,
                        ByteBufCodecs.BOOL, Sync::offhand, Sync::new),
                (msg, ctx) -> {
                    var world = ctx.player().level();
                    if (!(world.getEntity(msg.id) instanceof Mob mob)) return;
                    if (msg.ticks <= 0) { mob.removeData(STATE); return; }
                    Player caster = world.getEntity(msg.casterId) instanceof Player p ? p : null;
                    if (msg.casterId != 0 && caster == null) return;
                    mob.setData(STATE, new State(caster, caster == null ? Vec3.ZERO : origin(caster,msg.offhand),
                            caster == null ? 0 : msg.ticks, world.getGameTime()+msg.ticks, msg.yaw));
                }));
        NeoForge.EVENT_BUS.addListener(CorpseSeal::tick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer player && e.getTarget() instanceof Mob mob) {
                State state = state(mob);
                if (state != null && state.attached())
                    PacketDistributor.sendToPlayer(player, new Sync(mob.getId(), 0, state.left(mob), state.yaw));
            }
        });
    }

    static State state(LivingEntity mob) { return mob.getExistingDataOrNull(STATE); }

    public static boolean bound(LivingEntity mob) {
        if (!RitualCombat.undead(mob)) return false;
        State state = state(mob);
        return state != null && state.attached() && state.left(mob)>0 && mob.isAlive();
    }

    static boolean extendSeal(Mob mob, int extraTicks) {
        State state = state(mob);
        if (state == null || !state.attached() || state.left(mob) <= 0 || !mob.isAlive()) return false;
        long nextEnd = state.end() + extraTicks;
        mob.setData(STATE, new State(null, Vec3.ZERO, 0, nextEnd, state.yaw()));
        if (!mob.level().isClientSide) {
            int ticks = (int) (nextEnd - mob.level().getGameTime());
            PacketDistributor.sendToPlayersTrackingEntity(mob, new Sync(mob.getId(), 0, ticks, state.yaw()));
        }
        return true;
    }

    private static Vec3 origin(Player player, boolean offhand) {
        Vec3 aim = player.getLookAngle();
        double side = (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) != offhand ? 1 : -1;
        return player.getEyePosition().add(aim.scale(.72)).add(0,-.24,0)
                .add(aim.cross(new Vec3(0,1,0)).normalize().scale(.29*side));
    }

    static boolean launch(Player player, LivingEntity mob, InteractionHand hand) {
        if (state(mob) != null || mob instanceof Jiangshi j && j.rising()) return false;
        int flight = 7 + Math.round(player.distanceTo(mob)*.85f);
        boolean offhand = hand == InteractionHand.OFF_HAND;
        mob.setData(STATE, new State(player, origin(player,offhand), flight, mob.level().getGameTime()+flight,0));
        PacketDistributor.sendToPlayersTrackingEntity(mob,new Sync(mob.getId(),player.getId(),flight,0,offhand));
        return true;
    }

    static void clear(Mob mob) {
        mob.removeData(STATE);
        if (!mob.level().isClientSide)
            PacketDistributor.sendToPlayersTrackingEntity(mob,new Sync(mob.getId(),0,0,0));
    }

    private static void tick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || !RitualCombat.undead(mob)) return;
        State s = state(mob);
        if (s == null) return;
        if (!mob.isAlive()) { clear(mob); return; }
        int left = s.left(mob);
        if (!s.attached()) {
            if (!(mob.level() instanceof ServerLevel level)) {
                if (left < -10) clear(mob);
                return;
            }
            Player caster = s.caster;
            if (!caster.isAlive() || caster.isRemoved() || caster.level()!=level || caster.isSpectator()
                    || caster.isAlliedTo(mob) || !caster.canAttack(mob)
                    || s.origin.distanceToSqr(mob.getEyePosition()) > 144
                    || level.clip(new ClipContext(s.origin, mob.getEyePosition(), ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, caster)).getType() != HitResult.Type.MISS) {
                clear(mob);
                return;
            }
            if (left > 0) {
                if (left <= 6) mob.getLookControl().setLookAt(s.origin.x, mob.getEyeY(), s.origin.z, 45, 30);
                return;
            }
            if (!RitualCombat.hitSeal(caster,mob) || !mob.isAlive()) { clear(mob); return; }
            float yaw = facing(mob,s.origin);
            int hold = CostumeSystem.has4(caster, "taoist") ? HOLD + 40 : HOLD;
            s = new State(null,Vec3.ZERO,0,level.getGameTime()+hold,yaw);
            mob.setData(STATE,s);
            left = hold;
            mob.getNavigation().stop();
            if (mob instanceof Jiangshi j) j.interruptStrike();
            mob.playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.85f,.75f);
            PacketDistributor.sendToPlayersTrackingEntity(mob,new Sync(mob.getId(),0,hold,yaw));
        }
        if (left <= 0) {
            if (mob.level() instanceof ServerLevel level) {
                var at = forehead(mob,s.yaw);
                level.sendParticles(ParticleTypes.ASH,at.x,at.y,at.z,12,.12,.08,.12,.04);
                if (mob instanceof Jiangshi j) j.triggerAnim("motion","release");
                mob.playSound(SoundEvents.FIRE_EXTINGUISH,.42f,1.65f);
            }
            clear(mob);
            return;
        }
        mob.setYRot(s.yaw);
        mob.setYBodyRot(s.yaw);
        mob.setYHeadRot(s.yaw);
        mob.setXRot(0);
        mob.setDeltaMovement(0,Math.min(0,mob.getDeltaMovement().y),0);
        if (left <= BURN && mob.level() instanceof ServerLevel level) {
            var top = forehead(mob,s.yaw);
            double y = top.y - .53*mob.getScale()*left/BURN;
            if (left == BURN) mob.playSound(SoundEvents.FIRECHARGE_USE,.45f,1.45f);
            level.sendParticles(ParticleTypes.SMALL_FLAME,top.x,y,top.z,2,.055,.012,.035,.012);
            if (left%3==0) level.sendParticles(ParticleTypes.SMOKE,top.x,y+.04,top.z,1,.03,.02,.03,.015);
        }
    }

    static float facing(LivingEntity mob, Vec3 source) {
        return (float)Math.toDegrees(Math.atan2(mob.getX()-source.x,source.z-mob.getZ()));
    }

    static Vec3 forehead(LivingEntity mob, float yaw) {
        double scale = mob.getScale();
        return mob.position().add(0,(mob instanceof Jiangshi ? 1.98 : 1.94)*scale,0)
                .add(Vec3.directionFromRotation(0,yaw).scale((mob instanceof Jiangshi ? .435 : .29)*scale));
    }
}
