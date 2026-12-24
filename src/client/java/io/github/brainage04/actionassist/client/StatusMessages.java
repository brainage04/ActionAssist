package io.github.brainage04.actionassist.client;

import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Shows ActionAssist messages on the action bar through the target version's {@link PlayerMessages}. */
final class StatusMessages {
    private final Minecraft minecraft;
    private final BooleanSupplier enabled;

    StatusMessages(Minecraft minecraft, BooleanSupplier enabled) {
        this.minecraft = minecraft;
        this.enabled = enabled;
    }

    void show(String translationKey, Object... arguments) {
        if (!enabled.getAsBoolean() || minecraft.player == null) {
            return;
        }
        PlayerMessages.actionBar(minecraft.player, Component.translatable(translationKey, arguments));
    }
}
