package com.poweredlights.registry;

import com.poweredlights.PoweredLights;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModTabs {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PoweredLights.MOD_ID);

    public static final Supplier<CreativeModeTab> LIGHTS = TABS.register("lamps",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + PoweredLights.MOD_ID))
                    .icon(() -> new ItemStack(ModBlocks.lamp("floodlight").get()))
                    .displayItems((parameters, output) -> ModItems.lamps().forEach(lamp -> output.accept(lamp.get())))
                    .build());

    private ModTabs() {
    }
}
