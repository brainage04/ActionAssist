package io.github.brainage04.actionassist.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SettingsFileTest {
    @Test
    void firstLaunchWritesLoadableDefaults(@TempDir Path temporaryDirectory) throws IOException {
        Path configDirectory = temporaryDirectory.resolve("nested/config");
        List<String> warnings = new ArrayList<>();

        SettingsFile.Loaded loaded = SettingsFile.load(configDirectory, warnings::add);

        assertEquals(MacroSettings.defaults(), loaded.settings());
        assertTrue(loaded.fileIntact());
        JsonObject written =
                JsonParser.parseString(Files.readString(configDirectory.resolve(SettingsFile.FILE_NAME)))
                        .getAsJsonObject();
        assertEquals("key.ftbultimine", written.get("vein_mine_key").getAsString());
        assertEquals(
                MacroSettings.DEFAULT_COMPACT_ITEMS.size(), written.getAsJsonArray("compact_items").size());
        assertEquals("exdeorum:stone_pebble", written.getAsJsonArray("compact_items").get(0).getAsString());
        assertTrue(written.get("status_messages").getAsBoolean());
        assertEquals(MacroSettings.defaults(), SettingsFile.load(configDirectory, warnings::add).settings());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void writtenSettingsRoundTrip(@TempDir Path configDirectory) throws IOException {
        MacroSettings custom = new MacroSettings("key.veinminer", List.of("minecraft:clay_ball"), false);
        Path path = SettingsFile.path(configDirectory);

        SettingsFile.write(path, custom);

        assertEquals(custom, SettingsFile.read(path));
        assertFalse(Files.exists(path.resolveSibling(path.getFileName() + ".tmp")));
    }

    @Test
    void validJsonIsTrimmedAndBlankListEntriesSkipped(@TempDir Path configDirectory) throws IOException {
        Files.writeString(
                SettingsFile.path(configDirectory),
                """
                {"vein_mine_key": " key.veinminer ",
                 "compact_items": [" minecraft:clay_ball ", "", "minecraft:snowball"],
                 "status_messages": false}
                """);
        List<String> warnings = new ArrayList<>();

        MacroSettings settings = SettingsFile.load(configDirectory, warnings::add).settings();

        assertEquals("key.veinminer", settings.veinMineKey());
        assertEquals(List.of("minecraft:clay_ball", "minecraft:snowball"), settings.compactItems());
        assertFalse(settings.statusMessages());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void emptyCompactItemsDisablesCompaction(@TempDir Path configDirectory) throws IOException {
        Files.writeString(SettingsFile.path(configDirectory), "{\"compact_items\": []}");

        MacroSettings settings = SettingsFile.load(configDirectory, warning -> {}).settings();

        assertEquals(List.of(), settings.compactItems());
    }

    @Test
    void unknownKeysAreIgnoredAndMissingOnesDefault(@TempDir Path configDirectory) throws IOException {
        Files.writeString(
                SettingsFile.path(configDirectory),
                "{\"action\": \"attack\", \"actions_per_second\": 5, \"status_messages\": false}");
        List<String> warnings = new ArrayList<>();

        MacroSettings settings = SettingsFile.load(configDirectory, warnings::add).settings();

        assertEquals(MacroSettings.DEFAULT_VEIN_MINE_KEY, settings.veinMineKey());
        assertEquals(MacroSettings.DEFAULT_COMPACT_ITEMS, settings.compactItems());
        assertFalse(settings.statusMessages());
        assertTrue(warnings.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"vein_mine_key\": \"\"",
                "\"vein_mine_key\": 7",
                "\"compact_items\": [\"pebble\"]",
                "\"compact_items\": [\"minecraft:\"]",
                "\"compact_items\": [\":pebble\"]",
                "\"compact_items\": [\"a:b:c\"]",
                "\"compact_items\": \"minecraft:clay_ball\"",
                "\"compact_items\": [3]",
                "\"status_messages\": \"true\"",
                "\"status_messages\": null"
            })
    void anyInvalidSettingFallsBackToAllDefaultsAndKeepsTheFile(String invalidSetting, @TempDir Path configDirectory)
            throws IOException {
        String content = "{\"status_messages\": false, " + invalidSetting + "}";
        Files.writeString(SettingsFile.path(configDirectory), content);
        List<String> warnings = new ArrayList<>();

        SettingsFile.Loaded loaded = SettingsFile.load(configDirectory, warnings::add);

        assertEquals(MacroSettings.defaults(), loaded.settings());
        assertFalse(loaded.fileIntact());
        assertEquals(content, Files.readString(SettingsFile.path(configDirectory)));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().startsWith("Could not load "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not json", "[]", "{\"status_messages\": true"})
    void malformedFileIsRejectedWithoutBeingOverwritten(String content, @TempDir Path configDirectory)
            throws IOException {
        Files.writeString(SettingsFile.path(configDirectory), content);
        List<String> warnings = new ArrayList<>();

        SettingsFile.Loaded loaded = SettingsFile.load(configDirectory, warnings::add);

        assertEquals(MacroSettings.defaults(), loaded.settings());
        assertFalse(loaded.fileIntact());
        assertEquals(content, Files.readString(SettingsFile.path(configDirectory)));
        assertEquals(1, warnings.size());
    }

    @Test
    void readRejectsAMissingFile(@TempDir Path configDirectory) {
        assertThrows(IOException.class, () -> SettingsFile.read(SettingsFile.path(configDirectory)));
    }

    @Test
    void unwritableConfigPathWarnsAndUsesDefaults(@TempDir Path temporaryDirectory) throws IOException {
        Path configDirectory = temporaryDirectory.resolve("not-a-directory");
        Files.writeString(configDirectory, "occupied");
        List<String> warnings = new ArrayList<>();

        assertEquals(MacroSettings.defaults(), SettingsFile.load(configDirectory, warnings::add).settings());
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains(SettingsFile.path(configDirectory).toString()));
    }
}
