package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.core.MacroEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.ClickType;

/** Inventory clicks for Minecraft 1.21.x. */
final class ContainerClick {
    private ContainerClick() {
    }

    static void send(Minecraft minecraft, int containerId, int slot, int button, MacroEngine.ClickKind kind) {
        ClickType input = switch (kind) {
            case PICKUP -> ClickType.PICKUP;
            case QUICK_MOVE -> ClickType.QUICK_MOVE;
            case QUICK_CRAFT -> ClickType.QUICK_CRAFT;
        };
        minecraft.gameMode.handleInventoryMouseClick(containerId, slot, button, input, minecraft.player);
    }
}
