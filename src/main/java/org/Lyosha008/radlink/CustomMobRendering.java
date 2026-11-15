package org.Lyosha008.radlink;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CustomMobRendering {
    private static final Map<String, ModelData> MODELS = new LinkedHashMap<>();

    private CustomMobRendering() {
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        if (CustomMobRegistry.getDefinitions().isEmpty()) {
            return;
        }
        Path contentDirectory = CustomMobRegistry.getContentDirectory();
        if (contentDirectory == null) {
            throw new IllegalStateException("RadLink custom mob content directory is not available on the client.");
        }

        CustomMobRegistry.getDefinitions().forEach((id, definition) -> {
            CustomDefinitions.MobModelDefinition model = CustomMobRegistry.getModel(id);
            CustomDefinitions.MobAnimationsDefinition animations = CustomMobRegistry.getAnimations(id);
            if (model == null) {
                throw new IllegalStateException("RadLink model data is missing for custom mob '" + id + "'.");
            }
            CustomMobModel.createLayer(model);
            CustomMobModel.validateAnimations(model, animations);
            MODELS.put(id, new ModelData(model, animations));
            event.registerLayerDefinition(CustomMobModel.layerLocation(id), () -> CustomMobModel.createLayer(model));
        });
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        CustomMobRegistry.getEntityEntries().forEach((id, entityEntry) -> {
            ModelData model = MODELS.get(id);
            if (model == null) {
                throw new IllegalStateException("No RadLink model was loaded for custom mob '" + id + "'.");
            }
            CustomDefinitions.CustomMobDefinition definition = CustomMobRegistry.getDefinitions().get(id);
            event.registerEntityRenderer(entityEntry.get(),
                context -> new CustomMobRenderer(context, definition, model));
        });
    }

    static ResourceLocation textureLocation(CustomDefinitions.CustomMobDefinition definition) {
        String texture = definition.texturePath().trim();
        String[] parts = texture.split(":", 2);
        String namespace = parts.length == 2 ? parts[0] : Radlink.MOD_ID;
        String path = parts.length == 2 ? parts[1] : parts[0];
        if (path.startsWith("textures/")) {
            path = path.substring("textures/".length());
        }
        if (path.endsWith(".png")) {
            path = path.substring(0, path.length() - 4);
        }
        ResourceLocation location = ResourceLocation.tryParse(namespace + ":textures/" + path + ".png");
        if (location == null) {
            throw new IllegalArgumentException("Invalid custom mob texture reference '" + texture + "'.");
        }
        return location;
    }

    record ModelData(CustomDefinitions.MobModelDefinition model,
                     CustomDefinitions.MobAnimationsDefinition animations) {
    }
}
