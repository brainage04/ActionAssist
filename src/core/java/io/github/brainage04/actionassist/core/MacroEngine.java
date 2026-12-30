package io.github.brainage04.actionassist.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Loader-independent macro state machine, advanced once per client tick.
 *
 * <p>Inventory operations are expressed as player-inventory-menu clicks. That menu is laid out as:
 * result {@code 0}, crafting grid {@code 1}–{@code 4}, armour {@code 5}–{@code 8}, main inventory
 * {@code 9}–{@code 35}, and hotbar {@code 36}–{@code 44}.
 */
public final class MacroEngine {
    /** Free slots a macro needs to start. */
    public static final int MIN_FREE_SLOTS = 3;
    /** The pebble macro compacts once this few storage slots remain free. */
    public static final int COMPACT_AT_FREE_SLOTS = 2;
    /** Items are deposited once this few storage slots remain free. */
    public static final int DEPOSIT_AT_FREE_SLOTS = 1;
    /** Ticks inputs stay paused after inventory clicks so the server's result reaches the client. */
    public static final int SETTLE_TICKS = 3;
    /** Ticks sneak is released before the deposit container is opened. */
    public static final int DEPOSIT_RELEASE_TICKS = 2;
    public static final int DEPOSIT_OPEN_TIMEOUT_TICKS = 40;
    /** Minecraft drops a connection after 30 seconds of silence (Connection.java:433). */
    public static final int SERVER_SILENCE_TIMEOUT_TICKS = 600;
    /** Ticks waited after the container opens for its contents to synchronise. */
    public static final int DEPOSIT_SYNC_TICKS = 6;
    /** Ticks waited after depositing before free space is measured. */
    public static final int DEPOSIT_VERIFY_TICKS = 10;

    static final int RESULT_SLOT = 0;
    static final int FIRST_GRID_SLOT = 1;
    static final int LAST_GRID_SLOT = 4;
    static final int HOTBAR_MENU_OFFSET = 36;
    static final int OUTSIDE_SLOT = -999;
    static final int QUICK_CRAFT_START_EVEN_SPLIT = 0;
    static final int QUICK_CRAFT_ADD_SLOT_EVEN_SPLIT = 1;
    static final int QUICK_CRAFT_END_EVEN_SPLIT = 2;
    private static final int COMPACT_INPUTS = 4;

    private final Supplier<MacroSettings> settings;
    private final Set<String> uncompactable = new HashSet<>();
    private final Map<String, Integer> compactedTotals = new HashMap<>();
    private final boolean[] reserved = new boolean[InventoryView.SIZE];
    private final String[] depositedIds = new String[InventoryView.SIZE];
    private final int[] depositedCounts = new int[InventoryView.SIZE];

    private Macro macro;
    private Set<String> compactItems = Set.of();
    private Phase phase = Phase.RUNNING;
    private int phaseTicks;
    private boolean sneakTapDown;
    private boolean depositProgress;
    private int nextDepositSlot;

    /** Reads {@code settings} at each start, so a running macro keeps the items it started with. */
    public MacroEngine(Supplier<MacroSettings> settings) {
        this.settings = settings;
    }

    /**
     * Starts {@code requested}, stops it when it is already running, or switches to it from the other
     * macro. Slots occupied when a macro starts are reserved and never touched by it.
     */
    public void toggle(Macro requested, InventoryView inventory, Output output) {
        if (macro == requested) {
            stop(output, Status.STOPPED);
            return;
        }
        if (macro != null) {
            stop(output, null);
        }
        if (requested == Macro.PEBBLE && !inventory.mainHandEmpty()) {
            output.status(Status.HAND_NOT_EMPTY, requested);
            return;
        }
        for (int slot = 0; slot < InventoryView.SIZE; slot++) {
            reserved[slot] = inventory.itemId(slot) != null;
        }
        macro = requested;
        if (freeStorageSlots(inventory) < MIN_FREE_SLOTS) {
            macro = null;
            output.status(Status.NOT_ENOUGH_SPACE, requested);
            return;
        }
        compactItems = Set.copyOf(settings.get().compactItems());
        uncompactable.clear();
        compactedTotals.clear();
        sneakTapDown = false;
        enter(Phase.RUNNING);
        output.status(
                output.hasDepositContainer() ? Status.STARTED : Status.STARTED_WITHOUT_CONTAINER, requested);
    }

    /** Stops the active macro without a status message, e.g. on disconnect or shutdown. */
    public void stop(Output output) {
        if (macro != null) {
            stop(output, null);
        }
    }

