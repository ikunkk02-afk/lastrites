package com.shouyun.lastrites;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Optional;

/**
 * Worldgen guards for Last Rites surface sites (graveyard, mourning hall, mortuary).
 * Prevents overlapping any other surface structure (vanilla or modded) and rejects water or steep cliffs.
 */
final class RitualSites {
    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, LastRites.MODID);
    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENT_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, LastRites.MODID);

    static final DeferredHolder<StructureType<?>, StructureType<SiteStructure>> SITE_TYPE =
            STRUCTURE_TYPES.register("ritual_site", () -> () -> SiteStructure.CODEC);
    static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<Placement>> SPREAD_TYPE =
            PLACEMENT_TYPES.register("ritual_spread", () -> () -> Placement.CODEC);

    static void register(IEventBus bus) {
        STRUCTURE_TYPES.register(bus);
        PLACEMENT_TYPES.register(bus);
    }

    /**
     * Random-spread placement that also keeps a clean buffer from every other surface structure set
     * (villages, woodland mansions, pillager outposts, ruined portals, swamp huts, igloos, modded sites, etc.).
     */
    static final class Placement extends RandomSpreadStructurePlacement {
        private static final ThreadLocal<Boolean> CHECKING = ThreadLocal.withInitial(() -> Boolean.FALSE);

        static final MapCodec<Placement> CODEC = RecordCodecBuilder.<Placement>mapCodec(instance -> instance.group(
                Vec3i.offsetCodec(16).optionalFieldOf("locate_offset", Vec3i.ZERO).forGetter(p -> p.locateOffset()),
                FrequencyReductionMethod.CODEC.optionalFieldOf("frequency_reduction_method", FrequencyReductionMethod.DEFAULT)
                        .forGetter(p -> p.frequencyReductionMethod()),
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("frequency", 1.0F).forGetter(p -> p.frequency()),
                net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(p -> p.salt()),
                ExclusionZone.CODEC.optionalFieldOf("exclusion_zone").forGetter(p -> p.exclusionZone()),
                Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
                Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
                RandomSpreadType.CODEC.optionalFieldOf("spread_type", RandomSpreadType.LINEAR)
                        .forGetter(RandomSpreadStructurePlacement::spreadType),
                Codec.intRange(0, 16).optionalFieldOf("other_surface_buffer", 4)
                        .forGetter(p -> p.otherSurfaceBuffer),
                ExclusionZone.CODEC.listOf().optionalFieldOf("extra_exclusions", List.of())
                        .forGetter(p -> p.extraExclusions)
        ).apply(instance, Placement::new)).validate(p -> p.spacing() <= p.separation()
                ? DataResult.error(() -> "Spacing has to be larger than separation")
                : DataResult.success(p));

        final int otherSurfaceBuffer;
        final List<ExclusionZone> extraExclusions;

        Placement(Vec3i locateOffset, FrequencyReductionMethod frequencyReductionMethod, float frequency, int salt,
                  Optional<ExclusionZone> exclusionZone, int spacing, int separation,
                  RandomSpreadType spreadType, int otherSurfaceBuffer, List<ExclusionZone> extraExclusions) {
            super(locateOffset, frequencyReductionMethod, frequency, salt, exclusionZone, spacing, separation, spreadType);
            this.otherSurfaceBuffer = otherSurfaceBuffer;
            this.extraExclusions = extraExclusions;
        }

        @Override
        public boolean applyInteractionsWithOtherStructures(ChunkGeneratorStructureState state, int x, int z) {
            if (!super.applyInteractionsWithOtherStructures(state, x, z)) return false;
            if (CHECKING.get()) return true;
            CHECKING.set(true);
            try {
                for (ExclusionZone zone : extraExclusions) {
                    Holder<StructureSet> other = zone.otherSet();
                    if (other.value().placement() == this) continue;
                    if (hasNearbyPlacement(state, other, x, z, zone.chunkCount())) return false;
                }
                if (otherSurfaceBuffer > 0) {
                    for (Holder<StructureSet> other : state.possibleStructureSets()) {
                        StructureSet set = other.value();
                        if (set.placement() == this) continue;
                        if (!isSurfaceSet(set)) continue;
                        int buffer = bufferFor(other);
                        if (buffer <= 0) continue;
                        if (hasNearbyPlacement(state, other, x, z, buffer)) return false;
                    }
                }
                return true;
            } finally {
                CHECKING.set(false);
            }
        }

        private int bufferFor(Holder<StructureSet> other) {
            if (other.is(BuiltinStructureSets.VILLAGES)) return Math.max(10, otherSurfaceBuffer);
            if (other.is(BuiltinStructureSets.WOODLAND_MANSIONS)) return Math.max(8, otherSurfaceBuffer);
            return otherSurfaceBuffer;
        }

        private static boolean isSurfaceSet(StructureSet set) {
            for (var entry : set.structures()) {
                if (entry.structure().value().step() == GenerationStep.Decoration.SURFACE_STRUCTURES) {
                    return true;
                }
            }
            return false;
        }

        private static boolean hasNearbyPlacement(ChunkGeneratorStructureState state, Holder<StructureSet> other,
                                                  int x, int z, int radius) {
            StructurePlacement placement = other.value().placement();
            if (placement instanceof RandomSpreadStructurePlacement rs) {
                int spacing = Math.max(1, rs.spacing());
                long seed = state.getLevelSeed();
                int minGx = Math.floorDiv(x - radius, spacing);
                int maxGx = Math.floorDiv(x + radius, spacing);
                int minGz = Math.floorDiv(z - radius, spacing);
                int maxGz = Math.floorDiv(z + radius, spacing);
                for (int gx = minGx; gx <= maxGx; gx++) {
                    for (int gz = minGz; gz <= maxGz; gz++) {
                        ChunkPos cand = rs.getPotentialStructureChunk(seed, gx * spacing, gz * spacing);
                        if (Math.abs(cand.x - x) <= radius && Math.abs(cand.z - z) <= radius
                                && rs.applyAdditionalChunkRestrictions(cand.x, cand.z, seed)) {
                            return true;
                        }
                    }
                }
                return false;
            }
            return state.hasStructureChunkInRange(other, x, z, radius);
        }

        @Override
        public StructurePlacementType<?> type() {
            return SPREAD_TYPE.get();
        }
    }

    /**
     * Single-piece surface structure that validates the exact rotated footprint for dry, reasonably level ground
     * before placing the template piece, avoiding floating buildings over rivers or half-buried cliff cuts.
     */
    static final class SiteStructure extends Structure {
        static final MapCodec<SiteStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                settingsCodec(instance),
                StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
                Codec.intRange(0, 16).optionalFieldOf("sink_depth", 4).forGetter(s -> s.sinkDepth),
                Codec.intRange(1, 16).optionalFieldOf("max_slope", 5).forGetter(s -> s.maxSlope)
        ).apply(instance, SiteStructure::new));

        final Holder<StructureTemplatePool> startPool;
        final int sinkDepth;
        final int maxSlope;

        SiteStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int sinkDepth, int maxSlope) {
            super(settings);
            this.startPool = startPool;
            this.sinkDepth = sinkDepth;
            this.maxSlope = maxSlope;
        }

        @Override
        protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
            StructurePoolElement element = startPool.value().getRandomTemplate(context.random());
            if (element == EmptyPoolElement.INSTANCE) return Optional.empty();

            Rotation rotation = Rotation.getRandom(context.random());
            BlockPos probeOrigin = new BlockPos(context.chunkPos().getMinBlockX(), 0, context.chunkPos().getMinBlockZ());
            BoundingBox probeBox = element.getBoundingBox(context.structureTemplateManager(), probeOrigin, rotation);

            int minX = probeBox.minX();
            int maxX = probeBox.maxX();
            int minZ = probeBox.minZ();
            int maxZ = probeBox.maxZ();
            int midX = (minX + maxX) >> 1;
            int midZ = (minZ + maxZ) >> 1;

            int[] xs = {midX, minX, maxX, minX, maxX, midX, midX, minX, maxX};
            int[] zs = {midZ, minZ, minZ, maxZ, maxZ, minZ, maxZ, midZ, midZ};

            var gen = context.chunkGenerator();
            var height = context.heightAccessor();
            var randomState = context.randomState();

            int minY = Integer.MAX_VALUE;
            int maxY = Integer.MIN_VALUE;
            int wetEdges = 0;

            for (int i = 0; i < xs.length; i++) {
                int sx = xs[i];
                int sz = zs[i];
                int surface = gen.getFirstFreeHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, height, randomState);
                int floor = gen.getFirstFreeHeight(sx, sz, Heightmap.Types.OCEAN_FLOOR_WG, height, randomState);
                int depth = surface - floor;
                if (i == 0 && depth > 0) return Optional.empty(); // Center must be dry land
                if (depth > 1) return Optional.empty();           // Never overlap rivers, lakes, or oceans
                if (depth > 0 && ++wetEdges > 1) return Optional.empty();
                if (floor < minY) minY = floor;
                if (floor > maxY) maxY = floor;
            }

            if (maxY - minY > maxSlope) return Optional.empty();
            int placedY = minY - sinkDepth;
            if (placedY <= height.getMinBuildHeight() + 4) return Optional.empty();

            BlockPos placedOrigin = new BlockPos(probeOrigin.getX(), placedY, probeOrigin.getZ());
            BoundingBox placedBox = element.getBoundingBox(context.structureTemplateManager(), placedOrigin, rotation);
            BlockPos centerPos = new BlockPos(midX, minY, midZ);

            return Optional.of(new GenerationStub(centerPos, builder ->
                    builder.addPiece(new PoolElementStructurePiece(
                            context.structureTemplateManager(),
                            element,
                            placedOrigin,
                            sinkDepth,
                            rotation,
                            placedBox,
                            LiquidSettings.IGNORE_WATERLOGGING
                    ))
            ));
        }

        @Override
        public StructureType<?> type() {
            return SITE_TYPE.get();
        }
    }
}
