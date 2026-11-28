package org.Lyosha008.radlink;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CraftHandler {
    @SubscribeEvent
    public static void onItemCraft(PlayerEvent.ItemCraftedEvent event) {
        net.minecraft.world.entity.player.Player p = event.getEntity();
        if (p == null || !(p instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;

        ItemStack craftedStack = event.getCrafting();
        ScriptEngine.processCraftScripts(player, craftedStack);
    }
}
