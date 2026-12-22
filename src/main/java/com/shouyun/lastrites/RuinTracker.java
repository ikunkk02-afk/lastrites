package com.shouyun.lastrites;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.*;

/**
 * Persistently tracks ritual ruins (graveyard, mourning hall, mortuary) whose chests have been
 * opened/broken or whose shrine has been cleansed, so the compass skips already-looted sites
 * and guides players to fresh unexplored ruins.
 */
final class RuinTracker extends SavedData {
    private static final String DATA_NAME = "lastrites_cleared_ruins";
    private static final String CLEARED_KEY = "Cleared";

    static final ResourceKey<Structure> GRAVEYARD_KEY =
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("graveyard"));
    static final ResourceKey<Structure> MOURNING_HALL_KEY =
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("mourning_hall"));
    static final ResourceKey<Structure> MORTUARY_KEY =
            ResourceKey.create(Registries.STRUCTURE, LastRites.id("mortuary"));
    static final List<ResourceKey<Structure>> RUIN_KEYS = List.of(GRAVEYARD_KEY, MOURNING_HALL_KEY, MORTUARY_KEY);

    private static final Factory<RuinTracker> FACTORY = new Factory<>(RuinTracker::new, RuinTracker::load);

    private final LongOpenHashSet cleared = new LongOpenHashSet();

    RuinTracker() {}

    static RuinTracker load(CompoundTag tag, HolderLookup.Provider registries) {
        RuinTracker tracker = new RuinTracker();
        for (long key : tag.getLongArray(CLEARED_KEY)) {
            tracker.cleared.add(key);
        }
        return tracker;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray(CLEARED_KEY, cleared.toLongArray());
        return tag;
    }

    static RuinTracker get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    boolean isCleared(ChunkPos pos) {
        return cleared.contains(pos.toLong());
    }

    void markCleared(ChunkPos pos) {
        if (cleared.add(pos.toLong())) {
            setDirty();
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(RuinTracker::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(RuinTracker::onBreakBlock);
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getEntity().isSecondaryUseActive() && !event.getItemStack().isEmpty()) return;
        BlockPos pos = event.getPos();
        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity) {
            markRuinAt(level, pos);
        }
    }

    private static void onBreakBlock(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity) {
            markRuinAt(level, pos);
        }
    }

    /** Marks the Last Rites ruin containing `pos` (if any) as looted/cleared. */
    static boolean markRuinAt(ServerLevel level, BlockPos pos) {
        var starts = findRuinStartsNear(level, pos);
        if (starts.isEmpty()) return false;
        RuinTracker tracker = get(level);
        boolean marked = false;
        for (StructureStart start : starts) {
            if (start.getBoundingBox().isInside(pos)) {
                tracker.markCleared(start.getChunkPos());
                marked = true;
            }
        }
        if (!marked) {
            for (StructureStart start : starts) {
                if (start.getBoundingBox().inflatedBy(2).isInside(pos)) {
                    tracker.markCleared(start.getChunkPos());
                    marked = true;
                }
            }
        }
        return marked;
    }

    private static List<StructureStart> findRuinStartsNear(ServerLevel level, BlockPos pos) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Set<Structure> targets = new HashSet<>(3);
        for (var key : RUIN_KEYS) {
            Structure s = registry.get(key);
            if (s != null) targets.add(s);
        }
        if (targets.isEmpty()) return List.of();

        List<StructureStart> found = new ArrayList<>();
        var mgr = level.structureManager();
        ChunkPos center = new ChunkPos(pos);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = center.x + dx;
                int cz = center.z + dz;
                if (!level.hasChunk(cx, cz)) continue;
                for (var start : mgr.startsForStructure(new ChunkPos(cx, cz), targets::contains)) {
                    if (start.isValid()) found.add(start);
                }
            }
        }
        return found;
    }

    /**
     * For already-loaded ruins (including pre-update saves), inspects existing chests inside the
     * bounding box. If any chest has already been opened (lootTable == null) or no unopened
     * Last Rites loot chest remains, records the ruin as cleared and returns true.
     */
    private static boolean inspectIfAlreadyLooted(ServerLevel level, StructureStart start, RuinTracker tracker) {
        BoundingBox box = start.getBoundingBox();
        int minCx = SectionPos.blockToSectionCoord(box.minX());
        int maxCx = SectionPos.blockToSectionCoord(box.maxX());
        int minCz = SectionPos.blockToSectionCoord(box.minZ());
        int maxCz = SectionPos.blockToSectionCoord(box.maxZ());
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!level.hasChunk(cx, cz)) return false;
            }
        }
        int unopenedModChests = 0;
        boolean openedChestFound = false;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof ChestBlockEntity chest)) continue;
                    if (!box.isInside(be.getBlockPos())) continue;
                    var loot = chest.getLootTable();
                    if (loot == null) {
                        openedChestFound = true;
                        break;
                    }
                    if (LastRites.MODID.equals(loot.location().getNamespace())) {
                        unopenedModChests++;
                    }
                }
                if (openedChestFound) break;
            }
            if (openedChestFound) break;
        }
        if (openedChestFound || unopenedModChests == 0) {
            tracker.markCleared(start.getChunkPos());
            return true;
        }
        return false;
    }

    /**
     * Finds the nearest unlooted Last Rites ruin within `maxChunkRadius` chunks around `origin`,
     * skipping every ruin recorded in SavedData or already looted in loaded chunks.
     */
    static Pair<BlockPos, Holder<Structure>> findNearestUnlooted(ServerLevel level, BlockPos origin, int maxChunkRadius) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var state = level.getChunkSource().getGeneratorState();
        var structureManager = level.structureManager();
        var tracker = get(level);

        Map<RandomSpreadStructurePlacement, List<Holder<Structure>>> byPlacement = new LinkedHashMap<>();
        for (var key : RUIN_KEYS) {
            var opt = registry.getHolder(key);
            if (opt.isEmpty()) continue;
            Holder<Structure> holder = opt.get();
            for (StructurePlacement p : state.getPlacementsForStructure(holder)) {
                if (p instanceof RandomSpreadStructurePlacement rs) {
                    byPlacement.computeIfAbsent(rs, k -> new ArrayList<>()).add(holder);
                }
            }
        }
        if (byPlacement.isEmpty()) return null;

        int originCx = SectionPos.blockToSectionCoord(origin.getX());
        int originCz = SectionPos.blockToSectionCoord(origin.getZ());
        long seed = state.getLevelSeed();

        Pair<BlockPos, Holder<Structure>> best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (var entry : byPlacement.entrySet()) {
            RandomSpreadStructurePlacement placement = entry.getKey();
            List<Holder<Structure>> holders = entry.getValue();
            int spacing = Math.max(1, placement.spacing());
            int centerCellX = Math.floorDiv(originCx, spacing);
            int centerCellZ = Math.floorDiv(originCz, spacing);
            int maxRings = Math.max(1, (maxChunkRadius + spacing - 1) / spacing);

            Pair<BlockPos, Holder<Structure>> placementBest = null;
            double placementBestSq = bestDistSq;

            for (int ring = 0; ring <= maxRings; ring++) {
                boolean foundInRing = false;
                for (int dx = -ring; dx <= ring; dx++) {
                    for (int dz = -ring; dz <= ring; dz++) {
                        if (Math.abs(dx) != ring && Math.abs(dz) != ring) continue;
                        int cellX = centerCellX + dx;
                        int cellZ = centerCellZ + dz;
                        ChunkPos cand = placement.getPotentialStructureChunk(seed, cellX * spacing, cellZ * spacing);
                        if (Math.abs(cand.x - originCx) > maxChunkRadius || Math.abs(cand.z - originCz) > maxChunkRadius) {
                            continue;
                        }
                        if (!placement.isStructureChunk(state, cand.x, cand.z)) continue;
                        if (tracker.isCleared(cand)) continue;

                        for (Holder<Structure> holder : holders) {
                            Structure structure = holder.value();
                            StructureCheckResult check = structureManager.checkStructurePresence(cand, structure, placement, false);
                            if (check == StructureCheckResult.START_NOT_PRESENT) continue;

                            ChunkAccess chunk = level.getChunk(cand.x, cand.z, ChunkStatus.STRUCTURE_STARTS);
                            StructureStart start = structureManager.getStartForStructure(SectionPos.bottomOf(chunk), structure, chunk);
                            if (start == null || !start.isValid()) continue;
                            if (tracker.isCleared(start.getChunkPos())) break;
                            if (inspectIfAlreadyLooted(level, start, tracker)) break;

                            BlockPos locatePos = start.getBoundingBox().getCenter();
                            double distSq = origin.distSqr(locatePos);
                            if (distSq < placementBestSq) {
                                placementBestSq = distSq;
                                placementBest = Pair.of(locatePos, holder);
                            }
                            foundInRing = true;
                            break;
                        }
                    }
                }
                if (foundInRing && placementBest != null) {
                    best = placementBest;
                    bestDistSq = placementBestSq;
                    break;
                }
            }
        }
        return best;
    }
}
