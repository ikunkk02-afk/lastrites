package com.shouyun.lastrites;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

final class Offering extends Item {
    final String name;

    Offering(String name) {
        super(new Properties());
        this.name = name;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        RitualCombat.describe(name, lines);
        if (name.equals("ingot")) lines.add(net.minecraft.network.chat.Component.translatable("lastrites.offering")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(player.getItemInHand(hand));
        RitualCombat.begin(player, hand, RitualCombat.Art.of(name));
        if (level instanceof net.minecraft.server.level.ServerLevel server)
            RitualCombat.cast(server, player, RitualCombat.Art.of(name), hand);
        player.getCooldowns().addCooldown(this, CostumeSystem.scaleCooldown(player, 20));
        if (!level.isClientSide) {
            level.playSound(null, player.blockPosition(), name.equals("ingot") ? SoundEvents.AMETHYST_BLOCK_CHIME
                    : SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, .65f, .88f);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
