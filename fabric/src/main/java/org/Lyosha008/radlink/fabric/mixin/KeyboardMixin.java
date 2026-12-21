package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.client.KeyboardHandler;
import org.Lyosha008.radlink.fabric.FabricScriptNetworkingClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardMixin {
    @Inject(method = "keyPress", at = @At("TAIL"))
    private void radlink$onKey(long window, int key, int scanCode, int action, int modifiers, CallbackInfo callback) {
        if (key == GLFW.GLFW_KEY_UNKNOWN || action == GLFW.GLFW_REPEAT) return;
        FabricScriptNetworkingClient.sendKeyState(FabricScriptNetworkingClient.keyboardKeyName(key, scanCode),
            action == GLFW.GLFW_PRESS);
    }
}