    public void tick(
            boolean connected,
            boolean screenOpen,
            boolean containerOpen,
            InventoryView inventory,
            Output output) {
        if (macro == null) {
            return;
        }
        if (!connected) {
            macro = null;
            release(output);
            return;
        }
        if (isDepositing() && ((screenOpen && !containerOpen) || output.depositInterrupted())) {
            stop(output, Status.DEPOSIT_INTERRUPTED);
            return;
        }
        phaseTicks++;
        switch (phase) {
            case DEPOSIT_RELEASE -> tickDepositRelease(output);
            case DEPOSIT_OPEN -> tickDepositOpen(containerOpen, output);
            case DEPOSIT_TRANSFER -> tickDepositTransfer(containerOpen, inventory, output);
            case DEPOSIT_VERIFY -> tickDepositVerify(containerOpen, inventory, output);
            case DEPOSIT_RETURN -> tickDepositReturn(output);
            case RUNNING, SETTLE -> tickGameplay(screenOpen, inventory, output);
        }
    }

    private void tickGameplay(boolean screenOpen, InventoryView inventory, Output output) {
        if (screenOpen) {
            release(output);
            return;
        }
        if (phase == Phase.SETTLE) {
            applyHeldInputs(output);
            if (phaseTicks < SETTLE_TICKS) {
                return;
            }
            recordCompactionResults(inventory);
            enter(Phase.RUNNING);
        }
        if (manageInventory(inventory, output)) {
            if (macro != null && phase == Phase.RUNNING) {
                enter(Phase.SETTLE);
            }
            return;
        }
        applyHeldInputs(output);
        output.use();
    }

    /** Returns whether the tick was spent on inventory management instead of clicking. */
    private boolean manageInventory(InventoryView inventory, Output output) {
        int free = freeStorageSlots(inventory);
        if (!inventory.cursorEmpty() && free > 0) {
            output.click(menuSlot(firstFreeStorageSlot(inventory)), 0, ClickKind.PICKUP);
            return true;
        }
        if (!inventory.craftingGridEmpty() && free > 0) {
            for (int slot = FIRST_GRID_SLOT; slot <= LAST_GRID_SLOT; slot++) {
                output.click(slot, 0, ClickKind.QUICK_MOVE);
            }
            return true;
        }
        boolean handBlocked = macro == Macro.PEBBLE && !inventory.mainHandEmpty();
        if (handBlocked && free > 0) {
            for (int slot = 0; slot < InventoryView.HOTBAR_SIZE; slot++) {
                if (!reserved[slot] && inventory.itemId(slot) != null) {
                    output.click(menuSlot(slot), 0, ClickKind.QUICK_MOVE);
                }
            }
            return true;
        }
        if (macro == Macro.PEBBLE && free <= COMPACT_AT_FREE_SLOTS && compact(inventory, output)) {
            return true;
        }
        if (handBlocked || free <= DEPOSIT_AT_FREE_SLOTS) {
            beginDeposit(inventory, output);
            return true;
        }
        return false;
    }

    /**
     * Crafts every compactable stack of four or more into its 2x2 product: pick the stack up, split it
     * evenly across the crafting grid, return the remainder, shift-click the result, and shift-click
     * any grid leftovers back.
     */
    private boolean compact(InventoryView inventory, Output output) {
        boolean compacted = false;
        for (int slot = 0; slot < InventoryView.SIZE; slot++) {
            String id = inventory.itemId(slot);
            if (reserved[slot]
                    || id == null
                    || inventory.count(slot) < COMPACT_INPUTS
                    || !compactItems.contains(id)
                    || uncompactable.contains(id)) {
                continue;
            }
            compactedTotals.computeIfAbsent(id, item -> unreservedTotal(inventory, item));
            int source = menuSlot(slot);
            output.click(source, 0, ClickKind.PICKUP);
            output.click(OUTSIDE_SLOT, QUICK_CRAFT_START_EVEN_SPLIT, ClickKind.QUICK_CRAFT);
            for (int grid = FIRST_GRID_SLOT; grid <= LAST_GRID_SLOT; grid++) {
                output.click(grid, QUICK_CRAFT_ADD_SLOT_EVEN_SPLIT, ClickKind.QUICK_CRAFT);
            }
            output.click(OUTSIDE_SLOT, QUICK_CRAFT_END_EVEN_SPLIT, ClickKind.QUICK_CRAFT);
            output.click(source, 0, ClickKind.PICKUP);
            output.click(RESULT_SLOT, 0, ClickKind.QUICK_MOVE);
            for (int grid = FIRST_GRID_SLOT; grid <= LAST_GRID_SLOT; grid++) {
                output.click(grid, 0, ClickKind.QUICK_MOVE);
            }
            compacted = true;
        }
        return compacted;
    }

