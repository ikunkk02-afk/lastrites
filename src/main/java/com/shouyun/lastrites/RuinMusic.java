package com.shouyun.lastrites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.*;
import java.util.function.Consumer;

/**
 * Registers the four ceremonial music tracks, their playable jukebox discs,
 * and server-side ruin proximity detection that triggers random ambient ruin music on the client.
 */
final class RuinMusic {
    enum Track {
        DIRGE_FIRST("dirge_first"),
        DIRGE_SECOND("dirge_second"),
        FUNERAL_MARCH("funeral_march"),
        GREAT_COMPASSION("great_compassion");

        final String id;
        final String discId;
        final ResourceKey<JukeboxSong> songKey;
        DeferredHolder<SoundEvent, SoundEvent> sound;
        DeferredItem<Item> disc;

        Track(String id) {
            this.id = id;
            this.discId = "music_disc_" + id;
            this.songKey = ResourceKey.create(Registries.JUKEBOX_SONG, LastRites.id(id));
        }
    }

    record State(boolean inRuin) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(LastRites.id("ruin_music"));
        static final StreamCodec<net.minecraft.network.FriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, State::inRuin, State::new);
        @Override public Type<State> type() { return TYPE; }
    }

    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, LastRites.MODID);
    private static final Set<ResourceKey<Structure>> RUIN_KEYS = Set.of(
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("graveyard")),
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("mourning_hall")),
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("mortuary"))
    );
    private static final Map<UUID, Boolean> LAST_STATE = new HashMap<>();

    /** Client-only hook wired by LastRitesClient to receive ruin state updates without loading client classes on server. */
    static Consumer<Boolean> clientReceiver = inRuin -> {};

    static final List<DeferredItem<Item>> DISCS = new ArrayList<>();

    static void register(IEventBus bus) {
        for (Track track : Track.values()) {
            track.sound = SOUNDS.register("music." + track.id,
                    () -> SoundEvent.createVariableRangeEvent(LastRites.id("music." + track.id)));
            track.disc = LastRites.ITEMS.register(track.discId,
                    () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).jukeboxPlayable(track.songKey)));
            DISCS.add(track.disc);
        }
        SOUNDS.register(bus);

        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("2")
                .playToClient(State.TYPE, State.CODEC,
                        (msg, ctx) -> ctx.enqueueWork(() -> clientReceiver.accept(msg.inRuin()))));

        NeoForge.EVENT_BUS.addListener(RuinMusic::onPlayerTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> LAST_STATE.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> LAST_STATE.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            UUID id = e.getEntity().getUUID();
            LAST_STATE.remove(id);
            if (e.getEntity() instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new State(false));
            }
        });
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if ((player.tickCount + player.getId()) % 25 != 0) return;
        boolean inside = isInRuin(player.serverLevel(), player.blockPosition());
        Boolean prev = LAST_STATE.put(player.getUUID(), inside);
        if (prev == null || prev != inside) {
            PacketDistributor.sendToPlayer(player, new State(inside));
        }
    }

    static boolean isInRuin(ServerLevel level, BlockPos pos) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Set<Structure> targets = new HashSet<>(3);
        for (var key : RUIN_KEYS) {
            Structure s = registry.get(key);
            if (s != null) targets.add(s);
        }
        if (targets.isEmpty()) return false;

        var mgr = level.structureManager();
        ChunkPos center = new ChunkPos(pos);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                if (!level.hasChunk(cx, cz)) continue;
                for (var start : mgr.startsForStructure(new ChunkPos(cx, cz), targets::contains)) {
                    if (start.isValid() && start.getBoundingBox().inflatedBy(8).isInside(pos)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
