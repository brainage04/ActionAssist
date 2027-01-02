package io.github.brainage04.actionassist.forge;

import io.github.brainage04.actionassist.ActionAssist;
import io.github.brainage04.actionassist.client.ActionAssistKeys;
import io.github.brainage04.actionassist.client.ClientRuntime;
import io.github.brainage04.actionassist.client.ConfigCommand;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(ActionAssist.MOD_ID)
public final class ActionAssistForge {
    public ActionAssistForge() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        ClientRuntime.initialize(FMLPaths.CONFIGDIR.get());
        RegisterKeyMappingsEvent.BUS.addListener(event -> ActionAssistKeys.ALL.forEach(event::register));
        RegisterClientCommandsEvent.BUS.addListener(
                event -> event.getDispatcher().register(
                        ConfigCommand.create((source, message) -> source.sendSuccess(() -> message, false))));
        TickEvent.ClientTickEvent.Post.BUS.addListener(event -> ClientRuntime.tick(Minecraft.getInstance()));
        GameShuttingDownEvent.BUS.addListener(event -> ClientRuntime.shutdown());
    }
}
