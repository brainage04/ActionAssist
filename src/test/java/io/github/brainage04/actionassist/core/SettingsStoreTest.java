package io.github.brainage04.actionassist.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsStoreTest {
    private static final MacroSettings CUSTOM = new MacroSettings("key.veinminer", List.of("minecraft:clay_ball"), false);

    @Test
    void updateAppliesAndSaves(@TempDir Path configDirectory) throws IOException {
        SettingsStore store = SettingsStore.open(configDirectory, warning -> {});

        assertEquals(SettingsStore.Status.SAVED, store.update(CUSTOM).status());

        assertEquals(CUSTOM, store.settings());
        assertEquals(CUSTOM, SettingsFile.read(store.path()));
    }

    @Test
    void updateNeverOverwritesABrokenFile(@TempDir Path configDirectory) throws IOException {
        Files.writeString(SettingsFile.path(configDirectory), "{broken");
        SettingsStore store = SettingsStore.open(configDirectory, warning -> {});

        assertEquals(SettingsStore.Status.LOCKED, store.update(CUSTOM).status());

        assertEquals(CUSTOM, store.settings());
        assertEquals("{broken", Files.readString(store.path()));
    }

    @Test
    void reloadOfAStillBrokenFileKeepsTheSettingsAndTheLock(@TempDir Path configDirectory) throws IOException {
        SettingsStore store = SettingsStore.open(configDirectory, warning -> {});
        store.update(CUSTOM);
        Files.writeString(store.path(), "{broken");

        assertThrows(IOException.class, store::reload);

        assertEquals(CUSTOM, store.settings());
        assertEquals(SettingsStore.Status.LOCKED, store.update(MacroSettings.defaults()).status());
        assertEquals("{broken", Files.readString(store.path()));
    }

    @Test
    void reloadOfAFixedFileAppliesItAndUnlocksSaving(@TempDir Path configDirectory) throws IOException {
        Files.writeString(SettingsFile.path(configDirectory), "{broken");
        SettingsStore store = SettingsStore.open(configDirectory, warning -> {});
        Files.writeString(store.path(), "{\"status_messages\": false}");

        assertEquals(SettingsStore.Reload.READ, store.reload());

        assertEquals(false, store.settings().statusMessages());
        assertEquals(SettingsStore.Status.SAVED, store.update(CUSTOM).status());
        assertEquals(CUSTOM, SettingsFile.read(store.path()));
    }

    @Test
    void reloadAfterTheFileIsDeletedRecreatesItWithDefaultsAndUnlocksSaving(@TempDir Path configDirectory)
            throws IOException {
        Files.writeString(SettingsFile.path(configDirectory), "{broken");
        SettingsStore store = SettingsStore.open(configDirectory, warning -> {});
        Files.delete(store.path());

        assertEquals(SettingsStore.Reload.RECREATED_WITH_DEFAULTS, store.reload());

        assertEquals(MacroSettings.defaults(), store.settings());
        assertEquals(MacroSettings.defaults(), SettingsFile.read(store.path()));
        assertEquals(SettingsStore.Status.SAVED, store.update(CUSTOM).status());
    }
}
