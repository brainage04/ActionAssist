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
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/** The {@code /actionassist config} client command, independent of the loader's command source. */
public final class ConfigCommand<S> {
    private static final String KEY = "key";
    private static final String ITEM = "item";

    private final BiConsumer<S, Component> reply;

    private ConfigCommand(BiConsumer<S, Component> reply) {
        this.reply = reply;
    }

    /** The command tree; {@code reply} shows a message to the player who ran it. */
    public static <S> LiteralArgumentBuilder<S> create(BiConsumer<S, Component> reply) {
        return new ConfigCommand<>(reply).build();
    }

    private LiteralArgumentBuilder<S> build() {
        return literal(ActionAssist.MOD_ID).then(shown("config", context -> showAll(context.getSource()))
                .then(setting(SettingsFile.VEIN_MINE_KEY)
                        .then(RequiredArgumentBuilder.<S, String>argument(KEY, StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(Minecraft.getInstance().options.keyMappings)
                                                .map(KeyMapping::getName),
                                        builder))
                                .executes(context -> change(
                                        context.getSource(),
                                        SettingsFile.VEIN_MINE_KEY,
                                        settings().withVeinMineKey(StringArgumentType.getString(context, KEY))))))
                .then(setting(SettingsFile.COMPACT_ITEMS)
                        .then(literal("add").then(RequiredArgumentBuilder.<S, String>argument(
                                        ITEM, StringArgumentType.greedyString())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                        BuiltInRegistries.ITEM.keySet(), builder))
                                .executes(context -> addItem(
                                        context.getSource(), StringArgumentType.getString(context, ITEM).strip()))))
                        .then(literal("remove").then(RequiredArgumentBuilder.<S, String>argument(
                                        ITEM, StringArgumentType.greedyString())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        settings().compactItems(), builder))
                                .executes(context -> removeItem(
                                        context.getSource(), StringArgumentType.getString(context, ITEM).strip()))))
                        .then(literal("clear").executes(context -> changeItems(context.getSource(), List.of()))))
                .then(setting(SettingsFile.STATUS_MESSAGES)
                        .then(literal("enable").executes(context -> changeMessages(context.getSource(), true)))
                        .then(literal("disable").executes(context -> changeMessages(context.getSource(), false)))
                        .then(literal("toggle").executes(context -> changeMessages(
                                context.getSource(), !settings().statusMessages()))))
                .then(literal("reload").executes(context -> reload(context.getSource()))));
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
        show(source, SettingsFile.VEIN_MINE_KEY);
        show(source, SettingsFile.COMPACT_ITEMS);
        return show(source, SettingsFile.STATUS_MESSAGES);
    }

    private int show(S source, String setting) {
        return succeed(source, "value", setting, value(setting));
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
                    ? succeed(source, "changed", setting, value(setting))
                    : succeed(source, "save_locked", setting, value(setting), SettingsFile.FILE_NAME);
        } catch (IOException exception) {
            return succeed(
                    source, "save_failed", setting, value(setting), SettingsFile.FILE_NAME, exception.getMessage());
        }
    }

    private int reload(S source) {
        try {
            boolean read = ClientRuntime.settingsFile().reload();
            succeed(source, read ? "reloaded" : "recreated", SettingsFile.FILE_NAME);
        } catch (IOException exception) {
            return fail(source, "reload_failed", SettingsFile.FILE_NAME, exception.getMessage());
        }
        return showAll(source);
    }

    private int succeed(S source, String message, Object... arguments) {
        reply.accept(source, Component.translatable("command.actionassist.config." + message, arguments));
        return Command.SINGLE_SUCCESS;
    }

    private int fail(S source, String message, Object... arguments) {
        reply.accept(source, Component.translatable("command.actionassist.config." + message, arguments));
        return 0;
    }

    private static MacroSettings settings() {
        return ClientRuntime.settingsFile().settings();
    }

    private static String value(String setting) {
        return switch (setting) {
            case SettingsFile.VEIN_MINE_KEY -> settings().veinMineKey();
            case SettingsFile.COMPACT_ITEMS -> settings().compactItems().toString();
            case SettingsFile.STATUS_MESSAGES -> Boolean.toString(settings().statusMessages());
            default -> throw new IllegalArgumentException("Unknown setting " + setting);
        };
    }
}
