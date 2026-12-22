package com.shouyun.lastrites;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

final class Escort extends Goal {
    private final Jiangshi mob;
    private UUID leader, previous;
    private boolean halted;
    private long order;
    private int missing;

    Escort(Jiangshi mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    private static List<Jiangshi> team(Player p) {
        var list = p.level().getEntitiesOfClass(Jiangshi.class, p.getBoundingBox().inflate(48),
                j -> j.isAlive() && p.getUUID().equals(j.escort.leader));
        list.sort(Comparator.comparingLong(j -> j.escort.order));
        return list;
    }

    void toggle(Player p) {
        if (leader != null) {
            if (leader.equals(p.getUUID())) {
                release();
                ring((ServerLevel)p.level(), p, false);
                p.displayClientMessage(Component.translatable("lastrites.train.release"), true);
            } else p.displayClientMessage(Component.translatable("lastrites.train.busy"), true);
            return;
        }
        if (!CorpseSeal.bound(mob) || mob.rising()) {
            p.displayClientMessage(Component.translatable("lastrites.train.seal"), true);
            return;
        }
        var list = team(p);
        if (list.size() >= 8) {
            p.displayClientMessage(Component.translatable("lastrites.train.full"), true);
            return;
        }
        CorpseSeal.clear(mob);
        mob.interruptStrike();
        mob.setTarget(null);
        mob.getNavigation().stop();
        leader = p.getUUID();
        order = list.isEmpty() ? mob.level().getGameTime() :
                Math.max(mob.level().getGameTime(), list.getLast().escort.order+1);
        mob.getEntityData().set(Jiangshi.LED, true);
        ring((ServerLevel)p.level(), p, false);
    }

    static boolean ring(ServerLevel level, Player p) { return ring(level, p, true); }

    private static boolean ring(ServerLevel level, Player p, boolean command) {
        var list = team(p);
        if (list.isEmpty()) return false;
        boolean face = command && p.isShiftKeyDown();
        boolean stop = face || (command && !list.getFirst().escort.halted);
        UUID prev = null;
        for (var j : list) {
            j.escort.previous = prev;
            prev = j.getUUID();
            j.escort.halted = stop;
            if (stop) j.getNavigation().stop();
        }
        level.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, .7f, stop ? .85f : 1.35f);
        p.displayClientMessage(Component.translatable(stop ? "lastrites.train.stop" : "lastrites.train.go", list.size()), true);
        return true;
    }

    private void release() {
        leader = previous = null;
        missing = 0;
        mob.getEntityData().set(Jiangshi.LED, false);
        mob.getNavigation().stop();
    }

    @Override public boolean canUse() { return leader != null; }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void tick() {
        if (leader == null) return;
        mob.setTarget(null);
        var level = (ServerLevel)mob.level();
        Player p = level.getPlayerByUUID(leader);
        if (p == null || !p.isAlive() || p.distanceToSqr(mob) > 48*48) {
            mob.getNavigation().stop();
            if (++missing >= 200) release();
            return;
        }
        missing = 0;
        net.minecraft.world.entity.LivingEntity target = !halted && previous != null && level.getEntity(previous) instanceof Jiangshi j
                && j.isAlive() && leader.equals(j.escort.leader) ? j : p;
        mob.getLookControl().setLookAt(target, 40, 35);
        if (mob.isInWater()) mob.getJumpControl().jump();
        if (halted || mob.distanceToSqr(target) < 3.24) mob.getNavigation().stop();
        else if (mob.tickCount % 5 == 0) mob.getNavigation().moveTo(target, 1.22);
    }

    void save(CompoundTag tag) {
        if (leader == null) return;
        tag.putUUID("Leader", leader);
        if (previous != null) tag.putUUID("Previous", previous);
        tag.putLong("Order", order);
        tag.putBoolean("Halted", halted);
    }
    void load(CompoundTag tag) {
        if (!tag.hasUUID("Leader")) return;
        leader = tag.getUUID("Leader");
        previous = tag.hasUUID("Previous") ? tag.getUUID("Previous") : null;
        halted = tag.getBoolean("Halted");
        order = tag.getLong("Order");
        mob.getEntityData().set(Jiangshi.LED, true);
    }
}
