package org.Lyosha008.radlink;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

public final class CustomMobModel<T extends Mob> extends EntityModel<T> {
    private final ModelPart root;
    private final Map<String, ModelPart> bones = new HashMap<>();
    private final CustomDefinitions.MobModelDefinition model;
    private final CustomDefinitions.MobAnimationsDefinition animations;
    private final Function<T, CustomDefinitions.CustomMobDefinition> definitionProvider;
    private final ToDoubleFunction<T> attackAnimationElapsed;
    private final boolean customFaceUvs;
    private final boolean headUsesBodyFrame;

    public CustomMobModel(ModelPart root, CustomDefinitions.MobModelDefinition model,
                          CustomDefinitions.MobAnimationsDefinition animations,
                          Function<T, CustomDefinitions.CustomMobDefinition> definitionProvider,
                          ToDoubleFunction<T> attackAnimationElapsed) {
        this.root = root;
        this.model = model;
        this.animations = animations;
        this.definitionProvider = definitionProvider;
        this.attackAnimationElapsed = attackAnimationElapsed;
        this.customFaceUvs = hasCustomFaceUvs(model.bones);
        this.headUsesBodyFrame = hasChildNamed(model.bones, "body", "head");
        collectBones(root, model.bones, bones);
    }

    public static LayerDefinition createLayer(CustomDefinitions.MobModelDefinition model) {
        validateModel(model);
        MeshDefinition mesh = new MeshDefinition();
        Set<String> names = new HashSet<>();
        for (CustomDefinitions.MobBoneDefinition bone : model.bones) {
            addBone(mesh.getRoot(), bone, names);
        }
        return LayerDefinition.create(mesh, model.textureWidth, model.textureHeight);
    }

    public static void validateAnimations(CustomDefinitions.MobModelDefinition model,
                                          CustomDefinitions.MobAnimationsDefinition animations) {
        Set<String> boneNames = new HashSet<>();
        collectBoneNames(model.bones, boneNames);
        if (animations.animations == null) {
            return;
        }
        for (Map.Entry<String, CustomDefinitions.MobAnimationDefinition> animationEntry
            : animations.animations.entrySet()) {
            if (!"idle".equals(animationEntry.getKey()) && !"walk".equals(animationEntry.getKey())
                && !"attack".equals(animationEntry.getKey())) {
                throw new IllegalArgumentException("Unsupported custom mob animation '" + animationEntry.getKey()
                    + "'. Supported animations are idle, walk, and attack.");
            }
            CustomDefinitions.MobAnimationDefinition animation = animationEntry.getValue();
            if (animation == null || !Float.isFinite(animation.lengthTicks) || animation.lengthTicks <= 0.0F
                || animation.bones == null) {
                throw new IllegalArgumentException("Invalid animation '" + animationEntry.getKey() + "'.");
            }
            for (Map.Entry<String, CustomDefinitions.MobBoneAnimationDefinition> boneEntry : animation.bones.entrySet()) {
                if (!boneNames.contains(boneEntry.getKey()) || boneEntry.getValue() == null) {
                    throw new IllegalArgumentException("Animation '" + animationEntry.getKey()
                        + "' references an unknown or invalid bone '" + boneEntry.getKey() + "'.");
                }
                validateTrack(boneEntry.getValue().position, animation.lengthTicks, "position");
                validateTrack(boneEntry.getValue().rotation, animation.lengthTicks, "rotation");
                validateTrack(boneEntry.getValue().scale, animation.lengthTicks, "scale");
            }
        }
    }

