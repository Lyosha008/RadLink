package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
abstract class ResultSlotMixin {
    @Inject(method = "onTake", at = @At("RETURN"))
    private void radlink$onCraft(Player player, ItemStack stack, CallbackInfo callback) {
        if (player instanceof ServerPlayer serverPlayer) FabricScriptEventHandler.onItemCraft(serverPlayer, stack);
    }
}