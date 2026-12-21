package org.Lyosha008.radlink;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class BlockBreakHandler {
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        net.minecraft.world.entity.player.Player p = event.getPlayer();
        if (p == null || !(p instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;

        Block block = event.getState().getBlock();
        ScriptEngine.processBlockBreakScripts(player, block, event.getPos());
    }
}
