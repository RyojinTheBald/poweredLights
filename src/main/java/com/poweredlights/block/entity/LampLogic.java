package com.poweredlights.block.entity;

import com.poweredlights.Config;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.MountFrame;
import com.poweredlights.light.BeamScan;
import com.poweredlights.light.BeamVolume;
import com.poweredlights.light.BeamWatch;
import com.poweredlights.light.LampSightings;
import com.poweredlights.light.LightDriver;
import com.poweredlights.light.SurfaceLight;
import com.poweredlights.power.PowerGate;
import com.poweredlights.power.PowerRequirement;
import com.poweredlights.registry.ModBlocks;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Everything a lamp does, whichever block entity class carries it: following its power supply,
 * remembering where it is aimed and what casing it wears, and keeping its beam of light blocks in
 * step with all of that.
 */
public final class LampLogic {
    /** Chunks around a lamp that has just loaded may still be arriving; give them a moment. */
    private static final int SETTLE_TICKS_AFTER_LOAD = 5;
    private static final String CASING_KEY = "Casing";

    private final LampHost host;
    private final BlockEntity blockEntity;
    private final LightField lights = new LightField();
    private final LightDriver driver = new LightDriver(this.lights);
    private final PowerGate power = new PowerGate(Config::debounceTicks);

    private LampAim aim = LampAim.NONE;
    /** The casing block whose texture the lamp wears; null until a player applies one. */
    @Nullable
    private ResourceLocation casing;
    @Nullable
    private BlockState beamState;
    @Nullable
    private LampAim beamAim;
    @Nullable
    private Beam beam;
    @Nullable
    private SurfaceLight beamBrightness;
    /** The beam last handed to {@link BeamWatch}. */
    @Nullable
    private Beam watched;
    private boolean powerSynced;
    private boolean lightsReclaimed;
    private int ticksSinceLoad;

    public LampLogic(LampHost host, BlockEntity blockEntity) {
        this.host = host;
        this.blockEntity = blockEntity;
    }

    public LightField lights() {
        return this.lights;
    }

    /** Where the lamp's head points. Tube lights and LED panels cannot be aimed and stay at {@link LampAim#NONE}. */
    public LampAim aim() {
        return this.aim;
    }

    /** Points the lamp. The beam is rebuilt once the aim has stopped changing. */
    public void setAim(LampAim newAim) {
        if (newAim.equals(this.aim)) {
            return;
        }
        this.aim = newAim;
        this.blockEntity.setChanged();
        this.host.syncToClients();
    }

    /** The casing a player has applied, or null for the default look. Purely cosmetic. */
    @Nullable
    public ResourceLocation casing() {
        return this.casing;
    }

    public void setCasing(@Nullable ResourceLocation newCasing) {
        if (Objects.equals(newCasing, this.casing)) {
            return;
        }
        this.casing = newCasing;
        this.blockEntity.setChanged();
        this.host.syncToClients();
    }

    /** Schedules and runs this lamp's light rebuilds. */
    public LightDriver driver() {
        return this.driver;
    }

    /** Power sources report the voltage across the lamp's terminals here. */
    public PowerGate power() {
        return this.power;
    }

    /** Called every tick on both sides. */
    public void tick() {
        Level level = this.blockEntity.getLevel();
        BlockState state = this.blockEntity.getBlockState();
        if (level == null || !(state.getBlock() instanceof LampBlock lamp)) {
            return;
        }
        if (level.isClientSide()) {
            LampSightings.seen(this.blockEntity, level.getGameTime());
            return;
        }
        state = followPower(level, state, lamp);
        if (++this.ticksSinceLoad < SETTLE_TICKS_AFTER_LOAD) {
            return;
        }
        BlockPos pos = this.blockEntity.getBlockPos();
        LampFamily family = lamp.family();
        if (!this.lightsReclaimed) {
            // Which lamp owns which light block is only kept in memory, so after a restart the
            // positions saved with this lamp are claimed again. The rebuild that follows changes
            // only what differs.
            this.lightsReclaimed = true;
            this.lights.discardFartherThan(pos, family.range() + 2);
            this.lights.reclaim(level, pos);
            this.driver.invalidate();
        }
        Beam beam = beamFor(state, lamp);
        if (beam != this.watched) {
            this.watched = beam;
            BeamWatch.set(level, pos, this.blockEntity, this.lights,
                    beam == null ? null : new BeamVolume(pos, beam.direction(), beam.range(), beam.halfAngle()));
        }
        if (this.driver.tick(level, pos, beam, Config.aimSettleTicks(),
                () -> BeamScan.cone(level, pos, beam.direction(), beam.range(), beam.halfAngle(), beam.brightness()),
                ModBlocks.LIGHT.get())) {
            this.blockEntity.setChanged();
        }
    }

