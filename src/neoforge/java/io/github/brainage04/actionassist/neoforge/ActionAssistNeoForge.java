package io.github.brainage04.actionassist.neoforge;

import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.client.ActionAssistKeys;
import io.github.brainage04.actionassist.client.ClientRuntime;
import io.github.brainage04.actionassist.client.ConfigCommand;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

@Mod(ActionAssist.MOD_ID)
public final class ActionAssistNeoForge {
    public ActionAssistNeoForge(IEventBus modBus) {
        ClientRuntime.initialize(FMLPaths.CONFIGDIR.get());
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> ActionAssistKeys.ALL.forEach(event::register));
        NeoForge.EVENT_BUS.addListener(
                RegisterClientCommandsEvent.class,
                event -> event.getDispatcher().register(
                        ConfigCommand.create((source, message) -> source.sendSuccess(() -> message, false))));
        NeoForge.EVENT_BUS.addListener(
                ClientTickEvent.Post.class, event -> ClientRuntime.tick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(GameShuttingDownEvent.class, event -> ClientRuntime.shutdown());
    }
}