    public static ModelLayerLocation layerLocation(String id) {
        return new ModelLayerLocation(new ResourceLocation(RadlinkCommon.MOD_ID, "entity/" + id), "main");
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                          float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        CustomDefinitions.CustomMobDefinition definition = definitionProvider.apply(entity);
        float speed = definition != null ? definition.animationSpeed : 1.0F;
        float walkWeight = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
        applyAnimation("idle", ageInTicks * speed, 1.0F - walkWeight);
        applyAnimation("walk", ageInTicks * speed, walkWeight);
        float attackTime = (float) attackAnimationElapsed.applyAsDouble(entity) * speed;
        CustomDefinitions.MobAnimationDefinition attack = animations.animations == null
            ? null : animations.animations.get("attack");
        if (attack != null && attackTime >= 0.0F && attackTime < attack.lengthTicks) {
            applyAnimation("attack", attackTime, 1.0F);
        }

        ModelPart head = bones.get("head");
        if (head != null) {
            head.xRot += headPitch * Mth.DEG_TO_RAD;
            if (headUsesBodyFrame) {
                head.zRot -= netHeadYaw * Mth.DEG_TO_RAD;
            } else {
                head.yRot += netHeadYaw * Mth.DEG_TO_RAD;
            }
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        if (customFaceUvs) {
            for (CustomDefinitions.MobBoneDefinition bone : model.bones) {
                renderFaceUvBone(bone, poseStack, vertexConsumer, packedLight, packedOverlay,
                    red, green, blue, alpha);
            }
        } else {
            root.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
        }
    }

    private void renderFaceUvBone(CustomDefinitions.MobBoneDefinition definition, PoseStack poseStack,
                                 VertexConsumer consumer, int packedLight, int packedOverlay,
                                 float red, float green, float blue, float alpha) {
        ModelPart bone = bones.get(definition.name);
        if (bone == null || !bone.visible) {
            return;
        }
        poseStack.pushPose();
        bone.translateAndRotate(poseStack);
        if (definition.cubes != null) {
            for (CustomDefinitions.MobCubeDefinition cube : definition.cubes) {
                if (cube.faceUvs != null) {
                    renderFaceUvCube(cube, poseStack.last(), consumer, packedLight, packedOverlay,
                        red, green, blue, alpha);
                }
            }
        }
        if (definition.children != null) {
            for (CustomDefinitions.MobBoneDefinition child : definition.children) {
                renderFaceUvBone(child, poseStack, consumer, packedLight, packedOverlay,
                    red, green, blue, alpha);
            }
        }
        poseStack.popPose();
    }

    private void renderFaceUvCube(CustomDefinitions.MobCubeDefinition cube, PoseStack.Pose pose,
                                  VertexConsumer consumer, int packedLight, int packedOverlay,
                                  float red, float green, float blue, float alpha) {
        float x0 = cube.origin[0];
        float y0 = cube.origin[1];
        float z0 = cube.origin[2];
        float x1 = x0 + cube.size[0];
        float y1 = y0 + cube.size[1];
        float z1 = z0 + cube.size[2];
        renderFace(cube.faceUvs.get("north"), new float[][]{
            {x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}
        }, new float[]{0, 0, -1}, pose, consumer, packedLight, packedOverlay, red, green, blue, alpha);
        renderFace(cube.faceUvs.get("south"), new float[][]{
            {x1, y0, z1}, {x0, y0, z1}, {x0, y1, z1}, {x1, y1, z1}
        }, new float[]{0, 0, 1}, pose, consumer, packedLight, packedOverlay, red, green, blue, alpha);
        renderFace(cube.faceUvs.get("west"), new float[][]{
            {x0, y0, z1}, {x0, y0, z0}, {x0, y1, z0}, {x0, y1, z1}
        }, new float[]{-1, 0, 0}, pose, consumer, packedLight, packedOverlay, red, green, blue, alpha);
        renderFace(cube.faceUvs.get("east"), new float[][]{
            {x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}
        }, new float[]{1, 0, 0}, pose, consumer, packedLight, packedOverlay, red, green, blue, alpha);
        renderFace(cube.faceUvs.get("up"), new float[][]{
            {x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}
        }, new float[]{0, -1, 0}, pose, consumer, packedLight, packedOverlay, red, green, blue, alpha);
        renderFace(cube.faceUvs.get("down"), new float[][]{
            {x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}
        }, new float[]{0, 1, 0}, pose, consumer, packedLight, packedOverlay, red, green, blue, alpha);
    }

    private void renderFace(float[] uv, float[][] vertices, float[] normal, PoseStack.Pose pose,
                            VertexConsumer consumer, int packedLight, int packedOverlay,
                            float red, float green, float blue, float alpha) {
        if (uv == null) {
            return;
        }
        float u0 = uv[0] / model.textureWidth;
        float v0 = uv[1] / model.textureHeight;
        float u1 = uv[2] / model.textureWidth;
        float v1 = uv[3] / model.textureHeight;
        float[][] uvCorners = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        int rotation = uv.length > 4 ? Math.round(uv[4] / 90.0F) : 0;
        for (int i = 0; i < vertices.length; i++) {
            int corner = i == 1 ? 3 : i == 3 ? 1 : i;
            float[] position = vertices[corner];
            float[] texture = uvCorners[Math.floorMod(corner + rotation, 4)];
            consumer.vertex(pose.pose(), position[0] / 16.0F, position[1] / 16.0F, position[2] / 16.0F)
                .color(red, green, blue, alpha)
                .uv(texture[0], texture[1])
                .overlayCoords(packedOverlay)
                .uv2(packedLight)
                .normal(pose.normal(), normal[0], normal[1], normal[2])
                .endVertex();
        }
    }

    private void applyAnimation(String name, float ageInTicks, float weight) {
        if (weight <= 0.0F || animations.animations == null) {
            return;
        }
        CustomDefinitions.MobAnimationDefinition animation = animations.animations.get(name);
        if (animation == null || animation.bones == null || animation.lengthTicks <= 0.0F) {
            return;
        }
        float time = animation.loop ? ageInTicks % animation.lengthTicks
            : Mth.clamp(ageInTicks, 0.0F, animation.lengthTicks);
        for (Map.Entry<String, CustomDefinitions.MobBoneAnimationDefinition> entry : animation.bones.entrySet()) {
            ModelPart bone = bones.get(entry.getKey());
            if (bone == null) {
                continue;
            }
            CustomDefinitions.MobBoneAnimationDefinition tracks = entry.getValue();
            float[] position = sample(tracks.position, time, animation.lengthTicks, animation.loop, new float[]{0, 0, 0});
            float[] rotation = sample(tracks.rotation, time, animation.lengthTicks, animation.loop, new float[]{0, 0, 0});
            float[] scale = sample(tracks.scale, time, animation.lengthTicks, animation.loop, new float[]{1, 1, 1});
            bone.x += position[0] * weight;
            bone.y += position[1] * weight;
            bone.z += position[2] * weight;
            bone.xRot += rotation[0] * Mth.DEG_TO_RAD * weight;
            bone.yRot += rotation[1] * Mth.DEG_TO_RAD * weight;
            bone.zRot += rotation[2] * Mth.DEG_TO_RAD * weight;
            bone.xScale *= 1.0F + (scale[0] - 1.0F) * weight;
            bone.yScale *= 1.0F + (scale[1] - 1.0F) * weight;
            bone.zScale *= 1.0F + (scale[2] - 1.0F) * weight;
        }
    }

    private static float[] sample(List<CustomDefinitions.MobKeyframeDefinition> frames, float time,
                                  float length, boolean loop, float[] defaultValue) {
        if (frames == null || frames.isEmpty()) {
            return defaultValue;
        }
        CustomDefinitions.MobKeyframeDefinition first = frames.get(0);
        CustomDefinitions.MobKeyframeDefinition last = frames.get(frames.size() - 1);
        if (time < first.time) {
            if (!loop) {
                return first.value;
            }
            float before = last.time - length;
            return interpolate(last.value, first.value, (time - before) / (first.time - before));
        }
        if (time > last.time) {
            if (!loop) {
                return last.value;
            }
            float after = first.time + length;
            return interpolate(last.value, first.value, (time - last.time) / (after - last.time));
        }
        for (int i = 1; i < frames.size(); i++) {
            CustomDefinitions.MobKeyframeDefinition next = frames.get(i);
            if (time <= next.time) {
                CustomDefinitions.MobKeyframeDefinition previous = frames.get(i - 1);
                float segment = next.time - previous.time;
                float amount = segment <= 0.0F ? 0.0F : (time - previous.time) / segment;
                String interpolation = previous.interpolation == null ? "linear"
                    : previous.interpolation.replace("-", "_").toLowerCase(java.util.Locale.ROOT);
                if ("step".equals(interpolation)) {
                    amount = 0.0F;
                } else if ("ease_in_out".equals(interpolation) || "easeinout".equals(interpolation)) {
                    amount = amount * amount * (3.0F - 2.0F * amount);
                } else if ("catmullrom".equals(interpolation) || "catmull_rom".equals(interpolation)) {
                    float[] before = frames.get(Math.max(0, i - 2)).value;
                    float[] after = frames.get(Math.min(frames.size() - 1, i + 1)).value;
                    return catmullRom(before, previous.value, next.value, after, amount);
                } else if ("bezier".equals(interpolation)) {
                    return bezier(previous, next, time);
                }
                return interpolate(previous.value, next.value, amount);
            }
        }
        return last.value;
    }

    private static float[] interpolate(float[] from, float[] to, float amount) {
        return new float[]{
            Mth.lerp(amount, from[0], to[0]),
            Mth.lerp(amount, from[1], to[1]),
            Mth.lerp(amount, from[2], to[2])
        };
    }

    private static float[] catmullRom(float[] p0, float[] p1, float[] p2, float[] p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        float[] result = new float[3];
        for (int i = 0; i < result.length; i++) {
            result[i] = 0.5F * ((2.0F * p1[i]) + (-p0[i] + p2[i]) * t
                + (2.0F * p0[i] - 5.0F * p1[i] + 4.0F * p2[i] - p3[i]) * t2
                + (-p0[i] + 3.0F * p1[i] - 3.0F * p2[i] + p3[i]) * t3);
        }
        return result;
    }

    private static float[] bezier(CustomDefinitions.MobKeyframeDefinition from,
                                  CustomDefinitions.MobKeyframeDefinition to, float time) {
        float[] result = new float[3];
        for (int axis = 0; axis < result.length; axis++) {
            float duration = to.time - from.time;
            float startTime = from.time;
            float endTime = to.time;
            float control1Time = startTime + bezierValue(from.bezierRightTime, axis, duration / 3.0F);
            float control2Time = endTime + bezierValue(to.bezierLeftTime, axis, -duration / 3.0F);
            float control1Value = from.value[axis]
                + bezierValue(from.bezierRightValue, axis, (to.value[axis] - from.value[axis]) / 3.0F);
            float control2Value = to.value[axis]
                + bezierValue(to.bezierLeftValue, axis, (from.value[axis] - to.value[axis]) / 3.0F);
            float low = 0.0F;
            float high = 1.0F;
            for (int iteration = 0; iteration < 16; iteration++) {
                float parameter = (low + high) * 0.5F;
                if (cubic(startTime, control1Time, control2Time, endTime, parameter) < time) {
                    low = parameter;
                } else {
                    high = parameter;
                }
            }
            float parameter = (low + high) * 0.5F;
            result[axis] = cubic(from.value[axis], control1Value, control2Value, to.value[axis], parameter);
        }
        return result;
    }

    private static float bezierValue(float[] values, int index, float fallback) {
        return values != null && values.length == 3 && Float.isFinite(values[index]) ? values[index] : fallback;
    }

    private static float cubic(float p0, float p1, float p2, float p3, float t) {
        float inverse = 1.0F - t;
        return inverse * inverse * inverse * p0 + 3.0F * inverse * inverse * t * p1
            + 3.0F * inverse * t * t * p2 + t * t * t * p3;
    }

    private static void addBone(PartDefinition parent, CustomDefinitions.MobBoneDefinition bone, Set<String> names) {
        if (bone.name == null || !bone.name.matches("[A-Za-z0-9_]+") || !names.add(bone.name)) {
            throw new IllegalArgumentException("Invalid or duplicate RadLink model bone name: " + bone.name);
        }
        requireVector(bone.pivot, "pivot for bone " + bone.name);
        requireVector(bone.rotation, "rotation for bone " + bone.name);

        CubeListBuilder cubes = CubeListBuilder.create();
        if (bone.cubes != null) {
            for (CustomDefinitions.MobCubeDefinition cube : bone.cubes) {
                if (cube.origin == null || cube.size == null
                    || (cube.faceUvs == null && (cube.uv == null || cube.uv.length != 2))) {
                    throw new IllegalArgumentException("Invalid cube in RadLink model bone " + bone.name);
                }
                requireVector(cube.origin, "origin for bone " + bone.name);
                requireVector(cube.size, "size for bone " + bone.name);
                if (cube.faceUvs != null) {
                    validateFaceUvs(cube.faceUvs, bone.name);
                }
                if (cube.size[0] <= 0.0F || cube.size[1] <= 0.0F || cube.size[2] <= 0.0F) {
                    throw new IllegalArgumentException("Cube dimensions must be positive in bone " + bone.name);
                }
                if (cube.faceUvs == null) {
                    cubes.mirror(cube.mirror).texOffs(cube.uv[0], cube.uv[1])
                        .addBox(cube.origin[0], cube.origin[1], cube.origin[2],
                            cube.size[0], cube.size[1], cube.size[2]);
                }
            }
        }
        PartDefinition part = parent.addOrReplaceChild(bone.name, cubes,
            PartPose.offsetAndRotation(bone.pivot[0], bone.pivot[1], bone.pivot[2],
                (float) Math.toRadians(bone.rotation[0]),
                (float) Math.toRadians(bone.rotation[1]),
                (float) Math.toRadians(bone.rotation[2])));
        if (bone.children != null) {
            for (CustomDefinitions.MobBoneDefinition child : bone.children) {
                addBone(part, child, names);
            }
        }
    }

    private static void validateModel(CustomDefinitions.MobModelDefinition model) {
        if (model == null || model.bones == null || model.bones.isEmpty()
            || model.textureWidth <= 0 || model.textureHeight <= 0
            || model.textureWidth > 4096 || model.textureHeight > 4096) {
            throw new IllegalArgumentException("Invalid RadLink entity model dimensions or bones.");
        }
    }

    private static void collectBoneNames(List<CustomDefinitions.MobBoneDefinition> definitions, Set<String> names) {
        for (CustomDefinitions.MobBoneDefinition bone : definitions) {
            names.add(bone.name);
            if (bone.children != null) {
                collectBoneNames(bone.children, names);
            }
        }
    }

    private static boolean hasCustomFaceUvs(List<CustomDefinitions.MobBoneDefinition> definitions) {
        for (CustomDefinitions.MobBoneDefinition bone : definitions) {
            if (bone.cubes != null && bone.cubes.stream().anyMatch(cube -> cube.faceUvs != null)) {
                return true;
            }
            if (bone.children != null && hasCustomFaceUvs(bone.children)) {
                return true;
            }
        }
        return false;
    }

    private static void validateFaceUvs(Map<String, float[]> faceUvs, String boneName) {
        Set<String> validFaces = Set.of("north", "south", "east", "west", "up", "down");
        if (faceUvs.isEmpty() || !validFaces.containsAll(faceUvs.keySet())) {
            throw new IllegalArgumentException("Invalid face UV directions in bone " + boneName);
        }
        for (Map.Entry<String, float[]> entry : faceUvs.entrySet()) {
            float[] uv = entry.getValue();
            if (uv == null || (uv.length != 4 && uv.length != 5)) {
                throw new IllegalArgumentException("Invalid face UV data in bone " + boneName);
            }
            for (float value : uv) {
                if (!Float.isFinite(value)) {
                    throw new IllegalArgumentException("Non-finite face UV data in bone " + boneName);
                }
            }
        }
    }

    private static void validateTrack(List<CustomDefinitions.MobKeyframeDefinition> frames, float length, String name) {
        if (frames == null) {
            return;
        }
        frames.sort(java.util.Comparator.comparingDouble(frame -> frame.time));
        float previousTime = -1.0F;
        for (CustomDefinitions.MobKeyframeDefinition frame : frames) {
            requireVector(frame.value, name + " animation keyframe");
            validateOptionalVector(frame.bezierLeftTime, name + " Bezier left time");
            validateOptionalVector(frame.bezierLeftValue, name + " Bezier left value");
            validateOptionalVector(frame.bezierRightTime, name + " Bezier right time");
            validateOptionalVector(frame.bezierRightValue, name + " Bezier right value");
            if (!Float.isFinite(frame.time) || frame.time < 0.0F || frame.time > length || frame.time == previousTime) {
                throw new IllegalArgumentException("Invalid or duplicate keyframe time in " + name + " animation.");
            }
            previousTime = frame.time;
        }
    }

    private static void requireVector(float[] vector, String description) {
        if (vector == null || vector.length != 3
            || !Float.isFinite(vector[0]) || !Float.isFinite(vector[1]) || !Float.isFinite(vector[2])) {
            throw new IllegalArgumentException("Expected a finite 3D vector for " + description);
        }
    }

    private static void validateOptionalVector(float[] vector, String description) {
        if (vector != null) {
            requireVector(vector, description);
        }
    }

    private static void collectBones(ModelPart parent, List<CustomDefinitions.MobBoneDefinition> definitions,
                                     Map<String, ModelPart> result) {
        for (CustomDefinitions.MobBoneDefinition bone : definitions) {
            ModelPart child = parent.getChild(bone.name);
            result.put(bone.name, child);
            if (bone.children != null) {
                collectBones(child, bone.children, result);
            }
        }
    }

    private static boolean hasChildNamed(List<CustomDefinitions.MobBoneDefinition> definitions,
                                         String parentName, String childName) {
        for (CustomDefinitions.MobBoneDefinition bone : definitions) {
            if (parentName.equalsIgnoreCase(bone.name) && bone.children != null
                && bone.children.stream().anyMatch(child -> childName.equalsIgnoreCase(child.name))) {
                return true;
            }
            if (bone.children != null && hasChildNamed(bone.children, parentName, childName)) {
                return true;
            }
        }
        return false;
    }

}
