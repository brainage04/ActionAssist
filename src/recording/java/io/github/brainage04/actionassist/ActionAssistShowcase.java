package io.github.brainage04.actionassist;

import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.FilmMeasurements;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * The showcase film. {@link PackStandIn} plays the part of ATM10 To the Sky, the macros are the mod's own.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class ActionAssistShowcase {
    static final String PEBBLE_KEY = "key.actionassist.pebble_macro";
    static final String CROP_KEY = "key.actionassist.crop_macro";
    static final String SELECT_KEY = "key.actionassist.select_container";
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

    private final ClientGameTestContext context;
    private final TestSingleplayerContext world;
    private final BlockPos chest;
    private final List<String> faults = new ArrayList<>();

    private ActionAssistShowcase(final ClientGameTestContext context, final TestSingleplayerContext world) {
        this.context = context;
        this.world = world;
        this.chest = PackStandIn.dirt().offset(2, 0, 0);
    }

    public static void run(final ClientGameTestContext context) {
        PackStandIn.register();
        ClientGameTestRecorder.startRecording(context);
        try (final TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getServer().runOnServer(ActionAssistShowcase::buildYard);
            final ActionAssistShowcase showcase = new ActionAssistShowcase(context, world);
            context.waitTicks(VIGNETTE_FADE_TICKS);
            showcase.film();
            check(showcase.faults.isEmpty(), String.join("\n", showcase.faults));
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
        PackStandIn.placeDirt(level, new BlockPos(0, floor, 0));
        PackStandIn.placeField(level, new BlockPos(12, floor, 0));
        level.setBlockAndUpdate(
                PackStandIn.dirt().offset(2, 0, 0),
                Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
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
                player -> this.place(player, this.atDirt(), PackStandIn.dirt()),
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
                "container",
                "Choose a chest",
                "F6 selects the chest you look at",
                player -> this.place(player, this.atDirt(), this.chest),
                () -> press(this.context, SELECT_KEY));
        this.scene(
                "pebble_macro",
                "Pebble macro",
                "One press sneaks, clicks and keeps your hand empty. Another press stops it",
                player -> this.place(player, this.atDirt(), PackStandIn.dirt()),
                () -> {
                    press(this.context, PEBBLE_KEY);
                    ClientGameTestStages.hold(this.context, MACRO_TICKS);
                    press(this.context, PEBBLE_KEY);
                    this.onPlayer(player -> check(
                            count(player.getInventory(), Items.CLAY_BALL) == PackStandIn.PEBBLE_RUN,
                            "The macro must keep collecting pebbles"));
                });
        this.scene(
                "deposit",
                "Compact and deposit",
                "When your inventory fills up, it crafts blocks and puts them in the chest",
                player -> {
                    this.place(player, this.atDirt(), PackStandIn.dirt());
                    for (int slot = 1; slot < Inventory.INVENTORY_SIZE - FREE_SLOTS; slot++) {
                        player.getInventory().setItem(slot, new ItemStack(Items.PAPER));
                    }
                },
                () -> {
                    this.allowDetours(PackStandIn.PEBBLES, "The macro collects pebbles first and crafts them later");
                    this.allowDetours(PackStandIn.COMPACTED, "The macro crafts blocks first and deposits them later");
                    press(this.context, PEBBLE_KEY);
                    this.awaitServer(player -> this.deposited(player) > 0);
                    this.context.waitFor(client -> client.gui.screen() == null, SCREEN_TIMEOUT_TICKS);
                    press(this.context, PEBBLE_KEY);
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
                    PackStandIn.plant(player.level(), CropBlock.MAX_AGE);
                    this.place(player, this.atField(), PackStandIn.field());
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
                    PackStandIn.plant(player.level(), 0);
                    this.place(player, this.atField(), PackStandIn.field());
                },
                () -> {
                    press(this.context, CROP_KEY);
                    this.awaitServer(player -> count(player.getInventory(), Items.WHEAT) > 2 * PackStandIn.FIELD_SIZE);
                    press(this.context, CROP_KEY);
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

    private void allowDetours(final List<Item> items, final String reason) {
        for (final Item item : items) {
            ClientGameTestStages.allowItemDetour(
                    this.context, BuiltInRegistries.ITEM.getKey(item).toString(), reason);
        }
    }

    private Vec3 atDirt() {
        return Vec3.atBottomCenterOf(PackStandIn.dirt()).add(1.0D, 0.0D, 2.4D);
    }

    private Vec3 atField() {
        return Vec3.atBottomCenterOf(PackStandIn.field()).add(0.0D, 0.0D, PackStandIn.FIELD_RADIUS + 1.2D);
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
        this.collectFault(id, play);
        this.collectFault(id, () -> ClientGameTestStages.endStage(this.context, id));
    }

    /** A run takes long, so it reports the faults of every scene together. */
    private void collectFault(final String id, final Runnable step) {
        try {
            step.run();
        } catch (final AssertionError fault) {
            this.faults.add(id + ": " + fault.getMessage());
        }
    }

    /** Puts the player in place with an empty inventory, looking at {@code target}. */
    private void place(final ServerPlayer player, final Vec3 position, final BlockPos target) {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        PackStandIn.restartPebbles();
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

    static void press(final ClientGameTestContext context, final String name) {
        ClientGameTestPlayerActions.click(context, options -> {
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
        return PackStandIn.COMPACTED.stream().mapToInt(container::countItem).sum();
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
