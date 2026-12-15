package io.github.brainage04.actionassist.gametest;

import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/**
 * Runs the cross-target {@link PlatformScenario} under Fabric's client GameTest harness, so the same
 * scenario also covers the packaged jar in Loom's production client.
 */
@SuppressWarnings("UnstableApiUsage")
public final class ActionAssistProductionClientGameTest implements FabricClientGameTest {
    private static final int SCENARIO_TIMEOUT_TICKS = SharedConstants.TICKS_PER_MINUTE * 8;
    private static final int WORLD_WARMUP_TICKS = SharedConstants.TICKS_PER_SECOND * 2;

    @Override
    public void runTest(final ClientGameTestContext context) {
        ClientGameTestRecorder.startRecording(context);
        try (final TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            context.waitTicks(WORLD_WARMUP_TICKS);
            ClientGameTestRecorder.showStep(context, "pebbles", "Pebble macro", "Compact and deposit pebbles");
            context.runOnClient(client -> PlatformScenario.startEmbedded(
                    SharedConstants.getCurrentVersion().name() + "-fabric-client-gametest"));
            final int elapsed = context.waitFor(
                    client -> PlatformScenario.finished() || PlatformScenario.cropsStarted(),
                    SCENARIO_TIMEOUT_TICKS);
            if (!PlatformScenario.finished()) {
                ClientGameTestRecorder.showStep(context, "crops", "Crop macro", "Harvest and replant wheat");
                final int untilPause = context.waitFor(
                        client -> PlatformScenario.finished() || client.gui.screen() instanceof InventoryScreen,
                        SCENARIO_TIMEOUT_TICKS - elapsed);
                if (!PlatformScenario.finished()) {
                    final int remaining = SCENARIO_TIMEOUT_TICKS - elapsed - untilPause;
                    if (remaining <= PlatformScenario.INVENTORY_PAUSE_TICKS) {
                        throw new AssertionError("Scenario timed out during the inventory pause");
                    }
                    ClientGameTestStages.hold(context, PlatformScenario.INVENTORY_PAUSE_TICKS);
                    context.waitFor(client -> PlatformScenario.finished(),
                            remaining - PlatformScenario.INVENTORY_PAUSE_TICKS);
                }
            }
            if (PlatformScenario.failure() != null) {
                throw new AssertionError("Platform scenario failed", PlatformScenario.failure());
            }
        } finally {
            ClientGameTestRecorder.stopRecording(context);
        }
    }
}
