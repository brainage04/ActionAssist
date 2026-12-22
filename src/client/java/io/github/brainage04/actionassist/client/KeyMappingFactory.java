package io.github.brainage04.actionassist.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

public final class KeyMappingFactory {
    private KeyMappingFactory() {
    }

    public static ActionAssistKeys create() {
        return new ActionAssistKeys(
                create("key.actionassist.pebble_macro", InputConstants.getKey("key.mouse.5")),
                create("key.actionassist.crop_macro", InputConstants.getKey("key.mouse.4")),
                create("key.actionassist.select_container", InputConstants.getKey("key.keyboard.f6"))
        );
    }

    private static KeyMapping create(final String translationKey, final InputConstants.Key defaultKey) {
        return new KeyMapping(
                translationKey, defaultKey.getType(), defaultKey.getValue(), KeyCategory.ACTION_ASSIST);
    }
}
