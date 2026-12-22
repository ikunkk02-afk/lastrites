package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

final class CoffinEntity extends BlockEntity implements GeoBlockEntity {
    private static final RawAnimation OPENING = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation OPEN = RawAnimation.begin().thenLoop("opened");
    private static final RawAnimation CLOSING = RawAnimation.begin().thenPlayAndHold("close");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    java.util.UUID waiting;
    long deadline;
    boolean delivered;
    net.minecraft.world.item.ItemStack remains = net.minecraft.world.item.ItemStack.EMPTY;

    void syncContents() {
        setChanged();
        if (level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    private boolean sealed;
    private boolean haunted;
    private long nextEmergenceTick;

    CoffinEntity(BlockPos pos, BlockState state) {
        super(LastRites.COFFIN.get(), pos, state);
    }

    boolean isSealed() {
        return sealed;
    }

    void setSealed(boolean sealed) {
        if (this.sealed == sealed) return;
        this.sealed = sealed;
        setChanged();
    }

    boolean isHaunted() {
        return haunted;
    }

    void setHaunted(boolean haunted) {
        if (this.haunted == haunted) return;
        this.haunted = haunted;
        setChanged();
    }

    long nextEmergenceTick() {
        return nextEmergenceTick;
    }

    void setNextEmergenceTick(long tick) {
        this.nextEmergenceTick = tick;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!remains.isEmpty()) tag.put("Remains",remains.save(registries));
        if (delivered) tag.putBoolean("Delivered", true);
        if (sealed) tag.putBoolean("Sealed", true);
        if (haunted) tag.putBoolean("Haunted", true);
        if (nextEmergenceTick != 0) tag.putLong("NextEmergence", nextEmergenceTick);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        remains=tag.contains("Remains") ? net.minecraft.world.item.ItemStack.parse(registries,tag.getCompound("Remains"))
                .orElse(net.minecraft.world.item.ItemStack.EMPTY) : net.minecraft.world.item.ItemStack.EMPTY;
        delivered = tag.getBoolean("Delivered");
        sealed = tag.getBoolean("Sealed");
        haunted = tag.getBoolean("Haunted");
        nextEmergenceTick = tag.getLong("NextEmergence");
    }

    String variant() {
        return ((CoffinBlock)getBlockState().getBlock()).name;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "lid", 0, state -> switch (getBlockState().getValue(CoffinBlock.LID)) {
            case OPENING -> state.setAndContinue(OPENING);
            case OPEN -> state.setAndContinue(OPEN);
            case CLOSING -> state.setAndContinue(CLOSING);
            case CLOSED -> PlayState.STOP;
        }));
    }
}
