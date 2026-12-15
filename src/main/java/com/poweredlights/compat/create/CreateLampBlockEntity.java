package com.poweredlights.compat.create;

import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.block.entity.LampLogic;
import com.poweredlights.registry.ModBlockEntities;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The lamp block entity used while Create is installed. Create's in-world value boxes hang off a
 * {@link SmartBlockEntity}, so this is what gives floodlights and spotlights their aiming board.
 * Everything a lamp does is still in {@link LampLogic}.
 */
public class CreateLampBlockEntity extends SmartBlockEntity implements GeoBlockEntity, LampHost {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final LampLogic logic = new LampLogic(this, this);

    public CreateLampBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LAMP.get(), pos, state);
    }

    protected LampFamily family() {
        return getBlockState().getBlock() instanceof LampBlock lamp ? lamp.family() : LampFamily.FLOODLIGHT;
    }

    /** Called from the super constructor, before this class's fields exist: use nothing but the block state. */
    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        if (family().aimable()) {
            behaviours.add(new AimValueBehaviour(this));
        }
    }

    @Override
    public LampLogic logic() {
        return this.logic;
    }

    @Override
    public void tickLamp() {
        tick();
    }

    @Override
    public void tick() {
        super.tick();
        this.logic.tick();
    }

    @Override
    public void onLampRemoved() {
        this.logic.onRemoved();
        destroy();
    }

    /** Called when the block entity leaves the world for good (not on chunk unload), by any route. */
    @Override
    public void remove() {
        super.remove();
        this.logic.onRemoved();
    }

    @Override
    public void syncToClients() {
        sendData();
    }

    /** Lamps are posed by their renderer from their state; they have no animations. */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (clientPacket) {
            this.logic.saveForClient(tag);
        } else {
            this.logic.save(tag);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket) {
            this.logic.loadFromServer(tag);
        } else {
            this.logic.load(tag);
        }
    }
}
