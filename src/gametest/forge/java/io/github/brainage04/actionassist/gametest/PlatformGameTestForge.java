package io.github.brainage04.actionassist.gametest;

import io.github.brainage04.actionassist.ActionAssist;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Connects {@link PlatformScenario} to Forge's client tick, server tick, and block-use events. */
@Mod.EventBusSubscriber(modid = ActionAssist.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class PlatformGameTestForge {
    private PlatformGameTestForge() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        PlatformScenario.clientTick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        PlatformScenario.serverTick(event.server());
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        PlatformScenario.useBlock(event.getEntity(), event.getPos(), event.getHand() == InteractionHand.MAIN_HAND);
    }

    @SubscribeEvent(priority = Priority.LOWEST)
    public static void onGameShuttingDown(GameShuttingDownEvent event) {
        PlatformScenario.verifyLoaderShutdown(Minecraft.getInstance());
    }
}
