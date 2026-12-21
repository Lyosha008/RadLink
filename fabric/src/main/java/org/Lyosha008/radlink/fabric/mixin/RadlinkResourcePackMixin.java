package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.packs.repository.Pack;
import org.Lyosha008.radlink.fabric.FabricClientContentPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Pack.class)
abstract class RadlinkResourcePackMixin {
    @Inject(method = "isRequired", at = @At("HEAD"), cancellable = true)
    private void radlink$requireActiveResourcePack(CallbackInfoReturnable<Boolean> callback) {
        Pack pack = (Pack) (Object) this;
        if (FabricClientContentPacks.isRequiredPack(pack.getId())) {
            callback.setReturnValue(true);
        }
    }
}