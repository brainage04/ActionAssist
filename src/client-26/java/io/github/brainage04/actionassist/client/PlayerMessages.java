package io.github.brainage04.actionassist.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** Messages to the player for Minecraft 26.x, which replaced {@code displayClientMessage}. */
final class PlayerMessages {
    private PlayerMessages() {
    }

    static void actionBar(LocalPlayer player, Component message) {
        player.sendOverlayMessage(message);
    }

    static void chat(LocalPlayer player, Component message) {
        player.sendSystemMessage(message);
    }
}
