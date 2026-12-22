package com.shouyun.lastrites;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Position-based dynamics in blocks per tick. Left/right pairs are shoulders, hips, hands, feet.
 * The torso is braced with diagonals. The limb midpoints and sternum sample terrain between joints. */
final class BodyPhysics {
    static final int HEAD=8, COUNT=9;
    final Vec3[] x=new Vec3[COUNT], velocity=new Vec3[COUNT];
    final double size;
    final boolean villager;
    private int still;
    private static final int[][] BONES={{0,4},{1,5},{2,6},{3,7},{0,3},{1,2}};

    BodyPhysics(boolean villager, boolean baby) {
        this.villager=villager;
        size=baby?.5:1;
        Arrays.fill(velocity,Vec3.ZERO);
    }

    double radius(int i) {
        return size*(i==HEAD?(villager?.292:.255):i<4?(villager?.185:.145):.127);
    }

    void start(Vec3 feet,float yaw,Vec3 inertia) {
        Vec3 back=Vec3.directionFromRotation(0,yaw).scale(-1);
        Vec3 left=new Vec3(-back.z,0,back.x);
        Vec3 kick=inertia.lengthSqr()>1 ? inertia.normalize() : inertia;
        for(int i=0;i<2;i++) {
            double side=i==0?1:-1;
            Vec3 outward=left.scale(side*size);
            x[i]=feet.add(outward.scale(.335)).add(0,1.387*size,0);
            x[i+2]=feet.add(outward.scale(.125)).add(0,.75*size,0);
            x[i+4]=feet.add(outward.scale(.39)).add(0,.88*size,0);
            x[i+6]=feet.add(outward.scale(.134)).add(0,.134*size,0);
            velocity[i]=kick.add(back.scale(.105+side*.024));
            velocity[i+2]=kick.scale(.65).add(back.scale(.041));
            velocity[i+4]=kick.add(outward.scale(.085)).add(back.scale(.035*side));
            velocity[i+6]=kick.scale(.35).add(outward.scale(.023)).subtract(back.scale(.04));
        }
        x[HEAD]=feet.add(0,(villager?1.81:1.75)*size,0);
        velocity[HEAD]=kick.add(back.scale(.14));
    }

    AABB bounds() {
        AABB box=box(0);
        for (int i=1;i<COUNT;i++) box=box.minmax(box(i));
        return box;
    }

    private AABB box(int i) {
        double d=2*radius(i);
        return AABB.ofSize(x[i],d,d,d);
    }

    void impulse(Vec3 impulse) {
        still=0;
        for(int i=0;i<COUNT;i++) velocity[i]=velocity[i].add(impulse.scale(i<4?1:.75));
    }

    boolean sleeping() { return still>=14; }

    private void link(int a,int b,double length,double stiffness) {
        Vec3 delta=x[b].subtract(x[a]);
        double dist=delta.length();
        if (dist<1e-7) return;
        Vec3 correction=delta.scale((dist-length*size)*.5*stiffness/dist);
        x[a]=x[a].add(correction);
        x[b]=x[b].subtract(correction);
    }

    private void separate(int a,int b,double min) {
        if (x[a].distanceToSqr(x[b])<min*min*size*size) link(a,b,min,.9);
    }

    private void joints() {
        link(0,1,.67,1);
        link(2,3,.25,1);
        link(0,2,.671,1);
        link(1,3,.671,1);
        link(0,3,.786,1);
        link(1,2,.786,1);
        link(0,HEAD,villager?.54:.494,1);
        link(1,HEAD,villager?.54:.494,1);
        link(2,HEAD,villager?1.055:1.005,.55);
        link(3,HEAD,villager?1.055:1.005,.55);
        for (int i=0;i<2;i++) {
            link(i,i+4,.512,1);
            link(i+2,i+6,.62,1);
            separate(i+4,i+2,.29);
            separate(i+4,3-i,.47);
            separate(i+4,HEAD,.43);
            separate(i+6,i,1.02);
            separate(i+6,3-i,.62);
        }
        separate(6,7,.26);
        separate(4,5,.27);
    }

