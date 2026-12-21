package org.Lyosha008.radlink.fabric;

import net.fabricmc.api.ModInitializer;
import org.Lyosha008.radlink.fabric.content.FabricContentRegistry;
import org.Lyosha008.radlink.fabric.content.mob.FabricCustomMobDropHandler;

public final class RadlinkFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        FabricContentSync.registerServer();
        FabricContentPacks.registerServer();
        FabricCommandRegistry.register();
        FabricScriptRuntime.install();
        FabricScriptEventHandler.register();
        FabricScriptNetworking.registerServer();
        FabricCustomMobDropHandler.register();
        FabricContentRegistry.register();
    }
}