package org.Lyosha008.radlink;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

final class CustomMobRenderer extends MobRenderer<CustomMob, CustomMobModel<CustomMob>> {
    private final CustomDefinitions.CustomMobDefinition definition;
    private final ResourceLocation texture;

    CustomMobRenderer(EntityRendererProvider.Context context, CustomDefinitions.CustomMobDefinition definition,
                      CustomMobRendering.ModelData modelData) {
        super(context, new CustomMobModel<>(context.bakeLayer(CustomMobModel.layerLocation(definition.id)),
            modelData.model(), modelData.animations(), CustomMob::getDefinition,
            CustomMob::getAttackAnimationElapsed), definition.shadowSize);
        this.definition = definition;
        this.texture = CustomMobRendering.textureLocation(definition);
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
