package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.client.MouseHandler;
import org.Lyosha008.radlink.fabric.FabricScriptNetworkingClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onPress", at = @At("TAIL"))
    private void radlink$onMouseButton(long window, int button, int action, int modifiers, CallbackInfo callback) {
        if (button < 0 || button > 7 || action == GLFW.GLFW_REPEAT) return;
        FabricScriptNetworkingClient.sendKeyState("m" + (button + 1), action == GLFW.GLFW_PRESS);
    }

    @Inject(method = "onScroll", at = @At("TAIL"))
    private void radlink$onScroll(long window, double xOffset, double yOffset, CallbackInfo callback) {
        if (yOffset > 0) FabricScriptNetworkingClient.sendKeyState("scroll_up", true);
        if (yOffset < 0) FabricScriptNetworkingClient.sendKeyState("scroll_down", true);
        if (xOffset > 0) FabricScriptNetworkingClient.sendKeyState("scroll_right", true);
        if (xOffset < 0) FabricScriptNetworkingClient.sendKeyState("scroll_left", true);
    }
}