package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** Local right-hand keyframes. Mirror once for left-hand use, including offhand casts. */
enum CombatMotion {
    CUT(
        k(1,  .09f, .11f,-.05f,   8,  12, -16,  .49f),
        k(3, -.76f, .04f, .26f, -37, -12,  82, -.86f),
        k(4, -.83f,-.07f, .14f, -28, -15,  96, -.73f),
        k(6, -.21f,-.08f, .08f, -18,  -7,  29, -.31f), end(8)),
    DRAW(
        k(1, .10f,-.13f,  .02f, -23,  16, -32,  .51f),
        k(3,-.69f, .21f,  .24f, -32,  -5,  73, -.79f),
        k(4,-.52f, .25f,  .14f, -17, -18,  64, -.64f), end(8)),
    STRIKE(
        k(2,  -.13f, .14f, .03f,   6,  23,  -7,  .27f),
        k(3,   .13f, .29f,-.04f,  15,  12, -29,  .86f),
        k(4.5f,-.31f, .24f, .21f, -47,  11,  36,  .08f),
        k(6,  -.89f,-.09f, .23f, -26,  -9,  93,-1.03f),
        k(8,  -.91f,-.16f, .13f, -16,  -4, 106, -.91f),
        k(11, -.56f, .02f, .12f, -11,  -2,  73, -.62f),
        k(14, -.14f, .12f, .06f,  -9,   4,   9,  .19f), end(18)),
    CROSS(
        k(2.3f, .11f, .20f, .03f,   9,  10, -26,  .76f),
        k(4.8f,-.81f,-.07f, .22f, -37,  -7,  83, -.91f),
        k(6,   -.89f, .07f, .17f, -16, -10, 102, -.89f),
        k(7.3f,-.65f, .29f, .08f, -12, -24,  48, -.76f),
        k(9.5f, .01f, .03f, .31f, -47,  17, -41,  .93f),
        k(11,   .14f,-.08f, .19f, -42,  17, -63,  .93f),
        k(14,  -.13f,-.03f, .11f, -23,  11, -31,  .45f),
        k(16,  -.22f, .13f, .04f,  -3,  -8,  16, -.21f), end(20)),
    // Pinch and release, raise a marker, draw a spiral, flick a fan, then drive a weight down.
    TALISMAN(k(1,-.14f,.16f,-.02f, 9,-14, 14,-.22f),
            k(3,-.33f,.29f,.50f,-23, 9, -6,-.31f), end(8)),
    PAPER(k(2,-.09f,-.08f,.06f, 15, 11,-28, .38f),
            k(5,-.32f,.41f,.31f,-18,-14, 22,-.37f), end(10)),
    BANKNOTE(k(2,-.34f,.12f,.11f, 0,-19, 48,-.42f),
            k(4, .04f,.29f,.22f,-31,13,-28, .31f),
            k(6, .09f,-.03f,.15f,-14, 6,-53, .47f), end(11)),
    JOSS(k(1.5f,-.48f,.06f,.09f,  5,-24, 59,-.61f),
            k(4, .14f,.12f,.36f,-29,31,-55, .76f),
            k(6, .12f,.01f,.23f,-17,21,-37, .59f), end(10)),
    INGOT(k(2,-.03f,.42f,-.02f, 13,-14,-13, .24f),
            k(4,-.32f,-.11f,.36f,-53, -8, 16,-.35f),
            k(6,-.28f,-.15f,.30f,-39, -7, 11,-.31f), end(12));

    record Key(float tick, float x, float y, float reach, float pitch, float yaw, float roll, float twist) {}

    private final Key[] keys;
    final float duration;
    CombatMotion(Key... keys) {
        this.keys = keys;
        duration = keys[keys.length-1].tick;
    }

    private static Key k(float tick, float x, float y, float reach, float pitch, float yaw, float roll, float twist) {
        return new Key(tick,x,y,reach,pitch,yaw,roll,twist);
    }

    private static Key end(float t) { return k(t,0,0,0,0,0,0,0); }

