package io.github.brainage04.actionassist;

import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.GalleryCamp;
import io.github.brainage04.minecraftmodconventions.GalleryKit;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Takes the three store pictures while the macros really run. {@link PackStandIn} plays the modpack's part. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class ActionAssistGallery implements FabricClientGameTest {
    // The places are picked for the clearing-frozen-peak-ring world in gallery-worlds.json.
    private static final GalleryView HILLTOP = new GalleryView(-10.5D, 120.0D, -290.5D, 131.6F, 20.0F);
    private static final GalleryView MEADOW = new GalleryView(-1903.5D, 94.0D, 1704.5D, 96.4F, 20.0F);

    private static final int ITEM_NAME_TICKS = 45;
    private static final int PEBBLE_TICKS = 30;
    private static final int RESULT_TICKS = 10;
    private static final int DEPOSIT_TIMEOUT_TICKS = 2400;
    private static final int DEPOSITED_BLOCKS = 12;

    /** Leaves the pebble macro a few slots, so that it compacts and deposits soon. */
    private static final int FULL_SLOTS = 22;

    private NaturalGallery gallery;

    @Override
    public void runTest(final ClientGameTestContext context) {
        PackStandIn.register();
        // film-setting: nothing may attack the viewer while a macro runs
        NaturalGallery.run(context, Difficulty.PEACEFUL, _ -> HILLTOP, this::takePictures);
    }

    private void takePictures(final NaturalGallery session) {
        this.gallery = session;
        final ClientGameTestContext context = session.context();
        if (session.wants("01-pebble-macro")) {
            this.startPebbles(0);
            context.waitTicks(PEBBLE_TICKS);
            session.capture("01-pebble-macro");
            ActionAssistShowcase.press(context, ActionAssistShowcase.PEBBLE_KEY);
        }
        if (session.wants("02-crop-macro")) {
            this.arrive(MEADOW, 0);
            ClientGameTestPlayerActions.lookAt(context, Vec3.atCenterOf(PackStandIn.field()));
            ActionAssistShowcase.press(context, ActionAssistShowcase.CROP_KEY);
            context.waitFor(client -> isRipe(client.level.getBlockState(PackStandIn.field())));
            session.capture("02-crop-macro");
            ActionAssistShowcase.press(context, ActionAssistShowcase.CROP_KEY);
        }
        if (session.wants("03-compact-and-deposit")) {
            final BlockPos chest = this.startPebbles(FULL_SLOTS);
            this.awaitDeposit(chest);
            context.waitFor(client -> client.gui.screen() == null);
            ActionAssistShowcase.press(context, ActionAssistShowcase.PEBBLE_KEY);
            ClientGameTestPlayerActions.lookAt(context, Vec3.atCenterOf(chest));
            context.waitTicks(RESULT_TICKS);
            ClientGameTestPlayerActions.useOnBlock(context, chest);
            context.waitForScreen(ContainerScreen.class);
            context.waitTicks(RESULT_TICKS);
            session.capture("03-compact-and-deposit");
        }
    }

    private static boolean isRipe(final BlockState state) {
        return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
    }

    /** Selects the chest and starts the macro on the dirt beside it. */
    private BlockPos startPebbles(final int fullSlots) {
        final ClientGameTestContext context = this.gallery.context();
        final BlockPos chest = this.arrive(HILLTOP, fullSlots);
        ClientGameTestPlayerActions.lookAt(context, Vec3.atCenterOf(chest));
        ActionAssistShowcase.press(context, ActionAssistShowcase.SELECT_KEY);
        ClientGameTestPlayerActions.lookAt(context, Vec3.atCenterOf(PackStandIn.dirt()));
        ActionAssistShowcase.press(context, ActionAssistShowcase.PEBBLE_KEY);
        return chest;
    }

    private void awaitDeposit(final BlockPos chest) {
        for (int tick = 0; tick < DEPOSIT_TIMEOUT_TICKS; tick++) {
            final boolean done = this.gallery
                    .server()
                    .computeOnServer(server -> deposited(this.gallery.viewer(server).level(), chest));
            if (done) {
                return;
            }
            this.gallery.context().waitTick();
        }
        throw new AssertionError("The macro put fewer than " + DEPOSITED_BLOCKS + " blocks into the chest");
    }

    private static boolean deposited(final ServerLevel level, final BlockPos chest) {
        final Container container = (Container) level.getBlockEntity(chest);
        return PackStandIn.COMPACTED.stream().mapToInt(container::countItem).sum() >= DEPOSITED_BLOCKS;
    }

    /** Builds the dirt, the field and the chest in front of {@code view}, and returns the chest. */
    private BlockPos arrive(final GalleryView view, final int fullSlots) {
        final Direction ahead = Direction.fromYRot(view.yaw());
        final BlockPos feet = BlockPos.containing(view.position());
        final BlockPos chest = feet.relative(ahead, 3).relative(ahead.getClockWise(), 1);
        final boolean isField = view == MEADOW;
        this.gallery.onServer(viewer -> {
            kit(fullSlots).equip(viewer);
            view.place(viewer);
        });
        this.gallery.look(view, CameraType.FIRST_PERSON);
        this.gallery.settle();
        this.gallery.onServer(viewer -> {
            final ServerLevel level = viewer.level();
            view.place(viewer);
            GalleryCamp.levelGround(level, feet.relative(ahead, 3), level.getBlockState(feet.below()));
            if (isField) {
                PackStandIn.placeField(level, feet.relative(ahead, 3));
            } else {
                PackStandIn.placeDirt(
                        level, feet.relative(ahead, 3).relative(ahead.getCounterClockWise(), 1));
                level.setBlockAndUpdate(
                        chest,
                        Blocks.COPPER_CHEST.weathering().unaffected()
                                .defaultBlockState()
                                .setValue(BlockStateProperties.HORIZONTAL_FACING, ahead.getOpposite()));
            }
            PackStandIn.restartPebbles();
        });
        this.gallery.settle();
        this.gallery.context().waitTicks(ITEM_NAME_TICKS);
        ClientGameTestCommands.clearChat(this.gallery.context());
        return chest;
    }

    /** The macros work with an empty hand, so the first slot is free. */
    private static GalleryKit kit(final int fullSlots) {
        return GalleryKit.wearing(
                        Items.IRON_HELMET, Items.DIAMOND_CHESTPLATE, Items.IRON_LEGGINGS, Items.DIAMOND_BOOTS)
                .hotbar(
                        ItemStack.EMPTY,
                        new ItemStack(Items.DIAMOND_SWORD),
                        new ItemStack(Items.IRON_AXE),
                        new ItemStack(Items.DIAMOND_PICKAXE),
                        new ItemStack(Items.BREAD, 23),
                        new ItemStack(Items.GOLDEN_APPLE, 3),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.COBBLESTONE, 52),
                        new ItemStack(Items.WATER_BUCKET))
                .backpack(Stream.generate(() -> new ItemStack(Items.COBBLESTONE, 64))
                        .limit(fullSlots)
                        .toArray(ItemStack[]::new))
                .vitals(18.0F, 17, 14, 0.4F, 0.0F);
    }
}
