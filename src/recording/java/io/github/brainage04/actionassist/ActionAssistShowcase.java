package io.github.brainage04.actionassist;

import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.FilmMeasurements;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The showcase film. ATM10 To the Sky runs on Minecraft 1.21.1, so this film plays the pack's part itself: sneaking
 * clicks on dirt give items that stand in for its pebbles, sneaking grows the wheat, and a click harvests the whole
 * field while the vein-mining key is down. The macros are the mod's own.
 */
@SuppressWarnings("UnstableApiUsage")
public final class ActionAssistShowcase {
    private static final String PEBBLE_KEY = "key.actionassist.pebble_macro";
    private static final String CROP_KEY = "key.actionassist.crop_macro";
    private static final String SELECT_KEY = "key.actionassist.select_container";
    private static final List<Item> PEBBLES =
            List.of(Items.CLAY_BALL, Items.SNOWBALL, Items.QUARTZ, Items.AMETHYST_SHARD, Items.HONEYCOMB);
    private static final List<Item> COMPACTED = List.of(
            Items.CLAY, Items.SNOW_BLOCK, Items.QUARTZ_BLOCK, Items.AMETHYST_BLOCK, Items.HONEYCOMB_BLOCK);
    private static final int PEBBLE_RUN = 8;
    private static final int FIELD_RADIUS = 2;

    // The vignette starts fully dark on joining and fades by 1% a tick (Hud.java:1057).
    private static final int VIGNETTE_FADE_TICKS = 300;
    private static final int LOAD_TIMEOUT_TICKS = 2400;
    private static final double HORIZON = 100.0D;
    private static final Pattern NUMBERED_NAME = Pattern.compile("ATM10|\\bF\\d+\\b");
    private static final int RENDER_IDLE_TICKS = 5;
    private static final int SCENE_SETTLE_TICKS = 8;
    private static final int SNEAK_TICKS = 4;
    private static final int READ_TICKS = 20;
    private static final int TURN_TICKS = 12;
    private static final int COMMAND_TICKS = 14;
    private static final int MACRO_TICKS = 50;
    private static final int WORK_TIMEOUT_TICKS = 600;
    private static final int SCREEN_TIMEOUT_TICKS = 100;

    /** Leaves the pebble macro a few slots, so that it compacts and deposits soon. */
    private static final int FREE_SLOTS = 5;

    private static volatile BlockPos dirt;
    private static volatile BlockPos field;
    private static int pebbles;
    private static boolean wasCrouching;

    private final ClientGameTestContext context;
    private final TestSingleplayerContext world;
    private final BlockPos chest;

    private ActionAssistShowcase(final ClientGameTestContext context, final TestSingleplayerContext world) {
        this.context = context;
        this.world = world;
        this.chest = dirt.offset(2, 0, 0);
    }

