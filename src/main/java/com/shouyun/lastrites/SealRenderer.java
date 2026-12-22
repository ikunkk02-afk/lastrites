package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import static java.lang.Math.*;

final class SealRenderer {
    private static final RenderType PAPER = RenderType.entityCutoutNoCull(LastRites.id("textures/items/talisman.png"));

    static void draw(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || mc.level==null) return;
        var buffers = mc.renderBuffers().bufferSource();
        var pose = SoulFire.worldPose(e);
        var camera = e.getCamera();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        boolean drew = false;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !(mob instanceof Jiangshi || mob instanceof Zombie)
                    || !mob.isAlive() || mob.distanceToSqr(camera.getPosition()) > 64*64) continue;
            var state = CorpseSeal.state(mob);
            if (state == null && mob instanceof Jiangshi j && j.getEntityData().get(Jiangshi.LED))
                state = new CorpseSeal.State(null, mob.position(), 0, mob.level().getGameTime()+100,
                        Mth.rotLerp(partial,mob.yHeadRotO,mob.yHeadRot));
            if (state == null) continue;
            drew = true;
            float left = state.left(mob)-partial;
            float yaw = state.attached() ? state.yaw() : Mth.rotLerp(Mth.clamp(1-left/6,0,1),
                    Mth.rotLerp(partial,mob.yHeadRotO,mob.yHeadRot),CorpseSeal.facing(mob,state.origin()));
            Vec3 top = CorpseSeal.forehead(mob,yaw).add(mob.getPosition(partial).subtract(mob.position()));
            float t = state.attached() ? 1 : Mth.clamp(1-left/state.flight(),0,1);
            double burn = state.attached() ? Mth.clamp(1-left/CorpseSeal.BURN,0,1) : 0;
            Vec3 at = state.attached() ? top : path(state.origin(),top,t,yaw);
            Vec3 v = at.subtract(camera.getPosition());
            pose.pushPose();
            pose.translate(v.x,v.y,v.z);
            if (!state.attached()) {
                pose.pushPose();
                pose.mulPose(camera.rotation());
                var glow = buffers.getBuffer(SoulFire.FLAME);
                SoulFire.sprite(pose,glow,SoulFire.STAR,SoulFire.RED,t,.74,0,-.2,-.12,.52,.46);
                SoulFire.sprite(pose,glow,SoulFire.PLUME,SoulFire.GOLD,t,.7,0,-.15,-.11,.3,.46);
                pose.popPose();
            }
            var out = buffers.getBuffer(RenderType.lightning());
            if (!state.attached()) {
                for (int i=1;i<=14;i++) {
                    double k = i/15.;
                    Vec3 trail = path(state.origin(),top,max(0,t-k*.35),yaw).subtract(at);
                    pose.pushPose();
                    pose.translate(trail.x,trail.y-.19,trail.z);
                    pose.mulPose(camera.rotation());
                    double w = .042*(1-k);
                    quad(pose,out,-w,0,0,0,0,0,0,w,0xff5214,200);
                    quad(pose,out,0,0,0,w,w,0,0,0,0xffce39,200);
                    pose.popPose();
                }
            } else {
                pose.pushPose();
                Vec3 ground = mob.getPosition(partial).subtract(at);
                pose.translate(ground.x,ground.y+.026,ground.z);
                pose.mulPose(Axis.XP.rotationDegrees(90));
                double age = CorpseSeal.HOLD-left;
                CombatVisuals.seal(pose,out,.62+.045*sin(age*.16),age*1.4,0xff641e,
                        (.53+.17*cos(age*.18))*(1-burn),8);
                pose.popPose();
            }
            float fromYaw = state.attached() ? yaw : (float)toDegrees(atan2(top.x-state.origin().x,state.origin().z-top.z));
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(t*t,fromYaw,yaw)));
            float scale = (float)(mob.getScale()*(1+.28*sin(t*PI)));
            pose.scale(scale,scale,scale);
            pose.mulPose(Axis.ZP.rotationDegrees((float)(-45*pow(1-t,2)+19*sin(PI*2*t))));
            pose.mulPose(Axis.XP.rotationDegrees((float)(-24*sin(PI*t))));
            if (state.attached()) {
                double age = CorpseSeal.HOLD-left;
                pose.pushPose();
                pose.translate(0,-.18,.035);
                if (burn == 0 && age > 7) {
                    double light = .45+.3*sin(age*.17);
                    quad(pose,out,-.115,-.09,-.075,.29,.115,-.09,-.075,.29,0xff6614,(int)(58*light));
                    for (int side : new int[]{-1,1}) {
                        double h = .12-.38*((age%32)/32);
                        quad(pose,out,side*.104,h,-.006,.022,side*.164,h,-.006,0,0xffbc3d,(int)(195*light));
                    }
                }
                if (age<12) CombatVisuals.sparks(pose,out,.56,age/12,0xffbd2e,20);
                if (burn>0) {
                    for (int i=0;i<8;i++) {
                        double x = -.1+.028*i, y = .18-.56*(1-burn);
                        double h = .05+.075*(.5+.5*sin(i*13+left*1.45));
                        quad(pose,out,x,y,.01,.027,x+.017,y+h,.01,0,0xff6214,206);
                        quad(pose,out,x,y,.012,.014,x-.012,y+.57*h,.012,0,0xffea49,245);
                    }
                }
                pose.popPose();
            }
            var paper = buffers.getBuffer(PAPER);
            double time = (mc.level.getGameTime()%10000)+partial;
            for (int i=0;i<14;i++) {
                double a=i/14., b=(i+1)/14.;
                double endA=edge(a,burn), endB=edge(b,burn);
                double charA=max(0,endA-(burn>0?.075:0)), charB=max(0,endB-(burn>0?.075:0));
                strip(pose,paper,a,b,0,0,charA,charB,time,t,0xffffffff,0xffffffff);
                if (burn>0) strip(pose,paper,a,b,charA,charB,endA,endB,time,t,0xff48170a,0xffff7420);
            }
            pose.popPose();
        }
        if (drew) {
            buffers.endBatch(SoulFire.FLAME);
            buffers.endBatch(PAPER);
            buffers.endBatch(RenderType.lightning());
        }
    }

    private static void quad(PoseStack p, VertexConsumer out, double x, double y, double z, double w,
                             double X, double Y, double Z, double W, int color, int alpha) {
        int argb = color | (alpha << 24);
        var m = p.last().pose();
        out.addVertex(m, (float)x, (float)(y-w), (float)z).setColor(argb);
        out.addVertex(m, (float)X, (float)(Y-W), (float)Z).setColor(argb);
        out.addVertex(m, (float)X, (float)(Y+W), (float)Z).setColor(argb);
        out.addVertex(m, (float)x, (float)(y+w), (float)z).setColor(argb);
        // Lightning culls back faces. The effect must also read from the target's side.
        out.addVertex(m, (float)x, (float)(y+w), (float)z).setColor(argb);
        out.addVertex(m, (float)X, (float)(Y+W), (float)Z).setColor(argb);
        out.addVertex(m, (float)X, (float)(Y-W), (float)Z).setColor(argb);
        out.addVertex(m, (float)x, (float)(y-w), (float)z).setColor(argb);
    }

    private static Vec3 path(Vec3 start, Vec3 end, double t, float yaw) {
        Vec3 side = end.subtract(start).cross(new Vec3(0,1,0)).normalize();
        // When cast from behind, curl around the hat before landing on the face.
        Vec3 forward = Vec3.directionFromRotation(0,yaw);
        double behind = max(0,forward.dot(end.subtract(start).normalize()));
        double around = behind * pow(sin(PI * pow(t,3)),.8);
        return start.lerp(end,t).add(0,.32*sin(t*PI)+.64*around,0)
                .add(side.scale(.19*sin(2*PI*t)+.76*around)).add(forward.scale(.56*around));
    }

    private static double edge(double x,double burn) {
        return Mth.clamp(1-burn+sin(PI*burn)*(.033*sin(26*x+burn*15)+.02*cos(51*x)),0,1);
    }

    private static void strip(PoseStack pose,VertexConsumer out,double a,double b,double topA,double topB,
                              double bottomA,double bottomB,double time,double t,int tint,int rim) {
        vertex(pose,out,a,topA,time,t,tint);
        vertex(pose,out,a,bottomA,time,t,rim);
        vertex(pose,out,b,bottomB,time,t,rim);
        vertex(pose,out,b,topB,time,t,tint);
    }

    private static void vertex(PoseStack pose,VertexConsumer out,double x,double y,double time,double t,int color) {
        double curl = y*y*(.035+.022*sin(time*.32)+.12*(1-t));
        out.addVertex(pose.last().pose(),(float)((x-.5)*.19),(float)(-y*.56),(float)curl)
                .setColor(color).setUv((float)((1+x*14)/64),(float)((1+y*42)/64))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose.last(),0,0,1);
    }
}
