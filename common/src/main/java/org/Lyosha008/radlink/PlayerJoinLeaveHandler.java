package org.Lyosha008.radlink;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerJoinLeaveHandler {
    @SubscribeEvent
    public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
        ServerPlayer player = (ServerPlayer) event.getEntity();
        List<RadlinkConfigValidator.ValidationError> errors = RadlinkConfigValidator.validate(
            player.getServer().getWorldPath(LevelResource.ROOT).resolve("radlink"));
        if (!errors.isEmpty()) {
            player.sendSystemMessage(Component.literal(
                "[RadLink] Configuration errors found: " + errors.size() + ". First:"
            ));
            int shown = Math.min(errors.size(), 5);
            for (int index = 0; index < shown; index++) {
                player.sendSystemMessage(Component.literal(
                    "[RadLink] " + errors.get(index).format()
                ));
            }
            if (errors.size() > shown) {
                player.sendSystemMessage(Component.literal(
                    "[RadLink] Other errors: /radlink validate"
                ));
            }
        }
        ScriptEngine.processJoinScripts(player);
    }

    @SubscribeEvent
    public static void onPlayerLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        ServerPlayer player = (ServerPlayer) event.getEntity();
        ScriptEngine.processLeaveScripts(player);
        KeyPressTracker.onPlayerDisconnect(player);
    }
}
