package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.Lyosha008.radlink.fabric.content.block.FabricCustomCropBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FarmBlock.class)
abstract class FarmlandBlockMixin {
    @Inject(method = "turnToDirt", at = @At("HEAD"), cancellable = true)
    private static void radlink$preventMobTrampling(Entity entity, BlockState state, Level level,
                                                    BlockPos pos, CallbackInfo callback) {
        if (entity instanceof Mob
            && level.getBlockState(pos.above()).getBlock() instanceof FabricCustomCropBlock crop
            && !crop.mobsCanTrample()) {
            callback.cancel();
        }
    }
}