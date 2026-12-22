package io.github.brainage04.actionassist.core;

import java.util.List;
import java.util.regex.Pattern;

public record MacroSettings(String veinMineKey, List<String> compactItems, boolean statusMessages) {
    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    /** FTB Ultimine's key mapping name. */
    public static final String DEFAULT_VEIN_MINE_KEY = "key.ftbultimine";

    /** Ex Deorum pebbles; each has a 2x2 recipe producing its stone block. */
    public static final List<String> DEFAULT_COMPACT_ITEMS = List.of(
            "exdeorum:stone_pebble",
            "exdeorum:andesite_pebble",
            "exdeorum:basalt_pebble",
            "exdeorum:blackstone_pebble",
            "exdeorum:calcite_pebble",
            "exdeorum:deepslate_pebble",
            "exdeorum:diorite_pebble",
            "exdeorum:granite_pebble",
            "exdeorum:tuff_pebble");

    public MacroSettings {
        if (veinMineKey.isBlank()) {
            throw new IllegalArgumentException("vein_mine_key must not be blank");
        }
        compactItems = List.copyOf(compactItems);
        for (String item : compactItems) {
            if (!isItemId(item)) {
                throw new IllegalArgumentException("compact_items entry '" + item + "' is not a namespaced item id");
            }
        }
    }

    public static boolean isItemId(String text) {
        return ITEM_ID.matcher(text).matches();
    }

    public MacroSettings withVeinMineKey(String key) {
        return new MacroSettings(key, compactItems, statusMessages);
    }

    public MacroSettings withCompactItems(List<String> items) {
        return new MacroSettings(veinMineKey, items, statusMessages);
    }

    public MacroSettings withStatusMessages(boolean enabled) {
        return new MacroSettings(veinMineKey, compactItems, enabled);
    }

    public static MacroSettings defaults() {
        return new MacroSettings(DEFAULT_VEIN_MINE_KEY, DEFAULT_COMPACT_ITEMS, true);
    }
}
