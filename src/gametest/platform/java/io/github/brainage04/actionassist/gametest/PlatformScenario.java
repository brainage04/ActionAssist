package io.github.brainage04.actionassist.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.client.ClientRuntime;
import io.github.brainage04.actionassist.client.ConfigCommand;
import io.github.brainage04.actionassist.client.ScreenAccess;
import io.github.brainage04.actionassist.core.Macro;
import io.github.brainage04.actionassist.core.MacroEngine;
import io.github.brainage04.actionassist.core.MacroSettings;
import io.github.brainage04.actionassist.core.SettingsFile;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * One loader- and version-independent scenario that plays both macros end to end on every supported
 * target. Only vanilla blocks and recipes are used, with two server-side stand-ins for the modded
 * mechanics: sneaking right-clicks on dirt with an empty hand yield "pebbles" (as ATM10 To the Sky's
 * KubeJS script does), and each crouch grows nearby wheat while right-clicking mature wheat with the
 * vein-mining key held harvests the whole row (as Squat Grow and FTB Ultimine do). Everything the mod
 * itself does, from key handling to inventory clicks, crafting, and chest deposits, runs for real.
 *
 * <p>Minecraft APIs used here are restricted to those with identical signatures across all targets;
 * version-sensitive operations such as teleporting go through commands.
 */
public final class PlatformScenario {
    public static final String ENABLED_PROPERTY = "actionassist.platformGameTest";
    public static final String TARGET_PROPERTY = "actionassist.platformTarget";
    public static final String REPORT_FILE = "actionassist-platform-report.properties";
    static final String PEBBLE_KEY = "key.actionassist.pebble_macro";
    static final String CROP_KEY = "key.actionassist.crop_macro";
    static final String SELECT_KEY = "key.actionassist.select_container";
    /** Pebble stand-ins in runs of {@link #PEBBLE_RUN}; sticks are configured but have no 2x2 recipe. */
    private static final List<Item> PEBBLES = List.of(
            Items.CLAY_BALL, Items.SNOWBALL, Items.STICK, Items.QUARTZ, Items.FLINT, Items.AMETHYST_SHARD, Items.HONEYCOMB);
    private static final Map<Item, Item> COMPACTED = Map.of(
            Items.CLAY, Items.CLAY_BALL,
            Items.SNOW_BLOCK, Items.SNOWBALL,
            Items.QUARTZ_BLOCK, Items.QUARTZ,
            Items.AMETHYST_BLOCK, Items.AMETHYST_SHARD,
            Items.HONEYCOMB_BLOCK, Items.HONEYCOMB);
    private static final int PEBBLE_RUN = 8;
    static final int PEBBLE_BATCHES = 5;
    private static final int PEBBLE_BATCH_SIZE = PEBBLES.size() * PEBBLE_RUN;
    private static final int PEBBLE_TOTAL = PEBBLE_BATCH_SIZE * PEBBLE_BATCHES;
    private static final int PEBBLE_FREE_MAIN_SLOTS = 6;
    private static final int CROP_FREE_SLOTS = MacroEngine.MIN_FREE_SLOTS;
    static final int MAX_HAND_BLOCKED_TICKS = 12;
    private static final int MIN_CROP_TICKS = 400;
    private static final int PAUSE_AT_TICK = 200;
    static final int INVENTORY_PAUSE_TICKS = 20;
    private static final int PHASE_TIMEOUT_TICKS = 4_800;
    private static final long SERVER_STALL_MILLIS = 50L * MacroEngine.DEPOSIT_OPEN_TIMEOUT_TICKS * 3 / 2;
    /** Ticks between key-switch steps, enough for a queued key click to reach the macro and take effect. */
    private static final int KEY_SWITCH_STEP_TICKS = 6;
    private static final String OTHER_VEIN_KEY = "key.advancements";
    private static final int BOOT_TIMEOUT_TICKS = 2_400;

    private static volatile boolean active;
    private static boolean standalone;
    private static volatile boolean finished;
    private static volatile Throwable failure;

    private static Phase phase = Phase.BOOT;
    private static int phaseTicks;
    private static volatile boolean setupComplete;
    private static volatile BlockPos origin;
    private static BlockPos chest;
    private static FixtureInventory loadout;

    private static MacroObserver observer = new MacroObserver();
    private static int clientUses;
    private static int clientUsesAtPause;
    private static boolean clientUsedWithScreenOpen;
    private static boolean occlusionPassed;
    private static float beforeBlockedYaw;
    private static float beforeBlockedPitch;

    private static volatile int pebblesGenerated;
    private static volatile int overflow;
    private static volatile int cropHarvests;
    private static volatile int veinHarvests;
    private static volatile int growthSteps;
    private static volatile Map<String, Integer> chestContents = Map.of();
    private static volatile Map<String, Integer> serverInventory = Map.of();
    private static boolean serverWasCrouching;
    private static final Properties report = new Properties();

    private PlatformScenario() {
    }

    /** Standalone runs launch straight into the fixture world with {@code --quickPlaySingleplayer}. */
    public static boolean standaloneEnabled() {
        return Boolean.getBoolean(ENABLED_PROPERTY);
    }

    /** Starts the scenario inside an already open singleplayer world driven by another harness. */
    public static void startEmbedded(String target) {
        System.setProperty(TARGET_PROPERTY, target);
        standalone = false;
        active = true;
    }

    static boolean completedPebbleBatch(int batch) {
        return pebblesGenerated >= batch * PEBBLE_BATCH_SIZE;
    }

