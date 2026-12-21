package org.Lyosha008.radlink.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.javafmlmod.FMLJavaModLoadingContext;
import net.neoforged.fml.loading.FMLEnvironment;
import org.Lyosha008.radlink.RadlinkCommon;

@Mod(RadlinkCommon.MOD_ID)
public final class RadlinkNeoForge {
    public RadlinkNeoForge() {
        RadlinkCommon.initialize();
        NeoForgeRadlinkNetwork.register();
        NeoForgeCustomContentRegistry.register(FMLJavaModLoadingContext.get().getModEventBus());
        NeoForgeScriptRuntime.install();
        NeoForgeEventHandlers.registerAll();
        if (FMLEnvironment.dist == Dist.CLIENT) {
            NeoForgeClientSetup.registerConfigScreen();
        }
    }
}