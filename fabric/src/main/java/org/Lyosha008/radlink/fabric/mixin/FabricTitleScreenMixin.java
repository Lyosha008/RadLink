package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.Lyosha008.radlink.ClientMenuHandler;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class FabricTitleScreenMixin {
    @Shadow @Final @Mutable private SplashRenderer splash;

    @Inject(method = "init", at = @At("TAIL"))
    private void radlink$initializeMenuCustomization(CallbackInfo callbackInfo) {
        TitleScreen screen = (TitleScreen) (Object) this;
        boolean enabled = FabricContentConfig.isMenuBackgroundEnabled();
        ClientMenuHandler.onScreenInit(screen, enabled, FabricContentConfig.getContentDirectory(),
            widget -> ((ScreenAccessor) (Object) screen).radlink$addRenderableWidget(widget));
        if (enabled && ClientMenuHandler.shouldHideSplash()) {
            splash = null;
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void radlink$renderMenuCustomization(GuiGraphics graphics, int mouseX, int mouseY,
                                                 float partialTick, CallbackInfo callbackInfo) {
        TitleScreen screen = (TitleScreen) (Object) this;
        if (ClientMenuHandler.renderTitleScreen(screen, graphics, mouseX, mouseY, partialTick,
            FabricContentConfig.isMenuBackgroundEnabled())) {
            callbackInfo.cancel();
        }
    }
}