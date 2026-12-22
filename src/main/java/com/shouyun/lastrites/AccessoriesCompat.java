package com.shouyun.lastrites;

import io.wispforest.accessories.api.AccessoriesCapability;

/** Soft-dependency bridge for Wisp Forest Accessories (loaded only when mod "accessories" is present). */
final class AccessoriesCompat {
    static void init() {
        CostumeSystem.registerAccessoryScanner((entity, consumer) ->
                AccessoriesCapability.getOptionally(entity).ifPresent(cap -> {
                    for (var entry : cap.getAllEquipped()) {
                        var stack = entry.stack();
                        if (!stack.isEmpty()) consumer.accept(stack);
                    }
                }));
    }
}
