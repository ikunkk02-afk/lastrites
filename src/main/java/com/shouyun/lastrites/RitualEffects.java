package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.Map;

import static com.shouyun.lastrites.RitualCombat.Art;

final class RitualEffects {
    // Offerings also submit baked item layers. Flush them before the hand projection changes.
    private static final MultiBufferSource.BufferSource EFFECTS = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private static final Map<Integer, Action> actions = new HashMap<>();
    private static final Map<Integer, Integer> swings = new HashMap<>();
    private static ClientLevel world;
    private static net.minecraft.world.entity.Entity previousRest;

    private record Action(Player player, InteractionHand hand, int side, ItemStack stack, CombatMotion motion,
                          long start, float yaw, float pitch, boolean technique) {
        float age(float partial) { return world.getGameTime() - start + partial; }
        boolean finished() {
            return !player.isAlive() || player.isSpectator() || player.isRemoved() || player.level() != world
                    || !player.getItemInHand(hand).is(stack.getItem()) || age(0) >= motion.duration;
        }

        void stopBlade() {
            if (player instanceof LocalPlayer && stack.getItem() instanceof RitualSword sword) {
                var view = side > 0 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
                sword.getAnimatableInstanceCache().getManagerForId(view.ordinal()).stopTriggeredAnimation("blade",null);
            }
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(RitualEffects::tick);
        NeoForge.EVENT_BUS.addListener(RitualEffects::render);
    }

    static final class Hand implements IClientItemExtensions {
        @Override public boolean applyForgeHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm,
                ItemStack stack, float partial, float equip, float swing) {
            return transform(pose, player, arm, stack, partial, equip);
        }
    }

    static boolean transform(PoseStack pose, Player player, HumanoidArm arm, ItemStack stack, float partial, float equip) {
        var a = actions.get(player.getId());
        if (a == null || a.player != player || a.side != (arm == HumanoidArm.RIGHT ? 1 : -1)
                || !stack.is(a.stack.getItem()) || a.finished()) return false;
        a.motion.hand(pose, a.age(partial), a.side, equip);
        return true;
    }

    static double bladeProgress(Player player, RitualSword sword, int side, float partial) {
        if (player == null) return 0;
        var a = actions.get(player.getId());
        if (a == null || a.player != player || a.side != side || !a.stack.is(sword) || a.finished()) return 0;
        return a.age(partial)/a.motion.duration;
    }

    // ItemInHandLayer passes the holder's actual stack. A shared item renderer cannot store the last player.
    static double heldBlade(ItemStack stack, int side, float partial, boolean crossOnly) {
        for (Action a : actions.values()) {
            if (a.side == side && a.player.getItemInHand(a.hand) == stack && !a.finished()
                    && (!crossOnly || a.motion == CombatMotion.CROSS)) return a.age(partial)/a.motion.duration;
        }
        return 0;
    }

    static boolean body(HumanoidModel<?> model, Player player, float partial) {
        var a = actions.get(player.getId());
        if (a == null || a.player != player || a.finished()) return false;
        a.motion.body(model, player, a.age(partial), a.side);
        return true;
    }

    static void shift(PoseStack pose, Player player, float partial) {
        var a = actions.get(player.getId());
        if (a != null && a.player == player && !a.finished())
            a.motion.shift(pose,player,partial,a.age(partial),a.side);
    }

    static void wrist(PoseStack pose, Player player, HumanoidArm arm, float partial) {
        var a = actions.get(player.getId());
        if (a == null || a.player != player || a.finished() || a.side != (arm==HumanoidArm.RIGHT ? 1 : -1)) return;
        var k = a.motion.sample(a.age(partial));
        float turn = 149*k.reach() + Math.abs(k.roll()) * (a.motion == CombatMotion.DRAW ? .23f : .54f);
        pose.mulPose(Axis.XP.rotationDegrees(-Math.clamp(turn,-10f,93f)));
        pose.mulPose(Axis.ZP.rotationDegrees(-a.side*k.twist()*16));
    }

