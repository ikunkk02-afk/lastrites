package com.shouyun.lastrites;

import com.google.common.collect.ImmutableSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Registers the Taoist villager profession (workstation: incense_burner) and its 5 tiers of trades. */
final class TaoistVillager {
    private static final DeferredRegister<PoiType> POIS =
            DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, LastRites.MODID);
    private static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, LastRites.MODID);

    static final DeferredHolder<PoiType, PoiType> TAOIST_POI = POIS.register("taoist", () -> {
        Block burner = LastRites.DECOR.stream()
                .map(b -> b.get())
                .filter(b -> b.name.equals("incense_burner"))
                .findFirst().orElseThrow();
        return new PoiType(ImmutableSet.copyOf(burner.getStateDefinition().getPossibleStates()), 1, 1);
    });

    static final DeferredHolder<VillagerProfession, VillagerProfession> TAOIST = PROFESSIONS.register("taoist", () ->
            new VillagerProfession("taoist",
                    holder -> holder.is(TAOIST_POI.getKey()),
                    holder -> holder.is(TAOIST_POI.getKey()),
                    ImmutableSet.of(),
                    ImmutableSet.of(),
                    SoundEvents.BELL_BLOCK));

    static void register(IEventBus bus) {
        POIS.register(bus);
        PROFESSIONS.register(bus);
        NeoForge.EVENT_BUS.addListener(TaoistVillager::addTrades);
    }

    private static Item modItem(String path) {
        return BuiltInRegistries.ITEM.get(LastRites.id(path));
    }

    private static VillagerTrades.ItemListing buy(Item wanted, int count, int emeralds, int maxUses, int xp) {
        return (trader, rand) -> new MerchantOffer(new ItemCost(wanted, count), new ItemStack(Items.EMERALD, emeralds), maxUses, xp, 0.05f);
    }

    private static VillagerTrades.ItemListing sell(int emeralds, String path, int count, int maxUses, int xp) {
        return (trader, rand) -> new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), new ItemStack(modItem(path), count), maxUses, xp, 0.05f);
    }

    private static void addTrades(VillagerTradesEvent event) {
        if (event.getType() != TAOIST.get()) return;
        var trades = event.getTrades();

        // Level 1: Novice — everyday offerings and basic funeral supplies
        List<VillagerTrades.ItemListing> l1 = trades.get(1);
        l1.add(buy(Items.PAPER, 16, 1, 16, 2));
        l1.add(buy(Items.ROTTEN_FLESH, 20, 1, 16, 2));
        l1.add(sell(1, "paper", 4, 16, 2));
        l1.add(sell(1, "joss", 4, 16, 2));
        l1.add(sell(2, "incense", 3, 12, 2));
        l1.add(sell(2, "rice", 4, 12, 2));
        l1.add(sell(3, "candle", 4, 12, 2));

        // Level 2: Apprentice — talismans, cinnabar, coffin nails, basic tools & decor
        List<VillagerTrades.ItemListing> l2 = trades.get(2);
        l2.add(buy(Items.BONE, 16, 1, 16, 5));
        l2.add(buy(Items.REDSTONE, 12, 1, 12, 5));
        l2.add(sell(3, "talisman", 2, 12, 5));
        l2.add(sell(2, "cinnabar", 3, 12, 5));
        l2.add(sell(2, "banknote", 4, 12, 5));
        l2.add(sell(3, "nail", 4, 12, 5));
        l2.add(sell(4, "sword", 1, 6, 8));
        l2.add(sell(3, "lantern", 2, 12, 5));
        l2.add(sell(4, "wreath_white", 1, 8, 5));

        // Level 3: Journeyman — instruments, black dog blood, ink box, funeral furnishings
        List<VillagerTrades.ItemListing> l3 = trades.get(3);
        l3.add(buy(modItem("ingot"), 1, 4, 12, 10));
        l3.add(sell(5, "blood", 2, 8, 10));
        l3.add(sell(6, "ink_box", 1, 6, 10));
        l3.add(sell(5, "bell", 1, 6, 10));
        l3.add(sell(5, "wooden_fish", 1, 6, 10));
        l3.add(sell(6, "suona", 1, 6, 10));
        l3.add(sell(5, "staff", 1, 6, 10));
        l3.add(sell(6, "brazier", 1, 8, 10));
        l3.add(sell(6, "altar", 1, 8, 10));

        // Level 4: Expert — divination & exorcism artifacts, garments, percussion
        List<VillagerTrades.ItemListing> l4 = trades.get(4);
        l4.add(sell(8, "compass", 1, 4, 15));
        l4.add(sell(10, "mirror", 1, 4, 15));
        l4.add(sell(8, "banner", 1, 4, 15));
        l4.add(sell(6, "gong", 1, 6, 12));
        l4.add(sell(6, "cymbals", 1, 6, 12));
        l4.add(sell(6, "drum", 1, 6, 12));
        l4.add(sell(9, "taoist_helmet", 1, 4, 15));
        l4.add(sell(12, "taoist_chestplate", 1, 4, 15));
        l4.add(sell(10, "taoist_leggings", 1, 4, 15));
        l4.add(sell(8, "taoist_boots", 1, 4, 15));
        l4.add(sell(10, "music_disc_dirge_first", 1, 2, 15));
        l4.add(sell(10, "music_disc_dirge_second", 1, 2, 15));

        // Level 5: Master — coin sword, ornate coffins, ceremonial hall pieces
        List<VillagerTrades.ItemListing> l5 = trades.get(5);
        l5.add(sell(16, "cash_sword", 1, 3, 30));
        l5.add(sell(10, "coffin_black", 1, 4, 20));
        l5.add(sell(12, "coffin_red", 1, 4, 20));
        l5.add(sell(14, "coffin_carved", 1, 4, 20));
        l5.add(sell(18, "coffin_nanmu", 1, 3, 25));
        l5.add(sell(10, "soul_lamp", 2, 6, 15));
        l5.add(sell(10, "bier", 1, 4, 15));
        l5.add(sell(12, "music_disc_funeral_march", 1, 2, 20));
        l5.add(sell(12, "music_disc_great_compassion", 1, 2, 20));
    }
}
