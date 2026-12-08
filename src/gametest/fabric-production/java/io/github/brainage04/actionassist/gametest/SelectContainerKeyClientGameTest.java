package io.github.brainage04.actionassist.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.actionassist.client.ClientRuntime;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.debug.DebugOptionsScreen;
import net.minecraft.core.BlockPos;

/**
 * Presses the default select-container key (F6) through the real keyboard handler, alone and with
 * vanilla's debug modifier (F3) held, and records which of the two actions fires.
 */
@SuppressWarnings("UnstableApiUsage")
public final class SelectContainerKeyClientGameTest implements FabricClientGameTest {
    private static final BlockPos CHEST = new BlockPos(0, -60, 3);
    private static final int KEY_SETTLE_TICKS = 3;

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext singleplayer = context.worldBuilder().setUseConsistentSettings(true).create()) {
            singleplayer.getServer().runCommand("tp @p 0.5 -60 0.5");
            singleplayer.getServer().runCommand("setblock 0 -60 3 minecraft:chest");
            context.waitTicks(20);
            context.getInput().lookAt(CHEST);
            context.waitTicks(KEY_SETTLE_TICKS);

            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitTicks(KEY_SETTLE_TICKS);
            check(CHEST.equals(ClientRuntime.depositContainer()), "F6 alone should select the chest, selected "
                    + ClientRuntime.depositContainer());
            check(!debugOptionsOpen(context), "F6 alone must not open vanilla's debug options");
            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitTicks(KEY_SETTLE_TICKS);
            check(ClientRuntime.depositContainer() == null, "F6 alone a second time should clear the selection");

            context.getInput().holdKey(InputConstants.KEY_F3);
            context.waitTicks(KEY_SETTLE_TICKS);
            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitTicks(KEY_SETTLE_TICKS);
            boolean vanillaFired = debugOptionsOpen(context);
            boolean actionAssistFired = ClientRuntime.depositContainer() != null;
            context.getInput().releaseKey(InputConstants.KEY_F3);
            context.waitTicks(KEY_SETTLE_TICKS);
            System.out.println("ACTIONASSIST_F6_RESULT f6Alone=selects-chest f3F6.vanillaDebugOptions="
                    + vanillaFired + " f3F6.actionAssistSelect=" + actionAssistFired);
            check(vanillaFired, "F3+F6 should open vanilla's debug options");
            check(!actionAssistFired, "F3+F6 must not also select the chest");
            context.runOnClient(client -> client.gui.setScreen(null));
            context.waitTicks(KEY_SETTLE_TICKS);

            context.getInput().pressKey(InputConstants.KEY_F6);
            context.waitTicks(KEY_SETTLE_TICKS);
            check(CHEST.equals(ClientRuntime.depositContainer()),
                    "F6 alone should still select the chest after a F3+F6 press");
        }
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
