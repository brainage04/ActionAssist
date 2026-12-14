package io.github.brainage04.actionassist.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class SettingsFile {
    public static final String FILE_NAME = "actionassist.json";
    public static final String VEIN_MINE_KEY = "vein_mine_key";
    public static final String COMPACT_ITEMS = "compact_items";
    public static final String STATUS_MESSAGES = "status_messages";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private SettingsFile() {}

    /** The settings in effect after startup, and whether the file on disk may be overwritten. */
    public record Loaded(MacroSettings settings, boolean fileIntact) {}

    public static Path path(Path configDirectory) {
        return configDirectory.resolve(FILE_NAME);
    }

    public static Loaded load(Path configDirectory, Consumer<String> warningSink) {
        Path path = path(configDirectory);
        MacroSettings defaults = MacroSettings.defaults();

        if (Files.notExists(path)) {
            try {
                write(path, defaults);
            } catch (IOException exception) {
                warningSink.accept("Could not create " + path + ": " + exception.getMessage());
            }
            return new Loaded(defaults, true);
        }

        try {
            return new Loaded(read(path), true);
        } catch (IOException exception) {
            warningSink.accept("Could not load " + path + ": " + exception.getMessage() + "; using defaults");
            return new Loaded(defaults, false);
        }
    }

    /** Parses the file; a missing key keeps its default and an unknown key is ignored. */
    public static MacroSettings read(Path path) throws IOException {
        String text = Files.readString(path);
        try {
            return parse(JsonParser.parseString(text));
        } catch (JsonParseException | IllegalArgumentException exception) {
            throw new IOException(exception.getMessage(), exception);
        }
    }

    private static MacroSettings parse(JsonElement root) {
        if (!root.isJsonObject()) {
            throw new IllegalArgumentException("the file must hold a JSON object");
        }
        JsonObject object = root.getAsJsonObject();
        MacroSettings defaults = MacroSettings.defaults();
        return new MacroSettings(
                object.has(VEIN_MINE_KEY) ? string(object.get(VEIN_MINE_KEY), VEIN_MINE_KEY).strip() : defaults.veinMineKey(),
                object.has(COMPACT_ITEMS) ? list(object.get(COMPACT_ITEMS)) : defaults.compactItems(),
                object.has(STATUS_MESSAGES) ? bool(object.get(STATUS_MESSAGES)) : defaults.statusMessages());
    }

    private static String string(JsonElement element, String key) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(key + " must be a string");
        }
        return element.getAsString();
    }

    private static List<String> list(JsonElement element) {
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException(COMPACT_ITEMS + " must be an array of item ids");
        }
        List<String> items = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            String stripped = string(entry, COMPACT_ITEMS + " entry").strip();
            if (!stripped.isEmpty()) {
                items.add(stripped);
            }
        }
        return items;
    }

    private static boolean bool(JsonElement element) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(STATUS_MESSAGES + " must be true or false");
        }
        return element.getAsBoolean();
    }

    /** Writes through a temporary sibling file so a crash never leaves a half-written config. */
    public static void write(Path path, MacroSettings settings) throws IOException {
        JsonArray items = new JsonArray();
        settings.compactItems().forEach(items::add);
        JsonObject object = new JsonObject();
        object.addProperty(VEIN_MINE_KEY, settings.veinMineKey());
        object.add(COMPACT_ITEMS, items);
        object.addProperty(STATUS_MESSAGES, settings.statusMessages());

        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(temporary, GSON.toJson(object) + System.lineSeparator());
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException unsupportedAtomicMove) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }
}
