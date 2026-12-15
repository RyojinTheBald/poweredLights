package com.poweredlights.registry;

import com.poweredlights.PoweredLights;
import com.poweredlights.item.LampItem;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PoweredLights.MOD_ID);

    /** One item per lamp block, in the order of {@link ModBlocks#lamps()}. */
    private static final List<DeferredItem<LampItem>> LAMPS = new ArrayList<>();

    static {
        ModBlocks.lamps().forEach((path, block) ->
                LAMPS.add(ITEMS.register(path, () -> new LampItem((com.poweredlights.block.LampBlock) block.get(),
                        new Item.Properties()))));
    }

    private ModItems() {
    }

    public static List<DeferredItem<LampItem>> lamps() {
        return Collections.unmodifiableList(LAMPS);
    }
}
