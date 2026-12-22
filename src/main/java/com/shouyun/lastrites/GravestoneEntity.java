package com.shouyun.lastrites;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Stores gravestone inscription, death-grave metadata, recovered player drops, and delayed Jiangshi emergence. */
final class GravestoneEntity extends BlockEntity {
    static final long DEFAULT_HAUNT_DELAY = 6000L; // 5 minutes
    static final long RISE_COOLDOWN = 1200L;       // 60 seconds between rises
    static final int MAX_LINES = 4;
    static final int MAX_LINE_LENGTH = 20;
    static final int[] INK_COLORS = {0x1E1E24, 0xD8B044, 0xB32820, 0xECE8DE};

    /** Client-only hook wired by LastRitesClient to open the engraving screen without loading client classes on server. */
    static Consumer<BlockPos> clientOpener = pos -> {};

    record OpenEditor(BlockPos pos) implements CustomPacketPayload {
        static final Type<OpenEditor> TYPE = new Type<>(LastRites.id("gravestone_open"));
        static final StreamCodec<ByteBuf, OpenEditor> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, OpenEditor::pos, OpenEditor::new);
        @Override public Type<OpenEditor> type() { return TYPE; }
    }

    record SaveInscription(BlockPos pos, List<String> lines, boolean vertical, int color) implements CustomPacketPayload {
        static final Type<SaveInscription> TYPE = new Type<>(LastRites.id("gravestone_save"));
        static final StreamCodec<ByteBuf, SaveInscription> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, SaveInscription::pos,
                ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(MAX_LINES)), SaveInscription::lines,
                ByteBufCodecs.BOOL, SaveInscription::vertical,
                ByteBufCodecs.VAR_INT, SaveInscription::color,
                SaveInscription::new);
        @Override public Type<SaveInscription> type() { return TYPE; }
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("2")
                .playToClient(OpenEditor.TYPE, OpenEditor.CODEC,
                        (msg, ctx) -> ctx.enqueueWork(() -> clientOpener.accept(msg.pos())))
                .playToServer(SaveInscription.TYPE, SaveInscription.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
                    if (!(ctx.player() instanceof ServerPlayer sp)) return;
                    if (!sp.mayBuild()) return;
                    if (sp.position().distanceToSqr(Vec3.atCenterOf(msg.pos())) > 64.0) return;
                    if (sp.level().getBlockEntity(msg.pos()) instanceof GravestoneEntity ge) {
                        ge.setInscription(msg.lines(), msg.vertical(), msg.color());
                        sp.level().playSound(null, msg.pos(), SoundEvents.UI_STONECUTTER_TAKE_RESULT,
                                SoundSource.BLOCKS, 0.7f, 1.05f);
                    }
                })));
    }

    private String ownerName = "";
    private UUID ownerUuid;
    private boolean haunted;
    boolean collected;
    UUID bodyId;
    boolean playerGrave() { return ownerUuid!=null; }
    private long deathTime;
    private long nextRiseTick;
    private final List<ItemStack> items = new ArrayList<>();
    private final String[] inscription = new String[]{"", "", "", ""};
    private boolean vertical = true;
    private int inkColor = 0;

    GravestoneEntity(BlockPos pos, BlockState state) {
        super(LastRites.GRAVESTONE.get(), pos, state);
    }

    void setupDeath(String name, UUID uuid, long gameTime, long delayTicks) {
        this.ownerName = name == null ? "" : name;
        this.ownerUuid = uuid;
        this.haunted = true;
        this.deathTime = gameTime;
        this.nextRiseTick = gameTime + delayTicks;
        if (!this.ownerName.isEmpty() && !hasInscription()) {
            setInscription(List.of("故人之墓", sanitizeLine(this.ownerName), "", ""), false, 0);
        } else {
            setChanged();
        }
    }

    String ownerName() { return ownerName; }
    boolean hasOwner() { return !ownerName.isEmpty(); }
    boolean isHaunted() { return haunted; }
    boolean hasItems() { return !items.isEmpty(); }

    String[] inscription() { return Arrays.copyOf(inscription, MAX_LINES); }
    boolean isVertical() { return vertical; }
    int inkColor() { return inkColor; }

    boolean hasInscription() {
        for (String line : inscription) {
            if (line != null && !line.isBlank()) return true;
        }
        return false;
    }

    void setInscription(List<String> lines, boolean vertical, int color) {
        for (int i = 0; i < MAX_LINES; i++) {
            String raw = (lines != null && i < lines.size() && lines.get(i) != null) ? lines.get(i) : "";
            inscription[i] = sanitizeLine(raw);
        }
        this.vertical = vertical;
        this.inkColor = Math.floorMod(color, INK_COLORS.length);
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    static String sanitizeLine(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int i = 0; i < raw.length() && count < MAX_LINE_LENGTH; ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\n' || cp == '\r' || cp == '\t' || cp == 167 || Character.isISOControl(cp)) continue;
            sb.appendCodePoint(cp);
            count++;
        }
        return sb.toString();
    }

    void setHaunted(boolean haunted) {
        if (this.haunted == haunted) return;
        this.haunted = haunted;
        setChanged();
    }

    void setNextRiseTick(long tick) {
        this.nextRiseTick = tick;
        setChanged();
    }

    void addItem(ItemStack stack) {
        if (stack.isEmpty()) return;
        items.add(stack.copy());
        setChanged();
    }

    int claimItems(Player player) {
        if (items.isEmpty()) return 0;
        int count = items.size();
        for (ItemStack stack : items) {
            if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
        items.clear();
        haunted = false;
        setChanged();
        return count;
    }

    void dropAllItems(Level level, BlockPos pos) {
        if (items.isEmpty()) return;
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            }
        }
        items.clear();
        setChanged();
    }

    static void tick(ServerLevel level, BlockPos pos, BlockState state, GravestoneEntity ge) {
        if (!ge.haunted) return;
        long now = level.getGameTime();
        if ((now + pos.asLong()) % 40 != 0) return;
        if (now < ge.nextRiseTick) return;

        // Visual omen when a gravestone has lingered uncleared long enough to stir.
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 1.15, pos.getZ() + 0.5,
                4, 0.28, 0.35, 0.28, 0.01);
        level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5,
                3, 0.25, 0.25, 0.25, 0.01);

        if (level.getDifficulty() == Difficulty.PEACEFUL
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 24)) {
            return;
        }
        if (level.getEntitiesOfClass(Jiangshi.class, new AABB(pos).inflate(16)).size() >= 2) return;
        if (trySummonJiangshi(level, pos, state)) {
            ge.nextRiseTick = now + RISE_COOLDOWN;
            ge.setChanged();
        }
    }

    static boolean trySummonJiangshi(ServerLevel level, BlockPos pos, BlockState state) {
        Direction front = state.hasProperty(DecorBlock.FACING) ? state.getValue(DecorBlock.FACING) : Direction.NORTH;
        Direction[] order = new Direction[]{front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite()};
        for (Direction dir : order) {
            BlockPos at = pos.relative(dir);
            if (!level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
            if (!level.getFluidState(at).isEmpty()) continue;
            var mob = LastRites.JIANGSHI.get().create(level);
            if (mob == null) return false;
            mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, dir.toYRot(), 0);
            if (!level.noCollision(mob) || !level.isUnobstructed(mob)) continue;
            mob.beginRise(0, false);
            if (level.addFreshEntity(mob)) {
                level.sendParticles(ParticleTypes.SOUL, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5,
                        16, 0.35, 0.5, 0.35, 0.03);
                level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 1.0f, 0.72f);
                return true;
            }
        }
        return false;
    }

    private void saveClientData(CompoundTag tag) {
        if (!ownerName.isEmpty()) tag.putString("OwnerName", ownerName);
        if (hasInscription()) {
            ListTag lines = new ListTag();
            for (String line : inscription) lines.add(StringTag.valueOf(line == null ? "" : line));
            tag.put("Inscription", lines);
        }
        tag.putBoolean("Vertical", vertical);
        if (inkColor != 0) tag.putInt("InkColor", inkColor);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveClientData(tag);
        if (bodyId!=null) tag.putUUID("PhysicalBody",bodyId);
        if (collected) tag.putBoolean("Collected",true);
        if (ownerUuid != null) tag.putUUID("OwnerUuid", ownerUuid);
        if (haunted) tag.putBoolean("Haunted", true);
        if (deathTime != 0) tag.putLong("DeathTime", deathTime);
        if (nextRiseTick != 0) tag.putLong("NextRiseTick", nextRiseTick);
        if (!items.isEmpty()) {
            ListTag list = new ListTag();
            for (ItemStack stack : items) {
                if (!stack.isEmpty()) list.add(stack.save(registries));
            }
            tag.put("Items", list);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ownerName = tag.getString("OwnerName");
        bodyId=tag.hasUUID("PhysicalBody")?tag.getUUID("PhysicalBody"):null;
        collected=tag.getBoolean("Collected");
        ownerUuid = tag.hasUUID("OwnerUuid") ? tag.getUUID("OwnerUuid") : null;
        haunted = tag.getBoolean("Haunted");
        deathTime = tag.getLong("DeathTime");
        nextRiseTick = tag.getLong("NextRiseTick");
        Arrays.fill(inscription, "");
        if (tag.contains("Inscription", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Inscription", Tag.TAG_STRING);
            for (int i = 0; i < Math.min(MAX_LINES, list.size()); i++) {
                inscription[i] = sanitizeLine(list.getString(i));
            }
        }
        vertical = !tag.contains("Vertical") || tag.getBoolean("Vertical");
        inkColor = Math.floorMod(tag.getInt("InkColor"), INK_COLORS.length);
        items.clear();
        if (tag.contains("Items", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Items", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                ItemStack.parse(registries, list.getCompound(i)).ifPresent(items::add);
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveClientData(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
