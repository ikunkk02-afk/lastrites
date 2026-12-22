package com.shouyun.lastrites;

import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class RitualSword extends SwordItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    final String name;

    RitualSword(String name, Tiers tier) {
        super(tier, (tier == Tiers.NETHERITE ? new Properties().fireResistant() : new Properties()).attributes(SwordItem.createAttributes(tier, 3, -2.4f)));
        this.name = name;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        RitualCombat.describe(name, lines);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().getItem() instanceof net.minecraft.world.item.ShieldItem
                && !player.isShiftKeyDown()) return InteractionResultHolder.pass(stack);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        RitualCombat.begin(player, hand, RitualCombat.Art.of(name));
        // Switching materials must not bypass the technique cooldown.
        int cooldown = CostumeSystem.scaleCooldown(player, 32);
        for (var entry : LastRites.HANDHELD) {
            if (entry.get() instanceof RitualSword blade && blade.name.equals(name))
                player.getCooldowns().addCooldown(blade, cooldown);
        }
        if (level instanceof ServerLevel server) {
            if (RitualCombat.cast(server, player, RitualCombat.Art.of(name)) > 0)
                stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            player.playSound(name.equals("sword") ? SoundEvents.FIRECHARGE_USE : SoundEvents.AMETHYST_BLOCK_CHIME,
                    .63f, name.equals("sword") ? .76f : 1.35f);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "blade", 0, state -> PlayState.STOP)
                .triggerableAnim("cut", RawAnimation.begin().thenPlay(name.equals("cash_sword") ? "draw" : "cut"))
                .triggerableAnim("art", RawAnimation.begin().thenPlay(name.equals("cash_sword") ? "cross" : "strike")));
    }
}
