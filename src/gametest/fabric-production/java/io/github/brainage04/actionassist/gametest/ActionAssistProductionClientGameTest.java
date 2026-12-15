package io.github.brainage04.actionassist.gametest;

import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.SharedConstants;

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
            ClientGameTestRecorder.showStep(context, "macros", "Action Assist", "Pebbles and crops");
            context.runOnClient(client -> PlatformScenario.startEmbedded(
                    SharedConstants.getCurrentVersion().name() + "-fabric-client-gametest"));
            context.waitFor(client -> PlatformScenario.finished(), SCENARIO_TIMEOUT_TICKS);
            if (PlatformScenario.failure() != null) {
                throw new AssertionError("Platform scenario failed", PlatformScenario.failure());
            }
        } finally {
            ClientGameTestRecorder.stopRecording(context);
        }
    }
}