    static void receive(RitualCombat.Technique message) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || message.art() < 0 || message.art() >= Art.values().length
                || !(mc.level.getEntity(message.player()) instanceof Player player)) return;
        syncWorld(mc.level);
        var hand = message.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var item = player.getItemInHand(hand).getItem();
        Art art = Art.values()[message.art()];
        if (item instanceof RitualSword s && art == Art.of(s.name))
            start(player, hand, art == Art.SWORD ? CombatMotion.STRIKE : CombatMotion.CROSS, true);
        else if (item instanceof Offering o && art == Art.of(o.name))
            start(player, hand, CombatMotion.valueOf(art.name()), true);
    }

    private static void start(Player player, InteractionHand hand, CombatMotion motion, boolean technique) {
        var mc = Minecraft.getInstance();
        if (player.isSpectator() || player.distanceToSqr(mc.player) > 48*48) return;
        var stack = player.getItemInHand(hand);
        int side = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND) ? 1 : -1;
        var previous = actions.put(player.getId(), new Action(player, hand, side, stack.copyWithCount(1), motion,
                world.getGameTime(), player.getYRot(), player.getXRot(), technique));
        if (previous != null) previous.stopBlade();
        if (player == mc.player && player == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()
                && stack.getItem() instanceof RitualSword sword) {
            var view = side > 0 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
            var manager = sword.getAnimatableInstanceCache().getManagerForId(view.ordinal());
            manager.getAnimationControllers().get("blade").forceAnimationReset();
            manager.tryTriggerAnimation("blade", technique ? "art" : "cut");
        }
    }

    private static void syncWorld(ClientLevel level) {
        if (level == world) return;
        actions.values().forEach(Action::stopBlade);
        actions.clear();
        swings.clear();
        previousRest = null;
        world = level;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        syncWorld(mc.level);
        if (world == null || mc.player == null || mc.isPaused()) return;
        var rest = mc.player.getVehicle() instanceof CoffinRest || mc.player.getVehicle() instanceof Procession
                ? mc.player.getVehicle() : null;
        if (rest != previousRest && rest != null && mc.options.getCameraType().isFirstPerson()) {
            mc.player.setYRot(rest.getYRot());
            mc.player.setXRot(-52);
        }
        previousRest = rest;
        actions.values().removeIf(a -> {
            if (!a.finished()) return false;
            a.stopBlade();
            return true;
        });
        for (Action a : actions.values()) {
            if (!a.technique || a.player.isSilent()) continue;
            int age = (int)a.age(0);
            if (a.motion == CombatMotion.CROSS && (age==4 || age==9 || age==16)) {
                world.playLocalSound(a.player.getX(),a.player.getEyeY(),a.player.getZ(),
                        age==16 ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, age==16 ? .37f : .72f, age==4 ? 1.46f : .89f, false);
            } else if (a.motion == CombatMotion.STRIKE && age==5) {
                world.playLocalSound(a.player.getX(),a.player.getEyeY(),a.player.getZ(),
                        SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.PLAYERS,.89f,.67f,false);
            }
        }
        swings.keySet().removeIf(id -> world.getEntity(id) == null);
        for (var player : world.players()) {
            int id = player.getId();
            if (!player.swinging) {
                swings.remove(id);
                continue;
            }
            Integer last = swings.put(id, player.swingTime);
            if (last != null && last <= player.swingTime) continue;
            var hand = player.swingingArm;
            if (!(player.getItemInHand(hand).getItem() instanceof RitualSword sword)) continue;
            // Item.use is followed by a vanilla swing. Do not replace a just-started art with that swing.
            var a = actions.get(id);
            if (a != null && a.technique && a.hand == hand && a.age(0) <= 2) continue;
            if (player == mc.player && mc.gameMode != null && mc.gameMode.isDestroying()) continue;
            start(player, hand, sword.name.equals("sword") ? CombatMotion.CUT : CombatMotion.DRAW, false);
        }
    }

    private static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || actions.isEmpty() || world == null) return;

        PoseStack pose = SoulFire.worldPose(event);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Action a : actions.values()) {
            if (a.finished()) continue;
            // Carry the stroke with the shoulder but keep its initial aim when the player turns.
            var v = a.player.getEyePosition(partial).subtract(event.getCamera().getPosition());
            pose.pushPose();
            pose.translate(v.x, v.y-.24, v.z);
            pose.mulPose(Axis.YP.rotationDegrees(180 - a.yaw));
            pose.mulPose(Axis.XP.rotationDegrees(-a.pitch));
            if (a.player == event.getCamera().getEntity() &&
                    Minecraft.getInstance().options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT)
                pose.scale(.61f,.61f,.54f);
            if (a.stack.getItem() instanceof RitualSword)
                SoulFire.blade(pose, EFFECTS.getBuffer(SoulFire.FLAME), a.motion, a.age(partial), a.side,
                        v.lengthSqr()<20*20 && Minecraft.getInstance().options.particles().get() != net.minecraft.client.ParticleStatus.MINIMAL);
            else AttackTrails.offer(pose, EFFECTS, a.stack, a.motion, a.age(partial), a.side);
            pose.popPose();
        }
        EFFECTS.endBatch();
    }
}
