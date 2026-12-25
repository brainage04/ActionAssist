package io.github.brainage04.actionassist.client;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.core.MacroSettings;
import io.github.brainage04.actionassist.core.SettingsFile;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The {@code /actionassist config} client command, independent of the loader's command source. */
public final class ConfigCommand<S> {
    private static final String KEY = "key";
    private static final String ITEM = "item";
    private static final String TRANSLATIONS = "command.actionassist.config.";

    private final BiConsumer<S, Component> reply;

    private ConfigCommand(BiConsumer<S, Component> reply) {
        this.reply = reply;
    }

    /** The command tree; {@code reply} shows a message to the player who ran it. */
    public static <S> LiteralArgumentBuilder<S> create(BiConsumer<S, Component> reply) {
        return new ConfigCommand<>(reply).build();
    }

    private LiteralArgumentBuilder<S> build() {
        return literal(ActionAssist.MOD_ID)
                .then(
                        shown("config", context -> showAll(context.getSource()))
                                .then(
                                        setting(SettingsFile.VEIN_MINE_KEY)
                                                .then(
                                                        RequiredArgumentBuilder.<S, String>argument(
                                                                        KEY,
                                                                        StringArgumentType.word())
                                                                .suggests(
                                                                        (context, builder) ->
                                                                                SharedSuggestionProvider
                                                                                        .suggest(
                                                                                                Arrays
                                                                                                        .stream(
                                                                                                                Minecraft
                                                                                                                        .getInstance()
                                                                                                                        .options
                                                                                                                        .keyMappings)
                                                                                                        .map(
                                                                                                                KeyMapping
                                                                                                                        ::getName),
                                                                                                builder))
                                                                .executes(
                                                                        context ->
                                                                                change(
                                                                                        context
                                                                                                .getSource(),
                                                                                        SettingsFile
                                                                                                .VEIN_MINE_KEY,
                                                                                        settings()
                                                                                                .withVeinMineKey(
                                                                                                        StringArgumentType
                                                                                                                .getString(
                                                                                                                        context,
                                                                                                                        KEY))))))
                                .then(
                                        setting(SettingsFile.COMPACT_ITEMS)
                                                .then(
                                                        literal("add")
                                                                .then(
                                                                        RequiredArgumentBuilder
                                                                                .<S, String>
                                                                                        argument(
                                                                                                ITEM,
                                                                                                StringArgumentType
                                                                                                        .greedyString())
                                                                                .suggests(
                                                                                        (context,
                                                                                                builder) ->
                                                                                                SharedSuggestionProvider
                                                                                                        .suggestResource(
                                                                                                                BuiltInRegistries
                                                                                                                        .ITEM
                                                                                                                        .keySet(),
                                                                                                                builder))
                                                                                .executes(
                                                                                        context ->
                                                                                                addItem(
                                                                                                        context
                                                                                                                .getSource(),
                                                                                                        StringArgumentType
                                                                                                                .getString(
                                                                                                                        context,
                                                                                                                        ITEM)
                                                                                                                .strip()))))
                                                .then(
                                                        literal("remove")
                                                                .then(
                                                                        RequiredArgumentBuilder
                                                                                .<S, String>
                                                                                        argument(
                                                                                                ITEM,
                                                                                                StringArgumentType
                                                                                                        .greedyString())
                                                                                .suggests(
                                                                                        (context,
                                                                                                builder) ->
                                                                                                SharedSuggestionProvider
                                                                                                        .suggest(
                                                                                                                settings()
                                                                                                                        .compactItems(),
                                                                                                                builder))
                                                                                .executes(
                                                                                        context ->
                                                                                                removeItem(
                                                                                                        context
                                                                                                                .getSource(),
                                                                                                        StringArgumentType
                                                                                                                .getString(
                                                                                                                        context,
                                                                                                                        ITEM)
                                                                                                                .strip()))))
                                                .then(
                                                        literal("clear")
                                                                .executes(
                                                                        context ->
                                                                                changeItems(
                                                                                        context
                                                                                                .getSource(),
                                                                                        List
                                                                                                .of()))))
                                .then(
                                        setting(SettingsFile.STATUS_MESSAGES)
                                                .then(
                                                        literal("enable")
                                                                .executes(
                                                                        context ->
                                                                                changeMessages(
                                                                                        context
                                                                                                .getSource(),
                                                                                        true)))
                                                .then(
                                                        literal("disable")
                                                                .executes(
                                                                        context ->
                                                                                changeMessages(
                                                                                        context
                                                                                                .getSource(),
                                                                                        false)))
                                                .then(
                                                        literal("toggle")
                                                                .executes(
                                                                        context ->
                                                                                changeMessages(
                                                                                        context
                                                                                                .getSource(),
                                                                                        !settings()
                                                                                                .statusMessages()))))
                                .then(
                                        literal("reload")
                                                .executes(context -> reload(context.getSource()))));
    }

