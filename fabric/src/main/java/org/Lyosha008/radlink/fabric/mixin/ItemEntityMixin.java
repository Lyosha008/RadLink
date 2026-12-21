package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
    @Unique private ItemStack radlink$pickupStack = ItemStack.EMPTY;
    @Unique private int radlink$pickupCount;

    @Inject(method = "playerTouch", at = @At("HEAD"))
    private void radlink$beforePickup(Player player, CallbackInfo callback) {
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        radlink$pickupStack = itemEntity.getItem().copy();
        radlink$pickupCount = itemEntity.getItem().getCount();
    }

    @Inject(method = "playerTouch", at = @At("RETURN"))
    private void radlink$afterPickup(Player player, CallbackInfo callback) {
        ItemEntity itemEntity = (ItemEntity) (Object) this;
        if (player instanceof ServerPlayer serverPlayer && !radlink$pickupStack.isEmpty()
            && (itemEntity.isRemoved() || itemEntity.getItem().getCount() < radlink$pickupCount)) {
            FabricScriptEventHandler.onItemPickup(serverPlayer, radlink$pickupStack);
        }
        radlink$pickupStack = ItemStack.EMPTY;
        radlink$pickupCount = 0;
    }
}