package io.github.brainage04.actionassist.fabric;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** Fabric API key registration for Minecraft 26.x. */
final class KeyRegistration {
    private KeyRegistration() {
    }

    static void register(KeyMapping mapping) {
        KeyMappingHelper.registerKeyMapping(mapping);
    }
}
