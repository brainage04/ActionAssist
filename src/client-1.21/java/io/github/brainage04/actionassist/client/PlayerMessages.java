package io.github.brainage04.actionassist.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** Messages to the player for Minecraft 1.21.x, where the player shows them itself. */
final class PlayerMessages {
    private PlayerMessages() {
    }

    static void actionBar(LocalPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    static void chat(LocalPlayer player, Component message) {
        player.displayClientMessage(message, false);
    }
}
