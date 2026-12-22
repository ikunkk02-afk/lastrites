package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import static java.lang.Math.*;
import static com.shouyun.lastrites.AttackTrails.*;
import static com.shouyun.lastrites.RitualCombat.Art;

final class CombatVisuals {
    private record Burst(Vec3 center, double height, float yaw, Art art, long tick, int duration) {}
    private static final ArrayList<Burst> bursts = new ArrayList<>();
    private static ClientLevel world;
    private static long claw = -100;
    private static int clawSide;

    static void register() {
        NeoForge.EVENT_BUS.addListener(CombatVisuals::tick);
        NeoForge.EVENT_BUS.addListener(CombatVisuals::draw);
        NeoForge.EVENT_BUS.addListener(CombatVisuals::hud);
    }

    private static void tick(ClientTickEvent.Post event) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != world) {
            bursts.clear();
            claw = -100;
            world = current;
        }
        if (world != null) bursts.removeIf(b -> world.getGameTime() - b.tick >= b.duration);
    }

    static void receive(RitualCombat.Impact hit) {
        var mc = Minecraft.getInstance();
        if (world == null || world != mc.level || mc.player == null || hit.art() < 0 || hit.art() >= Art.values().length) return;
        var target = world.getEntity(hit.target());
        if (target == null || target.distanceToSqr(mc.player) > 48*48) return;
        Art art = Art.values()[hit.art()];
        var attacker = world.getEntity(hit.attacker());
        Vec3 from = attacker == null ? Vec3.ZERO : attacker.position().subtract(target.position());
        if (art == Art.CLAW && target == mc.player) {
            claw = world.getGameTime();
            clawSide = mc.player.getLookAngle().cross(new Vec3(0,1,0)).dot(from) < 0 ? -1 : 1;
            if (mc.options.getCameraType().isFirstPerson()) return;
        }
        int duration = switch (art) {
            case SWORD, CASH_SWORD, CLAW -> 14;
            case PAPER, BANKNOTE, INGOT, TALISMAN -> 20;
            default -> 12;
        };
        if (bursts.size() >= 32) bursts.removeFirst();
        bursts.add(new Burst(target.getBoundingBox().getCenter(), target.getBbHeight()*.5,
                (float)atan2(from.x,from.z), art, world.getGameTime(),duration));
    }

    // Concentric broken arcs, seal notches and four-point stars in local XY.
    static void seal(PoseStack pose, VertexConsumer out, double r, double turn, int color, double opacity, int points) {
        if (opacity <= 0 || r < .02) return;
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees((float)turn));
        for (int band = 0; band < 2; band++) {
            double radius = r * (band == 0 ? 1 : .84);
            for (int i = 0; i < 64; i++) {
                if (band == 1 && (i & 7) > 5) continue;
                double a = 2*PI*i/64, b = 2*PI*(i+1)/64;
                line(pose, out, radius*cos(a), radius*sin(a), radius*cos(b), radius*sin(b),
                        r * (band == 0 ? .009 : .016), color, opacity * .68);
            }
        }
        for (int i = 0; i < points; i++) {
            pose.mulPose(Axis.ZP.rotationDegrees(360f / points));
            line(pose, out, 0, .91*r, 0, 1.13*r, .013*r, 0xffe39a, opacity);
            line(pose, out, -.06*r, r, .06*r, r, .01*r, color, opacity);
            for (int j : new int[]{-1, 1}) {
                line(pose, out, .08*r*j, .87*r, 0, .73*r, .012*r, color, opacity);
                line(pose, out, .08*r*j, .87*r, 0, .96*r, .012*r, color, opacity);
            }
        }
        pose.popPose();
    }

    private static void line(PoseStack pose, VertexConsumer out, double x, double y, double X, double Y,
                             double width, int color, double opacity) {
        double length = hypot(X-x,Y-y);
        if (length < .00001) return;
        double a = width * (Y-y)/length, b = width * (x-X)/length;
        var m = pose.last().pose();
        int rgba = color | (int)(255 * Mth.clamp(opacity,0,1)) << 24;
        for (int s = -1; s <= 1; s += 2) {
            out.addVertex(m,(float)(x+s*a),(float)(y+s*b),0).setColor(rgba);
            out.addVertex(m,(float)(X+s*a),(float)(Y+s*b),0).setColor(rgba);
            out.addVertex(m,(float)(X-s*a),(float)(Y-s*b),0).setColor(rgba);
            out.addVertex(m,(float)(x-s*a),(float)(y-s*b),0).setColor(rgba);
        }
    }

    static void sparks(PoseStack pose, VertexConsumer out, double radius, double t, int color, int count) {
        for (int i = 0; i < count; i++) {
            double a = 2.4*i + .34*t, x = cos(a), y = sin(a);
            double r = radius * (.55 + .43*sin(i*13.7)) * (.32 + 1.2*sqrt(t));
            double end = r + radius * (.03 + .15*(1-t)) * (.65+.35*cos(53*i));
            line(pose, out, x*r, y*r, x*end, y*end, .011*(1-t), i%4==0 ? 0xfff6cd : color, 1-t);
            if (i%5==0) line(pose, out, x*end-y*.035,y*end+x*.035,x*end+y*.035,y*end-x*.035,.006,color,1-t);
        }
    }

    private static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || world == null || bursts.isEmpty()) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var p = SoulFire.worldPose(event);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var glow = buffers.getBuffer(SoulFire.FLAME);
        boolean details = Minecraft.getInstance().options.particles().get() != net.minecraft.client.ParticleStatus.MINIMAL;
        for (Burst b : bursts) {
            double t=unit((world.getGameTime()-b.tick+partial)/b.duration);
            Vec3 v=b.center.subtract(event.getCamera().getPosition());
            p.pushPose();
            p.translate(v.x,v.y,v.z);
            p.mulPose(event.getCamera().rotation());
            SoulFire.impact(p,glow,b.art,t,b.height,details && v.lengthSqr()<400);
            p.popPose();
        }
        buffers.endBatch(SoulFire.FLAME);
        var out = buffers.getBuffer(INK);
        for (Burst b : bursts) {
            double t = unit((world.getGameTime()-b.tick+partial)/b.duration);
            double fade = 1-t;
            int color = b.art.color;
            Vec3 v = b.center.subtract(event.getCamera().getPosition());
            p.pushPose();
            p.translate(v.x,v.y,v.z);
            p.mulPose(Axis.YP.rotation(b.yaw));
            // The floor and binding trails occupy the target's space, even when viewed from the side.
            if (b.art == Art.INGOT) quake(p,out,t,b.height);
            if (b.art == Art.BANKNOTE) bind(p,out,t);
            if (b.art == Art.TALISMAN) {
                p.popPose();
                continue;
            }
            p.mulPose(Axis.YP.rotation(-b.yaw));
            p.mulPose(event.getCamera().rotation());
            p.translate(0,.06,.44);
            switch (b.art) {
                case PAPER -> {
                    for (int i=0;i<4;i++) {
                        p.mulPose(Axis.ZP.rotationDegrees(90));
                        double d=.70-.23*sin(PI*sqrt(t));
                        stroke(p,out,d-.22,d,.024,d,d,.024,0xffcf53,fade);
                        stroke(p,out,d-.28,d+.059,0,d,d+.059,.013,0xffed88,fade);
                        line(p,out,d,d,d,d-.22,.024,color,fade);
                        line(p,out,d-.06,d-.06,d-.16,d-.16,.018,0xfff6d6,fade);
                    }
                }
                case SWORD, CASH_SWORD -> {
                    // Contact is brief and local. The moving blade already supplies the long cut.
                    p.mulPose(Axis.ZP.rotationDegrees(b.art == Art.SWORD ? 24 : -34));
                    flash(p,out,.49*fade,color,fade);
                    p.mulPose(Axis.ZP.rotationDegrees(90));
                    flash(p,out,.26*fade,0xffc04d,fade);
                }
                case CLAW -> {
                    p.mulPose(Axis.ZP.rotationDegrees(-52));
                    scratches(p,out,t);
                }
                default -> {}
            }
            motes(p,out,t,color,b.art == Art.HURT ? 9 : 18);
            p.popPose();
        }
        buffers.endBatch(INK);
    }

    private static void flash(PoseStack p, VertexConsumer out, double r, int color, double a) {
        for (int i=0;i<2;i++) {
            stroke(p,out,0,0,.22*r,r,0,0,color,.53*a);
            stroke(p,out,0,0,.072*r,1.19*r,0,0,0xfffbd5,a);
            p.mulPose(Axis.ZP.rotationDegrees(180));
        }
    }

    private static void motes(PoseStack p, VertexConsumer out, double t, int color, int count) {
        for (int i=0;i<count;i++) {
            double a=2.4*i, speed=.44+.59*abs(sin(17*i)), r=.06+speed*(1-pow(1-t,3));
            p.pushPose();
            p.translate(cos(a)*r,sin(a)*r-.39*t*t,.1*sin(13*i));
            p.mulPose(Axis.ZP.rotation((float)(a-.68*t*cos(a))));
            double f=1-t, w=(.013+.013*speed)*f;
            stroke(p,out,-.21*f*speed,0,0,0,0,w,color,f);
            stroke(p,out,0,0,w,.064*f,0,0,0xffffdd,f);
            p.popPose();
        }
    }

    private static void bind(PoseStack p, VertexConsumer out, double t) {
        for (int strand=0;strand<2;strand++) {
            double x=0,y=0,z=0,w=0;
            for (int i=0;i<=44;i++) {
                double u=i/44., a=PI*(u*2.7+strand-2.6*t);
                double r=.84-.41*sin(PI*sqrt(t)), X=r*cos(a), Y=(u-.5)*1.54-.16*t, Z=r*sin(a);
                double W=.048*sin(PI*u)*(1-t);
                if (i>0) {
                    band(p,out,x,y,z,w,X,Y,Z,W,tint(0x035862,.82*(1-t)),tint(0x33ffd1,1-t));
                    band(p,out,x,y+w,z,w*.16,X,Y+W,Z,W*.16,tint(0xc2ffef,1-t),tint(0xc2ffef,1-t));
                }
                x=X; y=Y; z=Z; w=W;
            }
        }
    }

    private static void quake(PoseStack p, VertexConsumer out, double t, double h) {
        double f=1-t, r=1.56*(1-f*f*f);
        p.pushPose();
        p.translate(0,-h+.045,0);
        for (int i=0;i<12;i++) {
            p.mulPose(Axis.YP.rotationDegrees(30));
            double d=r*(.72+.27*cos(21*i));
            stroke(p,out,d,0,0,d+.11,.83*f*abs(sin(12*i)),.041*f,0xffb51b,f);
            p.pushPose();
            p.mulPose(Axis.XP.rotationDegrees(90));
            stroke(p,out,.1,0,.035*f,d,.11,.015*f,0xffdb55,f);
            stroke(p,out,d,.11,.015*f,d+.31,-.04,0,0xff8212,f);
            p.popPose();
        }
        p.popPose();
    }

    private static void scratches(PoseStack p, VertexConsumer out, double t) {
        for (int i=-1;i<=1;i++) {
            double length=(.71-.09*abs(i))*(1-t*t), y=.145*i;
            double head=-length+2*length*unit(6*t);
            for (int j=0;j<18;j++) {
                double u=j/18., v=(j+1)/18.;
                double x=-length+(head+length)*u, X=-length+(head+length)*v;
                double Y=y+.21*x*x, Y2=y+.21*X*X;
                double w=.043*sin(PI*u)*(1-t), W=.043*sin(PI*v)*(1-t);
                stroke(p,out,x,Y,2.1*w,X,Y2,2.1*W,0x251139,.55*(1-t));
                stroke(p,out,x,Y,w,X,Y2,W,0x9741e5,1-t);
                stroke(p,out,x,Y-.3*w,.31*w,X,Y2-.3*W,.31*W,0x74fff0,1-t);
            }
        }
    }

    private static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (world == null || mc.player == null || !mc.player.isAlive() || mc.options.hideGui) return;
        double t=(world.getGameTime()-claw+event.getPartialTick().getGameTimeDeltaPartialTick(false))/15.;
        if (t<0 || t>=1) return;
        var g=event.getGuiGraphics();
        var p=g.pose();
        float scale=min(g.guiHeight()*.51f, g.guiWidth()*.32f);
        p.pushPose();
        p.translate(g.guiWidth()*(.5+clawSide*.382),g.guiHeight()*(.42+.12*t),0);
        p.scale(scale,scale,1);
        p.mulPose(Axis.ZP.rotationDegrees(90+clawSide*33));
        scratches(p,g.bufferSource().getBuffer(INK),t);
        g.flush();
        p.popPose();
    }
}
