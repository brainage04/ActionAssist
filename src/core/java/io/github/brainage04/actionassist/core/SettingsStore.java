package io.github.brainage04.actionassist.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** The settings in effect and their file. A file that failed to parse is never overwritten. */
public final class SettingsStore {
    /** How {@link #update} saved: {@code LOCKED} means a file that failed to load was left untouched. */
    public enum Status {
        SAVED,
        LOCKED,
        FAILED
    }

    public record SaveResult(Status status, String error) {
        static final SaveResult SAVED = new SaveResult(Status.SAVED, null);
        static final SaveResult LOCKED = new SaveResult(Status.LOCKED, null);
    }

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

    /** Applies {@code updated} for this session and saves it unless the file is locked. */
    public SaveResult update(MacroSettings updated) {
        settings = updated;
        if (!fileIntact) {
            return SaveResult.LOCKED;
        }
        try {
            SettingsFile.write(path, updated);
            return SaveResult.SAVED;
        } catch (IOException exception) {
            return new SaveResult(Status.FAILED, exception.getMessage());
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