    private LiteralArgumentBuilder<S> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    /** A literal that runs {@code show} both by itself and with {@code status} after it. */
    private LiteralArgumentBuilder<S> shown(String name, Command<S> show) {
        return literal(name).executes(show).then(literal("status").executes(show));
    }

    private LiteralArgumentBuilder<S> setting(String name) {
        return shown(name, context -> show(context.getSource(), name));
    }

    private int showAll(S source) {
        reply.accept(source, labelled(allSettings()));
        return Command.SINGLE_SUCCESS;
    }

    private int show(S source, String setting) {
        reply.accept(source, labelled(row(setting)));
        return Command.SINGLE_SUCCESS;
    }

    private static MutableComponent allSettings() {
        return Component.empty()
                .append(row(SettingsFile.VEIN_MINE_KEY))
                .append("\n")
                .append(row(SettingsFile.COMPACT_ITEMS))
                .append("\n")
                .append(row(SettingsFile.STATUS_MESSAGES));
    }

    /** A grey name with its value. */
    private static MutableComponent row(String setting) {
        return Component.translatable(TRANSLATIONS + "value", name(setting), value(setting))
                .withStyle(ChatFormatting.GRAY);
    }

    private static MutableComponent name(String setting) {
        return Component.translatable("config.actionassist." + setting);
    }

    private static Component labelled(Component message) {
        return Component.empty()
                .append(
                        Component.literal("[" + ActionAssist.MOD_NAME + "] ")
                                .withStyle(ChatFormatting.GRAY))
                .append(message);
    }

    private int addItem(S source, String item) {
        List<String> items = new ArrayList<>(settings().compactItems());
        if (items.contains(item)) {
            return fail(source, "item_present", item);
        }
        if (!MacroSettings.isItemId(item)) {
            return fail(source, "invalid_item", item);
        }
        items.add(item);
        return changeItems(source, items);
    }

    private int removeItem(S source, String item) {
        List<String> items = new ArrayList<>(settings().compactItems());
        return items.remove(item) ? changeItems(source, items) : fail(source, "item_absent", item);
    }

    private int changeItems(S source, List<String> items) {
        return change(source, SettingsFile.COMPACT_ITEMS, settings().withCompactItems(items));
    }

    private int changeMessages(S source, boolean enabled) {
        return change(source, SettingsFile.STATUS_MESSAGES, settings().withStatusMessages(enabled));
    }

    private int change(S source, String setting, MacroSettings updated) {
        try {
            return ClientRuntime.settingsFile().update(updated)
                    ? succeed(source, "changed", name(setting), value(setting))
                    : warn(
                            source,
                            "save_locked",
                            name(setting),
                            value(setting),
                            SettingsFile.FILE_NAME);
        } catch (IOException exception) {
            return warn(
                    source,
                    "save_failed",
                    name(setting),
                    value(setting),
                    SettingsFile.FILE_NAME,
                    exception.getMessage());
        }
    }

    private int reload(S source) {
        try {
            boolean read = ClientRuntime.settingsFile().reload();
            MutableComponent answer =
                    text(
                            ChatFormatting.GREEN,
                            read ? "reloaded" : "recreated",
                            SettingsFile.FILE_NAME);
            reply.accept(
                    source,
                    labelled(Component.empty().append(answer).append("\n").append(allSettings())));
            return Command.SINGLE_SUCCESS;
        } catch (IOException exception) {
            return fail(source, "reload_failed", SettingsFile.FILE_NAME, exception.getMessage());
        }
    }

    private int succeed(S source, String message, Object... arguments) {
        reply.accept(source, labelled(text(ChatFormatting.GREEN, message, arguments)));
        return Command.SINGLE_SUCCESS;
    }

    /** The setting changed, but not for the next start. */
    private int warn(S source, String message, Object... arguments) {
        fail(source, message, arguments);
        return Command.SINGLE_SUCCESS;
    }

    private int fail(S source, String message, Object... arguments) {
        reply.accept(source, labelled(text(ChatFormatting.RED, message, arguments)));
        return 0;
    }

    private static MutableComponent text(
            ChatFormatting colour, String message, Object... arguments) {
        return Component.translatable(TRANSLATIONS + message, arguments).withStyle(colour);
    }

    private static MacroSettings settings() {
        return ClientRuntime.settingsFile().settings();
    }

    private static Component value(String setting) {
        return switch (setting) {
            case SettingsFile.VEIN_MINE_KEY ->
                    Component.translatable(settings().veinMineKey())
                            .withStyle(ChatFormatting.WHITE);
            case SettingsFile.COMPACT_ITEMS ->
                    settings().compactItems().isEmpty()
                            ? text(ChatFormatting.WHITE, "none")
                            : Component.literal(String.join(", ", settings().compactItems()))
                                    .withStyle(ChatFormatting.WHITE);
            case SettingsFile.STATUS_MESSAGES ->
                    settings().statusMessages()
                            ? Component.literal("On").withStyle(ChatFormatting.GREEN)
                            : Component.literal("Off").withStyle(ChatFormatting.RED);
            default -> throw new IllegalArgumentException("Unknown setting " + setting);
        };
    }
}
