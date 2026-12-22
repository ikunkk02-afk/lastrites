package com.shouyun.lastrites;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import vazkii.patchouli.api.PatchouliAPI;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.registries.*;
import org.slf4j.Logger;
import java.util.*;

@Mod(LastRites.MODID)
public final class LastRites {
    public static final String MODID = "lastrites";
    public static final Logger LOGGER = LogUtils.getLogger();
    static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, MODID);
    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);
    static final DeferredHolder<EntityType<?>, EntityType<Jiangshi>> JIANGSHI = ENTITIES.register("jiangshi",
            () -> EntityType.Builder.of(Jiangshi::new, MobCategory.MONSTER).sized(.78f, 2.08f)
                    .eyeHeight(1.72f).build("lastrites:jiangshi"));
    static final DeferredHolder<EntityType<?>, EntityType<CoffinRest>> REST = ENTITIES.register("coffin_rest",
            () -> EntityType.Builder.of(CoffinRest::new, MobCategory.MISC).sized(.1f, .1f)
                    .noSave().noSummon().clientTrackingRange(10).build("lastrites:coffin_rest"));
    static final DeferredHolder<EntityType<?>, EntityType<Effigy>> EFFIGY = ENTITIES.register("effigy",
            () -> EntityType.Builder.of(Effigy::new, MobCategory.CREATURE).sized(.65f, 1.95f)
                    .build("lastrites:effigy"));
    static final DeferredHolder<EntityType<?>, EntityType<Corpse>> CORPSE = ENTITIES.register("corpse",
            () -> EntityType.Builder.of(Corpse::new,MobCategory.MISC).sized(.65f,.5f)
                    .noSummon().updateInterval(1).clientTrackingRange(10).build("lastrites:corpse"));
    static final DeferredHolder<EntityType<?>, EntityType<Procession>> PROCESSION = ENTITIES.register("procession",
            () -> EntityType.Builder.of(Procession::new, MobCategory.MISC).sized(1.5f, 1f)
                    .noSummon().updateInterval(1).clientTrackingRange(10).build("lastrites:procession"));
    static final List<DeferredItem<Garment>> CLOTHING = new ArrayList<>();
    static final List<DeferredBlock<DecorBlock>> DECOR = new ArrayList<>();
    static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoffinEntity>> COFFIN =
            BLOCK_ENTITIES.register("coffin", () -> BlockEntityType.Builder.of(CoffinEntity::new,
                    DECOR.stream().map(DeferredBlock::get).filter(CoffinBlock.class::isInstance).toArray(Block[]::new)).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GravestoneEntity>> GRAVESTONE =
            BLOCK_ENTITIES.register("gravestone", () -> BlockEntityType.Builder.of(GravestoneEntity::new,
                    DECOR.stream().map(DeferredBlock::get).filter(GravestoneBlock.class::isInstance).toArray(Block[]::new)).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PhotoEntity>> PHOTO =
            BLOCK_ENTITIES.register("photo", () -> BlockEntityType.Builder.of(PhotoEntity::new,
                    DECOR.stream().map(DeferredBlock::get).filter(PhotoBlock.class::isInstance).toArray(Block[]::new)).build(null));
    static final DeferredBlock<GraveShrine> SHRINE = BLOCKS.register("grave_shrine", GraveShrine::new);
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GraveShrine.Heart>> HEART =
            BLOCK_ENTITIES.register("grave_shrine", () -> BlockEntityType.Builder.of(GraveShrine.Heart::new, SHRINE.get()).build(null));
    static final List<DeferredItem<Item>> HANDHELD = new ArrayList<>();
    static final DeferredHolder<ArmorMaterial, ArmorMaterial> CLOTH = MATERIALS.register("cloth",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 1, ArmorItem.Type.CHESTPLATE, 3,
                    ArmorItem.Type.LEGGINGS, 2, ArmorItem.Type.BOOTS, 1), 15, SoundEvents.ARMOR_EQUIP_LEATHER,
                    () -> Ingredient.of(Items.STRING), List.of(new ArmorMaterial.Layer(id("cloth"))), 0, 0));
    static final DeferredHolder<ArmorMaterial, ArmorMaterial> RITUAL_CLOTH = MATERIALS.register("ritual_cloth",
            () -> new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 5,
                    ArmorItem.Type.LEGGINGS, 4, ArmorItem.Type.BOOTS, 2), 15, SoundEvents.ARMOR_EQUIP_LEATHER,
                    () -> Ingredient.of(Items.GOLD_NUGGET), List.of(new ArmorMaterial.Layer(id("cloth"))), 0, 0));

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    static void costume(String name) {
        for (var slot : List.of(ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS)) {
            CLOTHING.add(ITEMS.register(name + "_" + slot.getName(), () -> new Garment(name, slot)));
        }
    }

    private static ItemStack guide() {
        return PatchouliAPI.get().getBookStack(id("guide"));
    }

    private static void giveGuide(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator()) return;
        var data = player.getPersistentData();
        var persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        String key = "lastrites:received_guide";
        if (persisted.getBoolean(key)) return;
        ItemStack book = guide();
        if (book.isEmpty()) return;
        if (!player.getInventory().contains(book) && !player.addItem(book)) {
            if (player.drop(book, false) == null) return;
        }
        persisted.putBoolean(key, true);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    static void decor(String name, int width, int height, int depth, double... bounds) {
        DeferredBlock<DecorBlock> block = BLOCKS.register(name,
                () -> name.startsWith("coffin_") ? new CoffinBlock(name, width, height, depth, bounds)
                        : name.equals("stone") ? new GravestoneBlock(name, width, height, depth, bounds)
                        : name.equals("photo") ? new PhotoBlock(name, width, height, depth, bounds)
                        : width * height * depth == 1 ? new DecorBlock(name, 1, 1, 1, bounds)
                        : new DecorBlock.Multi(name, width, height, depth, bounds));
        DECOR.add(block);
        ITEMS.registerSimpleBlockItem(name, block);
    }

    static void handheld(String name) {
        if (name.equals("sword") || name.equals("cash_sword")) {
            // Keep the original registry IDs for existing stacks, trades and structure loot.
            for (Tiers tier : List.of(Tiers.WOOD, Tiers.STONE, Tiers.GOLD, Tiers.IRON, Tiers.DIAMOND, Tiers.NETHERITE)) {
                boolean original = tier == (name.equals("sword") ? Tiers.WOOD : Tiers.IRON);
                String path = original ? name : tier.name().toLowerCase(Locale.ROOT) + "_" + name;
                HANDHELD.add(ITEMS.register(path, () -> new RitualSword(name, tier)));
            }
        } else if (Set.of("joss", "paper", "banknote", "talisman", "ingot").contains(name)) {
            HANDHELD.add(ITEMS.register(name, () -> new Offering(name)));
        } else {
            HANDHELD.add(ITEMS.register(name, () -> new RitualProp(name)));
        }
    }

    static final List<DeferredItem<Item>> EXTRA_EGGS = new ArrayList<>();
    static final DeferredItem<SmithingTemplateItem> BLADE_TEMPLATE = ITEMS.register("ritual_upgrade_template",
            () -> new SmithingTemplateItem(
                    Component.translatable("lastrites.upgrade.base").withStyle(net.minecraft.ChatFormatting.BLUE),
                    Component.translatable("lastrites.upgrade.material").withStyle(net.minecraft.ChatFormatting.BLUE),
                    Component.translatable("lastrites.upgrade.title").withStyle(net.minecraft.ChatFormatting.GRAY),
                    Component.translatable("lastrites.upgrade.insert"),
                    Component.translatable("lastrites.upgrade.add"),
                    List.of(ResourceLocation.withDefaultNamespace("item/empty_slot_sword")),
                    List.of(ResourceLocation.withDefaultNamespace("item/empty_slot_ingot"))));
    static final DeferredItem<Item> REMAINS = ITEMS.register("remains", () -> new Item(new Item.Properties().stacksTo(1)));
    static DeferredItem<DeferredSpawnEggItem> EGG;

    public LastRites(IEventBus bus) {
        CorpseSeal.register(bus);
        RitualCombat.register(bus);
        GravestoneEntity.register(bus);
        PhotoEntity.register(bus);
        RitualWorld.register();
        NeoForge.EVENT_BUS.addListener(Effigy::sacrifice);
        NeoForge.EVENT_BUS.addListener(LastRites::giveGuide);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(EFFIGY.get(), Effigy.attributes().build()));
        DeathGraveHandler.register();
        CostumeSystem.register();
        if (ModList.get().isLoaded("curios")) CuriosCompat.init();
        if (ModList.get().isLoaded("accessories")) AccessoriesCompat.init();
        NeoForge.EVENT_BUS.addListener(LastRites::boostMineshaftSpawns);
        Catalog.register();
        CorpseKind.register(bus);
        RitualSites.register(bus);
        RuinMusic.register(bus);
        RuinTracker.register();
        NeoForge.EVENT_BUS.addListener(FengShui::tick);
        TaoistVillager.register(bus);
        EGG = ITEMS.register("jiangshi_spawn_egg", () ->
                new DeferredSpawnEggItem(JIANGSHI, 0x292949, 0xd3a043, new Item.Properties()));
        TABS.register("main", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.lastrites"))
                .icon(() -> CLOTHING.getFirst().get().getDefaultInstance())
                .displayItems((params, output) -> {
                    output.accept(guide());
                    output.accept(BLADE_TEMPLATE.get());
                    CLOTHING.forEach(i -> output.accept(i.get()));
                    output.accept(EGG.get());
                    EXTRA_EGGS.forEach(i -> output.accept(i.get()));
                    DECOR.forEach(b -> output.accept(b.get()));
                    HANDHELD.forEach(i -> output.accept(i.get()));
                    RuinMusic.DISCS.forEach(i -> output.accept(i.get()));
                }).build());
        MATERIALS.register(bus);
        ENTITIES.register(bus);
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) ->
                event.put(JIANGSHI.get(), Jiangshi.attributes().build()));
        bus.addListener((RegisterSpawnPlacementsEvent event) ->
                event.register(JIANGSHI.get(), SpawnPlacementTypes.ON_GROUND,
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules,
                        RegisterSpawnPlacementsEvent.Operation.REPLACE));
    }

    private static void boostMineshaftSpawns(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory() != MobCategory.MONSTER) return;
        if (!(event.getLevel() instanceof ServerLevel server)) return;
        BlockPos pos = event.getPos();
        if (pos.getY() > 64) return;
        if (server.structureManager().getStructureWithPieceAt(pos, StructureTags.MINESHAFT).isValid()) {
            event.addSpawnerData(new MobSpawnSettings.SpawnerData(JIANGSHI.get(), 45, 1, 2));
        }
    }
}
