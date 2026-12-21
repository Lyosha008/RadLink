package org.Lyosha008.radlink.fabric.content.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import org.Lyosha008.radlink.CustomMobModel;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.CustomDefinitions;

public final class FabricCustomMobRenderer extends MobRenderer<FabricCustomMob, CustomMobModel<FabricCustomMob>> {
    private final CustomDefinitions.CustomMobDefinition definition;
    private final ResourceLocation texture;

    public FabricCustomMobRenderer(EntityRendererProvider.Context context,
                                   CustomDefinitions.CustomMobDefinition definition,
                                   FabricCustomMobRegistry.MobAssets assets) {
        super(context, new CustomMobModel<>(context.bakeLayer(CustomMobModel.layerLocation(definition.id)),
            assets.model(), assets.animations(), FabricCustomMob::getDefinition,
            FabricCustomMob::getAttackAnimationElapsed), definition.shadowSize);
        this.definition = definition;
        this.texture = textureLocation(definition);
    }

    @Override
    public ResourceLocation getTextureLocation(FabricCustomMob entity) {
        return texture;
    }

    @Override
    protected void scale(FabricCustomMob entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(definition.modelScale, definition.modelScale, definition.modelScale);
    }

    private static ResourceLocation textureLocation(CustomDefinitions.CustomMobDefinition definition) {
        String[] parts = definition.texturePath().trim().split(":", 2);
        String namespace = parts.length == 2 ? parts[0] : RadlinkCommon.MOD_ID;
        String path = parts.length == 2 ? parts[1] : parts[0];
        if (path.startsWith("textures/")) path = path.substring("textures/".length());
        if (path.endsWith(".png")) path = path.substring(0, path.length() - 4);
        ResourceLocation texture = ResourceLocation.tryParse(namespace + ":textures/" + path + ".png");
        if (texture == null) throw new IllegalArgumentException("Invalid custom mob texture: " + definition.texturePath());
        return texture;
    }
}