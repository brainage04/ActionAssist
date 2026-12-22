package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.ActionAssist;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;

/** Registered key category for Minecraft 1.21.10. */
final class KeyCategory {
    static final KeyMapping.Category ACTION_ASSIST = KeyMapping.Category.register(
            ResourceLocation.fromNamespaceAndPath(ActionAssist.MOD_ID, "keys"));

    private KeyCategory() {
    }
}
