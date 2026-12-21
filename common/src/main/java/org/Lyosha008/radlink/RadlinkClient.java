package org.Lyosha008.radlink;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModLoadingContext;

public final class RadlinkClient {
    private RadlinkClient() {}

    public static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(
            ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new ConfigScreenHandler.ConfigScreenFactory(RadlinkConfigScreen::new)
        );
    }

    public static String resolveTextForCurrentPlayer(String text) {
        return ClientTextResolver.resolve(text, Minecraft.getInstance().player, Radlink.loadWorldVariables());
    }

    public static void refreshCreativeTab() {
        Minecraft minecraft = Minecraft.getInstance();
        CreativeModeTab.ItemDisplayParameters parameters = minecraft.player != null
            ? new CreativeModeTab.ItemDisplayParameters(
                minecraft.player.connection.enabledFeatures(),
                minecraft.player.canUseGameMasterBlocks(),
                minecraft.player.level().registryAccess()
            )
            : new CreativeModeTab.ItemDisplayParameters(
                FeatureFlags.DEFAULT_FLAGS,
                false,
                RegistryAccess.EMPTY
            );
        Radlink.RADLINK_TAB.get().buildContents(parameters);
        CreativeModeTabs.tabs();
    }

    public static void reloadResources() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.reloadResourcePacks().whenComplete((ignored, error) ->
            minecraft.execute(() -> {
                ClientMenuHandler.reloadCustomGuis();
                InGameOverlay.reloadCustomGuis();
                if (minecraft.screen instanceof TitleScreen titleScreen) {
                    titleScreen.resize(
                        minecraft,
                        minecraft.getWindow().getGuiScaledWidth(),
                        minecraft.getWindow().getGuiScaledHeight()
                    );
                }
                if (minecraft.player == null) {
                    return;
                }
                if (error == null) {
                    minecraft.player.displayClientMessage(
                        Component.literal("[RadLink] Client resources and user GUIs have been reloaded.."),
                        false
                    );
                } else {
                    minecraft.player.displayClientMessage(
                        Component.literal("[RadLink] Error restarting client resources: "
                            + error.getMessage()),
                        false
                    );
                }
            })
        );
    }
}
