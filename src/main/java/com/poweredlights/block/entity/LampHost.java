package com.poweredlights.block.entity;

/**
 * A block entity that is a lamp. There are two implementations — the plain one and the one Power
 * Grid needs — and both hand all behaviour to a {@link LampLogic}.
 */
public interface LampHost extends LightFieldHolder {
    LampLogic logic();

    /** The block's ticker calls this once per tick on both sides. */
    default void tickLamp() {
        logic().tick();
    }

    /** The block calls this when it is replaced by a different block, before the block entity goes. */
    default void onLampRemoved() {
        logic().onRemoved();
    }

    /** Sends the lamp's client-visible state (its aim) to players watching it. */
    void syncToClients();

    @Override
    default LightField lightField() {
        return logic().lights();
    }
}
