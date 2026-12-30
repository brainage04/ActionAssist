package io.github.brainage04.actionassist.gametest;

import io.github.brainage04.actionassist.client.ScreenAccess;
import io.github.brainage04.actionassist.core.MacroEngine;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Counts what one macro run does to the player's inputs, one client tick at a time. */
final class MacroObserver {
    int deposits;
    int longestHandBlockedTicks;
    /** Ticks outside deposits and screens, on which the macro clicks. */
    int clickingTicks;
    int sneakTicks;
    int sneakPresses;
    int veinTicks;
    private boolean wasDepositing;
    private float originalYaw;
    private float originalPitch;
    private boolean sawChest;
    private boolean sawMenu;
    private boolean sneakWasDown;
    private int handBlockedTicks;

    /**
     * Follows the macro's deposits on every running tick, including the pause window. Closing the
     * deposit chest resets every key mapping to its physical state, and the macro re-applies its held
     * keys only on its next tick, so the tick a deposit ends on is part of the deposit. A deposit that
     * starts while inputs are not observed must still be seen, or the tick it ends on would be counted.
     *
     * @return whether this tick belongs to a deposit
     */
    boolean trackDeposits(Minecraft minecraft, MacroEngine engine, BlockPos chest) {
        boolean depositing = engine.isDepositing();
        boolean depositJustEnded = wasDepositing && !depositing;
        if (depositing && !wasDepositing) {
            deposits++;
            originalYaw = minecraft.player.getYRot();
            originalPitch = minecraft.player.getXRot();
            sawChest = false;
            sawMenu = false;
        }
        if (depositing) {
            if (ScreenAccess.currentScreen(minecraft) instanceof ContainerScreen) {
                PlatformScenario.check(sawChest, "Chest opened without first looking at it");
                sawMenu = true;
            } else if (minecraft.hitResult instanceof BlockHitResult hit
                    && hit.getType() == HitResult.Type.BLOCK && chest.equals(hit.getBlockPos())) {
                sawChest = true;
            }
        } else if (depositJustEnded) {
            PlatformScenario.check(sawMenu, "Deposit ended without a visible chest screen");
            PlatformScenario.check(minecraft.player.getYRot() == originalYaw && minecraft.player.getXRot() == originalPitch,
                    "Deposit did not restore the original view");
        }
        wasDepositing = depositing;
        return depositing || depositJustEnded;
    }

    void observeInputs(Minecraft minecraft, KeyMapping veinKey, boolean depositTick) {
        if (depositTick || ScreenAccess.currentScreen(minecraft) != null) {
            sneakWasDown = false;
            return;
        }
        boolean sneak = minecraft.options.keyShift.isDown();
        clickingTicks++;
        if (sneak) {
            sneakTicks++;
            if (!sneakWasDown) {
                sneakPresses++;
            }
        }
        sneakWasDown = sneak;
        if (veinKey.isDown()) {
            veinTicks++;
        }
    }

    void observeHand(Minecraft minecraft, MacroEngine engine) {
        boolean blocked = !engine.isDepositing() && !minecraft.player.getMainHandItem().isEmpty();
        handBlockedTicks = blocked ? handBlockedTicks + 1 : 0;
        longestHandBlockedTicks = Math.max(longestHandBlockedTicks, handBlockedTicks);
    }

    /** Call when input observation pauses, so the next observed sneak counts as a new press. */
    void pause() {
        sneakWasDown = false;
    }
}
