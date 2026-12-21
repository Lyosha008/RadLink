package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void radlink$onPlace(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (!(context.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
            || !(context.getPlayer() instanceof ServerPlayer player)
            || !callback.getReturnValue().consumesAction()) return;

        var pos = context.getClickedPos();
        BlockState placedState = level.getBlockState(pos);
        if (!placedState.isAir()) FabricScriptEventHandler.onBlockPlace(player, placedState, pos);
    }
}