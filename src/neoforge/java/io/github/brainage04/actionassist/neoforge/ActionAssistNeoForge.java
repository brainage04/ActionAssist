package io.github.brainage04.actionassist.neoforge;

import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.client.ActionAssistKeys;
import io.github.brainage04.actionassist.client.ClientRuntime;
import io.github.brainage04.actionassist.client.ConfigCommand;
import io.github.brainage04.actionassist.client.KeyMappingFactory;
import net.minecraft.commands.CommandSourceStack;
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
    private final ActionAssistKeys keys = KeyMappingFactory.create();

    public ActionAssistNeoForge(IEventBus modBus) {
        ClientRuntime.initialize(FMLPaths.CONFIGDIR.get(), keys);
        modBus.addListener(this::registerKeyMappings);
        NeoForge.EVENT_BUS.addListener(this::registerClientCommands);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onGameShuttingDown);
    }

    private void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(keys.pebbleMacro());
        event.register(keys.cropMacro());
        event.register(keys.selectContainer());
    }

    private void registerClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(ConfigCommand.<CommandSourceStack>create(
                (source, message) -> source.sendSuccess(() -> message, false)));
    }

    private void onClientTick(ClientTickEvent.Post event) {
        ClientRuntime.tick(net.minecraft.client.Minecraft.getInstance());
    }

    private void onGameShuttingDown(GameShuttingDownEvent event) {
        ClientRuntime.shutdown();
    }
}
