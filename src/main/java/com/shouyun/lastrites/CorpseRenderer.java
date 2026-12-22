package com.shouyun.lastrites;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

/** Orient each cuboid along the simulated bone, retaining skin UVs and the player's outer layer. */
final class CorpseRenderer extends EntityRenderer<Corpse> {
    private static final ResourceLocation VILLAGER=ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
    private static final ResourceLocation ROBE=ResourceLocation.withDefaultNamespace("textures/entity/villager/type/plains.png");
    private final ModelPart wide,slim,villager;

    CorpseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        wide=ctx.bakeLayer(ModelLayers.PLAYER);
        slim=ctx.bakeLayer(ModelLayers.PLAYER_SLIM);
        var mesh=net.minecraft.client.model.VillagerModel.createBodyModel();
        // Separate arms instead of the villager's fused trading pose.
        for(String side:new String[]{"left","right"})
            mesh.getRoot().addOrReplaceChild(side+"_arm",CubeListBuilder.create().texOffs(44,22)
                    .addBox(-2,0,-2,4,8,4).texOffs(40,38).addBox(-2,8,-2,4,4,4),PartPose.ZERO);
        villager=LayerDefinition.create(mesh,64,64).bakeRoot();
        villager.getChild("head").getChild("hat").visible=false;
        shadowRadius=.28f;
    }

    private PlayerSkin skin(Corpse e) {
        var mc=Minecraft.getInstance();
        var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(e.ownerId());
        if (info!=null) return info.getSkin();
        if (e.profile==null) return DefaultPlayerSkin.get(e.ownerId());
        var profile=e.profile.gameProfile();
        var future=mc.getSkinManager().getOrLoad(profile);
        return future.isCompletedExceptionally()?DefaultPlayerSkin.get(profile):future.getNow(DefaultPlayerSkin.get(profile));
    }

    @Override public ResourceLocation getTextureLocation(Corpse e) {
        return e.physics==null || e.physics.villager?VILLAGER:skin(e).texture();
    }

    @Override public void render(Corpse e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (e.physics==null || e.physics.x[0]==null) return;
        Vec3[] v=new Vec3[BodyPhysics.COUNT];
        Vec3 origin=e.getPosition(partial);
        for (int i=0;i<v.length;i++) v[i]=e.point(i,partial).subtract(origin);
        if (e.physics.villager) {
            draw(villager,v,e.physics.size,pose,buffers.getBuffer(RenderType.entityCutoutNoCull(VILLAGER)),light);
            draw(villager,v,e.physics.size,pose,buffers.getBuffer(RenderType.entityCutoutNoCull(ROBE)),light);
        } else {
            var skin=skin(e);
            draw(skin.model()==PlayerSkin.Model.SLIM?slim:wide,v,e.physics.size,pose,
                    buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture())),light);
        }
    }

    private void draw(ModelPart root,Vec3[] v,double s,PoseStack pose,VertexConsumer out,int light) {
        boolean npc=root==villager;
        Vec3 across=v[0].subtract(v[1]).add(v[2].subtract(v[3])).normalize();
        Vec3 shoulder=v[0].lerp(v[1],.5);
        Vec3 hips=v[2].lerp(v[3],.5);
        Vec3 down=hips.subtract(shoulder).normalize();
        part(root,"body",npc?null:"jacket",shoulder.subtract(down.scale(.115*s)),down,across,0,0,s,pose,out,light);
        part(root,"head",npc?null:"hat",v[8],shoulder.subtract(v[8]),across,0,npc?5:4,s,pose,out,light);
        for (int i=0;i<2;i++) {
            String side=i==0?"left_":"right_";
            float armOffset=npc?0:(i==0?-1:1)*(root==slim?.5f:1);
            part(root,side+"arm",npc?null:side+"sleeve",v[i],v[i+4].subtract(v[i]),across,
                    armOffset,npc?-2:0,s,pose,out,light);
            part(root,side+"leg",npc?null:side+"pants",v[i+2],v[i+6].subtract(v[i+2]),across,0,0,s,pose,out,light);
        }
    }

    private static void part(ModelPart root,String name,String overlay,Vec3 at,Vec3 axis,Vec3 across,
                             float dx,float dy,double scale,PoseStack pose,VertexConsumer out,int light) {
        Vec3 y=axis.normalize();
        if (y.lengthSqr()<.5) return;
        Vec3 z=across.cross(y);
        if (z.lengthSqr()<.001) z=(Math.abs(y.x)<.9?new Vec3(1,0,0):new Vec3(0,0,1)).cross(y);
        z=z.normalize();
        Vec3 x=y.cross(z);
        var basis=new Matrix3f().setColumn(0,x.toVector3f()).setColumn(1,y.toVector3f()).setColumn(2,z.toVector3f());
        pose.pushPose();
        pose.translate(at.x,at.y,at.z);
        pose.mulPose(new Quaternionf().setFromNormalized(basis));
        pose.scale((float)scale,(float)scale,(float)scale);
        pose.translate(dx/16.,dy/16.,0);
        renderPart(root.getChild(name),pose,out,light);
        if (overlay!=null) renderPart(root.getChild(overlay),pose,out,light);
        pose.popPose();
    }

    private static void renderPart(ModelPart part,PoseStack pose,VertexConsumer out,int light) {
        part.setPos(0,0,0);
        part.render(pose,out,light,OverlayTexture.NO_OVERLAY);
    }
}
