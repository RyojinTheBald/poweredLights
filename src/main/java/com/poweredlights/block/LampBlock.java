package com.poweredlights.block;

import com.google.common.collect.ImmutableMap;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.compat.Compat;
import com.poweredlights.power.PowerGate;
import com.poweredlights.power.PowerRequirement;
import com.poweredlights.power.SupplyLevel;
import com.poweredlights.power.TerminalLayout;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Every lamp is this one block class; a {@link LampFamily} says which kind it is. A lamp is on when
 * it has electricity and its redstone input says so, which for a normally-on lamp means no signal.
 */
public class LampBlock extends Block implements EntityBlock {
    /**
     * The way the lamp looks out from the surface it is fixed to. A tube light, which only hangs
     * from ceilings, uses it for the way its placer was looking; see {@link LampFamily#frame}.
     */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    /** On a floor or ceiling: the base, with its terminals, sits a quarter turn round. */
    public static final BooleanProperty TURNED = BooleanProperty.create("turned");
    /** Whether the block has a redstone signal. */
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** Whether the lamp has electricity. Always true while no power mod requires it. */
    /** How bright the lamp's supply lets it be, 0 to 15. Always 15 where lamps need no electricity. */
    public static final IntegerProperty SUPPLY = IntegerProperty.create("supply", 0, SupplyLevel.FULL);

    /** How far a sneak-click swings the head. */
    private static final double NUDGE_DEGREES = 15.0;

    private final LampFamily family;
    private final boolean normallyOn;
    private final ImmutableMap<BlockState, VoxelShape> shapes;

    public LampBlock(Properties properties, LampFamily family, boolean normallyOn) {
        super(properties);
        this.family = family;
        this.normallyOn = normallyOn;
        registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, family.ceilingOnly() ? Direction.NORTH : Direction.UP)
                .setValue(TURNED, false)
                .setValue(POWERED, false)
                .setValue(SUPPLY, SupplyLevel.FULL));
        this.shapes = getShapeForEachState(this::outline);
    }

    /**
     * Block properties every lamp uses.
     *
     * @param glows whether the block itself gives off light while its beam is on, as much as its
     *     supply allows. A floodlight or spotlight does not: all of its light goes where it is pointed.
     */
    public static Properties lampProperties(float strength, boolean normallyOn, boolean glows) {
        return BlockBehaviour.Properties.of()
                .strength(strength)
                .requiresCorrectToolForDrops()
                .noOcclusion()
                .lightLevel(state -> glows
                        ? PowerGate.brightness(normallyOn, state.getValue(POWERED), state.getValue(SUPPLY)) : 0);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TURNED, POWERED, SUPPLY);
    }

    public LampFamily family() {
        return this.family;
    }

    /** A normally-on lamp is on without a redstone signal and off with one. */
    public boolean normallyOn() {
        return this.normallyOn;
    }

    public Direction facing(BlockState state) {
        return state.getValue(FACING);
    }

    public boolean turned(BlockState state) {
        return state.getValue(TURNED);
    }

    public boolean isLit(BlockState state) {
        return brightness(state) > 0;
    }

    /** How bright the lamp is now: 0 when off, otherwise 1 to 15 as its supply allows. */
    public int brightness(BlockState state) {
        return PowerGate.brightness(this.normallyOn, state.getValue(POWERED), state.getValue(SUPPLY));
    }

    /** The {@code supply} value for a lamp a player has just placed. */
    public int initialSupply() {
        return PowerRequirement.active() ? 0 : SupplyLevel.FULL;
    }

    /** The lamp's body, from its family's model boxes, and its two terminals. */
    private VoxelShape outline(BlockState state) {
        Direction facing = facing(state);
        MountFrame frame = this.family.frame(facing);
        VoxelShape shape = TerminalLayout.shape(this.family, facing, turned(state));
        for (double[] box : this.family.outline()) {
            shape = Shapes.or(shape, Shapes.create(frame.placeBox(box[0], box[1], box[2], box[3], box[4], box[5])));
        }
        return shape;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.shapes.get(state);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction looking = context.getHorizontalDirection();
        Direction facing = this.family.ceilingOnly() ? looking : context.getClickedFace();
        // Terminals side by side as the placer sees them.
        boolean turned = this.family.baseTurns(facing) && looking.getAxis() == Direction.Axis.X;
        return defaultBlockState()
                .setValue(FACING, facing)
                .setValue(TURNED, turned)
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()))
                .setValue(SUPPLY, initialSupply());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        // A lamp that arrives already aimed, copied with its data, keeps that aim.
        if (!level.isClientSide() && placer != null && this.family.aimable()
                && level.getBlockEntity(pos) instanceof LampHost host && host.logic().aim().equals(LampAim.NONE)) {
            host.logic().setAim(LampAim.leaningTowards(facing(state), placer.getDirection()));
        }
    }

    /**
     * Turning the block (a structure, a Create contraption) turns the mounting; a quarter turn of a
     * floor or ceiling lamp also turns its base. Where the head is aimed is not part of the block
     * state and is left as it is.
     */
    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        Direction facing = state.getValue(FACING);
        boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        boolean turnsBase = quarter && this.family.baseTurns(facing);
        return state.setValue(FACING, rotation.rotate(facing))
                .setValue(TURNED, turnsBase != state.getValue(TURNED));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean movedByPiston) {
        if (!level.isClientSide()) {
            boolean signal = level.hasNeighborSignal(pos);
            if (state.getValue(POWERED) != signal) {
                level.setBlock(pos, state.setValue(POWERED, signal), Block.UPDATE_ALL);
            }
        }
    }

    /** Right-clicking with a casing block dresses the lamp in it. The casing is not used up. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!LampCasings.accepts(stack) || !(level.getBlockEntity(pos) instanceof LampHost host)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        ResourceLocation casing = LampCasings.blockId(stack).orElseThrow();
        // A casing already worn still takes the click: passing it on would place the casing block.
        if (!level.isClientSide() && !casing.equals(LampCasings.worn(host.logic().casing()))) {
            host.logic().setCasing(casing);
            SoundType sound = stack.getItem() instanceof BlockItem blockItem
                    ? blockItem.getBlock().defaultBlockState().getSoundType(level, pos, player)
                    : SoundType.WOOD;
            level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, 0.5F, 1.05F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    /** Sneak-click a face of an aimable lamp and its head swings a step towards that face. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!this.family.aimable() || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof LampHost host) {
            host.logic().setAim(host.logic().aim()
                    .turnedTowards(facing(state), MountFrame.normal(hit.getDirection()), NUDGE_DEGREES));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // Drawn by the block entity renderer.
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return Compat.lampBlockEntity().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return (tickLevel, pos, tickState, blockEntity) -> {
            if (blockEntity instanceof LampHost host) {
                host.tickLamp();
            }
        };
    }

    /** However the lamp goes (broken, blown up, pushed, replaced by a command), its light goes with it. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()
                && level.getBlockEntity(pos) instanceof LampHost host) {
            host.onLampRemoved();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
