package com.poweredlights.gametest;

import com.mojang.authlib.GameProfile;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampCasings;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.block.entity.LampLogic;
import com.poweredlights.registry.ModBlocks;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The single lamp of each kind, the ids it replaces, and the casing a lamp wears. */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CasingGameTests {
    private static final String ROOM = "room";
    private static final BlockPos LAMP = new BlockPos(4, 8, 4);

    private CasingGameTests() {
    }

    private static BlockState ceilingLamp(String name) {
        return ModBlocks.lamp(name).get().defaultBlockState().setValue(LampBlock.FACING, Direction.DOWN);
    }

    private static LampLogic logic(GameTestHelper helper) {
        return ((LampHost) helper.getBlockEntity(LAMP)).logic();
    }

    private static ServerPlayer testPlayer(GameTestHelper helper) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "casing-test"));
    }

    private static ItemInteractionResult click(GameTestHelper helper, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos lamp = helper.absolutePos(LAMP);
        return helper.getBlockState(LAMP).useItemOn(stack, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(lamp), Direction.DOWN, lamp, false));
    }

    @GameTest(template = ROOM)
    public static void thereIsOneLampOfEachKind(GameTestHelper helper) {
        helper.assertTrue(ModBlocks.lamps().size() == 8, "8 lamp blocks, found " + ModBlocks.lamps().keySet());
        helper.succeed();
    }

    /** The whole of what the mod registers: eight lamps and the light they place. */
    @GameTest(template = ROOM)
    public static void theModRegistersItsLampsAndNothingElse(GameTestHelper helper) {
        java.util.List<String> lamps = new java.util.ArrayList<>();
        for (String kind : new String[] {"floodlight", "spotlight", "tube_light", "led_panel"}) {
            lamps.add(kind);
            lamps.add(kind + ModBlocks.NORMALLY_ON);
        }
        java.util.List<String> blocks = new java.util.ArrayList<>(lamps);
        blocks.add("beam_light");
        helper.assertTrue(ours(BuiltInRegistries.BLOCK.keySet()).equals(new java.util.TreeSet<>(blocks)),
                "blocks: " + ours(BuiltInRegistries.BLOCK.keySet()));
        helper.assertTrue(ours(BuiltInRegistries.ITEM.keySet()).equals(new java.util.TreeSet<>(lamps)),
                "items: " + ours(BuiltInRegistries.ITEM.keySet()));
        helper.assertTrue(ours(BuiltInRegistries.BLOCK_ENTITY_TYPE.keySet()).equals(java.util.Set.of("lamp")),
                "block entities: " + ours(BuiltInRegistries.BLOCK_ENTITY_TYPE.keySet()));
        helper.assertTrue(ours(BuiltInRegistries.MENU.keySet()).isEmpty(), "no menus");
        helper.succeed();
    }

    private static java.util.Set<String> ours(java.util.Set<ResourceLocation> ids) {
        java.util.Set<String> paths = new java.util.TreeSet<>();
        for (ResourceLocation id : ids) {
            if (id.getNamespace().equals(PoweredLights.MOD_ID)) {
                paths.add(id.getPath());
            }
        }
        return paths;
    }

    /** Structures and Create rotate blocks by their state; a lamp's facing and base follow. */
    @GameTest(template = ROOM)
    public static void turningALampWithItsBlockStateKeepsItMounted(GameTestHelper helper) {
        BlockState onWall = ModBlocks.lamp("floodlight").get().defaultBlockState().setValue(LampBlock.FACING, Direction.NORTH);
        helper.assertTrue(onWall.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90)
                .getValue(LampBlock.FACING) == Direction.EAST, "a quarter turn takes a north-facing lamp east");
        helper.assertTrue(onWall.mirror(net.minecraft.world.level.block.Mirror.LEFT_RIGHT)
                .getValue(LampBlock.FACING) == Direction.SOUTH, "mirroring front to back takes it south");
        BlockState onFloor = ModBlocks.lamp("floodlight").get().defaultBlockState().setValue(LampBlock.FACING, Direction.UP);
        BlockState turned = onFloor.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90);
        helper.assertTrue(turned.getValue(LampBlock.FACING) == Direction.UP && turned.getValue(LampBlock.TURNED),
                "a quarter turn of a floor lamp turns its base: " + turned);
        helper.assertTrue(!onFloor.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_180).getValue(LampBlock.TURNED),
                "a half turn leaves its terminals on the same line");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void aLampRemembersItsCasingAndTellsClients(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        ResourceLocation planks = ResourceLocation.withDefaultNamespace("oak_planks");
        helper.assertTrue(logic(helper).casing() == null, "a new lamp has no casing applied");

        logic(helper).setCasing(planks);
        BlockEntity blockEntity = helper.getBlockEntity(LAMP);
        CompoundTag saved = blockEntity.saveWithId(helper.getLevel().registryAccess());
        helper.assertTrue(planks.toString().equals(saved.getString("Casing")), "saved: " + saved);
        CompoundTag forClient = blockEntity.getUpdateTag(helper.getLevel().registryAccess());
        helper.assertTrue(planks.toString().equals(forClient.getString("Casing")), "sent to clients: " + forClient);

        BlockEntity reloaded = BlockEntity.loadStatic(helper.absolutePos(LAMP), helper.getBlockState(LAMP), saved,
                helper.getLevel().registryAccess());
        helper.assertTrue(reloaded instanceof LampHost host && planks.equals(host.logic().casing()),
                "a lamp loaded from that data wears the same casing");
        helper.succeed();
    }

    @GameTest(template = ROOM)
    public static void anOrdinaryItemIsNotACasing(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.assertTrue(!LampCasings.accepts(new ItemStack(Items.COBBLESTONE)), "cobblestone is not a casing");
        ItemInteractionResult result = click(helper, testPlayer(helper), new ItemStack(Items.COBBLESTONE));
        helper.assertTrue(!result.consumesAction(), "the click is left for other handlers: " + result);
        helper.assertTrue(logic(helper).casing() == null, "and the lamp is unchanged");
        helper.succeed();
    }

    /** Needs a casing to exist, so it only does anything in installations with Create. */
    @GameTest(template = ROOM)
    public static void rightClickingWithACasingAppliesItWithoutUsingItUp(GameTestHelper helper) {
        Optional<Item> casing = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("create", "brass_casing"));
        Optional<Item> train = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("create", "railway_casing"));
        if (casing.isEmpty() || train.isEmpty()) {
            helper.assertTrue(LampCasings.defaultCasing().isEmpty(), "without Create there is no default casing block");
            helper.succeed();
            return;
        }
        helper.assertTrue(LampCasings.defaultCasing().map(id -> id.getPath().equals("andesite_casing")).orElse(false),
                "with Create the default is the andesite casing: " + LampCasings.defaultCasing());
        helper.setBlock(LAMP, ceilingLamp("spotlight_normally_on"));
        ServerPlayer player = testPlayer(helper);

        ItemStack brass = new ItemStack(casing.get(), 3);
        ItemInteractionResult first = click(helper, player, brass);
        helper.assertTrue(first.consumesAction(), "applying a casing is handled: " + first);
        helper.assertTrue(BuiltInRegistries.ITEM.getKey(casing.get()).equals(logic(helper).casing()),
                "the lamp wears brass: " + logic(helper).casing());
        helper.assertTrue(brass.getCount() == 3, "the casing is not used up");

        ItemInteractionResult again = click(helper, player, brass);
        helper.assertTrue(again.consumesAction(), "the casing it already wears still takes the click: " + again);
        helper.assertTrue(BuiltInRegistries.ITEM.getKey(casing.get()).equals(logic(helper).casing()), "and changes nothing");

        click(helper, player, new ItemStack(train.get()));
        helper.assertTrue(BuiltInRegistries.ITEM.getKey(train.get()).equals(logic(helper).casing()),
                "a second casing replaces the first: " + logic(helper).casing());
        helper.succeed();
    }

    /** A lamp shows a block's texture, so what it stores is the block, whatever the item is called. */
    @GameTest(template = ROOM)
    public static void aCasingIsTheBlockNotTheItem(GameTestHelper helper) {
        helper.assertTrue(LampCasings.blockId(new ItemStack(Items.REDSTONE))
                        .map(id -> id.getPath().equals("redstone_wire")).orElse(false),
                "redstone dust stands for the redstone wire block: " + LampCasings.blockId(new ItemStack(Items.REDSTONE)));
        helper.assertTrue(LampCasings.blockId(new ItemStack(Items.STICK)).isEmpty(), "a stick is not a block");
        helper.assertTrue(LampCasings.blockId(ItemStack.EMPTY).isEmpty(), "an empty hand is not a block");
        helper.succeed();
    }

    /**
     * The whole right-click as the game runs it, including Create's value box, which sits on the
     * lamp's front face and would otherwise swallow the click. Needs Create for a casing to exist.
     */
    @GameTest(template = ROOM)
    public static void aRealRightClickOnTheFrontAppliesACasingAndNeverPlacesIt(GameTestHelper helper) {
        Optional<Item> casing = BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("create", "brass_casing"));
        if (casing.isEmpty()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(4, () -> {
            ServerPlayer player = testPlayer(helper);
            ItemStack brass = new ItemStack(casing.get(), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, brass);
            BlockPos lamp = helper.absolutePos(LAMP);
            BlockHitResult front = new BlockHitResult(Vec3.atBottomCenterOf(lamp), Direction.DOWN, lamp, false);

            player.gameMode.useItemOn(player, helper.getLevel(), brass, InteractionHand.MAIN_HAND, front);
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(casing.get()).equals(logic(helper).casing()),
                    "a click on the front face, where the value box is, still applies the casing: " + logic(helper).casing());

            player.gameMode.useItemOn(player, helper.getLevel(), brass, InteractionHand.MAIN_HAND, front);
            helper.assertTrue(helper.getBlockState(LAMP.below()).isAir(),
                    "clicking again with the same casing must not place it: " + helper.getBlockState(LAMP.below()));
            helper.assertTrue(brass.getCount() == 3, "and must not use one up: " + brass.getCount());
            helper.succeed();
        });
    }

    /** Power Grid's casing is a Create casing block that Create's own tag does not list. */
    @GameTest(template = ROOM)
    public static void casingsFromOtherModsCount(GameTestHelper helper) {
        Optional<Item> conductive = BuiltInRegistries.ITEM.getOptional(
                ResourceLocation.fromNamespaceAndPath("powergrid", "conductive_casing"));
        helper.assertTrue(conductive.isEmpty() || LampCasings.accepts(new ItemStack(conductive.get())),
                "Power Grid's conductive casing is accepted");
        helper.succeed();
    }
}
