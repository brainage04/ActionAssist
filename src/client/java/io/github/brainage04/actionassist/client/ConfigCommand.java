package io.github.brainage04.actionassist.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.core.MacroSettings;
import io.github.brainage04.actionassist.core.SettingsFile;
import io.github.brainage04.actionassist.core.SettingsStore;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/** The {@code /actionassist config} client command tree, independent of the loader's command source. */
public final class ConfigCommand {
    private static final String STATUS = "status";
    private static final String KEY_ARGUMENT = "key";
    private static final String ITEM_ARGUMENT = "item";
    private static final Pattern ITEM_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private ConfigCommand() {
    }

    public static <S> LiteralArgumentBuilder<S> create(BiConsumer<S, Component> reply) {
        LiteralArgumentBuilder<S> config = LiteralArgumentBuilder.<S>literal("config")
                .executes(context -> showAll(context, reply))
                .then(LiteralArgumentBuilder.<S>literal(STATUS).executes(context -> showAll(context, reply)))
                .then(veinMineKey(reply))
                .then(compactItems(reply))
                .then(statusMessages(reply))
                .then(LiteralArgumentBuilder.<S>literal("reload").executes(context -> reload(context, reply)));
        return LiteralArgumentBuilder.<S>literal(ActionAssist.MOD_ID).then(config);
    }

    private static <S> LiteralArgumentBuilder<S> veinMineKey(BiConsumer<S, Component> reply) {
        return LiteralArgumentBuilder.<S>literal(SettingsFile.VEIN_MINE_KEY)
                .executes(context -> show(context, reply, SettingsFile.VEIN_MINE_KEY))
                .then(LiteralArgumentBuilder.<S>literal(STATUS)
                        .executes(context -> show(context, reply, SettingsFile.VEIN_MINE_KEY)))
                .then(RequiredArgumentBuilder.<S, String>argument(KEY_ARGUMENT, StringArgumentType.word())
                        .suggests((context, builder) -> suggest(keyMappingNames(), builder))
                        .executes(context -> change(
                                context,
                                reply,
                                SettingsFile.VEIN_MINE_KEY,
                                withVeinMineKey(StringArgumentType.getString(context, KEY_ARGUMENT)))));
    }

    private static <S> LiteralArgumentBuilder<S> compactItems(BiConsumer<S, Component> reply) {
        return LiteralArgumentBuilder.<S>literal(SettingsFile.COMPACT_ITEMS)
                .executes(context -> show(context, reply, SettingsFile.COMPACT_ITEMS))
                .then(LiteralArgumentBuilder.<S>literal(STATUS)
                        .executes(context -> show(context, reply, SettingsFile.COMPACT_ITEMS)))
                .then(LiteralArgumentBuilder.<S>literal("add")
                        .then(RequiredArgumentBuilder.<S, String>argument(
                                        ITEM_ARGUMENT, StringArgumentType.greedyString())
                                .suggests((context, builder) -> suggest(itemIds(), builder))
                                .executes(context -> addItem(
                                        context, reply, StringArgumentType.getString(context, ITEM_ARGUMENT)))))
                .then(LiteralArgumentBuilder.<S>literal("remove")
                        .then(RequiredArgumentBuilder.<S, String>argument(
                                        ITEM_ARGUMENT, StringArgumentType.greedyString())
                                .suggests((context, builder) ->
                                        suggest(ClientRuntime.settings().compactItems(), builder))
                                .executes(context -> removeItem(
                                        context, reply, StringArgumentType.getString(context, ITEM_ARGUMENT)))))
                .then(LiteralArgumentBuilder.<S>literal("clear")
                        .executes(context -> change(
                                context,
                                reply,
                                SettingsFile.COMPACT_ITEMS,
                                withCompactItems(List.of()))));
    }

    private static <S> LiteralArgumentBuilder<S> statusMessages(BiConsumer<S, Component> reply) {
        return LiteralArgumentBuilder.<S>literal(SettingsFile.STATUS_MESSAGES)
                .executes(context -> show(context, reply, SettingsFile.STATUS_MESSAGES))
                .then(LiteralArgumentBuilder.<S>literal(STATUS)
                        .executes(context -> show(context, reply, SettingsFile.STATUS_MESSAGES)))
                .then(LiteralArgumentBuilder.<S>literal("enable")
                        .executes(context -> change(
                                context, reply, SettingsFile.STATUS_MESSAGES, withStatusMessages(true))))
                .then(LiteralArgumentBuilder.<S>literal("disable")
                        .executes(context -> change(
                                context, reply, SettingsFile.STATUS_MESSAGES, withStatusMessages(false))))
                .then(LiteralArgumentBuilder.<S>literal("toggle")
                        .executes(context -> change(
                                context,
                                reply,
                                SettingsFile.STATUS_MESSAGES,
                                withStatusMessages(!ClientRuntime.settings().statusMessages()))));
    }

