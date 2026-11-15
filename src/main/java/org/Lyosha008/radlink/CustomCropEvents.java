package org.Lyosha008.radlink;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID)
public final class CustomCropEvents {
    private CustomCropEvents() {
    }

    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getEntity() instanceof Mob)) {
            return;
        }
        BlockState cropState = event.getLevel().getBlockState(event.getPos().above());
        if (cropState.getBlock() instanceof CustomCropBlock crop && !crop.mobsCanTrample()) {
            event.setCanceled(true);
        }
    }
}
