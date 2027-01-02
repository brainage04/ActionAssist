package io.github.brainage04.actionassist.client;

import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.BuiltInRegistries;

final class CommandSuggestions {
    private CommandSuggestions() {}

    static <S> SuggestionProvider<S> strings(Supplier<Stream<String>> candidates) {
        return (context, builder) -> SharedSuggestionProvider.suggest(candidates.get(), builder);
    }

    static <S> SuggestionProvider<S> itemIds() {
        return (context, builder) ->
                SharedSuggestionProvider.suggestResource(BuiltInRegistries.ITEM.keySet(), builder);
    }
}