    private static Vec3 clip(AABB box,Vec3 d,List<VoxelShape> shapes) {
        if (shapes.isEmpty()) return d;
        double y=Shapes.collide(Direction.Axis.Y,box,shapes,d.y);
        box=box.move(0,y,0);
        double x=Shapes.collide(Direction.Axis.X,box,shapes,d.x);
        double z=Shapes.collide(Direction.Axis.Z,box.move(x,0,0),shapes,d.z);
        return new Vec3(x,y,z);
    }

    boolean step(Level level, Corpse body) {
        Vec3[] old=x.clone();
        var shapes=new ArrayList<VoxelShape>();
        level.getBlockCollisions(body,bounds().inflate(1.05)).forEach(shapes::add);
        boolean water=level.getFluidState(BlockPos.containing(x[2])).is(net.minecraft.tags.FluidTags.WATER);
        Vec3 flow=water?level.getFluidState(BlockPos.containing(x[2])).getFlow(level,BlockPos.containing(x[2])).scale(.014):Vec3.ZERO;
        for(int i=0;i<COUNT;i++) {
            Vec3 v=velocity[i].scale(water?.68:.974).add(flow).add(0,water?-.009:-.064,0);
            x[i]=x[i].add(v.lengthSqr()>1?v.normalize():v);
        }
        boolean[] ground=new boolean[COUNT];
        for (int pass=0;pass<7;pass++) {
            joints();
            for (var bone:BONES) {
                int a=bone[0], b=bone[1];
                Vec3 mid=old[a].lerp(old[b],.5);
                Vec3 move=x[a].lerp(x[b],.5).subtract(mid);
                double width=(a<2 && b<4?.30:.24)*size;
                Vec3 shift=clip(AABB.ofSize(mid,width,width,width),move,shapes).subtract(move);
                x[a]=x[a].add(shift);
                x[b]=x[b].add(shift);
            }
            for(int i=0;i<COUNT;i++) {
                double d=radius(i)*2;
                Vec3 move=x[i].subtract(old[i]);
                Vec3 allowed=clip(AABB.ofSize(old[i],d,d,d),move,shapes);
                if (allowed.y>move.y+1e-6) ground[i]=true;
                x[i]=old[i].add(allowed);
            }
        }
        double max=0;
        boolean supported=false;
        for (int i=0;i<COUNT;i++) {
            Vec3 v=x[i].subtract(old[i]);
            supported|=ground[i];
            velocity[i]=ground[i]?v.multiply(.56,.15,.56):v;
            max=Math.max(max,v.lengthSqr());
        }
        still=supported && max<.000036 ? still+1:0;
        if(sleeping()) Arrays.fill(velocity,Vec3.ZERO);
        return max>1e-10;
    }

    // One local origin keeps precision at the world border and avoids full doubles per point.
    net.minecraft.nbt.CompoundTag snapshot() {
        var tag=new net.minecraft.nbt.CompoundTag();
        var base=BlockPos.containing(x[2]);
        tag.putLong("Origin",base.asLong());
        int[] coords=new int[COUNT*3];
        for(int i=0;i<COUNT;i++) {
            coords[3*i]=(int)Math.round((x[i].x-base.getX())*4096);
            coords[3*i+1]=(int)Math.round((x[i].y-base.getY())*4096);
            coords[3*i+2]=(int)Math.round((x[i].z-base.getZ())*4096);
        }
        tag.putIntArray("Joints",coords);
        return tag;
    }

    boolean restore(net.minecraft.nbt.CompoundTag tag) {
        int[] a=tag.getIntArray("Joints");
        if(a.length!=COUNT*3) return false;
        Vec3 base=Vec3.atLowerCornerOf(BlockPos.of(tag.getLong("Origin")));
        for(int i=0;i<COUNT;i++) x[i]=base.add(a[3*i]/4096.,a[3*i+1]/4096.,a[3*i+2]/4096.);
        return true;
    }
}
