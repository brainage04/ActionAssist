package io.github.brainage04.actionassist;

import io.github.brainage04.actionassist.client.ClientRuntime;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * ATM10 To the Sky runs on Minecraft 1.21.1, so the film and the pictures play its part: sneaking clicks on dirt give
 * items that stand in for its pebbles, sneaking grows the wheat, and a click harvests the whole field while the
 * vein-mining key is down.
 */
final class PackStandIn {
    static final List<Item> COMPACTED = List.of(
            Items.CLAY, Items.SNOW_BLOCK, Items.QUARTZ_BLOCK, Items.AMETHYST_BLOCK, Items.HONEYCOMB_BLOCK);
    static final int PEBBLE_RUN = 8;
    static final int FIELD_RADIUS = 2;
    static final int FIELD_SIZE = (2 * FIELD_RADIUS + 1) * (2 * FIELD_RADIUS + 1);

    static final List<Item> PEBBLES =
            List.of(Items.CLAY_BALL, Items.SNOWBALL, Items.QUARTZ, Items.AMETHYST_SHARD, Items.HONEYCOMB);

    private static volatile BlockPos dirt;
    private static volatile BlockPos field;
    private static int pebbles;
    private static boolean wasCrouching;

    private PackStandIn() {}

    static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) ->
                hand == InteractionHand.MAIN_HAND && useBlock(player, level, hit.getBlockPos())
                        ? InteractionResult.SUCCESS
                        : InteractionResult.PASS);
        ServerTickEvents.END_SERVER_TICK.register(PackStandIn::growWhenSneaking);
    }

    static BlockPos dirt() {
        return dirt;
    }

    static BlockPos field() {
        return field;
    }

    static void restartPebbles() {
        pebbles = 0;
    }

    static void placeDirt(final ServerLevel level, final BlockPos pos) {
        dirt = pos.immutable();
        level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
    }

    static void placeField(final ServerLevel level, final BlockPos centre) {
        field = centre.immutable();
        for (final BlockPos crop : crops()) {
            level.setBlockAndUpdate(
                    crop.below(), Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
        }
        plant(level, 0);
    }

    private static Iterable<BlockPos> crops() {
        return BlockPos.betweenClosed(
                field.offset(-FIELD_RADIUS, 0, -FIELD_RADIUS), field.offset(FIELD_RADIUS, 0, FIELD_RADIUS));
    }

    static void plant(final Level level, final int age) {
        for (final BlockPos crop : crops()) {
            level.setBlockAndUpdate(crop, ((CropBlock) Blocks.WHEAT).getStateForAge(age));
        }
    }

    /** The pack's part of a click. Returns whether it took the click. */
    private static boolean useBlock(final Player player, final Level level, final BlockPos pos) {
        if (level.isClientSide()) {
            return false;
        }
        if (pos.equals(dirt)) {
            if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
                return false;
            }
            give(player, new ItemStack(PEBBLES.get(pebbles++ / PEBBLE_RUN % PEBBLES.size())));
            return true;
        }
        if (!(level.getBlockState(pos).getBlock() instanceof CropBlock)) {
            return false;
        }
        final boolean isVein = KeyMapping.get(ClientRuntime.settingsFile().settings().veinMineKey()).isDown();
        boolean harvested = false;
        for (final BlockPos crop : crops()) {
            final BlockState state = level.getBlockState(crop);
            if ((isVein || crop.equals(pos)) && state.getBlock() instanceof CropBlock block && block.isMaxAge(state)) {
                level.setBlockAndUpdate(crop, block.getStateForAge(0));
                give(player, new ItemStack(Items.WHEAT));
                harvested = true;
            }
        }
        return harvested;
    }

    private static void give(final Player player, final ItemStack stack) {
        player.getInventory().add(stack);
    }

    /** Each sneak grows the field by one stage, as Squat Grow does in the pack. */
    private static void growWhenSneaking(final MinecraftServer server) {
        for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
            final boolean crouching = player.isCrouching();
            if (crouching && !wasCrouching && field != null && player.blockPosition().closerThan(field, 5.0D)) {
                for (final BlockPos crop : crops()) {
                    final BlockState state = player.level().getBlockState(crop);
                    if (state.getBlock() instanceof CropBlock block && !block.isMaxAge(state)) {
                        player.level().setBlockAndUpdate(crop, block.getStateForAge(block.getAge(state) + 1));
                    }
                }
            }
            wasCrouching = crouching;
        }
    }
}
