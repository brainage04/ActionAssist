package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.core.Macro;
import io.github.brainage04.actionassist.core.MacroEngine;
import io.github.brainage04.actionassist.mixin.MinecraftActionInvoker;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class MinecraftMacroOutput implements MacroEngine.Output {
    private final Minecraft minecraft;
    private final StatusMessages statusMessages;

    private boolean sneakPressed;
    private boolean veinPressed;
    private KeyMapping veinMineKey;
    private BlockPos depositContainer;
    private AbstractContainerMenu depositMenu;
    private boolean awaitingDepositMenu;

    MinecraftMacroOutput(Minecraft minecraft, StatusMessages statusMessages) {
        this.minecraft = minecraft;
        this.statusMessages = statusMessages;
    }

    /**
     * Held inputs are re-asserted every tick so focus changes that release all key mappings do not
     * silently drop them; a key is only released if this output pressed it.
     */
    @Override
    public void setSneak(boolean down) {
        if (down) {
            minecraft.options.keyShift.setDown(true);
            sneakPressed = true;
        } else if (sneakPressed) {
            minecraft.options.keyShift.setDown(false);
            sneakPressed = false;
        }
    }

    @Override
    public void setVeinKey(boolean down) {
        if (veinMineKey == null) {
            return;
        }
        if (down) {
            veinMineKey.setDown(true);
            veinPressed = true;
        } else if (veinPressed) {
            veinMineKey.setDown(false);
            veinPressed = false;
        }
    }

    @Override
    public void use() {
        ((MinecraftActionInvoker) minecraft).actionassist$startUseItem();
    }

    @Override
    public void click(int menuSlot, int button, MacroEngine.ClickKind kind) {
        click(minecraft.player.inventoryMenu, menuSlot, button, kind);
    }

    @Override
    public void depositSlot(int inventorySlot) {
        AbstractContainerMenu menu = depositMenu;
        var inventory = minecraft.player.getInventory();
        for (int index = 0; index < menu.slots.size(); index++) {
            Slot slot = menu.slots.get(index);
            if (slot.container == inventory && slot.getContainerSlot() == inventorySlot) {
                click(menu, index, 0, MacroEngine.ClickKind.QUICK_MOVE);
                return;
            }
        }
    }

    @Override
    public boolean hasDepositContainer() {
        return depositContainer != null;
    }

    @Override
    public boolean openDepositContainer() {
        if (depositContainer == null) {
            return false;
        }
        depositMenu = null;
        awaitingDepositMenu = true;
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(depositContainer), Direction.UP, depositContainer, false);
        minecraft.gameMode.useItemOn(minecraft.player, InteractionHand.MAIN_HAND, hit);
        return true;
    }

    @Override
    public boolean isAwaitingServer() {
        return ((ServerAnswers) minecraft.level).actionassist$isAwaitingServer();
    }

    @Override
    public void closeContainer() {
        if (depositMenu != null && isDepositContainerOpen()) {
            minecraft.player.closeContainer();
        }
        depositMenu = null;
        awaitingDepositMenu = false;
    }

    /** Claims the first container response to our open request, then requires that exact menu. */
    boolean isDepositContainerOpen() {
        if (minecraft.player == null
                || minecraft.player.containerMenu == minecraft.player.inventoryMenu
                || !(ScreenAccess.currentScreen(minecraft) instanceof AbstractContainerScreen<?> screen)
                || screen.getMenu() != minecraft.player.containerMenu) {
            return false;
        }
        if (awaitingDepositMenu) {
            depositMenu = minecraft.player.containerMenu;
            awaitingDepositMenu = false;
        }
        return depositMenu != null && minecraft.player.containerMenu == depositMenu;
    }

    @Override
    public void status(MacroEngine.Status status, Macro macro) {
        ActionAssist.LOGGER.info("{} macro: {}", macro, status);
        statusMessages.show(
                "message.actionassist." + status.name().toLowerCase(Locale.ROOT),
                Component.translatable(
                        "message.actionassist.macro." + macro.name().toLowerCase(Locale.ROOT)));
    }

    BlockPos depositContainer() {
        return depositContainer;
    }

    void setDepositContainer(BlockPos position) {
        depositContainer = position;
    }

    /**
     * Picks the key the next macro holds, releasing the one before it.
     *
     * @return whether a loaded mod registers a key mapping with that name
     */
    boolean useVeinMineKey(String name) {
        setVeinKey(false);
        veinMineKey = null;
        for (KeyMapping mapping : minecraft.options.keyMappings) {
            if (mapping.getName().equals(name)) {
                veinMineKey = mapping;
                break;
            }
        }
        return veinMineKey != null;
    }

    void release() {
        setSneak(false);
        setVeinKey(false);
        depositMenu = null;
        awaitingDepositMenu = false;
    }

    private void click(AbstractContainerMenu menu, int slot, int button, MacroEngine.ClickKind kind) {
        ContainerClick.send(minecraft, menu.containerId, slot, button, kind);
    }
}
