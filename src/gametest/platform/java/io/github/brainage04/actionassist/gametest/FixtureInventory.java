package io.github.brainage04.actionassist.gametest;

import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Same free space in the recorded and sentinel layouts. Neither provides any harvested items. */
final class FixtureInventory {
    static final boolean RECORDING = !System.getenv().getOrDefault("CLIENT_GAMETEST_RECORDING_START_SIGNAL", "").isBlank();
    private static final List<Item> TOOLS = List.of(
            Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_HOE, Items.WATER_BUCKET, Items.TORCH, Items.BREAD);
    private static final List<Item> SUPPLIES = List.of(
            Items.OAK_LOG, Items.OAK_PLANKS, Items.OAK_SLAB, Items.OAK_STAIRS, Items.OAK_FENCE, Items.OAK_FENCE_GATE,
            Items.OAK_TRAPDOOR, Items.OAK_DOOR, Items.LADDER, Items.STONE_BRICKS, Items.CRAFTING_TABLE, Items.FURNACE,
            Items.CHEST, Items.BARREL, Items.HOPPER, Items.COMPOSTER, Items.GLASS, Items.DIRT, Items.GRASS_BLOCK,
            Items.OAK_SAPLING, Items.BONE_MEAL, Items.HAY_BLOCK, Items.BEETROOT_SEEDS, Items.CARROT, Items.POTATO,
            Items.MELON_SEEDS, Items.PUMPKIN_SEEDS);

    private final ItemStack[] reserved = new ItemStack[36];

    FixtureInventory(boolean pebbles, int freeSlots) {
        if (RECORDING) {
            // Both shots start with the same tools at the right of the hotbar. The planting
            // supplies occupy the last main slots only in the crop scene.
            for (int slot = 3; slot < 9; slot++) {
                reserved[slot] = new ItemStack(TOOLS.get(slot - 3));
            }
            for (int slot = 9; slot < (pebbles ? 36 - freeSlots : 36); slot++) {
                reserved[slot] = new ItemStack(SUPPLIES.get(slot - 9), 16);
            }
        } else if (pebbles) {
            reserved[8] = new ItemStack(Items.WOODEN_SHOVEL);
            for (int slot = 9; slot < 36 - freeSlots; slot++) {
                reserved[slot] = new ItemStack(Items.PAPER);
            }
        } else {
            for (int slot = 1; slot <= 36 - freeSlots; slot++) {
                reserved[slot] = new ItemStack(Items.PAPER);
            }
        }
    }

    void prepare(Inventory inventory) {
        inventory.clearContent();
        for (int slot = 0; slot < reserved.length; slot++) {
            if (reserved[slot] != null) {
                inventory.setItem(slot, reserved[slot].copy());
            }
        }
    }

    void assertReserved(Inventory inventory) {
        for (int slot = 0; slot < reserved.length; slot++) {
            ItemStack expected = reserved[slot];
            if (expected != null) {
                ItemStack actual = inventory.getItem(slot);
                if (!actual.is(expected.getItem()) || actual.getCount() != expected.getCount()) {
                    throw new AssertionError("Expected " + expected + " in reserved slot " + slot + ", found " + actual);
                }
            }
        }
    }
}
