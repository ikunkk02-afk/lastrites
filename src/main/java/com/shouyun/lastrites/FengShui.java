package com.shouyun.lastrites;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Local survey. Never store a global score or load chunks to poll remote houses. */
final class FengShui {
    record Reading(int fortune, int yin, boolean water, boolean hill, boolean green, int graves, int wards) {
        int blessing() { return yin>=50 || fortune<40 ? 0 : fortune>=70 ? 2 : 1; }
    }

    static Reading read(ServerLevel level, BlockPos center) {
        int water=0, leaves=0, graves=0, wards=0, soul=0;
        boolean tower=false, lotus=false, gate=false, boat=false, sedan=false, wealth=false;
        for (BlockPos pos:BlockPos.betweenClosed(center.offset(-6,-3,-6),center.offset(6,3,6))) {
            if (!level.hasChunkAt(pos)) continue;
            var s=level.getBlockState(pos);
            if (s.isAir()) continue;
            if (s.getFluidState().is(FluidTags.WATER)) water++;
            if (s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS)) leaves++;
            if (s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL)) soul++;
            if (!(s.getBlock() instanceof DecorBlock b) || b.count>1 && s.getValue(DecorBlock.PART)!=0) continue;
            switch (b.name) {
                case "stone","grave" -> graves++;
                case "lion" -> wards++;
                case "paper_pagoda" -> tower=true;
                case "paper_lotus" -> lotus=true;
                case "paper_gate" -> gate=true;
                case "paper_boat" -> boat=true;
                case "paper_sedan" -> sedan=true;
                case "paper_treasury" -> wealth=true;
                default -> {
                    if (b instanceof CoffinBlock && level.getBlockEntity(pos) instanceof CoffinEntity c && c.isHaunted()) graves++;
                }
            }
        }
        int slopes=0;
        for (Direction dir:Direction.Plane.HORIZONTAL) {
            BlockPos sample=center.relative(dir,9);
            if (!level.hasChunkAt(sample)) continue;
            var top=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,sample).below();
            var s=level.getBlockState(top);
            if (top.getY()>=center.getY()+3 && (s.is(BlockTags.DIRT)||s.is(BlockTags.BASE_STONE_OVERWORLD))) slopes++;
        }
        boolean wet=water>=4, green=leaves>=6, hill=slopes>0;
        int sun=level.getBrightness(LightLayer.SKY,center);
        int light=level.getBrightness(LightLayer.BLOCK,center);
        var biome=level.getBiome(center);
        int terrain=biome.is(Biomes.DEEP_DARK) || biome.is(Biomes.SOUL_SAND_VALLEY) ? 20 :
                biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) || biome.is(Biomes.DARK_FOREST) ? 10 : 0;
        int yin=terrain+(!level.isDay()?20:0)+(level.isThundering()?10:0)+(light<5?10:0)
                +(sun<4?10:0)+(center.getY()<level.getSeaLevel()-12?10:0)
                + Math.min(30,graves*10)+Math.min(20,soul*4)+(gate?15:0)+(sedan?10:0)
                -Math.min(20,wards*10)-(tower?15:0)-(lotus?10:0);
        int luck=(wet?25:0)+(green?20:0)+(hill?20:0)+(light>=7?10:0)
                +(lotus?10:0)+(wet && boat?10:0)+(wealth?10:0)+(tower?10:0)+Math.min(10,wards*5)
                -Math.min(30,graves*10);
        return new Reading(Math.clamp(luck,0,100),Math.clamp(yin,0,100),wet,hill,green,graves,wards);
    }

    static boolean house(ServerLevel level, BlockPos bed) {
        if (!(level.getBlockState(bed).getBlock() instanceof BedBlock)) return false;
        boolean roof=false;
        for(int i=2;i<=7;i++) {
            var pos=bed.above(i);
            if (!level.getBlockState(pos).is(Blocks.BARRIER) && level.getBlockState(pos).isFaceSturdy(level,pos,Direction.DOWN)) {roof=true;break;}
        }
        if (!roof) return false;
        int walls=0;
        for (Direction dir:Direction.Plane.HORIZONTAL) {
            for(int i=1;i<=8;i++) {
                var pos=bed.relative(dir,i).above();
                if (!level.hasChunkAt(pos)) break;
                var s=level.getBlockState(pos);
                if (s.is(BlockTags.DOORS) || s.is(BlockTags.WALLS) || s.isFaceSturdy(level,pos,dir.getOpposite())
                        || s.getBlock() instanceof IronBarsBlock) {walls++;break;}
            }
        }
        return walls>=3;
    }

    static BlockPos nearestBed(ServerLevel level,BlockPos center) {
        BlockPos best=null;
        double dist=65;
        for (var pos:BlockPos.betweenClosed(center.offset(-7,-3,-7),center.offset(7,3,7))) {
            if (pos.distSqr(center)>=dist || !level.hasChunkAt(pos)) continue;
            var s=level.getBlockState(pos);
            if (s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART)==BedPart.HEAD && house(level,pos)) {
                best=pos.immutable();
                dist=pos.distSqr(center);
            }
        }
        return best;
    }

    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.isSpectator() || !p.isAlive()
                || (p.tickCount+p.getId())%100!=0) return;
        bless(p.serverLevel(),p);
    }

    static void bless(ServerLevel level,Player p) {
        var bed=nearestBed(level,p.blockPosition());
        if (bed==null) return;
        var r=read(level,bed);
        if (r.yin()>=50) {
            level.sendParticles(ParticleTypes.SOUL,bed.getX()+.5,bed.getY()+.8,bed.getZ()+.5,3,.4,.18,.4,.02);
        }
        if (r.blessing()==0) return;
        p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED,140,0,true,false,true));
        p.addEffect(new MobEffectInstance(MobEffects.LUCK,140,0,true,false,true));
        if (r.blessing()==2) p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,140,0,true,false,true));
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,bed.getX()+.5,bed.getY()+.8,bed.getZ()+.5,2,.3,.15,.3,0);
    }

    static void report(ServerLevel level,Player p) {
        var bed=nearestBed(level,p.blockPosition());
        var pos=bed==null?p.blockPosition():bed;
        var r=read(level,pos);
        p.displayClientMessage(Component.translatable("lastrites.site",r.fortune,r.yin,
                Component.translatable("lastrites.site."+(bed==null?"wild":r.blessing()))),true);
        p.displayClientMessage(Component.translatable("lastrites.site.info",pos.getX(),pos.getY(),pos.getZ(),
                r.water?"✓":"×",r.hill?"✓":"×",r.green?"✓":"×",r.graves,r.wards),false);

    }
}
