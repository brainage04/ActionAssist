package io.github.brainage04.actionassist.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;

/** The mod's key mappings, which each loader registers. */
public final class ActionAssistKeys {
    static final KeyMapping PEBBLE_MACRO = create("pebble_macro", "key.mouse.5");
    static final KeyMapping CROP_MACRO = create("crop_macro", "key.mouse.4");
    static final KeyMapping SELECT_CONTAINER = create("select_container", "key.keyboard.f6");
    public static final List<KeyMapping> ALL = List.of(PEBBLE_MACRO, CROP_MACRO, SELECT_CONTAINER);

    private ActionAssistKeys() {
    }

    private static KeyMapping create(String name, String defaultKey) {
        InputConstants.Key key = InputConstants.getKey(defaultKey);
        return new KeyMapping("key.actionassist." + name, key.getType(), key.getValue(), KeyCategory.ACTION_ASSIST);
    }
}