    private static <S> int showAll(CommandContext<S> context, BiConsumer<S, Component> reply) {
        for (String setting : List.of(
                SettingsFile.VEIN_MINE_KEY, SettingsFile.COMPACT_ITEMS, SettingsFile.STATUS_MESSAGES)) {
            show(context, reply, setting);
        }
        return 1;
    }

    private static <S> int show(CommandContext<S> context, BiConsumer<S, Component> reply, String setting) {
        reply.accept(
                context.getSource(),
                Component.translatable("command.actionassist.config.value", setting, display(setting)));
        return 1;
    }

    private static <S> int change(
            CommandContext<S> context, BiConsumer<S, Component> reply, String setting, MacroSettings updated) {
        SettingsStore.SaveResult result = ClientRuntime.update(updated);
        reply.accept(
                context.getSource(),
                switch (result.status()) {
                    case SAVED -> Component.translatable(
                            "command.actionassist.config.changed", setting, display(setting));
                    case LOCKED -> Component.translatable(
                            "command.actionassist.config.save_locked",
                            setting,
                            display(setting),
                            SettingsFile.FILE_NAME);
                    case FAILED -> Component.translatable(
                            "command.actionassist.config.save_failed",
                            setting,
                            display(setting),
                            SettingsFile.FILE_NAME,
                            result.error());
                });
        return 1;
    }

    private static <S> int addItem(CommandContext<S> context, BiConsumer<S, Component> reply, String raw) {
        String item = raw.strip();
        List<String> items = ClientRuntime.settings().compactItems();
        if (items.contains(item)) {
            reply.accept(
                    context.getSource(),
                    Component.translatable("command.actionassist.config.item_present", item));
            return 0;
        }
        if (!ITEM_ID.matcher(item).matches()) {
            reply.accept(
                    context.getSource(),
                    Component.translatable("command.actionassist.config.invalid_item", item));
            return 0;
        }
        List<String> updated = new ArrayList<>(items);
        updated.add(item);
        return change(context, reply, SettingsFile.COMPACT_ITEMS, withCompactItems(updated));
    }

    private static <S> int removeItem(CommandContext<S> context, BiConsumer<S, Component> reply, String raw) {
        String item = raw.strip();
        List<String> updated = new ArrayList<>(ClientRuntime.settings().compactItems());
        if (!updated.remove(item)) {
            reply.accept(
                    context.getSource(),
                    Component.translatable("command.actionassist.config.item_absent", item));
            return 0;
        }
        return change(context, reply, SettingsFile.COMPACT_ITEMS, withCompactItems(updated));
    }

    private static <S> int reload(CommandContext<S> context, BiConsumer<S, Component> reply) {
        SettingsStore.Reload result;
        try {
            result = ClientRuntime.reload();
        } catch (IOException exception) {
            reply.accept(
                    context.getSource(),
                    Component.translatable(
                            "command.actionassist.config.reload_failed",
                            SettingsFile.FILE_NAME,
                            exception.getMessage()));
            return 0;
        }
        reply.accept(
                context.getSource(),
                Component.translatable(
                        result == SettingsStore.Reload.READ
                                ? "command.actionassist.config.reloaded"
                                : "command.actionassist.config.recreated",
                        SettingsFile.FILE_NAME));
        return showAll(context, reply);
    }

    private static MacroSettings withVeinMineKey(String key) {
        MacroSettings current = ClientRuntime.settings();
        return new MacroSettings(key, current.compactItems(), current.statusMessages());
    }

    private static MacroSettings withCompactItems(List<String> items) {
        MacroSettings current = ClientRuntime.settings();
        return new MacroSettings(current.veinMineKey(), items, current.statusMessages());
    }

    private static MacroSettings withStatusMessages(boolean enabled) {
        MacroSettings current = ClientRuntime.settings();
        return new MacroSettings(current.veinMineKey(), current.compactItems(), enabled);
    }

    private static String display(String setting) {
        MacroSettings current = ClientRuntime.settings();
        return switch (setting) {
            case SettingsFile.VEIN_MINE_KEY -> current.veinMineKey();
            case SettingsFile.COMPACT_ITEMS -> current.compactItems().toString();
            case SettingsFile.STATUS_MESSAGES -> Boolean.toString(current.statusMessages());
            default -> throw new IllegalArgumentException("Unknown setting " + setting);
        };
    }

    private static List<String> keyMappingNames() {
        List<String> names = new ArrayList<>();
        for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            names.add(mapping.getName());
        }
        return names;
    }

    private static List<String> itemIds() {
        List<String> ids = new ArrayList<>();
        for (Object id : BuiltInRegistries.ITEM.keySet()) {
            ids.add(id.toString());
        }
        return ids;
    }

    private static CompletableFuture<Suggestions> suggest(Iterable<String> candidates, SuggestionsBuilder builder) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(typed)) {
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }
}
