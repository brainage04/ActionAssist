package io.github.brainage04.actionassist.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public enum ScreenAccess {
    ;

    public static boolean isScreenOpen(final Minecraft minecraft) {
        return currentScreen(minecraft) != null;
    }

    public static Screen currentScreen(final Minecraft minecraft) {
        return minecraft.gui.screen();
    }
}
