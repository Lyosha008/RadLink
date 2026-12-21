package org.Lyosha008.radlink.neoforge;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.CustomMobModel;
import org.Lyosha008.radlink.RadlinkCommon;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = RadlinkCommon.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NeoForgeCustomMobRendering {
    private static final Map<String, ModelData> MODELS = new LinkedHashMap<>();

    private NeoForgeCustomMobRendering() {
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        if (NeoForgeCustomMobRegistry.getDefinitions().isEmpty()) return;
        Path contentDirectory = NeoForgeCustomMobRegistry.getContentDirectory();
        if (contentDirectory == null) {
            throw new IllegalStateException("RadLink custom mob content directory is not available on the client.");
        }
        NeoForgeCustomMobRegistry.getDefinitions().forEach((id, definition) -> {
            CustomDefinitions.MobModelDefinition model = NeoForgeCustomMobRegistry.getModel(id);
            CustomDefinitions.MobAnimationsDefinition animations = NeoForgeCustomMobRegistry.getAnimations(id);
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
        NeoForgeCustomMobRegistry.getEntityEntries().forEach((id, entityType) -> {
            ModelData model = MODELS.get(id);
            if (model == null) {
                throw new IllegalStateException("No RadLink model was loaded for custom mob '" + id + "'.");
            }
            CustomDefinitions.CustomMobDefinition definition = NeoForgeCustomMobRegistry.getDefinitions().get(id);
            event.registerEntityRenderer(entityType.get(), context -> new NeoForgeCustomMobRenderer(context, definition, model));
        });
    }

    static ResourceLocation textureLocation(CustomDefinitions.CustomMobDefinition definition) {
        String texture = definition.texturePath().trim();
        String[] parts = texture.split(":", 2);
        String namespace = parts.length == 2 ? parts[0] : RadlinkCommon.MOD_ID;
        String path = parts.length == 2 ? parts[1] : parts[0];
        if (path.startsWith("textures/")) path = path.substring("textures/".length());
        if (path.endsWith(".png")) path = path.substring(0, path.length() - 4);
        ResourceLocation location = ResourceLocation.tryParse(namespace + ":textures/" + path + ".png");
        if (location == null) {
            throw new IllegalArgumentException("Invalid custom mob texture reference '" + texture + "'.");
        }
        return location;
    }

    record ModelData(CustomDefinitions.MobModelDefinition model, CustomDefinitions.MobAnimationsDefinition animations) {
    }
}
