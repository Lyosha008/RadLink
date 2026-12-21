package org.Lyosha008.radlink.fabric;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.Lyosha008.radlink.ScriptEngine;

public final class FabricScriptNetworking {
    static final ResourceLocation GUI_OPEN = new ResourceLocation("radlink", "script_gui_open");
    static final ResourceLocation KEY_STATE = new ResourceLocation("radlink", "script_key_state");
    static final ResourceLocation CLIENT_RELOAD = new ResourceLocation("radlink", "client_reload");

    private FabricScriptNetworking() {}

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(GUI_OPEN, (server, player, handler, buffer, responseSender) -> {
            String guiType = buffer.readUtf(32);
            server.execute(() -> ScriptEngine.processGuiOpenScripts(player, guiType));
        });
        ServerPlayNetworking.registerGlobalReceiver(KEY_STATE, (server, player, handler, buffer, responseSender) -> {
            String key = buffer.readUtf(64);
            boolean pressed = buffer.readBoolean();
            server.execute(() -> org.Lyosha008.radlink.KeyPressTracker.updateKeyPress(player, key, pressed));
        });
    }

    public static void sendClientReload(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, CLIENT_RELOAD)) {
            ServerPlayNetworking.send(player, CLIENT_RELOAD, PacketByteBufs.create());
        }
    }

}