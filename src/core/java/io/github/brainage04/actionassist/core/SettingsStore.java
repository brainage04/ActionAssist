package io.github.brainage04.actionassist.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** The settings in effect and their file. A file that failed to parse is never overwritten. */
public final class SettingsStore {
    public static final String LOCKED_MESSAGE =
            "the file failed to load and was left untouched, fix it and run /actionassist config reload";

    /** What {@link #reload()} did with the file. */
    public enum Reload {
        READ,
        RECREATED_WITH_DEFAULTS
    }

    private final Path path;
    private MacroSettings settings;
    private boolean fileIntact;

    private SettingsStore(Path path, SettingsFile.Loaded loaded) {
        this.path = path;
        this.settings = loaded.settings();
        this.fileIntact = loaded.fileIntact();
    }

    public static SettingsStore open(Path configDirectory, Consumer<String> warningSink) {
        return new SettingsStore(SettingsFile.path(configDirectory), SettingsFile.load(configDirectory, warningSink));
    }

    public Path path() {
        return path;
    }

    public MacroSettings settings() {
        return settings;
    }

    /** Applies {@code updated} and saves it. Returns why the save failed, or {@code null}. */
    public String update(MacroSettings updated) {
        settings = updated;
        if (!fileIntact) {
            return LOCKED_MESSAGE;
        }
        try {
            SettingsFile.write(path, updated);
            return null;
        } catch (IOException exception) {
            return exception.getMessage();
        }
    }

    /**
     * Re-reads the file. A missing file is recreated with defaults. On failure the settings stay and the
     * file stays locked against saves.
     */
    public Reload reload() throws IOException {
        if (Files.notExists(path)) {
            MacroSettings defaults = MacroSettings.defaults();
            SettingsFile.write(path, defaults);
            settings = defaults;
            fileIntact = true;
            return Reload.RECREATED_WITH_DEFAULTS;
        }
        try {
            settings = SettingsFile.read(path);
        } catch (IOException exception) {
            fileIntact = false;
            throw exception;
        }
        fileIntact = true;
        return Reload.READ;
    }
}
