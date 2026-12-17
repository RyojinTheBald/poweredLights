package com.poweredlights.registry;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.BeamLightBlock;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.compat.Compat;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PoweredLights.MOD_ID);

    /** The suffix of a lamp that is on without a redstone signal. */
    public static final String NORMALLY_ON = "_normally_on";

    /** The invisible light a lamp puts where its beam lands. */
    public static final DeferredBlock<Block> LIGHT = BLOCKS.register("beam_light",
            () -> new BeamLightBlock(BeamLightBlock.lightProperties()));

    /** Registry path to block, in creative-tab order: each lamp, then its normally-on twin. */
    private static final Map<String, DeferredBlock<Block>> LAMPS = new LinkedHashMap<>();

    static {
        for (LampFamily family : LampFamily.values()) {
            float strength = family == LampFamily.LED_PANEL ? 2.0F : 3.0F;
            for (boolean normallyOn : new boolean[] {false, true}) {
                String path = family.id() + (normallyOn ? NORMALLY_ON : "");
                // Compat decides the block class, so the registry name is the same whichever mods are installed.
                LAMPS.put(path, BLOCKS.register(path,
                        () -> Compat.lampBlock(family, LampBlock.lampProperties(strength, normallyOn, !family.aimable()), normallyOn)));
            }
        }
    }

    private ModBlocks() {
    }

    public static DeferredBlock<Block> lamp(String path) {
        DeferredBlock<Block> block = LAMPS.get(path);
        if (block == null) {
            throw new IllegalArgumentException("No lamp named " + path);
        }
        return block;
    }

    /** All 8 lamp blocks by registry path, in creative-tab order. */
    public static Map<String, DeferredBlock<Block>> lamps() {
        return Collections.unmodifiableMap(LAMPS);
    }

    public static Block[] lampBlocks() {
        return LAMPS.values().stream().map(DeferredBlock::get).toArray(Block[]::new);
    }
}
