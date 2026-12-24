package io.github.brainage04.actionassist.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The settings in effect and their JSON file. A file that failed to load is never overwritten. */
public final class SettingsFile {
    public static final String FILE_NAME = "actionassist.json";
    public static final String VEIN_MINE_KEY = "vein_mine_key";
    public static final String COMPACT_ITEMS = "compact_items";
    public static final String STATUS_MESSAGES = "status_messages";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private MacroSettings settings = MacroSettings.defaults();
    private boolean broken;
    private String launchFailure;

    /** Loads the file, or creates it with the defaults. On failure the defaults stay in effect. */
    public SettingsFile(Path configDirectory, Consumer<String> warningSink) {
        path = configDirectory.resolve(FILE_NAME);
        try {
            reload();
        } catch (IOException exception) {
            launchFailure = exception.getMessage();
            warningSink.accept("Could not load " + path + ": " + exception.getMessage() + "; using defaults");
        }
    }

    public Path path() {
        return path;
    }

    /** Why the file did not load at launch, or {@code null} when it did or has been reloaded since. */
    public String launchFailure() {
        return launchFailure;
    }

    public MacroSettings settings() {
        return settings;
    }

    /**
     * Applies {@code updated} for this session and saves it.
     *
     * @return {@code false} when the file failed to load and was therefore left untouched
     */
    public boolean update(MacroSettings updated) throws IOException {
        settings = updated;
        if (broken) {
            return false;
        }
        write();
        return true;
    }

    /**
     * Re-reads the file, keeping the settings in effect when that fails. A missing key gets its default
     * and an unknown key is ignored.
     *
     * @return {@code false} when the file was missing and was created with the defaults
     */
    public boolean reload() throws IOException {
        if (Files.notExists(path)) {
            broken = false;
            settings = MacroSettings.defaults();
            write();
            launchFailure = null;
            return false;
        }
        broken = true;
        try {
            settings = parse(JsonParser.parseString(Files.readString(path)));
        } catch (JsonParseException | IllegalArgumentException exception) {
            throw new IOException(exception.getMessage(), exception);
        }
        broken = false;
        launchFailure = null;
        return true;
    }

    private static MacroSettings parse(JsonElement root) {
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("the file must hold a JSON object");
        }
        JsonObject object = root.getAsJsonObject();
        MacroSettings defaults = MacroSettings.defaults();
        return new MacroSettings(
                object.has(VEIN_MINE_KEY) ? string(object.get(VEIN_MINE_KEY), VEIN_MINE_KEY) : defaults.veinMineKey(),
                object.has(COMPACT_ITEMS) ? items(object.get(COMPACT_ITEMS)) : defaults.compactItems(),
                object.has(STATUS_MESSAGES) ? bool(object.get(STATUS_MESSAGES)) : defaults.statusMessages());
    }

    private static String string(JsonElement element, String name) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(name + " must be a string");
        }
        return element.getAsString().strip();
    }

    private static List<String> items(JsonElement element) {
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException(COMPACT_ITEMS + " must be an array of item ids");
        }
        List<String> items = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            items.add(string(entry, COMPACT_ITEMS + " entry"));
        }
        return items;
    }

    private static boolean bool(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(STATUS_MESSAGES + " must be true or false");
        }
        return element.getAsBoolean();
    }

    /** Writes through a temporary file, so a crash never leaves half a config. */
    private void write() throws IOException {
        JsonArray items = new JsonArray();
        settings.compactItems().forEach(items::add);
        JsonObject object = new JsonObject();
        object.addProperty(VEIN_MINE_KEY, settings.veinMineKey());
        object.add(COMPACT_ITEMS, items);
        object.addProperty(STATUS_MESSAGES, settings.statusMessages());

        Files.createDirectories(path.getParent());
        Path temporary = path.resolveSibling(FILE_NAME + ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(object) + "\n");
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