    Key sample(float age) {
        Key a = end(0);
        for (Key b : keys) {
            if (age <= b.tick) {
                float f = Mth.clamp((age-a.tick)/(b.tick-a.tick),0,1);
                f *= f*(3-2*f);
                return k(age, Mth.lerp(f,a.x,b.x), Mth.lerp(f,a.y,b.y), Mth.lerp(f,a.reach,b.reach),
                        Mth.lerp(f,a.pitch,b.pitch), Mth.lerp(f,a.yaw,b.yaw), Mth.lerp(f,a.roll,b.roll),
                        Mth.lerp(f,a.twist,b.twist));
            }
            a = b;
        }
        return a;
    }

    void hand(PoseStack pose, float age, int side, float equip) {
        Key key = sample(age);
        float weight = weight(age);
        // Attacking also resets vanilla equip height. Keep the grip above the lower edge during the cut.
        float drop = .6f * equip * (1 - weight);
        if (this == TALISMAN) drop += 1.24f * Mth.clamp(age/1.4f,0,1) * Mth.clamp((duration-age)/3,0,1);
        pose.translate(side * (.56 + key.x), -.52 + key.y - drop, -.72 - key.reach);
        pose.mulPose(Axis.YP.rotationDegrees(side * key.yaw));
        pose.mulPose(Axis.ZP.rotationDegrees(side * key.roll));
        pose.mulPose(Axis.XP.rotationDegrees(key.pitch));
    }

    private float weight(float age) {
        return Mth.clamp(Math.min(age / keys[0].tick, (duration-age)/(duration-keys[keys.length-2].tick)),0,1);
    }

    // Keep the feet close to the ground. Running, mounting and swimming retain their original locomotion.
    private float plant(Player player, float age) {
        if (!player.onGround() || player.isPassenger() || player.isSwimming() || player.isFallFlying()) return 0;
        float still = Mth.clamp(1-player.walkAnimation.speed()*1.4f,0,1);
        float stance = this==STRIKE || this==CROSS ? 1 : this==CUT || this==DRAW ? .64f : .37f;
        return weight(age) * still * stance;
    }

    void shift(PoseStack p, Player player, float partial, float age, int side) {
        float stance=plant(player,age);
        if (stance<=0) return;
        Key key=sample(age);
        float thrust=Mth.clamp(3.4f*key.reach,-.24f,1);
        float facing=Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot);
        p.mulPose(Axis.YP.rotationDegrees(-facing));
        p.translate(-.054f*side*key.twist*stance,-.044f*stance*stance,.064f*thrust*stance);
        p.mulPose(Axis.XP.rotationDegrees((9*thrust-1.5f)*stance));
        p.mulPose(Axis.ZP.rotationDegrees(4*side*key.twist*stance));
        p.mulPose(Axis.YP.rotationDegrees(facing));
    }

    void body(HumanoidModel<?> model, Player player, float age, int side) {
        Key key = sample(age);
        float w = weight(age);
        var arm = side > 0 ? model.rightArm : model.leftArm;
        var other = side > 0 ? model.leftArm : model.rightArm;
        float twist = side * key.twist;
        float stance = plant(player,age);
        var lead = side>0 ? model.rightLeg : model.leftLeg;
        var back = side>0 ? model.leftLeg : model.rightLeg;
        lead.xRot -= .38f*stance;
        back.xRot += .29f*stance;
        lead.zRot += .15f*stance*side;
        back.zRot -= .17f*stance*side;
        back.yRot -= .36f*stance*side;
        model.head.xRot -= .29f*key.reach*stance;
        model.body.yRot = .53f * twist;
        model.rightArm.z = 5 * Mth.sin(model.body.yRot);
        model.leftArm.z = -model.rightArm.z;
        model.rightArm.x = -5 * Mth.cos(model.body.yRot);
        model.leftArm.x = -model.rightArm.x;
        // The arms pivot around the rotated shoulder line. Preserve pitch when aiming up or down.
        arm.xRot = Mth.lerp(w, arm.xRot, -1.39f + .72f * model.head.xRot) - 1.92f*key.y + .004f*key.pitch;
        arm.yRot += 1.11f * twist - side * .17f * w;
        arm.zRot += side * .0026f * key.roll;
        if (!player.isUsingItem()) {
            other.xRot -= .39f * w + .67f * key.twist;
            other.zRot -= side * (.27f * w+.33f*stance);
            other.yRot += .39f*twist;
        }
    }
}
