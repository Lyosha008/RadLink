package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.EntityHitResult;
import org.Lyosha008.radlink.fabric.content.mob.FabricCustomMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
abstract class FishingHookMixin {
    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void radlink$preventFishing(EntityHitResult hit, CallbackInfo callback) {
        if (hit.getEntity() instanceof FabricCustomMob mob && !mob.getDefinition().canBeFished) {
            callback.cancel();
        }
    }
}