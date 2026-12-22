package com.shouyun.lastrites;

import com.mojang.authlib.properties.PropertyMap;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.function.Consumer;

/** BlockEntity for `lastrites:photo` supporting either the default portrait or a monochrome player head portrait. */
final class PhotoEntity extends BlockEntity {
    static Consumer<BlockPos> clientOpener = pos -> {};

    record OpenEditor(BlockPos pos) implements CustomPacketPayload {
        static final Type<OpenEditor> TYPE = new Type<>(LastRites.id("photo_open"));
        static final StreamCodec<ByteBuf, OpenEditor> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, OpenEditor::pos, OpenEditor::new);
        @Override public Type<OpenEditor> type() { return TYPE; }
    }

    record SetPortrait(BlockPos pos, String playerName) implements CustomPacketPayload {
        static final Type<SetPortrait> TYPE = new Type<>(LastRites.id("photo_set"));
        static final StreamCodec<ByteBuf, SetPortrait> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, SetPortrait::pos,
                ByteBufCodecs.stringUtf8(32), SetPortrait::playerName,
                SetPortrait::new);
        @Override public Type<SetPortrait> type() { return TYPE; }
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("2")
                .playToClient(OpenEditor.TYPE, OpenEditor.CODEC,
                        (msg, ctx) -> ctx.enqueueWork(() -> clientOpener.accept(msg.pos())))
                .playToServer(SetPortrait.TYPE, SetPortrait.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
                    if (!(ctx.player() instanceof ServerPlayer sp)) return;
                    if (!sp.mayBuild()) return;
                    if (sp.position().distanceToSqr(Vec3.atCenterOf(msg.pos())) > 64.0) return;
                    if (sp.level().getBlockEntity(msg.pos()) instanceof PhotoEntity pe) {
                        pe.setOwnerByName(msg.playerName(), sp.getServer());
                        sp.level().playSound(null, msg.pos(), SoundEvents.PAINTING_PLACE,
                                SoundSource.BLOCKS, 0.75f, 1.0f);
                    }
                })));
    }

    @Nullable
    private ResolvableProfile owner;

    PhotoEntity(BlockPos pos, BlockState state) {
        super(LastRites.PHOTO.get(), pos, state);
    }

    @Nullable
    ResolvableProfile owner() {
        return owner;
    }

    String ownerName() {
        return owner == null ? "" : owner.name().orElse(owner.gameProfile().getName());
    }

    void setOwnerByName(String rawName, @Nullable MinecraftServer server) {
        String clean = sanitizePlayerName(rawName);
        if (clean.isEmpty()) {
            setOwner(null);
            return;
        }
        if (server != null) {
            ServerPlayer online = server.getPlayerList().getPlayerByName(clean);
            if (online != null) {
                setOwner(new ResolvableProfile(online.getGameProfile()));
                return;
            }
        }
        setOwner(new ResolvableProfile(Optional.of(clean), Optional.empty(), new PropertyMap()));
    }

    void setOwner(@Nullable ResolvableProfile profile) {
        this.owner = profile;
        setChanged();
        syncToClients();
        if (profile != null && !profile.isResolved() && level != null && !level.isClientSide) {
            MinecraftServer server = level.getServer();
            if (server != null) {
                profile.resolve().thenAcceptAsync(resolved -> {
                    if (!isRemoved() && this.owner == profile) {
                        this.owner = resolved;
                        setChanged();
                        syncToClients();
                    }
                }, server);
            }
        }
    }

    private void syncToClients() {
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    static String sanitizePlayerName(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.length() > 16) trimmed = trimmed.substring(0, 16);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch >= 33 && ch <= 126 && ch != 167) sb.append(ch);
        }
        return sb.toString();
    }

    private void saveProfile(CompoundTag tag) {
        if (owner != null) {
            ResolvableProfile.CODEC.encodeStart(NbtOps.INSTANCE, owner)
                    .resultOrPartial(err -> LastRites.LOGGER.warn("Failed to save portrait profile: {}", err))
                    .ifPresent(encoded -> tag.put("Profile", encoded));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveProfile(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Profile")) {
            ResolvableProfile.CODEC.parse(NbtOps.INSTANCE, tag.get("Profile"))
                    .resultOrPartial(err -> LastRites.LOGGER.warn("Failed to load portrait profile: {}", err))
                    .ifPresentOrElse(p -> this.owner = p, () -> this.owner = null);
        } else {
            this.owner = null;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveProfile(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
