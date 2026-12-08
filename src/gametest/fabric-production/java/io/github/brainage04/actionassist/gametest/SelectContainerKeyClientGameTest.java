package io.github.brainage04.actionassist.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.actionassist.client.ClientRuntime;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Presses the default select-container key (F6) through the real keyboard handler, alone and with
 * vanilla's debug modifier (F3) held, and records which of the two actions fires. It can only fail
 * if Action Assist stops reading its press from a key mapping, because vanilla keeps F3+F6 away
 * from every key mapping. It does nothing in a recording run, which films the other scenario.
 */
@SuppressWarnings("UnstableApiUsage")
public final class SelectContainerKeyClientGameTest {
    private static final String RECORDING_START_ENV = "CLIENT_GAMETEST_RECORDING_START_SIGNAL";
    private static final BlockPos CHEST = new BlockPos(0, -60, 3);
    private static final int READY_TIMEOUT_TICKS = 200;
    private static final int KEY_SETTLE_TICKS = 3;

    private SelectContainerKeyClientGameTest() {
    }

    /** Run from {@link ActionAssistProductionClientGameTest}, after the platform scenario. */
    public static void run(ClientGameTestContext context) {
        String recording = System.getenv(RECORDING_START_ENV);
        if (recording != null && !recording.isBlank()) {
            return;
        }
        try (TestSingleplayerContext singleplayer = context.worldBuilder().setUseConsistentSettings(true).create()) {
            singleplayer.getServer().runCommand("tp @p 0.5 -60 0.5");
            singleplayer.getServer().runCommand("setblock 0 -60 3 minecraft:chest");
            context.waitFor(
                    client -> client.player != null
                            && client.player.blockPosition().equals(new BlockPos(0, -60, 0))
                            && client.level.getBlockEntity(CHEST) != null,
                    READY_TIMEOUT_TICKS);
            context.getInput().lookAt(CHEST);
            context.waitFor(
                    client -> client.hitResult instanceof BlockHitResult hit
                            && hit.getType() == HitResult.Type.BLOCK
                            && hit.getBlockPos().equals(CHEST),
                    READY_TIMEOUT_TICKS);

            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitFor(client -> CHEST.equals(ClientRuntime.depositContainer()), READY_TIMEOUT_TICKS);
            check(!debugOptionsOpen(context), "F6 alone must not open vanilla's debug options");
            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitFor(client -> ClientRuntime.depositContainer() == null, READY_TIMEOUT_TICKS);

            boolean vanillaFired;
            boolean actionAssistFired;
            context.getInput().holdKey(InputConstants.KEY_F3);
            try {
                context.waitTicks(KEY_SETTLE_TICKS);
                context.getInput().pressKey(InputConstants.KEY_F6);
                context.waitTicks(KEY_SETTLE_TICKS);
                vanillaFired = debugOptionsOpen(context);
                actionAssistFired = selected(context) != null;
            } finally {
                context.getInput().releaseKey(InputConstants.KEY_F3);
            }
            context.waitTicks(KEY_SETTLE_TICKS);
            System.out.println("ACTIONASSIST_F6_RESULT f6Alone=selects-chest f3F6.vanillaDebugOptions="
                    + vanillaFired + " f3F6.actionAssistSelect=" + actionAssistFired);
            check(vanillaFired, "F3+F6 should open vanilla's debug options");
            check(!actionAssistFired, "F3+F6 must not also select the chest");
            context.runOnClient(client -> client.gui.setScreen(null));
            context.waitTicks(KEY_SETTLE_TICKS);

            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitFor(client -> CHEST.equals(ClientRuntime.depositContainer()), READY_TIMEOUT_TICKS);
            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitFor(client -> ClientRuntime.depositContainer() == null, READY_TIMEOUT_TICKS);
        }
    }

    private static BlockPos selected(ClientGameTestContext context) {
        return context.computeOnClient(client -> ClientRuntime.depositContainer());
    }

    private static boolean debugOptionsOpen(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen() instanceof DebugOptionsScreen);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
