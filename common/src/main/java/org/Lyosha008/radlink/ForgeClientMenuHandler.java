package org.Lyosha008.radlink;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ForgeClientMenuHandler {
    private ForgeClientMenuHandler() {}

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof TitleScreen screen)) return;
        boolean enabled;
        try {
            enabled = RadlinkConfig.IS_MENU_CHANGE.get();
        } catch (Exception ignored) {
            return;
        }

        ClientMenuHandler.onScreenInit(screen, enabled, resolveMenuContentDirectory(), widget -> event.addListener(widget));
        if (enabled && ClientMenuHandler.shouldHideSplash()) {
            try {
                Field splashField = ObfuscationReflectionHelper.findField(TitleScreen.class, "splash");
                splashField.setAccessible(true);
                splashField.set(screen, null);
            } catch (Exception ignored) {}
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof TitleScreen screen)) return;
        boolean enabled;
        try {
            enabled = RadlinkConfig.IS_MENU_CHANGE.get();
        } catch (Exception ignored) {
            return;
        }
        if (ClientMenuHandler.renderTitleScreen(screen, event.getGuiGraphics(), event.getMouseX(),
            event.getMouseY(), event.getPartialTick(), enabled)) {
            event.setCanceled(true);
        }
    }

    private static Path resolveMenuContentDirectory() {
        Minecraft minecraft = Minecraft.getInstance();
        Path gameDir = minecraft.gameDirectory.toPath();
        String configTarget = StartupContentPack.getConfiguredServerAddress();
        if (!configTarget.isBlank()) {
            return StartupContentPack.resolveConfiguredContentDirectory(
                gameDir, configTarget, StartupContentPack.getDownloadedDirectory());
        }

        Path activeWorldDir = Radlink.resolveWorldDataDir();
        if (activeWorldDir != null) return activeWorldDir;

        Path savesDir = gameDir.resolve("saves");
        if (Files.exists(savesDir)) {
            try (var stream = Files.list(savesDir)) {
                return stream.filter(Files::isDirectory)
                    .max((first, second) -> Long.compare(first.toFile().lastModified(), second.toFile().lastModified()))
                    .map(path -> path.resolve("radlink"))
                    .orElse(null);
            } catch (Exception exception) {
                System.err.println("[RadLink] Error searching for save: " + exception.getMessage());
            }
        }
        return null;
    }
}