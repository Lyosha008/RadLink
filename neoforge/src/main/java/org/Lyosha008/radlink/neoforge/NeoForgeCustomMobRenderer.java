package org.Lyosha008.radlink.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.CustomMob;
import org.Lyosha008.radlink.CustomMobModel;

final class NeoForgeCustomMobRenderer extends MobRenderer<CustomMob, CustomMobModel<CustomMob>> {
    private final CustomDefinitions.CustomMobDefinition definition;
    private final ResourceLocation texture;

    NeoForgeCustomMobRenderer(EntityRendererProvider.Context context, CustomDefinitions.CustomMobDefinition definition,
                              NeoForgeCustomMobRendering.ModelData modelData) {
        super(context, new CustomMobModel<>(context.bakeLayer(CustomMobModel.layerLocation(definition.id)),
            modelData.model(), modelData.animations(), CustomMob::getDefinition,
            CustomMob::getAttackAnimationElapsed), definition.shadowSize);
        this.definition = definition;
        this.texture = NeoForgeCustomMobRendering.textureLocation(definition);
    }

    @Override
    public ResourceLocation getTextureLocation(CustomMob entity) {
        return texture;
    }

    @Override
    protected void scale(CustomMob entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(definition.modelScale, definition.modelScale, definition.modelScale);
    }
}