    /** An item whose total did not fall has no 2x2 recipe here; stop retrying it for this run. */
    private void recordCompactionResults(InventoryView inventory) {
        for (Map.Entry<String, Integer> entry : compactedTotals.entrySet()) {
            if (unreservedTotal(inventory, entry.getKey()) >= entry.getValue()) {
                uncompactable.add(entry.getKey());
            }
        }
        compactedTotals.clear();
    }

    private void beginDeposit(InventoryView inventory, Output output) {
        boolean depositable = false;
        for (int slot = 0; slot < InventoryView.SIZE && !depositable; slot++) {
            depositable = !reserved[slot] && inventory.itemId(slot) != null;
        }
        if (!depositable) {
            stop(output, Status.NOT_ENOUGH_SPACE);
            return;
        }
        if (!output.hasDepositContainer()) {
            stop(output, Status.NO_DEPOSIT_CONTAINER);
            return;
        }
        release(output);
        output.beginDepositView();
        enter(Phase.DEPOSIT_RELEASE);
    }

    private void tickDepositRelease(Output output) {
        release(output);
        if (phaseTicks < DEPOSIT_RELEASE_TICKS) {
            return;
        }
        if (output.aimAtDeposit()) {
            output.openDepositContainer();
            enter(Phase.DEPOSIT_OPEN);
        } else if (phaseTicks >= DEPOSIT_OPEN_TIMEOUT_TICKS) {
            stop(output, Status.DEPOSIT_UNREACHABLE);
        }
    }

    private void tickDepositOpen(boolean containerOpen, Output output) {
        if (containerOpen) {
            nextDepositSlot = 0;
            depositProgress = false;
            enter(Phase.DEPOSIT_TRANSFER);
            // The server sends the container before it answers the click (ServerPlayer.java:1406,
            // ServerGamePacketListenerImpl.java:302), so an answer without one is final.
        } else if (phaseTicks
                >= (output.isAwaitingServer() ? SERVER_SILENCE_TIMEOUT_TICKS : DEPOSIT_OPEN_TIMEOUT_TICKS)) {
            stop(output, Status.DEPOSIT_UNREACHABLE);
        }
    }

    private void tickDepositTransfer(boolean containerOpen, InventoryView inventory, Output output) {
        if (!containerOpen) {
            stop(output, Status.DEPOSIT_INTERRUPTED);
            return;
        }
        if (phaseTicks < DEPOSIT_SYNC_TICKS) {
            return;
        }
        // At most one shift-click per tick, with a fresh screen and interruption check between clicks.
        while (nextDepositSlot < InventoryView.SIZE) {
            int slot = nextDepositSlot++;
            String id = reserved[slot] ? null : inventory.itemId(slot);
            depositedIds[slot] = id;
            if (id != null) {
                depositedCounts[slot] = inventory.count(slot);
                output.depositSlot(slot);
                // Local clicks apply before incoming drops can refill the same stack.
                depositProgress |= stackShrank(inventory, slot);
                return;
            }
        }
        enter(Phase.DEPOSIT_VERIFY);
    }

    private void tickDepositVerify(boolean containerOpen, InventoryView inventory, Output output) {
        if (!containerOpen) {
            stop(output, Status.DEPOSIT_INTERRUPTED);
            return;
        }
        depositProgress |= depositMadeProgress(inventory);
        if (phaseTicks < DEPOSIT_VERIFY_TICKS) {
            return;
        }
        output.closeContainer();
        enter(Phase.DEPOSIT_RETURN);
    }

    private void tickDepositReturn(Output output) {
        if (output.restoreView()) {
            output.endDepositView();
            enter(Phase.SETTLE);
            if (!depositProgress) {
                stop(output, Status.DEPOSIT_FULL);
            }
        } else if (phaseTicks >= DEPOSIT_OPEN_TIMEOUT_TICKS) {
            stop(output, Status.DEPOSIT_INTERRUPTED);
        }
    }

    /**
     * The container is full when no deposited stack shrank. Free space is no measure: items still in
     * flight are picked up into the emptied slots while the container is open.
     */
    private boolean depositMadeProgress(InventoryView inventory) {
        for (int slot = 0; slot < InventoryView.SIZE; slot++) {
            if (depositedIds[slot] != null && stackShrank(inventory, slot)) {
                return true;
            }
        }
        return false;
    }

