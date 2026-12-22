package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.core.MacroEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ContainerInput;

/** Inventory clicks for Minecraft 26.x. */
final class ContainerClick {
    private ContainerClick() {
    }

    static void send(Minecraft minecraft, int containerId, int slot, int button, MacroEngine.ClickKind kind) {
        ContainerInput input = switch (kind) {
            case PICKUP -> ContainerInput.PICKUP;
            case QUICK_MOVE -> ContainerInput.QUICK_MOVE;
            case QUICK_CRAFT -> ContainerInput.QUICK_CRAFT;
        };
        minecraft.gameMode.handleContainerInput(containerId, slot, button, input, minecraft.player);
    }
}
