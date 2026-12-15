package com.poweredlights.block;

import com.poweredlights.PoweredLights;
import com.poweredlights.compat.Compat;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Which blocks a lamp can wear as its casing. The casing only changes the texture drawn on the
 * lamp's base, arms and drum; see {@code client.CasingTextures}.
 */
public final class LampCasings {
    /** Items that can be applied to a lamp. Lists Create's casing tag and Power Grid's casings as optional entries. */
    public static final TagKey<Item> TAG = TagKey.create(Registries.ITEM, PoweredLights.id("lamp_casings"));

    private static final ResourceLocation ANDESITE_CASING = ResourceLocation.fromNamespaceAndPath("create", "andesite_casing");

    private LampCasings() {
    }

    /** Whether right-clicking a lamp with this stack changes its casing. */
    public static boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem
                && (stack.is(TAG) || Compat.isCreateCasing(blockItem.getBlock()));
    }

    /** The block a stack places, which is what a lamp stores and takes its texture from. */
    public static Optional<ResourceLocation> blockId(ItemStack stack) {
        return stack.getItem() instanceof BlockItem blockItem
                ? Optional.of(BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()))
                : Optional.empty();
    }

    /** What a lamp wears before anyone applies a casing: Create's andesite casing if it exists, else our own texture. */
    public static Optional<ResourceLocation> defaultCasing() {
        return BuiltInRegistries.BLOCK.containsKey(ANDESITE_CASING) ? Optional.of(ANDESITE_CASING) : Optional.empty();
    }

    /** The casing block a lamp shows for the given stored value; null means the built-in texture. */
    @Nullable
    public static ResourceLocation worn(@Nullable ResourceLocation applied) {
        return applied != null ? applied : defaultCasing().orElse(null);
    }
}
