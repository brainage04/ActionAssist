package io.github.brainage04.actionassist.fabric;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

/** Fabric API key registration for Minecraft 1.21.x. */
final class KeyRegistration {
    private KeyRegistration() {
    }

    static void register(KeyMapping mapping) {
        KeyBindingHelper.registerKeyBinding(mapping);
    }
}
