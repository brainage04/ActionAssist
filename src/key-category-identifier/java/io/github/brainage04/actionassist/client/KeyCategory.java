package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.ActionAssist;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Registered key category for Minecraft 1.21.11 and newer. */
final class KeyCategory {
    static final KeyMapping.Category ACTION_ASSIST = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(ActionAssist.MOD_ID, "keys"));

    private KeyCategory() {
    }
}
