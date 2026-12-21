package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.EntityHitResult;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Snowball.class)
abstract class CustomSnowballMixin {
    @Inject(method = "onHitEntity", at = @At("HEAD"))
    private void radlink$onHitEntity(EntityHitResult hit, CallbackInfo callback) {
        Snowball projectile = (Snowball) (Object) this;
        if (projectile.level() instanceof ServerLevel level) {
            FabricScriptEventHandler.onProjectileHit(level, projectile.getItem(),
                hit.getEntity().blockPosition(), hit.getEntity());
        }
    }
}