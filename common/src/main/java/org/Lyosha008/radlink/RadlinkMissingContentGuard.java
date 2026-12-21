package org.Lyosha008.radlink;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.MissingMappingsEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RadlinkMissingContentGuard {
    private static final Logger LOGGER = LogManager.getLogger();

    private RadlinkMissingContentGuard() {}

    @SubscribeEvent
    public static void onMissingMappings(MissingMappingsEvent event) {
        List<MissingMappingsEvent.Mapping<?>> missing = getRadlinkMappings(event);
        if (missing.isEmpty()) {
            return;
        }

        missing.forEach(MissingMappingsEvent.Mapping::fail);
        List<String> missingIds = missing.stream()
            .map(MissingMappingsEvent.Mapping::getKey)
            .map(ResourceLocation::toString)
            .toList();
        LOGGER.error("[RadLink] Refusing to load a world with missing RadLink registry entries in {}: {}",
            event.getKey(), missingIds);
        throw new IllegalStateException("World loading stopped to protect saved RadLink content. Missing entries: "
            + String.join(", ", missingIds.stream().limit(8).toList()));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<MissingMappingsEvent.Mapping<?>> getRadlinkMappings(MissingMappingsEvent event) {
        return event.getMappings((ResourceKey) event.getKey(), Radlink.MOD_ID);
    }
}