package org.Lyosha008.radlink.neoforge;

import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.ConfigScreenHandler;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

final class NeoForgeClientSetup {
    private NeoForgeClientSetup() {
    }

    static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new ConfigScreenHandler.ConfigScreenFactory(NeoForgeConfigScreen::new));
        NeoForge.EVENT_BUS.addListener(NeoForgeClientMenuHandler::onScreenInit);
        NeoForge.EVENT_BUS.addListener(NeoForgeClientMenuHandler::onScreenRenderPre);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
            NeoForgeContentSyncClient.removeTransfer(event.getConnection()));
    }
}
