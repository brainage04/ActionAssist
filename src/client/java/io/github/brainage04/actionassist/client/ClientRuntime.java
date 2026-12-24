package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.core.Macro;
import io.github.brainage04.actionassist.core.MacroEngine;
import io.github.brainage04.actionassist.core.SettingsFile;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class ClientRuntime {
    private static SettingsFile settingsFile;
    private static MacroEngine engine;
    private static MinecraftMacroOutput output;
    private static ClientInventoryView inventory;
    private static StatusMessages statusMessages;
    private static boolean wasConnected;

    private ClientRuntime() {
    }

    public static void initialize(Path configDirectory) {
        settingsFile = new SettingsFile(configDirectory, ActionAssist.LOGGER::warn);
        engine = new MacroEngine(settingsFile::settings);
        ActionAssist.LOGGER.info("Loaded {}: {}", SettingsFile.FILE_NAME, settingsFile.settings());
    }

    public static void tick(Minecraft minecraft) {
        if (output == null) {
            statusMessages = new StatusMessages(minecraft, () -> settingsFile.settings().statusMessages());
            output = new MinecraftMacroOutput(minecraft, statusMessages);
            inventory = new ClientInventoryView(minecraft);
        }

        boolean connected = minecraft.player != null && minecraft.level != null && minecraft.gameMode != null;
        consumeControls(minecraft, connected);
        if (!connected && wasConnected) {
            output.release();
            output.setDepositContainer(null);
        }
        if (connected && !wasConnected && settingsFile.launchFailure() != null) {
            PlayerMessages.chat(
                    minecraft.player,
                    Component.translatable(
                            "message.actionassist.settings_failed",
                            SettingsFile.FILE_NAME,
                            settingsFile.launchFailure()));
        }
        wasConnected = connected;

        boolean screenOpen = connected && ScreenAccess.currentScreen(minecraft) != null;
        boolean containerOpen = connected && engine.isDepositing() && output.isDepositContainerOpen();
        engine.tick(connected, screenOpen, containerOpen, inventory, output);
    }

    public static void shutdown() {
        if (output == null) {
            return;
        }
        engine.stop(output);
        output.release();
    }

    /** The settings; the next macro start and every status message read them. */
    public static SettingsFile settingsFile() {
        return settingsFile;
    }

    /** The engine driving the macros; exposed for the client GameTests. */
    public static MacroEngine engine() {
        return engine;
    }

    /** The selected deposit container, or {@code null}; exposed for the client GameTests. */
    public static BlockPos depositContainer() {
        return output == null ? null : output.depositContainer();
    }

    private static void consumeControls(Minecraft minecraft, boolean connected) {
        while (ActionAssistKeys.PEBBLE_MACRO.consumeClick()) {
            if (connected) {
                toggle(Macro.PEBBLE);
            }
        }
        while (ActionAssistKeys.CROP_MACRO.consumeClick()) {
            if (connected) {
                toggle(Macro.CROP);
            }
        }
        while (ActionAssistKeys.SELECT_CONTAINER.consumeClick()) {
            if (connected) {
                selectContainer(minecraft);
            }
        }
    }

    private static void toggle(Macro macro) {
        String veinMineKey = settingsFile.settings().veinMineKey();
        boolean veinMineKeyFound = engine.activeMacro() == macro || output.useVeinMineKey(veinMineKey);
        engine.toggle(macro, inventory, output);
        if (engine.activeMacro() == Macro.CROP && !veinMineKeyFound) {
            statusMessages.show("message.actionassist.vein_key_missing", veinMineKey);
        }
    }

    private static void selectContainer(Minecraft minecraft) {
        HitResult hit = minecraft.hitResult;
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            statusMessages.show("message.actionassist.container_invalid");
            return;
        }
        BlockPos position = blockHit.getBlockPos();
        if (position.equals(output.depositContainer())) {
            output.setDepositContainer(null);
            statusMessages.show("message.actionassist.container_cleared");
            return;
        }
        if (minecraft.level.getBlockEntity(position) == null) {
            statusMessages.show("message.actionassist.container_invalid");
            return;
        }
        output.setDepositContainer(position.immutable());
        statusMessages.show(
                "message.actionassist.container_selected", position.getX(), position.getY(), position.getZ());
    }
}
