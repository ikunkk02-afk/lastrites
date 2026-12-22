package com.shouyun.lastrites;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Tiers;

import java.io.IOException;

// Resolve the material once per texture load, including resource pack reloads.
final class BladeTexture extends SimpleTexture {
    private final boolean coins;
    private final int[] palette;

    private BladeTexture(ResourceLocation base, RitualSword blade) {
        super(base);
        coins = blade.name.equals("cash_sword");
        palette = switch ((Tiers) blade.getTier()) {
            case WOOD -> new int[]{0x341508, 0x894321, 0xe69549};
            case STONE -> new int[]{0x242531, 0x626572, 0xbab8ad};
            case GOLD -> new int[]{0x984406, 0xffc119, 0xfffaae};
            case IRON -> new int[]{0x485564, 0xbac6cb, 0xffffff};
            case DIAMOND -> new int[]{0x003d48, 0x0bc7bf, 0xbaffff};
            case NETHERITE -> new int[]{0x150f1b, 0x483b49, 0xa18c9b};
        };
    }

    static ResourceLocation register(RitualSword blade) {
        var base = LastRites.id("textures/items/" + blade.name + ".png");
        if (blade.getTier() == Tiers.WOOD && blade.name.equals("sword")) return base;
        var id = LastRites.id("dynamic/blades/" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(blade).getPath());
        Minecraft.getInstance().getTextureManager().register(id, new BladeTexture(base, blade));
        return id;
    }

    @Override
    protected TextureImage getTextureImage(ResourceManager resources) {
        var texture = super.getTextureImage(resources);
        try {
            var image = texture.getImage();
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    // Preserve the wrapped grip, cinnabar cord, seal and constellation inlays.
                    int u = x * 128 / image.getWidth(), v = y * 128 / image.getHeight();
                    if (coins ? v < 38 && (u < 15 || u > 17) : u > 20 || v >= 97) continue;
                    int pixel = image.getPixelRGBA(x, y);
                    int r = pixel & 255, g = pixel >> 8 & 255, b = pixel >> 16 & 255;
                    if (pixel >>> 24 == 0 || g < 30 || g * 4 < r || (!coins && g > 155 && r > 220)) continue;
                    int light = Math.clamp((r + 2 * g + b) / 4 + (coins ? -25 : 36), 0, 255);
                    int i = light / 128, t = light % 128;
                    int mapped = pixel & 0xff000000;
                    for (int channel = 0; channel < 3; channel++) {
                        int shift = 16 - 8 * channel;
                        int low = palette[i] >> shift & 255, high = palette[i+1] >> shift & 255;
                        mapped |= (low + (high-low)*t/127) << (8*channel);
                    }
                    image.setPixelRGBA(x, y, mapped);
                }
            }
            return texture;
        } catch (IOException e) {
            return new TextureImage(e);
        }
    }
}