    private boolean stackShrank(InventoryView inventory, int slot) {
        return !depositedIds[slot].equals(inventory.itemId(slot)) || inventory.count(slot) < depositedCounts[slot];
    }

    private void applyHeldInputs(Output output) {
        if (macro == Macro.PEBBLE) {
            output.setSneak(true);
            output.setVeinKey(false);
        } else {
            sneakTapDown = !sneakTapDown;
            output.setSneak(sneakTapDown);
            output.setVeinKey(true);
        }
    }

    private void stop(Output output, Status status) {
        Macro stopped = macro;
        if (phase == Phase.DEPOSIT_TRANSFER || phase == Phase.DEPOSIT_VERIFY) {
            output.closeContainer();
        }
        if (isDepositing()) {
            output.endDepositView();
        }
        macro = null;
        enter(Phase.RUNNING);
        compactedTotals.clear();
        release(output);
        if (status != null) {
            output.status(status, stopped);
        }
    }

    private static void release(Output output) {
        output.setSneak(false);
        output.setVeinKey(false);
    }

    private void enter(Phase next) {
        phase = next;
        phaseTicks = 0;
    }

    /**
     * Storage the macro fills: the pebble macro keeps the hotbar clear, so only unreserved main
     * inventory slots count; the crop macro counts every unreserved slot.
     */
    private int freeStorageSlots(InventoryView inventory) {
        int free = 0;
        for (int slot = firstStorageSlot(); slot < InventoryView.SIZE; slot++) {
            if (!reserved[slot] && inventory.itemId(slot) == null) {
                free++;
            }
        }
        return free;
    }

    private int firstFreeStorageSlot(InventoryView inventory) {
        for (int slot = firstStorageSlot(); slot < InventoryView.SIZE; slot++) {
            if (!reserved[slot] && inventory.itemId(slot) == null) {
                return slot;
            }
        }
        throw new IllegalStateException("No free storage slot");
    }

    private int firstStorageSlot() {
        return macro == Macro.PEBBLE ? InventoryView.HOTBAR_SIZE : 0;
    }

    private int unreservedTotal(InventoryView inventory, String id) {
        int total = 0;
        for (int slot = 0; slot < InventoryView.SIZE; slot++) {
            if (!reserved[slot] && id.equals(inventory.itemId(slot))) {
                total += inventory.count(slot);
            }
        }
        return total;
    }

    static int menuSlot(int inventorySlot) {
        return inventorySlot < InventoryView.HOTBAR_SIZE ? HOTBAR_MENU_OFFSET + inventorySlot : inventorySlot;
    }

    public Macro activeMacro() {
        return macro;
    }

    public boolean isDepositing() {
        return macro != null && phase != Phase.RUNNING && phase != Phase.SETTLE;
    }

    private enum Phase {
        RUNNING,
        SETTLE,
        DEPOSIT_RELEASE,
        DEPOSIT_OPEN,
        DEPOSIT_TRANSFER,
        DEPOSIT_VERIFY,
        DEPOSIT_RETURN
    }

    public enum ClickKind {
        PICKUP,
        QUICK_MOVE,
        QUICK_CRAFT
    }

    public enum Status {
        STARTED,
        STARTED_WITHOUT_CONTAINER,
        STOPPED,
        HAND_NOT_EMPTY,
        NOT_ENOUGH_SPACE,
        NO_DEPOSIT_CONTAINER,
        DEPOSIT_UNREACHABLE,
        DEPOSIT_INTERRUPTED,
        DEPOSIT_FULL
    }

    public interface Output {
        void setSneak(boolean down);

        void setVeinKey(boolean down);

        /** Right-clicks once, as a physical use-key press would. */
        void use();

        /** Clicks a slot of the player's own inventory menu. */
        void click(int menuSlot, int button, ClickKind kind);

        /** Shift-clicks an inventory slot into the open deposit container. */
        void depositSlot(int inventorySlot);

        boolean hasDepositContainer();

        void beginDepositView();

        boolean depositInterrupted();

        /** Advances the turn; true only once the live crosshair hits the selected container. */
        boolean aimAtDeposit();

        void openDepositContainer();

        /** Advances the return turn; true when gameplay can resume. */
        boolean restoreView();

        /** Releases the saved view, restoring it on failure unless the player took control. */
        void endDepositView();

        /** Whether the server has yet to process the click that opens the deposit container. */
        boolean isAwaitingServer();

        void closeContainer();

        void status(Status status, Macro macro);
    }
}
