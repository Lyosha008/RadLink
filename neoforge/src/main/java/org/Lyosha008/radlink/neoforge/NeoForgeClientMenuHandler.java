package org.Lyosha008.radlink.neoforge;

import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.Lyosha008.radlink.ClientMenuHandler;

import java.lang.reflect.Field;

final class NeoForgeClientMenuHandler {
    private NeoForgeClientMenuHandler() {
    }

    static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof TitleScreen screen)) return;

        boolean enabled = NeoForgeCustomContentRegistry.isMenuCustomizationEnabled();
        ClientMenuHandler.onScreenInit(screen, enabled, NeoForgeCustomContentRegistry.resolveContentDirectory(),
            event::addListener);
        if (enabled && ClientMenuHandler.shouldHideSplash()) {
            try {
                Field splashField = TitleScreen.class.getDeclaredField("splash");
                splashField.setAccessible(true);
                splashField.set(screen, null);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }

    static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof TitleScreen screen)) return;

        boolean enabled = NeoForgeCustomContentRegistry.isMenuCustomizationEnabled();
        if (ClientMenuHandler.renderTitleScreen(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY(),
            event.getPartialTick(), enabled)) {
            event.setCanceled(true);
        }
    }
}
