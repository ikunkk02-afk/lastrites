package com.shouyun.lastrites;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

final class Burial {
    static void collect(ServerLevel level, GravestoneEntity grave, Player p, ItemStack cloth) {
        if (grave==null || !p.mayBuild() || !level.mayInteract(p,grave.getBlockPos())) return;
        if (!grave.hasOwner() || grave.collected) { tell(p,"empty"); return; }
        if (grave.bodyId!=null) {
            p.displayClientMessage(Component.translatable("lastrites.body.hint",grave.ownerName()),true);
            return;
        }
        // Old worlds only have a gravestone. Keep their unclaimed shrouds accessible.
        grave.collected=true;
        grave.setHaunted(false);
        grave.setChanged();
        wrap(p,cloth,grave.ownerName(),grave.playerGrave(),null);
    }

    static void wrap(Player p,ItemStack cloth,String name,boolean player,java.util.UUID owner) {
        var data=new CompoundTag();
        if (owner!=null) data.putUUID("Owner",owner);
        data.putString("Name",name);
        data.putBoolean("Player",player);
        var remains=new ItemStack(LastRites.REMAINS.get());
        remains.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        remains.set(DataComponents.CUSTOM_NAME,Component.translatable("lastrites.burial.name",name));
        cloth.consume(1,p);
        if (!p.getInventory().add(remains)) p.drop(remains,false);
        tell(p,"collected");
    }

    static void insert(ServerLevel level, BlockPos base, Player p, ItemStack stack, boolean occupied) {
        if (!p.mayBuild() || !level.mayInteract(p,base) || !(level.getBlockEntity(base) instanceof CoffinEntity c)) return;
        if (occupied || !c.remains.isEmpty() || c.isHaunted() || c.isSealed()
                || c.getBlockState().getValue(CoffinBlock.LID)!=CoffinBlock.Lid.OPEN) {tell(p,"open"); return;}
        if (!stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains("Name")) {
            tell(p,"empty"); return;
        }
        c.remains=stack.split(1);
        c.syncContents();
        level.playSound(null,base,SoundEvents.WOOL_PLACE,SoundSource.BLOCKS,1,.6f);
        tell(p,"inside");
    }

    static CorpseKind grade(int yin,boolean player) {
        int power=yin+(player?10:0);
        return power>=80 ? CorpseKind.KING : power>=60 ? CorpseKind.LEAPER :
                power>=40 ? CorpseKind.BLACK : CorpseKind.WHITE;
    }

    static void ring(ServerLevel level, BlockPos soil, Player p,boolean survey) {
        BlockPos part=soil.below();
        BlockState state=level.getBlockState(part);
        if (!(state.getBlock() instanceof CoffinBlock b) || !p.mayBuild()) return;
        Direction dir=state.getValue(DecorBlock.FACING);
        BlockPos base=b.offset(part,dir,state.getValue(DecorBlock.PART),-1);
        if (!(level.getBlockEntity(base) instanceof CoffinEntity c) || !level.mayInteract(p,base)) return;
        if (c.remains.isEmpty()) {tell(p,"empty");return;}
        if (c.isSealed() || state.getValue(CoffinBlock.LID)!=CoffinBlock.Lid.CLOSED) {tell(p,"sealed");return;}
        for(int i=0;i<6;i++) {
            BlockPos at=b.offset(base,dir,i,1);
            if (level.getBlockState(at)!=state.setValue(DecorBlock.PART,i)
                    || !level.getBlockState(at.above()).is(BlockTags.DIRT) || !level.mayInteract(p,at.above())) {
                tell(p,"soil"); return;
            }
        }
        var tag=c.remains.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        var r=FengShui.read(level,base.above(2));
        var k=grade(r.yin(),tag.getBoolean("Player"));
        if (survey || level.isDay()) {
            p.displayClientMessage(Component.translatable("lastrites.burial.preview",r.yin(),k.type.get().getDescription()),true);
            return;
        }
        if (level.getDifficulty()==Difficulty.PEACEFUL || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || level.getEntitiesOfClass(Jiangshi.class,new AABB(base).inflate(16)).size()>=4) {
            tell(p,"blocked"); return;
        }
        for (int i=0;i<6;i++) {
            var at=b.offset(base,dir,i,1).above(2);
            if (!level.getFluidState(at).isEmpty() || !level.mayInteract(p,at)) continue;
            var mob=k.type.get().create(level);
            if (mob==null) break;
            mob.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,dir.toYRot(),0);
            if (!level.noCollision(mob) || !level.isUnobstructed(mob)
                    || !level.getEntitiesOfClass(Player.class,mob.getBoundingBox()).isEmpty()) continue;
            mob.setCustomName(Component.translatable("lastrites.burial.risen",tag.getString("Name"),k.type.get().getDescription()));
            mob.beginRise(0,true);
            if (!level.addFreshEntity(mob)) break;
            c.remains=ItemStack.EMPTY;
            c.syncContents();
            level.sendParticles(ParticleTypes.SOUL,at.getX()+.5,at.getY(),at.getZ()+.5,30,.6,.25,.6,.05);
            level.playSound(null,at,SoundEvents.BELL_BLOCK,SoundSource.BLOCKS,1,.55f);
            p.displayClientMessage(Component.translatable("lastrites.burial.summon",r.yin(),mob.getDisplayName()),true);
            return;
        }
        tell(p,"blocked");
    }

    private static void tell(Player p,String key) {
        p.displayClientMessage(Component.translatable("lastrites.burial."+key),true);
    }
}
