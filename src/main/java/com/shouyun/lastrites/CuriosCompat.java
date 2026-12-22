package com.shouyun.lastrites;

import top.theillusivec4.curios.api.CuriosApi;

/** Soft-dependency bridge for Curios API (loaded only when mod "curios" is present). */
final class CuriosCompat {
    static void init() {
        CostumeSystem.registerAccessoryScanner((entity, consumer) ->
                CuriosApi.getCuriosInventory(entity).ifPresent(handler -> {
                    var equipped = handler.getEquippedCurios();
                    for (int i = 0; i < equipped.getSlots(); i++) {
                        var stack = equipped.getStackInSlot(i);
                        if (!stack.isEmpty()) consumer.accept(stack);
                    }
                }));
    }
}