    static boolean cropsStarted() {
        return phase.ordinal() >= Phase.PLANT_CROPS.ordinal();
    }

    public static boolean finished() {
        return finished;
    }

    public static Throwable failure() {
        return failure;
    }

    /** Called after the real loader shutdown listeners, while an active macro needs releasing. */
    public static void verifyLoaderShutdown(Minecraft minecraft) {
        if (!finished || !standalone) {
            return;
        }
        try {
            check(ClientRuntime.engine().activeMacro() == null, "Expected the loader shutdown hook to stop the macro");
            check(!minecraft.options.keyShift.isDown(), "Expected loader shutdown to release sneak");
            check(!minecraft.options.keyPlayerList.isDown(), "Expected loader shutdown to release the vein key");
            ActionAssist.LOGGER.info("ACTIONASSIST_SHUTDOWN_GAMETEST_PASS {}", target());
        } catch (Throwable error) {
            fail(minecraft, error);
        }
    }

    public static void clientTick(Minecraft minecraft) {
        if (!active && standaloneEnabled() && !finished) {
            standalone = true;
            active = true;
        }
        if (!active || finished) {
            return;
        }
        try {
            tick(minecraft);
        } catch (Throwable error) {
            fail(minecraft, error);
        }
    }

    /** Squat Grow stand-in: every new crouch on the ground grows wheat within three blocks by one age. */
    public static void serverTick(MinecraftServer server) {
        if (!active || origin == null || phase.ordinal() < Phase.RUN_CROP.ordinal()) {
            return;
        }
        for (Player player : server.getPlayerList().getPlayers()) {
            boolean crouching = player.isCrouching() && player.onGround();
            if (crouching && !serverWasCrouching) {
                Level level = player.level();
                for (BlockPos crop : cropPositions()) {
                    BlockState state = level.getBlockState(crop);
                    if (state.getBlock() instanceof CropBlock block && !block.isMaxAge(state)) {
                        level.setBlock(crop, block.getStateForAge(block.getAge(state) + 1), 3);
                        growthSteps++;
                    }
                }
            }
            serverWasCrouching = crouching;
        }
    }

