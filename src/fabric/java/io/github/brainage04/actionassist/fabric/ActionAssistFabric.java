package io.github.brainage04.actionassist.fabric;

import io.github.brainage04.actionassist.client.ActionAssistKeys;
import io.github.brainage04.actionassist.client.ClientRuntime;
import io.github.brainage04.actionassist.client.ConfigCommand;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class ActionAssistFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ActionAssistKeys.ALL.forEach(KeyRegistration::register);
        ClientRuntime.initialize(FabricLoader.getInstance().getConfigDir());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ConfigCommand.create(FabricClientCommandSource::sendFeedback)));
        ClientTickEvents.END_CLIENT_TICK.register(ClientRuntime::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ClientRuntime.shutdown());
    }
}