    /** What a lit lamp wants to light; two equal beams light the same positions. */
    private record Beam(Vec3 direction, int range, double halfAngle, SurfaceLight brightness) {
    }

    /** The beam for a state, the current aim and the config, worked out once and kept until one changes. */
    @Nullable
    private Beam beamFor(BlockState state, LampBlock lamp) {
        LampFamily family = lamp.family();
        // Asked every time: the config can change while the game runs.
        SurfaceLight brightness = Config.surfaceLight(family);
        if (state != this.beamState || !this.aim.equals(this.beamAim) || !brightness.equals(this.beamBrightness)) {
            this.beamState = state;
            this.beamAim = this.aim;
            this.beamBrightness = brightness;
            int power = lamp.brightness(state);
            this.beam = power > 0 ? new Beam(beamDirection(state, lamp), family.range(), family.halfAngle(),
                    brightness.dimmed(power)) : null;
        }
        return this.beam;
    }

    /** The centre line of this lamp's beam. */
    public Vec3 beamDirection(BlockState state, LampBlock lamp) {
        LampFamily family = lamp.family();
        if (family.aimable()) {
            return this.aim.direction(lamp.facing(state));
        }
        return family.ceilingOnly() ? new Vec3(0.0, -1.0, 0.0) : MountFrame.normal(lamp.facing(state));
    }

    /** Called when the lamp leaves the world for good, by any route. Safe to call more than once. */
    public void onRemoved() {
        Level level = this.blockEntity.getLevel();
        if (level != null && !level.isClientSide()) {
            BlockPos pos = this.blockEntity.getBlockPos();
            this.driver.cancel();
            this.watched = null;
            BeamWatch.stop(level, pos);
            this.lights.reclaim(level, pos);
            this.lights.removeAll(level, pos);
        }
    }

    public void save(CompoundTag tag) {
        this.lights.save(tag);
        saveForClient(tag);
    }

    public void load(CompoundTag tag) {
        this.lights.load(tag);
        loadFromServer(tag);
    }

    /** What clients need to draw the lamp: its aim and its casing. */
    public void saveForClient(CompoundTag tag) {
        this.aim.save(tag);
        if (this.casing != null) {
            tag.putString(CASING_KEY, this.casing.toString());
        }
    }

    public void loadFromServer(CompoundTag tag) {
        this.aim = LampAim.load(tag).orElse(LampAim.NONE);
        this.casing = tag.contains(CASING_KEY, Tag.TAG_STRING) ? ResourceLocation.tryParse(tag.getString(CASING_KEY)) : null;
    }

    /** Keeps the block's {@code supply} state in step with what the power sources report. */
    private BlockState followPower(Level level, BlockState state, LampBlock lamp) {
        if (!this.powerSynced) {
            this.power.sync(state.getValue(LampBlock.SUPPLY));
            this.powerSynced = true;
        }
        LampFamily family = lamp.family();
        int supply = this.power.tick(PowerRequirement.active(),
                (source, volts) -> Config.supplyLevel(source, family, volts));
        if (supply == state.getValue(LampBlock.SUPPLY)) {
            return state;
        }
        BlockState updated = state.setValue(LampBlock.SUPPLY, supply);
        level.setBlock(this.blockEntity.getBlockPos(), updated, Block.UPDATE_ALL);
        return updated;
    }
}
