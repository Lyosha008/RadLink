package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
    @Inject(method = "drop", at = @At("RETURN"))
    private void radlink$onDrop(ItemStack stack, boolean dropAround,
                                CallbackInfoReturnable<ItemEntity> callback) {
        if ((Object) this instanceof ServerPlayer player && callback.getReturnValue() != null) {
            FabricScriptEventHandler.onItemDrop(player, callback.getReturnValue().getItem());
        }
    }
}