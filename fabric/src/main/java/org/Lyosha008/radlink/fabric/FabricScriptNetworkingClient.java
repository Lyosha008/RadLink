package org.Lyosha008.radlink.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public final class FabricScriptNetworkingClient {
    private FabricScriptNetworkingClient() {}

    public static void registerClient() {
        ClientPlayNetworking.registerGlobalReceiver(FabricScriptNetworking.CLIENT_RELOAD,
            (client, handler, buffer, responseSender) -> client.execute(() -> {
                FabricHudOverlay.reload();
                client.reloadResourcePacks().whenComplete((unused, failure) -> {
                    if (failure != null) {
                        client.execute(() -> client.gui.getChat().addMessage(
                            Component.literal("[RadLink] Client resource reload failed.")));
                    }
                });
            }));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            String guiType = guiType(screen);
            if (guiType != null && ClientPlayNetworking.canSend(FabricScriptNetworking.GUI_OPEN)) {
                FriendlyByteBuf buffer = PacketByteBufs.create();
                buffer.writeUtf(guiType, 32);
                ClientPlayNetworking.send(FabricScriptNetworking.GUI_OPEN, buffer);
            }
        });
    }

    public static void sendKeyState(String key, boolean pressed) {
        if (!ClientPlayNetworking.canSend(FabricScriptNetworking.KEY_STATE)) return;
        FriendlyByteBuf buffer = PacketByteBufs.create();
        buffer.writeUtf(key, 64);
        buffer.writeBoolean(pressed);
        ClientPlayNetworking.send(FabricScriptNetworking.KEY_STATE, buffer);
    }

    public static String keyboardKeyName(int key, int scanCode) {
        String name = InputConstants.getKey(key, scanCode).getName();
        if (name.startsWith("key.keyboard.")) name = name.substring("key.keyboard.".length());
        return name.replace('.', '_').replace('-', '_');
    }

    private static String guiType(Screen screen) {
        if (screen instanceof AnvilScreen) return "anvil";
        if (screen instanceof BeaconScreen) return "beacon";
        if (screen instanceof BrewingStandScreen) return "brewing_stand";
        if (screen instanceof CartographyTableScreen) return "cartography_table";
        if (screen instanceof CraftingScreen) return "crafting_table";
        if (screen instanceof EnchantmentScreen) return "enchanting_table";
        if (screen instanceof BlastFurnaceScreen) return "blast_furnace";
        if (screen instanceof FurnaceScreen) return "furnace";
        if (screen instanceof GrindstoneScreen) return "grindstone";
        if (screen instanceof HopperScreen) return "hopper";
        if (screen instanceof HorseInventoryScreen) return "horse";
        if (screen instanceof InventoryScreen) return "inventory";
        if (screen instanceof LecternScreen) return "lectern";
        if (screen instanceof LoomScreen) return "loom";
        if (screen instanceof MerchantScreen) return "merchant";
        if (screen instanceof ShulkerBoxScreen) return "shulker_box";
        if (screen instanceof SmithingScreen) return "smithing_table";
        if (screen instanceof SmokerScreen) return "smoker";
        if (screen instanceof StonecutterScreen) return "stonecutter";
        if (screen instanceof ContainerScreen) return "chest";
        return screen instanceof AbstractContainerScreen<?> ? "other" : null;
    }

}