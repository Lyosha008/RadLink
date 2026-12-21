package org.Lyosha008.radlink.fabric.content.mob;

import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import org.Lyosha008.radlink.CustomMobModel;

public final class FabricCustomMobRendering {
    private FabricCustomMobRendering() {}

    public static void register() {
        FabricCustomMobRegistry.definitions().forEach((id, definition) -> {
            FabricCustomMobRegistry.MobAssets assets = FabricCustomMobRegistry.assets(id);
            CustomMobModel.createLayer(assets.model());
            CustomMobModel.validateAnimations(assets.model(), assets.animations());
            EntityModelLayerRegistry.registerModelLayer(CustomMobModel.layerLocation(id),
                () -> CustomMobModel.createLayer(assets.model()));
            EntityRendererRegistry.register(FabricCustomMobRegistry.entityTypes().get(id),
                context -> new FabricCustomMobRenderer(context, definition, assets));
        });
    }
}