    public static void run(final ClientGameTestContext context) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                hand == InteractionHand.MAIN_HAND && useBlock(player, level, hit.getBlockPos())
                        ? InteractionResult.SUCCESS
                        : InteractionResult.PASS);
        ServerTickEvents.END_SERVER_TICK.register(ActionAssistShowcase::growWhenSneaking);
        try (final TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runOnServer(ActionAssistShowcase::buildYard);
            final ActionAssistShowcase showcase = new ActionAssistShowcase(context, world);
            context.waitTicks(VIGNETTE_FADE_TICKS);
            ClientGameTestRecorder.startRecording(context);
            showcase.film();
        } finally {
            ClientGameTestRecorder.stopRecording(context);
        }
    }

    private static void buildYard(final MinecraftServer server) {
        // film-setting: the whole film is at one time of day
        server.getCommands()
                .performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
        // film-setting: the whole film is at one time of day
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, server);
        final ServerLevel level = server.overworld();
        final int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        dirt = new BlockPos(0, floor, 0);
        field = new BlockPos(12, floor, 0);
        level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(
                dirt.offset(2, 0, 0),
                Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        for (final BlockPos crop : crops()) {
            level.setBlockAndUpdate(
                    crop.below(), Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
        }
        plant(level, 0);
    }

    private static Iterable<BlockPos> crops() {
        return BlockPos.betweenClosed(
                field.offset(-FIELD_RADIUS, 0, -FIELD_RADIUS), field.offset(FIELD_RADIUS, 0, FIELD_RADIUS));
    }

    private static void plant(final Level level, final int age) {
        for (final BlockPos crop : crops()) {
            level.setBlockAndUpdate(crop, ((CropBlock) Blocks.WHEAT).getStateForAge(age));
        }
    }

    /** The pack's part of a click. Returns whether it took the click. */
    private static boolean useBlock(final Player player, final Level level, final BlockPos pos) {
        if (level.isClientSide()) {
            return false;
        }
        if (pos.equals(dirt)) {
            if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
                return false;
            }
            give(player, new ItemStack(PEBBLES.get(pebbles++ / PEBBLE_RUN % PEBBLES.size())));
            return true;
        }
        if (!(level.getBlockState(pos).getBlock() instanceof CropBlock)) {
            return false;
        }
        final boolean isVein = Minecraft.getInstance().options.keyPlayerList.isDown();
        boolean harvested = false;
        for (final BlockPos crop : crops()) {
            final BlockState state = level.getBlockState(crop);
            if ((isVein || crop.equals(pos)) && state.getBlock() instanceof CropBlock block && block.isMaxAge(state)) {
                level.setBlockAndUpdate(crop, block.getStateForAge(0));
                give(player, new ItemStack(Items.WHEAT));
                harvested = true;
            }
        }
        return harvested;
    }

    private static void give(final Player player, final ItemStack stack) {
        player.getInventory().add(stack);
    }

    /** Each sneak grows the field by one stage, as Squat Grow does in the pack. */
    private static void growWhenSneaking(final MinecraftServer server) {
        for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
            final boolean crouching = player.isCrouching();
            if (crouching && !wasCrouching && field != null && player.blockPosition().closerThan(field, 5.0D)) {
                for (final BlockPos crop : crops()) {
                    final BlockState state = player.level().getBlockState(crop);
                    if (state.getBlock() instanceof CropBlock block && !block.isMaxAge(state)) {
                        player.level().setBlockAndUpdate(crop, block.getStateForAge(block.getAge(state) + 1));
                    }
                }
            }
            wasCrouching = crouching;
        }
    }

    /** A chunk is first drawn when the camera turns to it, so it turns once before the film. */
    private void drawAround() {
        final Vec3 eye = this.context.computeOnClient(client -> client.player.getEyePosition());
        for (final Direction side : Direction.Plane.HORIZONTAL) {
            ClientGameTestPlayerActions.lookAt(this.context, eye.relative(side, HORIZON));
            ClientGameTestWaits.waitForWholeView(this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        }
    }

    private void film() {
        this.drawAround();
        this.scene(
                "pebble_by_hand",
                "Pebbles by hand",
                "In ATM10 To the Sky, sneak-clicking dirt gives pebbles. A stand-in gives clay balls here",
                player -> this.place(player, this.atDirt(), dirt),
                () -> {
                    this.context.getInput().holdShift();
                    this.context.waitTicks(SNEAK_TICKS);
                    ClientGameTestPlayerActions.click(this.context, options -> options.keyUse);
                    this.context.waitTicks(READ_TICKS);
                    ClientGameTestPlayerActions.click(this.context, options -> options.keyUse);
                    this.context.getInput().releaseShift();
                    this.onPlayer(player -> check(
                            count(player.getInventory(), Items.CLAY_BALL) == 1,
                            "A pebble in the hand must stop the next click"));
                });
        this.scene(
                "pebble_macro",
                "Pebble macro",
                "One press sneaks, clicks and keeps your hand empty. Another press stops it",
                player -> this.place(player, this.atDirt(), dirt),
                () -> {
                    this.press(PEBBLE_KEY);
                    ClientGameTestStages.hold(this.context, MACRO_TICKS);
                    this.press(PEBBLE_KEY);
                    this.onPlayer(player -> check(
                            count(player.getInventory(), Items.CLAY_BALL) == PEBBLE_RUN,
                            "The macro must keep collecting pebbles"));
                });
        this.scene(
                "container",
                "Choose a chest",
                "F6 selects the chest you look at",
                player -> this.place(player, this.atDirt(), this.chest),
                () -> this.press(SELECT_KEY));
        this.scene(
                "deposit",
                "Compact and deposit",
                "When your inventory fills up, it crafts blocks and puts them in the chest",
                player -> {
                    this.place(player, this.atDirt(), dirt);
                    for (int slot = 1; slot < Inventory.INVENTORY_SIZE - FREE_SLOTS; slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.PAPER));
                    }
                },
                () -> {
                    this.press(PEBBLE_KEY);
                    this.awaitServer(player -> this.deposited(player) > 0);
                    this.context.waitFor(client -> client.gui.screen() == null, SCREEN_TIMEOUT_TICKS);
                    this.press(PEBBLE_KEY);
                    ClientGameTestPlayerActions.turnTowards(
                            this.context, Vec3.atCenterOf(this.chest), TURN_TICKS);
                    ClientGameTestPlayerActions.useOnBlock(this.context, this.chest);
                    this.context.waitForScreen(ContainerScreen.class);
                    this.context.waitTicks(READ_TICKS);
                    this.context.getInput().pressKey(options -> options.keyInventory);
                    this.context.waitFor(client -> client.gui.screen() == null, SCREEN_TIMEOUT_TICKS);
                });
        this.scene(
                "crop_by_hand",
                "Crops by hand",
                "Each click harvests one plant",
                player -> {
                    plant(player.level(), CropBlock.MAX_AGE);
                    this.place(player, this.atField(), field);
                },
                () -> {
                    ClientGameTestPlayerActions.click(this.context, options -> options.keyUse);
                    this.onPlayer(player -> check(
                            count(player.getInventory(), Items.WHEAT) == 1, "One click must harvest one plant"));
                });
        this.scene(
                "crop_macro",
                "Crop macro",
                "It sneaks for Squat Grow and holds the pack's vein-mining key. Stand-ins grow and harvest here",
                player -> {
                    plant(player.level(), 0);
                    this.place(player, this.atField(), field);
                },
                () -> {
                    this.press(CROP_KEY);
                    this.awaitServer(player -> count(player.getInventory(), Items.WHEAT) > 2 * fieldSize());
                    this.press(CROP_KEY);
                });
        this.scene(
                "config",
                "Settings",
                "/actionassist config shows the vein-mining key and the items it compacts",
                player -> {},
                () -> {
                    ClientGameTestStages.hold(() ->
                            ClientGameTestCommands.typeCommand(this.context, "actionassist config", COMMAND_TICKS));
                    ClientGameTestCommands.awaitChat(this.context, "minecraft:clay_ball");
                });
    }

    private static int fieldSize() {
        return (2 * FIELD_RADIUS + 1) * (2 * FIELD_RADIUS + 1);
    }

    private Vec3 atDirt() {
        return Vec3.atBottomCenterOf(dirt).add(1.0D, 0.0D, 2.4D);
    }

    private Vec3 atField() {
        return Vec3.atBottomCenterOf(field).add(0.0D, 0.0D, FIELD_RADIUS + 1.2D);
    }

    /** One scene: puts everything in place off camera, then films {@code play} as one stage. */
    private void scene(
            final String name,
            final String title,
            final String subtitle,
            final Consumer<ServerPlayer> setup,
            final Runnable play) {
        this.onPlayer(setup);
        this.context.waitTicks(SCENE_SETTLE_TICKS);
        ClientGameTestWaits.waitForWholeView(this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestCommands.clearChat(this.context);
        final String id = "actionassist." + name;
        ClientGameTestStages.markStage(id);
        final Matcher numbered = NUMBERED_NAME.matcher(title + " " + subtitle);
        if (numbered.find()) {
            FilmMeasurements.showNamedStep(
                    this.context, id, title, subtitle, "", numbered.group(), "The name of the modpack or the key");
        } else {
            ClientGameTestRecorder.showStep(this.context, id, title, subtitle);
        }
        play.run();
        ClientGameTestStages.endStage(this.context, id);
    }

    /** Puts the player in place with an empty inventory, looking at {@code target}. */
    private void place(final ServerPlayer player, final Vec3 position, final BlockPos target) {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        pebbles = 0;
        final Vec3 look = Vec3.atCenterOf(target).subtract(position.add(0.0D, player.getEyeHeight(), 0.0D));
        player.teleportTo(
                player.level(),
                position.x,
                position.y,
                position.z,
                Set.of(),
                (float) Math.toDegrees(Math.atan2(-look.x, look.z)),
                (float) Math.toDegrees(-Math.atan2(look.y, look.horizontalDistance())),
                true);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private void press(final String name) {
        ClientGameTestPlayerActions.click(this.context, options -> {
            for (final KeyMapping mapping : options.keyMappings) {
                if (mapping.getName().equals(name)) {
                    return mapping;
                }
            }
            throw new AssertionError("Missing key mapping " + name);
        });
    }

    private int deposited(final ServerPlayer player) {
        final Container container = (Container) player.level().getBlockEntity(this.chest);
        return COMPACTED.stream().mapToInt(container::countItem).sum();
    }

    private static int count(final Container container, final Item item) {
        return container.countItem(item);
    }

    private void onPlayer(final Consumer<ServerPlayer> action) {
        this.world.getServer().runOnServer(server -> action.accept(player(server)));
    }

    private void awaitServer(final Predicate<ServerPlayer> condition) {
        ClientGameTestStages.hold(() -> {
            for (int tick = 0; tick < WORK_TIMEOUT_TICKS; tick++) {
                if (this.world.getServer().computeOnServer(server -> condition.test(player(server)))) {
                    return;
                }
                this.context.waitTick();
            }
            throw new AssertionError("The macro did not finish in " + WORK_TIMEOUT_TICKS + " ticks");
        });
    }

    private static ServerPlayer player(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void check(final boolean condition, final String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
