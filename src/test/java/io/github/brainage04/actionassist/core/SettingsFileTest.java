package io.github.brainage04.actionassist.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    private static final MacroSettings CUSTOM =
            new MacroSettings("key.veinminer", List.of("minecraft:clay_ball", "minecraft:snowball"), false);

    @TempDir
    private Path directory;

    private final List<String> warnings = new ArrayList<>();

    @Test
    void firstLaunchWritesDefaultsAndLaterLaunchesReadWhatWasSaved() throws IOException {
        Path configDirectory = directory.resolve("nested/config");

        SettingsFile first = new SettingsFile(configDirectory, warnings::add);
        assertEquals(MacroSettings.defaults(), first.settings());
        assertEquals(MacroSettings.defaults(), new SettingsFile(configDirectory, warnings::add).settings());

        assertTrue(first.update(CUSTOM));
        assertEquals(CUSTOM, new SettingsFile(configDirectory, warnings::add).settings());
        assertTrue(warnings.isEmpty());
    }

    @Test
    void valuesAreTrimmedUnknownKeysIgnoredAndMissingKeysDefault() throws IOException {
        write("""
                {"vein_mine_key": " key.veinminer ",
                 "compact_items": [" minecraft:clay_ball ", "minecraft:snowball"],
                 "status_messages": false, "action": "attack"}
                """);
        assertEquals(CUSTOM, open().settings());

        write("{\"compact_items\": []}");
        assertEquals(MacroSettings.defaults().withCompactItems(List.of()), open().settings());
        assertTrue(warnings.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "not json",
                "[]",
                "{\"status_messages\": true",
                "{\"vein_mine_key\": \"\"}",
                "{\"vein_mine_key\": 7}",
                "{\"compact_items\": [\"pebble\"]}",
                "{\"compact_items\": [\"minecraft:\"]}",
                "{\"compact_items\": [\":pebble\"]}",
                "{\"compact_items\": [\"a:b:c\"]}",
                "{\"compact_items\": [\"\"]}",
                "{\"compact_items\": \"minecraft:clay_ball\"}",
                "{\"compact_items\": [3]}",
                "{\"status_messages\": \"true\"}",
                "{\"status_messages\": null}"
            })
    void aBrokenFileLeavesTheSettingsAloneAndIsNeverOverwritten(String content) throws IOException {
        write(content);

        SettingsFile atLaunch = open();
        assertEquals(MacroSettings.defaults(), atLaunch.settings());
        assertEquals(1, warnings.size());
        assertFalse(atLaunch.update(CUSTOM));
        assertEquals(CUSTOM, atLaunch.settings());
        assertThrows(IOException.class, atLaunch::reload);
        assertEquals(CUSTOM, atLaunch.settings());
        assertEquals(content, Files.readString(atLaunch.path()));

        write("{\"status_messages\": false}");
        assertTrue(atLaunch.reload());
        assertTrue(atLaunch.update(CUSTOM));
        assertEquals(CUSTOM, open().settings());
    }

    @Test
    void reloadRecreatesAMissingFileWithDefaults() throws IOException {
        SettingsFile file = open();
        file.update(CUSTOM);
        Files.delete(file.path());

        assertFalse(file.reload());

        assertEquals(MacroSettings.defaults(), file.settings());
        assertEquals(MacroSettings.defaults(), open().settings());
    }

    @Test
    void failedReloadOfAMissingFileKeepsTheCurrentSettings() throws IOException {
        SettingsFile file = open();
        assertTrue(file.update(CUSTOM));
        Files.delete(file.path());
        Files.createDirectory(directory.resolve(SettingsFile.FILE_NAME + ".tmp"));

        assertThrows(IOException.class, file::reload);

        assertEquals(CUSTOM, file.settings());
    }

    @Test
    void unwritableConfigPathWarnsAndUsesDefaults() throws IOException {
        Path configDirectory = directory.resolve("not-a-directory");
        Files.writeString(configDirectory, "occupied");

        assertEquals(MacroSettings.defaults(), new SettingsFile(configDirectory, warnings::add).settings());
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains(configDirectory.resolve(SettingsFile.FILE_NAME).toString()));
    }

    private SettingsFile open() {
        return new SettingsFile(directory, warnings::add);
    }

    private void write(String content) throws IOException {
        Files.writeString(directory.resolve(SettingsFile.FILE_NAME), content);
    }
}
