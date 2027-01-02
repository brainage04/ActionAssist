package io.github.brainage04.actionassist.client;

import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.core.HeldKey;
import io.github.brainage04.actionassist.core.Macro;
import io.github.brainage04.actionassist.core.MacroEngine;
import io.github.brainage04.actionassist.mixin.MinecraftActionInvoker;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.block.entity.BlockEntity;

final class MinecraftMacroOutput implements MacroEngine.Output {
    private final Minecraft minecraft;
    private final StatusMessages statusMessages;

    private final HeldKey sneakHeld = new HeldKey();
    private final HeldKey veinHeld = new HeldKey();
    private KeyMapping veinMineKey;
    private BlockEntity depositContainer;
    private DepositView depositView;
    private AbstractContainerScreen<?> depositScreen;
    private boolean awaitingDepositMenu;

    MinecraftMacroOutput(Minecraft minecraft, StatusMessages statusMessages) {
        this.minecraft = minecraft;
        this.statusMessages = statusMessages;
    }

    /**
     * Held inputs are re-asserted every tick so focus changes that release all key mappings do not
     * silently drop them; a key is only released if this output pressed it, and a key the player
     * already holds is left alone.
     */
    @Override
    public void setSneak(boolean down) {
        KeyMapping key = minecraft.options.keyShift;
        if (sneakHeld.shouldChange(down, key.isDown())) {
            key.setDown(down);
        }
    }

    @Override
    public void setVeinKey(boolean down) {
        if (veinMineKey == null) {
            return;
        }
        if (veinHeld.shouldChange(down, veinMineKey.isDown())) {
            veinMineKey.setDown(down);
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
        AbstractContainerMenu menu = depositScreen.getMenu();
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
    public void beginDepositView() {
        depositView = new DepositView(minecraft, depositContainer);
    }

    @Override
    public boolean depositInterrupted() {
        return depositView.interrupted(minecraft, depositContainer);
    }

    @Override
    public boolean aimAtDeposit() {
        return depositView.aim(minecraft);
    }

    @Override
    public void openDepositContainer() {
        awaitingDepositMenu = true;
        use();
    }

    @Override
    public boolean restoreView() {
        return depositView.restore(minecraft);
    }

    @Override
    public void endDepositView() {
        depositView.finish(minecraft);
        depositView = null;
        depositScreen = null;
        awaitingDepositMenu = false;
    }

    @Override
    public boolean isAwaitingServer() {
        return ((ServerAnswers) minecraft.level).actionassist$isAwaitingServer();
    }

    @Override
    public void closeContainer() {
        if (depositScreen != null && isDepositContainerOpen() && depositScreen.getMenu().getCarried().isEmpty()) {
            minecraft.player.closeContainer();
        }
        depositScreen = null;
        awaitingDepositMenu = false;
    }

    /** Claims the first container response to our open request, then requires that exact menu. */
    boolean isDepositContainerOpen() {
        if (minecraft.player == null
                || minecraft.level == null
                || minecraft.player.containerMenu == minecraft.player.inventoryMenu
                || !(ScreenAccess.currentScreen(minecraft) instanceof AbstractContainerScreen<?> screen)
                || screen.getMenu() != minecraft.player.containerMenu) {
            return false;
        }
        if (awaitingDepositMenu) {
            depositScreen = screen;
            awaitingDepositMenu = false;
        }
        return screen == depositScreen;
    }

    @Override
    public void status(MacroEngine.Status status, Macro macro) {
        ActionAssist.LOGGER.info("{} macro: {}", macro, status);
        statusMessages.show(
                "message.actionassist." + status.name().toLowerCase(Locale.ROOT),
                Component.translatable(
                        "message.actionassist.macro." + macro.name().toLowerCase(Locale.ROOT)));
    }

    void clearRemovedContainer() {
        if (depositContainer != null && (depositContainer.isRemoved() || depositContainer.getLevel() != minecraft.level)) {
            depositContainer = null;
        }
    }

    BlockPos depositContainer() {
        return depositContainer == null ? null : depositContainer.getBlockPos();
    }

    void setDepositContainer(BlockEntity container) {
        depositContainer = container;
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
        depositView = null;
        depositScreen = null;
        awaitingDepositMenu = false;
    }

    private void click(AbstractContainerMenu menu, int slot, int button, MacroEngine.ClickKind kind) {
        ContainerClick.send(minecraft, menu.containerId, slot, button, kind);
    }
}
