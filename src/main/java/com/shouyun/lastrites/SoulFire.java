package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;
import java.io.UncheckedIOException;

import static com.shouyun.lastrites.AttackTrails.unit;
import static com.shouyun.lastrites.RitualCombat.Art;
import static java.lang.Math.*;
import static net.minecraft.client.renderer.RenderStateShard.*;

/** One draw format for the curved meshes and the analytic glyphs. All times are local to a cast. */
final class SoulFire {
    private static ShaderInstance shader;
    static final RenderType FLAME = RenderType.create("lastrites_soul_fire", DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS, 16384, RenderType.CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> shader)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));
    static final int CUT=0, WHEEL=1, STAR=2, COIN=3, PLUME=4;
    static final int RED=0, GOLD=1, JADE=2, BLUE=3, VIOLET=4;

    // AFTER_LEVEL runs after the shader pack composite, with the camera rotation popped.
    static PoseStack worldPose(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        var pose = new PoseStack();
        pose.mulPose(event.getModelViewMatrix());
        return pose;
    }

    static void register(RegisterShadersEvent event) {
        try {
            var program = new ShaderInstance(event.getResourceProvider(), LastRites.id("soul_fire"),
                    DefaultVertexFormat.POSITION_TEX_COLOR);
            event.registerShader(program, loaded -> shader=loaded);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int effect(int motif, int hue, double age, double opacity) {
        // Per-quad data allows simultaneous casts without changing a uniform halfway through a buffer.
        return (int)(255*unit(opacity))<<24 | motif<<16 | hue<<8 | (int)(255*unit(age));
    }

    private static void vertex(PoseStack pose, VertexConsumer out, double x, double y, double z,
                               double u, double v, int effect) {
        out.addVertex(pose.last().pose(),(float)x,(float)y,(float)z).setUv((float)u,(float)v).setColor(effect);
    }

    static void sprite(PoseStack p, VertexConsumer out, int motif, int hue, double age, double opacity,
                       double x, double y, double z, double w, double h) {
        if (opacity < .006 || w <= .001 || h <= .001) return;
        int fx=effect(motif,hue,age,opacity);
        vertex(p,out,x-w,y-h,z,-1,-1,fx);
        vertex(p,out,x+w,y-h,z, 1,-1,fx);
        vertex(p,out,x+w,y+h,z, 1, 1,fx);
        vertex(p,out,x-w,y+h,z,-1, 1,fx);
    }

    static double ease(double x) {
        double u=unit(x);
        return u*u*(3-2*u);
    }

    // A partial cylinder around the wielder, with individually swept head, dissolving tail and rising tips.
    static void wave(PoseStack p, VertexConsumer out, double t, int side, int hue,
                     double tilt, double width, double depth, double thickness, double alpha) {
        if (t<=0 || t>=1) return;
        p.pushPose();
        p.translate(0,-.12,-depth);
        p.mulPose(Axis.ZP.rotationDegrees((float)(side*tilt)));
        double head=unit(t*4.05), tail=ease((t-.39)/.61)*.93;
        double thick=thickness*(.48+.52*unit(t*6))*(1-t*.32);
        int fx=effect(CUT,hue,t,alpha*(1-pow(t,2.4))*unit(t*15));
        double X=0,Y=0,Z=0;
        for (int i=0;i<=40;i++) {
            double u=i/40., q=tail+(head-tail)*u, a=1.20*(1-2*q);
            double x=side*width*sin(a), z=width*.62*(1-cos(a));
            double y=width*((hue==GOLD ? .155 : .29)*(1-cos(a*1.85))-.064);
            if (i>0) {
                vertex(p,out,X,Y-thick,Z,(i-1)/40.,-1,fx);
                vertex(p,out,x,y-thick,z,u,-1,fx);
                vertex(p,out,x,y+thick,z,u, 1,fx);
                vertex(p,out,X,Y+thick,Z,(i-1)/40.,1,fx);
            }
            X=x; Y=y; Z=z;
        }
        p.popPose();
    }

    static void blade(PoseStack p, VertexConsumer out, CombatMotion motion, double age, int side, boolean detailed) {
        boolean gold=motion==CombatMotion.CROSS || motion==CombatMotion.DRAW;
        boolean art=motion==CombatMotion.CROSS || motion==CombatMotion.STRIKE;
        int hue=gold ? GOLD : RED;
        if (!art) {
            double t=(age-.55)/6.7;
            wave(p,out,t,side,hue,gold ? -32 : 22,1.34,1.58+.54*t,.56,.98);
            if (detailed) scatter(p,out,t,side,hue,gold ? -32 : 22,1.6,1.28,18);
            return;
        }

        // Bridge the gap from the actual reach of the hand to the detached wave in side views.
        double launch=(age-(gold ? 2.5 : 3.1))/4.6;
        if (launch>0 && launch<1)
            wave(p,out,launch,side,hue,gold ? 39 : 30,1.08+launch*.83,1.14+1.55*launch,.25,.73);
        if (gold) {
            double back=(age-7.45)/4.3;
            if (back>0 && back<1)
                wave(p,out,back,-side,hue,39,1.06+back*.76,1.11+back*1.55,.25,.73);
        }

        double t=age/motion.duration, gather=ease(age/3)*(1-ease((age-3)/3));
        // Draw energy along the weapon side during the wind-up.
        sprite(p,out,STAR,hue,t,gather,.63*side,.19,-1.16,.86,.72);
        if (detailed && gather>.01) {
            for (int i=0;i<15;i++) {
                double a=i*2.4+1.6*age, r=(1-ease(age/4))*(.36+.34*sin(i*3.7));
                sprite(p,out,STAR,hue,t,gather,.63*side+r*cos(a),.19+r*sin(a),-1.21,.12,.11);
            }
        }
        if (gold) {
            constellation(p,out,age,side,detailed);
            double first=(age-2.3)/14.6, second=(age-6.85)/11.7;
            wave(p,out,first,side,GOLD,39,1.92,2.25+first*1.33,.76,1);
            wave(p,out,second,-side,GOLD,39,2.03,2.19+second*1.7,.83,1);
            if (detailed) {
                scatter(p,out,first,side,GOLD,39,2.16,1.85,31);
                scatter(p,out,second,-side,GOLD,39,2.13,1.97,31);
            }
            double pulse=unit((age-8.2)/5.);
            sprite(p,out,STAR,GOLD,t,sin(PI*sqrt(pulse)),0,-.18,-2.5,2.3,.81);
        } else {
            double cut=(age-2.6)/12.3;
            double depth=2.33+max(0,cut)*2.18;
            if (detailed) {
                wave(p,out,(age-3.5)/12,side,RED,23,2.38,depth+.38,.59,.71);
                wave(p,out,(age-4.1)/9.4,side,GOLD,37,2.19,depth-.08,.17,.79);
                scatter(p,out,cut,side,RED,30,2.33,2.17,53);
            }
            wave(p,out,cut,side,RED,30,2.32,depth,1.21,1);
            double burst=unit((age-3.5)/5);
            sprite(p,out,STAR,RED,t,sin(PI*sqrt(burst)),-.15*side,-.21,-2.29,2.35,.85);
        }
    }

    static void impact(PoseStack p, VertexConsumer out, Art art, double t, double height, boolean detailed) {
        int hue=switch (art) {
            case SWORD, TALISMAN -> RED;
            case PAPER, CASH_SWORD, INGOT -> GOLD;
            case BANKNOTE, HURT -> JADE;
            case JOSS -> BLUE;
            case CLAW -> VIOLET;
        };
        double fade=1-ease(t), hit=1-ease(t*2.3);
        double spread=1-pow(1-t,3);
        if (art!=Art.TALISMAN) {
            sprite(p,out,STAR,hue,t,hit,0,.08,.51,1.21,.6);
            sprite(p,out,STAR,hue,t,.67*hit,0,.08,.5,.56,.99);
        }
        if (art==Art.HURT) return;
        if (art==Art.PAPER || art==Art.TALISMAN) {
            // A closing seal behind the target leaves the face and the paper legible.
            p.pushPose();
            p.mulPose(Axis.ZP.rotationDegrees((float)(68*spread)));
            double size=art==Art.TALISMAN ? 1.56-.55*spread : .51+.87*spread;
            sprite(p,out,WHEEL,hue,t,fade*.96,0,0,-.57,size,size);
            p.popPose();
        }
        if (art==Art.BANKNOTE || art==Art.INGOT) {
            p.pushPose();
            p.translate(0,-height+.12,0);
            p.mulPose(Axis.XP.rotationDegrees(74));
            p.mulPose(Axis.ZP.rotationDegrees((float)(-125*t)));
            double size=(art==Art.INGOT ? 1.94 : 1.31)*spread;
            sprite(p,out,WHEEL,hue,t,fade,0,0,0,size,size);
            p.popPose();
        }
        if (art==Art.JOSS) {
            p.pushPose();
            p.mulPose(Axis.ZP.rotationDegrees((float)(-60+165*spread)));
            double r=.26+.46*spread;
            sprite(p,out,COIN,hue,t,.88*fade,0,0,.49,r,r);
            p.popPose();
        }
        if (!detailed) return;
        int count=art==Art.INGOT ? 13 : art==Art.JOSS ? 5 : 8;
        for (int i=0;i<count;i++) {
            double a=i*TAU/count;
            double q=unit((t-.025*(i%4))/.89), f=sin(PI*sqrt(q));
            double scale=.65+.34*cos(17*i);
            if (art==Art.SWORD || art==Art.INGOT || art==Art.BANKNOTE || art==Art.CLAW) {
                double radius=art==Art.INGOT ? 1.55*spread : .36+.59*spread;
                double angle=a+(art==Art.BANKNOTE ? 3.7*t : .31*t);
                double y=art==Art.INGOT ? -height+.17 : -.66+.81*q;
                double h=(art==Art.INGOT ? 1.36 : .64)*scale*f;
                double x=cos(angle)*radius, z=sin(angle)*radius;
                sprite(p,out,PLUME,hue,q,.94*f,x,y+.65*h,z,.46*h,h);
                sprite(p,out,STAR,hue,q,f,x,y,z,.32,.32);
            } else {
                p.pushPose();
                p.mulPose(Axis.ZP.rotation((float)(a+.28*t)));
                double r=spread*(.75+.79*scale);
                sprite(p,out,STAR,hue,q,f,0,r,.51,.14*f,.5*f);
                if (art==Art.PAPER || art==Art.TALISMAN)
                    sprite(p,out,PLUME,hue,q,.81*f,0,r,-.27,.12*f,.36*f);
                p.popPose();
            }
        }
    }

    private static void constellation(PoseStack p, VertexConsumer out, double age, int side, boolean detailed) {
        double t=age/20., enter=ease(age/4.2), exit=ease((age-12.5)/6.2);
        double glow=enter*(1-exit);
        double radius=.53+.89*enter+.25*exit;
        p.pushPose();
        p.translate(0,-.13,-3.07);
        p.mulPose(Axis.ZP.rotationDegrees((float)(side*(46+99*t))));
        sprite(p,out,WHEEL,GOLD,t,.91*glow,0,0,0,radius,radius);
        p.popPose();
        for (int i=0;i<7;i++) {
            double f=ease((age-i*.28)/3.15)*(1-ease((age-12.6-i*.23)/4.6));
            if (f<=0) continue;
            double angle=TAU*i/7.+side*(t*4.43+.36*sin(PI*t));
            double x=(1-f)*side*(.56+i*.02)+f*1.6*cos(angle);
            double y=(1-f)*(-.3+.12*i)+f*(1.52*sin(angle)-.13);
            double z=-1.15-f*(1.86+.25*cos(angle));
            if (detailed) {
                for (int j=1;j<=6;j++) {
                    double a=angle-j*.072*side;
                    sprite(p,out,STAR,GOLD,t,glow*(7-j)*.084,cos(a)*1.6,sin(a)*1.52-.13,z,.16,.16);
                }
            }
            sprite(p,out,STAR,GOLD,t,.79*f,x,y,z,.54,.54);
            p.pushPose();
            p.translate(x,y,z+.015);
            p.mulPose(Axis.ZP.rotation((float)(-angle*.78)));
            p.mulPose(Axis.YP.rotationDegrees((float)(43*sin(angle*3)+360*exit)));
            double size=.19*f;
            sprite(p,out,COIN,GOLD,t,f,0,0,0,size,size);
            p.popPose();
        }
    }

    private static void scatter(PoseStack p, VertexConsumer out, double t, int side, int hue,
                                float tilt, double depth, double width, int count) {
        if (t<=0 || t>=1) return;
        p.pushPose();
        p.translate(0,-.12,-depth);
        p.mulPose(Axis.ZP.rotationDegrees(side*tilt));
        for (int i=0;i<count;i++) {
            double u=(i+.5)/count, a=(1-2*u)*1.2, q=(t-u*.235)/(.47+.32*abs(sin(i*71.)));
            if (q<=0 || q>=1) continue;
            double lift=.27+1.16*abs(sin(i*11.4)), f=sin(PI*sqrt(q));
            double x=side*(width*sin(a)-(.31+.47*sin(i*3.7))*q);
            double y=width*((hue==GOLD ? .155 : .29)*(1-cos(a*1.85))-.064)+lift*q*(i%5==1 ? -.82 : 1)-.48*q*q;
            double z=width*.62*(1-cos(a))-.94*q;
            p.pushPose();
            p.translate(x,y,z);
            p.mulPose(Axis.ZP.rotationDegrees((float)(side*(24+52*sin(12.7*i)+49*q))));
            if (i%4==0 && hue==RED)
                sprite(p,out,PLUME,hue,q,.87*f,0,.16*f,0,.17*f,.38*f);
            else sprite(p,out,STAR,hue,q,f,0,0,0,.034*f,(.11+lift*.11)*f);
            p.popPose();
        }
        p.popPose();
    }
}
