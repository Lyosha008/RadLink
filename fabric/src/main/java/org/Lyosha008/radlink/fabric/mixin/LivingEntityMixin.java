package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Unique private ItemStack radlink$consumedItem = ItemStack.EMPTY;

    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void radlink$beforeConsume(CallbackInfo callback) {
        radlink$consumedItem = ((LivingEntity) (Object) this).getUseItem().copy();
    }

    @Inject(method = "completeUsingItem", at = @At("RETURN"))
    private void radlink$afterConsume(CallbackInfo callback) {
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity instanceof ServerPlayer player && !radlink$consumedItem.isEmpty()) {
            FabricScriptEventHandler.onItemEaten(player, radlink$consumedItem);
        }
        radlink$consumedItem = ItemStack.EMPTY;
    }
}