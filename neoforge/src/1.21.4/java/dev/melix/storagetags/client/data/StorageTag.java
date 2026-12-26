package dev.melix.storagetags.client.data;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.Objects;

public final class StorageTag {
    private final String itemId;
    private final int colorRgb;
    private transient ItemStack cachedStack;

    public StorageTag(String itemId, int colorRgb) {
        this.itemId = Objects.requireNonNull(itemId, "itemId");
        this.colorRgb = colorRgb & 0x00FFFFFF;
    }

    public String itemId() {
        return itemId;
    }

    public int colorRgb() {
        return colorRgb;
    }

    public int colorArgb() {
        return 0xFF000000 | colorRgb;
    }

    public String colorHex() {
        return formatHex(colorRgb);
    }

    public ItemStack itemStack() {
        ItemStack stack = cachedStack;
        if (stack == null) {
            Item item = resolveItem(itemId);
            stack = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
            cachedStack = stack;
        }
        return stack;
    }

    public static Item resolveItem(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return Items.AIR;
        }
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null) {
            return Items.AIR;
        }
        return BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
    }

    public static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static String formatHex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0x00FFFFFF);
    }

    public static Integer parseHex(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.length() != 6) {
            return null;
        }
        try {
            return Integer.parseInt(trimmed, 16) & 0x00FFFFFF;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static int shadeColor(int rgb, float factor) {
        int r = clampChannel(Math.round(((rgb >> 16) & 0xFF) * factor));
        int g = clampChannel(Math.round(((rgb >> 8) & 0xFF) * factor));
        int b = clampChannel(Math.round((rgb & 0xFF) * factor));
        return (r << 16) | (g << 8) | b;
    }

    public static int mixColor(int rgbA, int rgbB, float t) {
        float clamped = Math.max(0.0F, Math.min(1.0F, t));
        int r = clampChannel(Math.round(((rgbA >> 16) & 0xFF) * (1.0F - clamped) + ((rgbB >> 16) & 0xFF) * clamped));
        int g = clampChannel(Math.round(((rgbA >> 8) & 0xFF) * (1.0F - clamped) + ((rgbB >> 8) & 0xFF) * clamped));
        int b = clampChannel(Math.round((rgbA & 0xFF) * (1.0F - clamped) + (rgbB & 0xFF) * clamped));
        return (r << 16) | (g << 8) | b;
    }

    private static int clampChannel(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
