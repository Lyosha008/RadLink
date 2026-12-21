package org.Lyosha008.radlink.fabric.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.phys.BlockHitResult;
import org.Lyosha008.radlink.fabric.FabricScriptEventHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Projectile.class)
abstract class SnowballMixin {
    @Inject(method = "onHitBlock", at = @At("HEAD"))
    private void radlink$onHitBlock(BlockHitResult hit, CallbackInfo callback) {
        Projectile projectile = (Projectile) (Object) this;
        if (projectile instanceof Snowball snowball && projectile.level() instanceof ServerLevel level) {
            FabricScriptEventHandler.onProjectileHit(level, snowball.getItem(), hit.getBlockPos(), null);
        }
    }
}