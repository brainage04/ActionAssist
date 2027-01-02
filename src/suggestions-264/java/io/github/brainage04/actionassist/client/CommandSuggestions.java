package io.github.brainage04.actionassist.client;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;

final class CommandSuggestions {
    private CommandSuggestions() {}

    static <S> SuggestionProvider<S> strings(Supplier<Stream<String>> candidates) {
        return custom(builder -> SuggestionContext.suggest(candidates.get(), builder));
    }

    static <S> SuggestionProvider<S> itemIds() {
        return custom(builder -> SuggestionContext.suggestResource(BuiltInRegistries.ITEM.keySet(), builder));
    }

    private static <S> SuggestionProvider<S> custom(
            Function<SuggestionsBuilder, CompletableFuture<Suggestions>> generator) {
        return new ServerOnlyCustomSuggestion() {
            @Override
            public CompletableFuture<Suggestions> generate(
                    CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
                return generator.apply(builder);
            }

            @Override
            public CompletableFuture<Suggestions> generate(
                    MinecraftServer server,
                    CommandContext<? extends SuggestionContext> context,
                    SuggestionsBuilder builder) {
                return generator.apply(builder);
            }
        }.toBrigadier();
    }
}