    /**
     * Counts client right-clicks on any block for the screen-pause check: the macro clicks the wheat
     * while harvesting and the chest when it resumes into a deposit. On the server, dirt yields one
     * pebble stand-in per sneaking empty-hand click; mature wheat is harvested and replanted, along
     * the whole row while the vein-mining key is held.
     *
     * @return whether the server-side stand-in consumed the click; always false on the client
     */
    public static boolean useBlock(Player player, BlockPos position, boolean mainHand) {
        if (!active || origin == null || !mainHand) {
            return false;
        }
        Level level = player.level();
        if (level.isClientSide()) {
            check(phase != Phase.CHECK_OCCLUSION || !ClientRuntime.engine().isDepositing(),
                    "A blocked deposit must not use the chest or the obstruction");
            if (position.equals(chest)) {
                assertTargeted(Minecraft.getInstance(), chest, "deposit chest at use");
            }
            clientUses++;
            if (ScreenAccess.currentScreen(Minecraft.getInstance()) != null) {
                clientUsedWithScreenOpen = true;
            }
            return false;
        }
        BlockState state = level.getBlockState(position);
        if (state.is(Blocks.DIRT) && position.equals(origin)) {
            if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty() || pebblesGenerated >= PEBBLE_TOTAL) {
                return false;
            }
            Item pebble = PEBBLES.get((pebblesGenerated / PEBBLE_RUN) % PEBBLES.size());
            pebblesGenerated++;
            give(player, new ItemStack(pebble));
            return true;
        }
        if (!(state.getBlock() instanceof CropBlock) || !position.equals(origin)) {
            return false;
        }
        boolean vein = Minecraft.getInstance().options.keyPlayerList.isDown();
        boolean harvested = false;
        for (BlockPos crop : cropPositions()) {
            if (!vein && !crop.equals(position)) {
                continue;
            }
            BlockState cropState = level.getBlockState(crop);
            if (cropState.getBlock() instanceof CropBlock block && block.isMaxAge(cropState)) {
                level.setBlock(crop, block.getStateForAge(0), 3);
                give(player, new ItemStack(Items.WHEAT));
                give(player, new ItemStack(Items.WHEAT_SEEDS));
                cropHarvests++;
                if (!crop.equals(position)) {
                    veinHarvests++;
                }
                harvested = true;
            }
        }
        return harvested;
    }

    private static void give(Player player, ItemStack stack) {
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            overflow += stack.getCount();
        }
    }

    private static void tick(Minecraft minecraft) throws Exception {
        if (phase == Phase.BOOT) {
            check(++phaseTicks < BOOT_TIMEOUT_TICKS, "Expected quick play to open the fixture world; the screen is "
                    + ScreenAccess.currentScreen(minecraft));
            if (minecraft.player != null && minecraft.level != null && minecraft.getSingleplayerServer() != null
                    && ScreenAccess.currentScreen(minecraft) == null) {
                ActionAssist.LOGGER.info("[Platform GameTest] World ready on {}", target());
                submitPebbleSetup(minecraft);
                enter(Phase.CONFIG_COMMANDS, "Running the config commands");
            }
            return;
        }
        if (minecraft.player == null || minecraft.getSingleplayerServer() == null) {
            return;
        }
        phaseTicks++;
        switch (phase) {
            case CONFIG_COMMANDS -> configCommands(minecraft);
            case SELECT_CONTAINER -> selectContainer(minecraft);
            case START_PEBBLE -> startPebble(minecraft);
            case RUN_PEBBLE -> runPebble(minecraft);
            case VERIFY_PEBBLE -> verifyPebble(minecraft);
            case PLANT_CROPS -> plantCrops(minecraft);
            case AIM_CROP -> aimCrop(minecraft);
            case START_CROP -> startCrop(minecraft);
            case RUN_CROP -> runCrop(minecraft);
            case FINISH -> finish(minecraft);
            case PREPARE_SHUTDOWN -> prepareShutdown(minecraft);
            case CHECK_OCCLUSION -> checkOcclusion(minecraft);
            case KEY_SWITCH -> keySwitch(minecraft);
            case CHECK_SHUTDOWN -> checkShutdown(minecraft);
            default -> throw new IllegalStateException("Unexpected phase " + phase);
        }
    }

    /** Runs a command as typed in chat, through the loader's own client command registration. */
    private static void config(Minecraft minecraft, String arguments) {
        minecraft.player.connection.sendCommand("actionassist config " + arguments);
    }

    /** The answer as the player reads it, with the colour in front of each part. */
    private static String answer(String arguments) throws CommandSyntaxException {
        StringBuilder answer = new StringBuilder();
        CommandDispatcher<Object> dispatcher = new CommandDispatcher<>();
        dispatcher.register(ConfigCommand.create((source, message) -> {
            String[] colour = {""};
            message.getVisualOrderText().accept((index, style, codePoint) -> {
                String next = "<" + style.getColor() + ">";
                if (!next.equals(colour[0])) {
                    answer.append(next);
                    colour[0] = next;
                }
                answer.appendCodePoint(codePoint);
                return true;
            });
        }));
        dispatcher.execute("actionassist config " + arguments, new Object());
        return answer.toString();
    }

    private static void checkAnswer(String arguments, String expected) throws CommandSyntaxException {
        String answer = answer(arguments);
        check(answer.equals("<gray>[ActionAssist] " + expected),
                "Expected config " + arguments + " to answer \"" + expected + "\", found \"" + answer + "\"");
    }

    private static void configAnswers() throws CommandSyntaxException {
        checkAnswer("status_messages", "Status Messages: <red>Off");
        checkAnswer("compact_items", "Compacted Items: <white>Dirt (minecraft:dirt)");
        checkAnswer("compact_items add minecraft:dirt", "<red>Dirt (minecraft:dirt) is already a compacted item");
        checkAnswer("status_messages enable", "<green>Status Messages set to On");
        checkAnswer("status_messages disable", "<green>Status Messages set to <red>Off");
        String all = answer("vein_mine_key") + answer("reload");
        check(all.lines().count() == 4 && all.split("ActionAssist").length == 3,
                "Expected one label above each answer, found " + all);
    }

    private static void configCommands(Minecraft minecraft) throws IOException, CommandSyntaxException {
        SettingsFile settings = ClientRuntime.settingsFile();
        String original = Files.readString(settings.path());
        MacroSettings fixture = settings.settings();
        MacroSettings changed = fixture.withStatusMessages(false).withCompactItems(List.of("minecraft:dirt"));

        config(minecraft, "status_messages disable");
        config(minecraft, "compact_items clear");
        config(minecraft, "compact_items add not an id");
        config(minecraft, "compact_items add minecraft:dirt");
        check(settings.settings().equals(changed), "Expected the config commands to apply at once, found " + settings.settings());
        settings.reload();
        check(settings.settings().equals(changed), "Expected the config commands to be saved, found " + settings.settings());
        configAnswers();

        Files.writeString(settings.path(), "{broken");
        config(minecraft, "reload");
        config(minecraft, "status_messages toggle");
        check(settings.settings().equals(changed.withStatusMessages(true)),
                "Expected a failed reload to keep the settings and a later change to apply, found " + settings.settings());
        check("{broken".equals(Files.readString(settings.path())), "Expected a broken config file never to be overwritten");

        Files.writeString(settings.path(), original);
        config(minecraft, "reload");
        check(settings.settings().equals(fixture), "Expected reload to read the fixed file, found " + settings.settings());
        enter(Phase.SELECT_CONTAINER, "Selecting the deposit chest");
    }

    /** A new vein_mine_key reaches the next macro start, and the key held before it is released. */
    private static void keySwitch(Minecraft minecraft) {
        KeyMapping fixtureKey = minecraft.options.keyPlayerList;
        KeyMapping otherKey = mapping(minecraft, OTHER_VEIN_KEY);
        MacroEngine engine = ClientRuntime.engine();
        if (phaseTicks == 2) {
            check(engine.activeMacro() == Macro.CROP && fixtureKey.isDown(), "Expected the crop macro to hold the fixture key");
            config(minecraft, "vein_mine_key " + OTHER_VEIN_KEY);
        } else if (phaseTicks == 2 + KEY_SWITCH_STEP_TICKS) {
            check(fixtureKey.isDown() && !otherKey.isDown(), "Expected a running crop macro to keep the key it started with");
            click(minecraft, PEBBLE_KEY);
        } else if (phaseTicks == 2 + 2 * KEY_SWITCH_STEP_TICKS) {
            check(engine.activeMacro() == Macro.PEBBLE, "Expected the pebble key to switch from the crop macro");
            check(!fixtureKey.isDown(), "Expected switching macros after a key change to release the old vein key");
            click(minecraft, CROP_KEY);
        } else if (phaseTicks == 2 + 3 * KEY_SWITCH_STEP_TICKS) {
            check(engine.activeMacro() == Macro.CROP, "Expected the crop key to switch from the pebble macro");
            check(otherKey.isDown() && !fixtureKey.isDown(), "Expected the crop macro to hold the new vein key");
            config(minecraft, "vein_mine_key " + fixtureKey.getName());
            click(minecraft, CROP_KEY);
        } else if (phaseTicks == 2 + 4 * KEY_SWITCH_STEP_TICKS) {
            check(engine.activeMacro() == null, "Expected the crop key to stop the macro");
            check(!otherKey.isDown() && !fixtureKey.isDown(), "Expected stopping to release the key the macro held");
            click(minecraft, CROP_KEY);
            enter(Phase.CHECK_SHUTDOWN, "Checking runtime and loader shutdown input release");
        }
    }

    private static void selectContainer(Minecraft minecraft) {
        if (!setupComplete || phaseTicks < 20) {
            return;
        }
        if (phaseTicks == 20) {
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(origin).add(0.0, 0.0, 0.5));
        } else if (phaseTicks == 21) {
            assertTargeted(minecraft, origin, "dirt");
            click(minecraft, SELECT_KEY);
        } else if (phaseTicks == 23) {
            check(ClientRuntime.depositContainer() == null, "Expected F6 on dirt not to select a deposit container");
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(chest));
        } else if (phaseTicks == 24) {
            assertTargeted(minecraft, chest, "deposit chest");
            click(minecraft, SELECT_KEY);
        } else if (phaseTicks == 26) {
            check(chest.equals(ClientRuntime.depositContainer()),
                    "Expected F6 to select the chest at " + chest + ", found " + ClientRuntime.depositContainer());
            assertActionBar(minecraft, Component.translatable(
                    "message.actionassist.container_selected", chest.getX(), chest.getY(), chest.getZ()));
            click(minecraft, SELECT_KEY);
        } else if (phaseTicks == 28) {
            check(ClientRuntime.depositContainer() == null, "Expected F6 again to clear the selected chest");
            assertActionBar(minecraft, Component.translatable("message.actionassist.container_cleared"));
            click(minecraft, SELECT_KEY);
        } else if (phaseTicks == 30) {
            check(chest.equals(ClientRuntime.depositContainer()), "Expected F6 to reselect the cleared chest");
            minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(origin).add(0.0, 0.0, 0.5));
            enter(Phase.START_PEBBLE, "Starting the pebble macro");
        }
    }

    private static void startPebble(Minecraft minecraft) {
        if (phaseTicks == 2) {
            assertTargeted(minecraft, origin, "dirt");
            click(minecraft, PEBBLE_KEY);
            resetObservations();
            enter(Phase.RUN_PEBBLE, "Running the pebble macro");
        }
    }

    private static void runPebble(Minecraft minecraft) {
        MacroEngine engine = ClientRuntime.engine();
        if (phaseTicks <= 2) {
            return;
        }
        check(engine.activeMacro() == Macro.PEBBLE,
                "Expected the pebble macro to keep running; stopped after " + phaseTicks + " ticks, "
                        + pebblesGenerated + " pebbles, " + observer.deposits + " deposits");
        int depositsBefore = observer.deposits;
        observer.observeInputs(minecraft, minecraft.options.keyPlayerList, observer.trackDeposits(minecraft, engine, chest));
        if (depositsBefore == 0 && observer.deposits == 1) {
            stallServer(minecraft);
        }
        observer.observeHand(minecraft, engine);
        loadout.assertReserved(minecraft.player.getInventory());
        if (pebblesGenerated < PEBBLE_TOTAL) {
            check(phaseTicks < PHASE_TIMEOUT_TICKS, "Expected " + PEBBLE_TOTAL + " pebbles within "
                    + PHASE_TIMEOUT_TICKS + " ticks; generated " + pebblesGenerated + " with " + observer.deposits + " deposits");
            return;
        }
        if (engine.isDepositing()) {
            return;
        }
        click(minecraft, PEBBLE_KEY);
        check(observer.longestHandBlockedTicks <= MAX_HAND_BLOCKED_TICKS,
                "Expected the main hand cleared promptly; occupied for " + observer.longestHandBlockedTicks + " ticks");
        check(observer.sneakTicks == observer.clickingTicks, "Expected sneak held on every clicking tick (" + observer.sneakTicks + "/" + observer.clickingTicks + ")");
        check(observer.veinTicks == 0, "Expected the pebble macro not to hold the vein-mining key");
        check(observer.deposits >= 2, "Expected at least two deposits, found " + observer.deposits);
        report.setProperty("pebble.ticks", Integer.toString(phaseTicks));
        report.setProperty("pebble.deposits", Integer.toString(observer.deposits));
        report.setProperty("pebble.longestHandBlockedTicks", Integer.toString(observer.longestHandBlockedTicks));
        enter(Phase.VERIFY_PEBBLE, "Verifying pebble conservation");
    }

    private static void verifyPebble(Minecraft minecraft) {
        if (phaseTicks == 2) {
            check(ClientRuntime.engine().activeMacro() == null, "Expected the pebble key to stop the macro");
            assertMacroStatus(minecraft, "stopped", "pebble");
            check(!minecraft.options.keyShift.isDown(), "Expected stopping to release sneak");
        }
        if (phaseTicks == 10) {
            snapshotServer(minecraft);
        }
        if (phaseTicks < 20) {
            return;
        }
        check(minecraft.player.inventoryMenu.getCarried().isEmpty(), "Expected an empty cursor");
        for (int slot = 1; slot <= 4; slot++) {
            check(!minecraft.player.inventoryMenu.getSlot(slot).hasItem(), "Expected an empty crafting grid");
        }
        check(overflow == 0, "Expected every pebble to fit in the inventory; " + overflow + " overflowed");
        Map<String, Integer> equivalents = new TreeMap<>();
        Map<String, Integer> products = new TreeMap<>();
        addEquivalents(chestContents, equivalents, products);
        addEquivalents(serverInventory, equivalents, products);
        Map<String, Integer> expected = new TreeMap<>();
        for (int index = 0; index < PEBBLE_TOTAL; index++) {
            expected.merge(id(PEBBLES.get((index / PEBBLE_RUN) % PEBBLES.size())), 1, Integer::sum);
        }
        check(expected.equals(equivalents),
                "Expected every generated pebble in the chest or inventory, counting compacted blocks as four: expected "
                        + expected + ", found " + equivalents + " (chest " + chestContents + ", inventory " + serverInventory + ")");
        check(!products.isEmpty(), "Expected at least one compacted block");
        check(!chestContents.isEmpty(), "Expected deposits in the chest");
        report.setProperty("pebble.conserved", "true");
        report.setProperty("pebble.compactedTypes", String.join(",", new TreeSet<>(products.keySet())));
        report.setProperty("pebble.chest", chestContents.toString());
        submitCropSetup(minecraft);
        enter(Phase.PLANT_CROPS, "Pebble macro passed; preparing wheat");
    }

    /** Server task completion does not mean the client has received the blocks or their sky light. */
    private static void plantCrops(Minecraft minecraft) {
        check(phaseTicks < PHASE_TIMEOUT_TICKS, "Expected lit farmland on the client before planting wheat");
        if (!setupComplete) {
            return;
        }
        BlockState wheat = Blocks.WHEAT.defaultBlockState();
        for (BlockPos crop : cropPositions()) {
            if (!minecraft.level.getBlockState(crop).isAir() || !wheat.canSurvive(minecraft.level, crop)) {
                return;
            }
        }
        submitCropPlanting(minecraft);
        enter(Phase.AIM_CROP, "Waiting for planted wheat on the client");
    }

    private static void aimCrop(Minecraft minecraft) {
        check(phaseTicks < PHASE_TIMEOUT_TICKS, "Expected all three planted wheat blocks on the client");
        if (!setupComplete) {
            return;
        }
        for (BlockPos crop : cropPositions()) {
            if (!minecraft.level.getBlockState(crop).is(Blocks.WHEAT)) {
                return;
            }
        }
        minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atBottomCenterOf(origin).add(0.0, 0.05, 0.3));
        enter(Phase.START_CROP, "Starting the crop macro");
    }

    private static void startCrop(Minecraft minecraft) {
        check(phaseTicks < PHASE_TIMEOUT_TICKS, "Expected the crosshair on the visible centre wheat after aiming");
        // Catch-up ticks can run before the next frame processes packets and updates the crosshair.
        if (!minecraft.level.getBlockState(origin).is(Blocks.WHEAT)
                || !(minecraft.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(origin)) {
            return;
        }
        assertTargeted(minecraft, origin, "centre wheat");
        click(minecraft, CROP_KEY);
        resetObservations();
        enter(Phase.RUN_CROP, "Running the crop macro");
    }

    private static void runCrop(Minecraft minecraft) {
        MacroEngine engine = ClientRuntime.engine();
        if (phaseTicks <= 2) {
            return;
        }
        boolean depositTick = observer.trackDeposits(minecraft, engine, chest);
        if (phaseTicks >= PAUSE_AT_TICK && phaseTicks <= PAUSE_AT_TICK + 40) {
            exercisePause(minecraft, engine);
            return;
        }
        check(engine.activeMacro() == Macro.CROP,
                "Expected the crop macro to keep running; stopped after " + phaseTicks + " ticks with " + observer.deposits + " deposits");
        observer.observeInputs(minecraft, minecraft.options.keyPlayerList, depositTick);
        loadout.assertReserved(minecraft.player.getInventory());
        if (phaseTicks % 10 == 0) {
            snapshotServer(minecraft);
        }
        boolean wheatDeposited = chestContents.getOrDefault(id(Items.WHEAT), 0) > 0;
        if (phaseTicks < MIN_CROP_TICKS || observer.deposits < 1 || !wheatDeposited || veinHarvests == 0) {
            check(phaseTicks < PHASE_TIMEOUT_TICKS, "Expected growth, a vein harvest, and a deposit; deposits="
                    + observer.deposits + ", chest=" + chestContents + ", harvests=" + cropHarvests + ", vein=" + veinHarvests
                    + ", growth=" + growthSteps);
            return;
        }
        if (engine.isDepositing()) {
            return;
        }
        int tolerance = 2 * (observer.deposits + 2) + 2;
        check(Math.abs(observer.sneakPresses * 2 - observer.clickingTicks) <= tolerance,
                "Expected one sneak press every other clicking tick; " + observer.sneakPresses + " over " + observer.clickingTicks);
        check(observer.veinTicks == observer.clickingTicks, "Expected the vein-mining key held on every clicking tick (" + observer.veinTicks + "/" + observer.clickingTicks + ")");
        check(growthSteps > 0, "Expected crouches to grow wheat");
        click(minecraft, CROP_KEY);
        report.setProperty("crop.ticks", Integer.toString(phaseTicks));
        report.setProperty("crop.deposits", Integer.toString(observer.deposits));
        report.setProperty("crop.harvests", Integer.toString(cropHarvests));
        report.setProperty("crop.veinHarvests", Integer.toString(veinHarvests));
        report.setProperty("crop.chest", chestContents.toString());
        enter(Phase.FINISH, "Crop macro passed");
    }

    /** Opening a screen must pause the macro and release its held keys; closing it resumes. */
    private static void exercisePause(Minecraft minecraft, MacroEngine engine) {
        int tick = phaseTicks - PAUSE_AT_TICK;
        if (tick == 0) {
            observer.pause();
            if (engine.isDepositing()) {
                phaseTicks--;
                return;
            }
            // Observe client dispatch throughout the inventory pause, including ticks 1–2.
            clientUsedWithScreenOpen = false;
            // Establish the screen before another end-tick listener can begin a deposit or reset keys.
            openInventory(minecraft);
        } else if (tick == 3) {
            check(ScreenAccess.currentScreen(minecraft) instanceof InventoryScreen, "Expected the inventory screen to stay open");
            check(!minecraft.options.keyShift.isDown(), "Expected an open screen to release sneak");
            check(!minecraft.options.keyPlayerList.isDown(), "Expected an open screen to release the vein-mining key");
            // Server processing can lag behind these client ticks; measure client dispatch instead.
            clientUsesAtPause = clientUses;
        } else if (tick == INVENTORY_PAUSE_TICKS) {
            check(ScreenAccess.currentScreen(minecraft) instanceof InventoryScreen, "Expected the inventory screen to stay open until closed by the scenario");
            check(!clientUsedWithScreenOpen, "Expected no right-clicks while a screen is open");
            check(engine.activeMacro() == Macro.CROP, "Expected the macro to stay enabled while paused");
            minecraft.player.closeContainer();
        } else if (tick == 40) {
            // The resumed macro may already be depositing into its chest.
            check(ScreenAccess.currentScreen(minecraft) == null || engine.isDepositing(), "Expected the inventory screen to close");
            check(clientUses > clientUsesAtPause, "Expected right-clicks to resume after the screen closed");
            report.setProperty("crop.pauseReleasedInputs", "true");
        }
    }

    /** 26.2 moved vanilla's screen setter from Minecraft to Gui. */
    private static void openInventory(Minecraft minecraft) {
        try {
            Object owner = minecraft;
            java.lang.reflect.Method setter;
            try {
                setter = Minecraft.class.getMethod("setScreen", Screen.class);
            } catch (NoSuchMethodException movedToGui) {
                owner = minecraft.gui;
                setter = owner.getClass().getMethod("setScreen", Screen.class);
            }
            setter.invoke(owner, new InventoryScreen(minecraft.player));
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Could not open the inventory screen", error);
        }
        check(ScreenAccess.currentScreen(minecraft) instanceof InventoryScreen, "Expected the inventory screen to open");
    }

    private static void finish(Minecraft minecraft) {
        if (phaseTicks < 2) {
            return;
        }
        check(ClientRuntime.engine().activeMacro() == null, "Expected the crop key to stop the macro");
        check(!minecraft.options.keyShift.isDown(), "Expected stopping to release sneak");
        check(!minecraft.options.keyPlayerList.isDown(), "Expected stopping to release the vein-mining key");
        submitSetup(minecraft, (server, player) -> {
            for (BlockPos crop : cropPositions()) {
                player.level().setBlock(crop, Blocks.AIR.defaultBlockState(), 3);
            }
            if (standalone) {
                player.level().setBlock(chest.west().above(), (occlusionPassed ? Blocks.AIR : Blocks.STONE).defaultBlockState(), 3);
            }
            player.getInventory().clearContent();
            player.inventoryMenu.broadcastChanges();
        });
        enter(Phase.PREPARE_SHUTDOWN, "Preparing a stable inventory for shutdown checks");
    }

    private static void prepareShutdown(Minecraft minecraft) {
        check(phaseTicks < PHASE_TIMEOUT_TICKS, "Expected the cleared shutdown fixture on the client");
        if (!setupComplete) {
            return;
        }
        for (BlockPos crop : cropPositions()) {
            if (!minecraft.level.getBlockState(crop).isAir()) {
                return;
            }
        }
        for (int slot = 0; slot < 36; slot++) {
            if (!minecraft.player.getInventory().getItem(slot).isEmpty()) {
                return;
            }
        }
        if (standalone && !occlusionPassed) {
            if (!minecraft.level.getBlockState(chest.west().above()).is(Blocks.STONE)) {
                return;
            }
            beforeBlockedYaw = minecraft.player.getYRot();
            beforeBlockedPitch = minecraft.player.getXRot();
            click(minecraft, CROP_KEY);
            enter(Phase.CHECK_OCCLUSION, "Checking that a blocked chest is never clicked");
            return;
        }
        click(minecraft, CROP_KEY);
        enter(Phase.KEY_SWITCH, "Switching the vein-mining key between macro starts");
    }

    private static void checkOcclusion(Minecraft minecraft) {
        check(phaseTicks < 200, "Expected a bounded stop for the obstructed chest");
        if (phaseTicks == 2) {
            check(ClientRuntime.engine().activeMacro() == Macro.CROP, "Expected the crop macro to start");
            submitSetup(minecraft, (server, player) -> {
                for (int slot = 1; slot < 36; slot++) {
                    player.getInventory().setItem(slot, new ItemStack(Items.WHEAT));
                }
                player.inventoryMenu.broadcastChanges();
            });
        }
        if (phaseTicks <= 2 || ClientRuntime.engine().activeMacro() != null) {
            return;
        }
        assertMacroStatus(minecraft, "deposit_unreachable", "crop");
        check(minecraft.player.getYRot() == beforeBlockedYaw && minecraft.player.getXRot() == beforeBlockedPitch,
                "Expected the original view after failing to aim");
        check(ScreenAccess.currentScreen(minecraft) == null, "A blocked deposit opened a screen");
        occlusionPassed = true;
        report.setProperty("deposit.occlusion", "true");
        enter(Phase.FINISH, "Blocked deposit stopped safely");
    }

    private static void checkShutdown(Minecraft minecraft) throws IOException {
        if (phaseTicks == 2) {
            check(ClientRuntime.engine().activeMacro() == Macro.CROP, "Expected crop restart before shutdown");
            check(minecraft.options.keyPlayerList.isDown(), "Expected the vein key held before shutdown");
            ClientRuntime.shutdown();
            ClientRuntime.shutdown();
            check(ClientRuntime.engine().activeMacro() == null, "Expected shutdown to stop the macro");
            // Shutdown stops without a message, so the start message is still the last one.
            assertMacroStatus(minecraft, "started", "crop");
            check(!minecraft.options.keyShift.isDown(), "Expected shutdown to release sneak");
            check(!minecraft.options.keyPlayerList.isDown(), "Expected shutdown to release the vein key");
            report.setProperty("lifecycle.shutdownReleasedInputs", "true");
        } else if (standalone && phaseTicks == 4) {
            click(minecraft, CROP_KEY);
        }
        if (phaseTicks < 20) {
            return;
        }
        if (standalone) {
            check(ClientRuntime.engine().activeMacro() == Macro.CROP,
                    "Expected a running crop macro at the real loader shutdown boundary");
        }
        report.setProperty("target", target());
        report.setProperty("result", "pass");
        if (standalone) {
            try (var output = Files.newOutputStream(Path.of(REPORT_FILE))) {
                report.store(output, "Action Assist platform GameTest");
            }
        }
        ActionAssist.LOGGER.info("ACTIONASSIST_PLATFORM_GAMETEST_PASS {} {}", target(), report);
        finished = true;
        active = false;
        if (standalone) {
            minecraft.stop();
        }
    }

    private static void resetObservations() {
        observer = new MacroObserver();
        chestContents = Map.of();
    }

    private static void addEquivalents(Map<String, Integer> items, Map<String, Integer> equivalents, Map<String, Integer> products) {
        for (Map.Entry<String, Integer> entry : items.entrySet()) {
            Item base = null;
            for (Map.Entry<Item, Item> compacted : COMPACTED.entrySet()) {
                if (id(compacted.getKey()).equals(entry.getKey())) {
                    base = compacted.getValue();
                }
            }
            if (base != null) {
                products.merge(entry.getKey(), entry.getValue(), Integer::sum);
                equivalents.merge(id(base), 4 * entry.getValue(), Integer::sum);
            } else if (PEBBLES.stream().anyMatch(pebble -> id(pebble).equals(entry.getKey()))) {
                equivalents.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        }
    }

    /** Holds the server for longer than the macro waits for a container that does not open. */
    private static void stallServer(Minecraft minecraft) {
        minecraft.getSingleplayerServer().execute(() -> {
            try {
                Thread.sleep(SERVER_STALL_MILLIS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private static void submitPebbleSetup(Minecraft minecraft) {
        loadout = new FixtureInventory(true, PEBBLE_FREE_MAIN_SLOTS);
        submitSetup(minecraft, (server, player) -> {
            BlockPos base = player.blockPosition();
            origin = base;
            chest = base.offset(2, 0, 1);
            Level level = player.level();
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 5; z++) {
                    for (int y = -1; y <= 3; y++) {
                        level.setBlock(base.offset(x, y, z),
                                (y == -1 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
                    }
                }
            }
            level.setBlock(origin, Blocks.DIRT.defaultBlockState(), 3);
            level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
            run(server, "difficulty peaceful");
            run(server, "gamemode survival @a");
            loadout.prepare(player.getInventory());
            positionPlayer(server);
        });
    }

    private static void submitCropSetup(Minecraft minecraft) {
        loadout = new FixtureInventory(false, CROP_FREE_SLOTS);
        submitSetup(minecraft, (server, player) -> {
            Level level = player.level();
            if (level.getBlockEntity(chest) instanceof Container container) {
                container.clearContent();
            }
            level.setBlock(origin, Blocks.AIR.defaultBlockState(), 3);
            for (BlockPos crop : cropPositions()) {
                // Dry farmland without a crop turns back into dirt at its next random tick.
                level.setBlock(
                        crop.below(),
                        Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7),
                        3);
            }
            loadout.prepare(player.getInventory());
            positionPlayer(server);
        });
    }

    /** Plants once the client can see the prepared, lit farmland. */
    private static void submitCropPlanting(Minecraft minecraft) {
        submitSetup(minecraft, (server, player) -> {
            for (BlockPos crop : cropPositions()) {
                player.level().setBlock(crop, Blocks.WHEAT.defaultBlockState(), 3);
            }
        });
    }

    private static void positionPlayer(MinecraftServer server) {
        run(server, "tp @p " + (origin.getX() + 0.5) + " " + origin.getY() + " " + (origin.getZ() + 1.35) + " 180 45");
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static BlockPos[] cropPositions() {
        return new BlockPos[] {origin.west(), origin, origin.east()};
    }

    private static void submitSetup(Minecraft minecraft, ServerSetup setup) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        var playerId = minecraft.player.getUUID();
        setupComplete = false;
        server.execute(() -> {
            Player player = server.getPlayerList().getPlayer(playerId);
            setup.apply(server, player);
            setupComplete = true;
        });
    }

    /** Reads block entities and the authoritative inventory on the server thread. */
    private static void snapshotServer(Minecraft minecraft) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        var playerId = minecraft.player.getUUID();
        server.execute(() -> {
            Player player = server.getPlayerList().getPlayer(playerId);
            if (player == null) {
                return;
            }
            if (player.level().getBlockEntity(chest) instanceof Container container) {
                Map<String, Integer> contents = new TreeMap<>();
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    addStack(contents, container.getItem(slot));
                }
                chestContents = contents;
            }
            Map<String, Integer> inventory = new TreeMap<>();
            for (int slot = 0; slot < 36; slot++) {
                addStack(inventory, player.getInventory().getItem(slot));
            }
            serverInventory = inventory;
        });
    }

    private static void addStack(Map<String, Integer> contents, ItemStack stack) {
        if (!stack.isEmpty()) {
            contents.merge(id(stack.getItem()), stack.getCount(), Integer::sum);
        }
    }

    static void assertTargeted(Minecraft minecraft, BlockPos expected, String description) {
        boolean targeted = minecraft.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(expected);
        check(targeted, "Expected the crosshair on the " + description + " at " + expected + ", found "
                + (minecraft.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : minecraft.hitResult)
                + " while " + minecraft.level.getBlockState(expected) + " is there; player at " + minecraft.player.position());
    }

    private static void assertMacroStatus(Minecraft minecraft, String status, String macro) {
        assertActionBar(minecraft, Component.translatable(
                "message.actionassist." + status, Component.translatable("message.actionassist.macro." + macro)));
    }

    /** The selection message must reach the action bar and nothing else, such as the player's name. */
    private static void assertActionBar(Minecraft minecraft, Component expected) {
        check(minecraft.player.getCustomName() == null,
                "Expected the status message not to rename the player, found " + minecraft.player.getCustomName());
        Component shown = actionBarMessage(minecraft);
        check(shown != null && shown.getString().equals(expected.getString()),
                "Expected \"" + expected.getString() + "\" on the action bar, found "
                        + (shown == null ? "nothing" : "\"" + shown.getString() + "\""));
    }

    /** 1.21.1 to 26.1.2 keep the action-bar text on {@code Gui}; 26.2 moved it to {@code Gui.hud}. */
    private static Component actionBarMessage(Minecraft minecraft) {
        try {
            Object owner = minecraft.gui;
            Field text = declaredField(owner.getClass(), "overlayMessageString");
            if (text == null) {
                Field hud = declaredField(owner.getClass(), "hud");
                check(hud != null, "Expected the action-bar text on Gui or Gui.hud");
                owner = hud.get(owner);
                text = declaredField(owner.getClass(), "overlayMessageString");
                check(text != null, "Expected the action-bar text on Gui.hud");
            }
            return (Component) text.get(owner);
        } catch (IllegalAccessException exception) {
            throw new AssertionError("Could not read the action bar", exception);
        }
    }

    private static Field declaredField(Class<?> type, String name) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Keep looking in the superclass.
            }
        }
        return null;
    }

    static void click(Minecraft minecraft, String name) {
        KeyMapping.click(mapping(minecraft, name).getDefaultKey());
    }

    static KeyMapping mapping(Minecraft minecraft, String name) {
        for (KeyMapping mapping : minecraft.options.keyMappings) {
            if (mapping.getName().equals(name)) {
                return mapping;
            }
        }
        throw new AssertionError("Missing key mapping " + name);
    }

    private static String id(Item item) {
        return String.valueOf(BuiltInRegistries.ITEM.getKey(item));
    }

    private static String target() {
        return System.getProperty(TARGET_PROPERTY, "unknown");
    }

    private static void enter(Phase next, String message) {
        phase = next;
        phaseTicks = 0;
        ActionAssist.LOGGER.info("[Platform GameTest] {}", message);
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void fail(Minecraft minecraft, Throwable error) {
        failure = error;
        finished = true;
        active = false;
        KeyMapping.releaseAll();
        ActionAssist.LOGGER.error("ACTIONASSIST_PLATFORM_GAMETEST_FAIL {}", target(), error);
        if (standalone) {
            List<String> lines = new ArrayList<>();
            lines.add("target=" + target());
            lines.add("result=fail");
            try {
                Files.write(Path.of(REPORT_FILE), lines);
            } catch (IOException ignored) {
                // The log line above already records the failure.
            }
            System.exit(1);
        }
    }

    private enum Phase {
        BOOT,
        CONFIG_COMMANDS,
        SELECT_CONTAINER,
        START_PEBBLE,
        RUN_PEBBLE,
        VERIFY_PEBBLE,
        PLANT_CROPS,
        AIM_CROP,
        START_CROP,
        RUN_CROP,
        FINISH,
        PREPARE_SHUTDOWN,
        CHECK_OCCLUSION,
        KEY_SWITCH,
        CHECK_SHUTDOWN
    }

    @FunctionalInterface
    private interface ServerSetup {
        void apply(MinecraftServer server, Player player);
    }
}
