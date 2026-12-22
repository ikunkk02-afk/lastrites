package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.util.RenderUtil;

import static java.lang.Math.*;
import static net.minecraft.client.renderer.RenderStateShard.*;

final class AttackTrails {
    // Depth-test against the scene. Transparent feathered edges must not write depth over the next stroke.
    static final RenderType INK = RenderType.create("lastrites_stroke", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 8192, RenderType.CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(COLOR_WRITE).setCullState(NO_CULL).createCompositeState(false));

    static double unit(double x) { return Mth.clamp(x, 0, 1); }

    static int tint(int color, double opacity) {
        return color | (int)(255 * unit(opacity)) << 24;
    }

    // Width and opacity can taper independently at either end and at either edge.
    static void band(PoseStack p, VertexConsumer out, double x, double y, double z, double w,
                             double X, double Y, double Z, double W, int lower, int upper) {
        var m = p.last().pose();
        out.addVertex(m,(float)x,(float)(y-w),(float)z).setColor(lower);
        out.addVertex(m,(float)X,(float)(Y-W),(float)Z).setColor(lower);
        out.addVertex(m,(float)X,(float)(Y+W),(float)Z).setColor(upper);
        out.addVertex(m,(float)x,(float)(y+w),(float)z).setColor(upper);
    }

    static void stroke(PoseStack p, VertexConsumer out, double x, double y, double w,
                       double X, double Y, double W, int color, double alpha) {
        int rgba = tint(color, alpha);
        band(p,out,x,y,0,w,X,Y,0,W,rgba,rgba);
    }

    // Work in each animated sleeve's local coordinates. The four nail tips follow both shoulder and root.
    static void claws(PoseStack p, VertexConsumer out, GeoBone root) {
        p.pushPose();
        RenderUtil.prepMatrixForBone(p,root);
        double extension = unit(-root.getPosZ()/4.15);
        double glow = unit((abs(root.getRotY()) + abs(root.getRotX()))*4);
        for (var arm : root.getChildBones()) {
            int side = switch (arm.getName()) {
                case "armRight" -> -1;
                case "armLeft" -> 1;
                default -> 0;
            };
            if (side == 0) continue;
            for (int i=0;i<4;i++) {
                p.pushPose();
                RenderUtil.prepMatrixForBone(p,arm);
                p.translate(side*(4.89+.92*i)/16,10.55/16,1.32/16);
                p.mulPose(Axis.ZP.rotationDegrees(-90));
                double length=(.063+.25*extension)*glow;
                for (int j=0;j<2;j++) {
                    p.mulPose(Axis.XP.rotationDegrees(90));
                    stroke(p,out,-.08,0,.029,length,0,0,0x742bd3,.86*glow);
                    stroke(p,out,-.06,0,.012,.87*length,0,0,0x76fff0,glow);
                }
                p.popPose();
            }
        }
        p.popPose();
    }

    static void offer(PoseStack p, MultiBufferSource buffers, ItemStack stack, CombatMotion motion, double age, int side) {
        if (motion == CombatMotion.TALISMAN) return; // The server tracks the real flying seal.
        int count = switch (motion) {
            case INGOT -> 1;
            case BANKNOTE -> 5;
            case PAPER -> 3;
            default -> 9;
        };
        int color = RitualCombat.Art.of(((Offering)stack.getItem()).name).color;
        for (int i=0; i<count; i++) {
            double t = unit((age - .85 - i*(motion == CombatMotion.JOSS ? .25 : .5))/(motion.duration-3));
            if (t <= 0 || t >= 1) continue;
            double u = count == 1 ? 0 : 2.*i/(count-1)-1;
            double pulse = unit(t*6)*unit((1-t)*3);
            double a = 2*PI*i/count + 4.6*t;
            double x, y, depth, roll, flip;
            switch (motion) {
                case INGOT -> {
                    x=.43*(1-t); y=.66*sin(PI*t)-.93*t*t; depth=1.18+2.52*t;
                    roll=-16*(1-t); flip=32*t;
                }
                case PAPER -> {
                    x=.42*(1-t)+u*.89*sqrt(t); y=-.35+.98*t-.15*abs(u);
                    depth=1.1+2.36*t; roll=-u*26+10*sin(a); flip=14*cos(a);
                }
                case BANKNOTE -> {
                    x=.39*(1-t)+.94*sin(a)*sqrt(t); y=.52*cos(a)*sqrt(t)-.12;
                    depth=1.24+2.28*t; roll=30*sin(a)+24; flip=42*cos(a);
                }
                default -> {
                    double fan=u*.83;
                    x=.13+sin(fan)*(1.03+2.45*t); y=.28*sin(PI*t)-.22*t+.16*cos(i*2.4);
                    depth=(1.27+2.58*t)*cos(fan); roll=-u*61+237*t; flip=55*sin(a);
                }
            }
            p.pushPose();
            p.translate(side*x,y,-depth);
            var ink = buffers.getBuffer(INK);
            p.mulPose(Axis.ZP.rotationDegrees((float)(side*roll)));
            double length = motion == CombatMotion.INGOT ? .63 : .33;
            for (int s=-1; s<=1; s+=2) {
                double dx=s*.11*pulse;
                band(p,ink,dx,0,0,.019*pulse,dx*.47,-.09,length,0,tint(color,.8*pulse),tint(color,.17*pulse));
            }
            p.mulPose(Axis.XP.rotationDegrees((float)flip));
            p.mulPose(Axis.YP.rotationDegrees((float)(motion == CombatMotion.INGOT ? 180*t : 21*sin(a))));
            float scale = (float)(pulse * (motion == CombatMotion.INGOT ? .68 : motion == CombatMotion.JOSS ? .29 : .40));
            p.scale(scale,scale,scale);
            var mc = Minecraft.getInstance();
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, p, buffers, mc.level, i);
            p.popPose();
        }
    }
}
