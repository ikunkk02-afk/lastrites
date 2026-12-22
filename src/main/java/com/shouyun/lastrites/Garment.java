package com.shouyun.lastrites;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.function.Consumer;

final class Garment extends ArmorItem {
    final String outfit;
    final ResourceLocation skin;

    Garment(String outfit, Type type) {
        super(isCombatOutfit(outfit) ? LastRites.RITUAL_CLOTH : LastRites.CLOTH,
                type, new Properties().durability(type.getDurability(isCombatOutfit(outfit) ? 12 : 8)));
        this.outfit = outfit;
        this.skin = LastRites.id("textures/gear/" + outfit + ".png");
    }

    private static boolean isCombatOutfit(String outfit) {
        return outfit.equals("taoist") || outfit.equals("official");
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean inner) {
        return skin;
    }

    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, T entity, Consumer<net.minecraft.world.item.Item> onBroken) {
        // Hemp 2pc halves armor durability loss
        if (outfit.equals("hemp") && entity != null && CostumeSystem.has2(entity, "hemp")
                && amount > 0 && entity.getRandom().nextBoolean()) {
            return Math.max(0, amount - 1);
        }
        return super.damageItem(stack, amount, entity, onBroken);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        int worn = CostumeSystem.clientCounter.apply(outfit);
        lines.add(Component.translatable("lastrites.costume.set." + outfit, worn)
                .withStyle(worn >= 4 ? ChatFormatting.GOLD : worn >= 2 ? ChatFormatting.AQUA : ChatFormatting.YELLOW));
        lines.add(Component.translatable("lastrites.costume." + outfit + ".2")
                .withStyle(worn >= 2 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        lines.add(Component.translatable("lastrites.costume." + outfit + ".4")
                .withStyle(worn >= 4 ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        if (CostumeSystem.hasAccessoryMod()) {
            lines.add(Component.translatable("lastrites.costume.accessory_supported")
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
