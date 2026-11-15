package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class BlockbenchModelImporter {
    private BlockbenchModelImporter() {}

    static CustomDefinitions.MobModelDefinition loadJem(Path file) {
        JsonObject source = read(file);
        CustomDefinitions.MobModelDefinition model = new CustomDefinitions.MobModelDefinition();
        int[] textureSize = integerVector(source.getAsJsonArray("textureSize"), 2, "textureSize", file);
        model.textureWidth = textureSize[0];
        model.textureHeight = textureSize[1];
        JsonArray parts = source.getAsJsonArray("models");
        if (parts == null || parts.isEmpty()) {
            throw invalid(file, "JEM file has no models.");
        }
        Set<String> names = new HashSet<>();
        for (JsonElement element : parts) {
            if (element.isJsonObject()) {
                model.bones.add(readJemPart(element.getAsJsonObject(), names, file));
            }
        }
        return model;
    }

    static ImportedModel loadBbmodel(Path file) {
        return loadBbmodel(file, new float[]{0.0F, 0.0F, 0.0F});
    }

    static ImportedModel loadBbmodel(Path file, float[] headRotationPivotOffset) {
        JsonObject source = read(file);
        JsonObject metadata = source.getAsJsonObject("meta");
        String projectFormat = metadata == null ? "" : stringValue(metadata, "model_format", "");
        boolean flipY = source.has("modded_entity_flip_y")
            && source.get("modded_entity_flip_y").getAsBoolean();
        if (!projectFormat.isBlank() && !"java".equalsIgnoreCase(projectFormat)
            && !"java_entity".equalsIgnoreCase(projectFormat)
            && !"modded_entity".equalsIgnoreCase(projectFormat)) {
            throw invalid(file, "The .bbmodel project must use the Minecraft Java Entity format.");
        }
        CustomDefinitions.MobModelDefinition model = new CustomDefinitions.MobModelDefinition();
        JsonObject resolution = source.getAsJsonObject("resolution");
        if (resolution == null) {
            throw invalid(file, "Blockbench project is missing its texture resolution.");
        }
        model.textureWidth = intValue(resolution, "width", 64);
        model.textureHeight = intValue(resolution, "height", 64);

        JsonArray sourceElements = source.getAsJsonArray("elements");
        JsonArray outliner = source.getAsJsonArray("outliner");
        JsonArray sourceGroups = source.getAsJsonArray("groups");
        if (sourceElements == null || outliner == null || sourceGroups == null) {
            throw invalid(file, "Blockbench project must contain elements, groups, and an outliner.");
        }
        Map<String, JsonObject> elements = new HashMap<>();
        Map<String, JsonObject> groupDefinitions = new HashMap<>();
        Map<String, String> boneNames = new HashMap<>();
        for (JsonElement element : sourceElements) {
            if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                if (object.has("uuid")) {
                    elements.put(object.get("uuid").getAsString(), object);
                }
            }
        }
        for (JsonElement element : sourceGroups) {
            if (element.isJsonObject()) {
                JsonObject group = element.getAsJsonObject();
                if (group.has("uuid")) {
                    groupDefinitions.put(group.get("uuid").getAsString(), group);
                }
            }
        }
        assignGroupNames(sourceGroups, boneNames, new HashSet<>(Set.of("root")));
        Set<String> usedNames = new HashSet<>(Set.of("root"));
        CustomDefinitions.MobBoneDefinition root = new CustomDefinitions.MobBoneDefinition();
        root.name = "root";
        if (flipY) {
            root.pivot = new float[]{0, 24, 0};
        }
        model.bones.add(root);
        for (JsonElement element : outliner) {
            if (element.isJsonObject()) {
                root.children.add(readBbGroup(element.getAsJsonObject(), groupDefinitions, elements,
                    boneNames, usedNames, new float[]{0, 0, 0}, flipY, file));
            } else if (element.isJsonPrimitive()) {
                addBbCube(elements.get(element.getAsString()), root, new float[]{0, 0, 0},
                    usedNames, boneNames, flipY, file);
            }
        }
        attachHeadToBody(root, headRotationPivotOffset);
        if (!hasCubes(model.bones)) {
            throw invalid(file, "Blockbench outliner contains no cuboids.");
        }
        CustomDefinitions.MobAnimationsDefinition animations = readBbAnimations(
            source.getAsJsonArray("animations"), boneNames, flipY, file);
        return new ImportedModel(model, animations);
    }

    private static CustomDefinitions.MobBoneDefinition readJemPart(JsonObject source, Set<String> names, Path file) {
        CustomDefinitions.MobBoneDefinition bone = new CustomDefinitions.MobBoneDefinition();
        bone.name = uniqueName(source.has("id") ? source.get("id").getAsString()
            : source.has("part") ? source.get("part").getAsString() : "part", names);
        bone.pivot = vector(source.getAsJsonArray("translate"), new float[]{0, 0, 0});
        bone.rotation = vector(source.getAsJsonArray("rotate"), new float[]{0, 0, 0});
        JsonArray boxes = source.getAsJsonArray("boxes");
        if (boxes != null) {
            for (JsonElement boxElement : boxes) {
                if (!boxElement.isJsonObject()) {
                    continue;
                }
                JsonObject box = boxElement.getAsJsonObject();
                float[] coordinates = vector(box.getAsJsonArray("coordinates"), null);
                int[] texture = integerVector(box.getAsJsonArray("textureOffset"), 2, "textureOffset", file);
                if (coordinates == null || coordinates.length < 6) {
                    throw invalid(file, "JEM boxes require six coordinate values.");
                }
                CustomDefinitions.MobCubeDefinition cube = new CustomDefinitions.MobCubeDefinition();
                cube.origin = new float[]{coordinates[0], coordinates[1], coordinates[2]};
                cube.size = new float[]{coordinates[3], coordinates[4], coordinates[5]};
                cube.uv = texture;
                cube.mirror = box.has("mirror") && box.get("mirror").getAsBoolean();
                bone.cubes.add(cube);
            }
        }
        JsonArray submodels = source.getAsJsonArray("submodels");
        if (submodels != null) {
            for (JsonElement child : submodels) {
                if (child.isJsonObject()) {
                    bone.children.add(readJemPart(child.getAsJsonObject(), names, file));
                }
            }
        }
        return bone;
    }

    private static CustomDefinitions.MobBoneDefinition readBbGroup(
        JsonObject groupReference,
        Map<String, JsonObject> groupDefinitions,
        Map<String, JsonObject> elements,
        Map<String, String> boneNames,
        Set<String> usedNames,
        float[] parentOrigin,
        boolean flipY,
        Path file
    ) {
        String uuid = stringValue(groupReference, "uuid", "");
        JsonObject group = groupDefinitions.get(uuid);
        if (group == null) {
            throw invalid(file, "Blockbench outliner references a missing group '" + uuid + "'.");
        }
        CustomDefinitions.MobBoneDefinition bone = new CustomDefinitions.MobBoneDefinition();
        bone.name = uniqueName(boneNames.getOrDefault(uuid, stringValue(group, "name", "bone")), usedNames);
        float[] absoluteOrigin = transformPosition(
            vector(group.getAsJsonArray("origin"), new float[]{0, 0, 0}), flipY);
        bone.pivot = subtract(absoluteOrigin, parentOrigin);
        bone.rotation = transformRotation(vector(group.getAsJsonArray("rotation"), new float[]{0, 0, 0}), flipY);
        JsonArray children = groupReference.getAsJsonArray("children");
        if (children != null) {
            for (JsonElement child : children) {
                if (child.isJsonObject()) {
                    bone.children.add(readBbGroup(child.getAsJsonObject(), groupDefinitions, elements,
                        boneNames, usedNames, absoluteOrigin, flipY, file));
                } else if (child.isJsonPrimitive()) {
                    JsonObject cube = elements.get(child.getAsString());
                    if (cube != null) {
                        addBbCube(cube, bone, absoluteOrigin, usedNames, boneNames, flipY, file);
                    }
                }
            }
        }
        return bone;
    }

    private static void attachHeadToBody(CustomDefinitions.MobBoneDefinition parent, float[] headRotationPivotOffset) {
        if (parent.children == null) {
            return;
        }

        CustomDefinitions.MobBoneDefinition body = findChild(parent, "body");
        CustomDefinitions.MobBoneDefinition head = findChild(parent, "head");
        if (body != null && head != null) {
            for (String partName : List.of("comb", "beak")) {
                CustomDefinitions.MobBoneDefinition part = findChild(parent, partName);
                if (part != null) {
                    reparent(part, parent, head);
                }
            }
            reparent(head, parent, body);
            raiseHeadPivot(head, body.rotation, headRotationPivotOffset);
        }

        for (CustomDefinitions.MobBoneDefinition child : parent.children) {
            attachHeadToBody(child, headRotationPivotOffset);
        }
    }

    private static void raiseHeadPivot(CustomDefinitions.MobBoneDefinition head, float[] parentRotation,
                                       float[] offset) {
        if (offset[0] == 0.0F && offset[1] == 0.0F && offset[2] == 0.0F) {
            return;
        }
        float[] pivotShift = rotateInverse(new float[]{offset[0], -offset[1], offset[2]}, parentRotation);
        float[] geometryShift = rotateInverse(
            new float[]{-pivotShift[0], -pivotShift[1], -pivotShift[2]}, head.rotation);

        for (int i = 0; i < 3; i++) {
            head.pivot[i] += pivotShift[i];
        }
        for (CustomDefinitions.MobCubeDefinition cube : head.cubes) {
            for (int i = 0; i < 3; i++) {
                cube.origin[i] += geometryShift[i];
            }
        }
        for (CustomDefinitions.MobBoneDefinition child : head.children) {
            for (int i = 0; i < 3; i++) {
                child.pivot[i] += geometryShift[i];
            }
        }
    }

    private static CustomDefinitions.MobBoneDefinition findChild(
        CustomDefinitions.MobBoneDefinition parent, String name) {
        for (CustomDefinitions.MobBoneDefinition child : parent.children) {
            if (name.equalsIgnoreCase(child.name)) {
                return child;
            }
        }
        return null;
    }

    private static void reparent(CustomDefinitions.MobBoneDefinition child,
                                 CustomDefinitions.MobBoneDefinition oldParent,
                                 CustomDefinitions.MobBoneDefinition newParent) {
        float[] delta = subtract(child.pivot, newParent.pivot);
        child.pivot = rotateInverse(delta, newParent.rotation);
        child.rotation = relativeRotation(child.rotation, newParent.rotation);
        oldParent.children.remove(child);
        newParent.children.add(child);
    }

    private static float[] rotateInverse(float[] vector, float[] rotation) {
        double x = Math.toRadians(rotation[0]);
        double y = Math.toRadians(rotation[1]);
        double z = Math.toRadians(rotation[2]);
        float[] result = rotateZ(vector, -z);
        result = rotateY(result, -y);
        return rotateX(result, -x);
    }

    private static float[] rotateX(float[] vector, double angle) {
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        return new float[]{vector[0], (float) (vector[1] * cosine - vector[2] * sine),
            (float) (vector[1] * sine + vector[2] * cosine)};
    }

    private static float[] rotateY(float[] vector, double angle) {
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        return new float[]{(float) (vector[0] * cosine + vector[2] * sine), vector[1],
            (float) (-vector[0] * sine + vector[2] * cosine)};
    }

    private static float[] rotateZ(float[] vector, double angle) {
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        return new float[]{(float) (vector[0] * cosine - vector[1] * sine),
            (float) (vector[0] * sine + vector[1] * cosine), vector[2]};
    }

    private static float[] relativeRotation(float[] childRotation, float[] parentRotation) {
        double[][] parent = rotationMatrix(parentRotation);
        double[][] child = rotationMatrix(childRotation);
        double[][] relative = new double[3][3];
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                for (int index = 0; index < 3; index++) {
                    relative[row][column] += parent[index][row] * child[index][column];
                }
            }
        }
        double y = Math.asin(Math.max(-1.0D, Math.min(1.0D, -relative[2][0])));
        double x;
        double z;
        if (Math.abs(Math.cos(y)) > 1.0E-6D) {
            x = Math.atan2(relative[2][1], relative[2][2]);
            z = Math.atan2(relative[1][0], relative[0][0]);
        } else {
            x = Math.atan2(-relative[1][2], relative[1][1]);
            z = 0.0D;
        }
        return new float[]{(float) Math.toDegrees(x), (float) Math.toDegrees(y), (float) Math.toDegrees(z)};
    }

    private static double[][] rotationMatrix(float[] rotation) {
        double x = Math.toRadians(rotation[0]);
        double y = Math.toRadians(rotation[1]);
        double z = Math.toRadians(rotation[2]);
        double cosX = Math.cos(x);
        double sinX = Math.sin(x);
        double cosY = Math.cos(y);
        double sinY = Math.sin(y);
        double cosZ = Math.cos(z);
        double sinZ = Math.sin(z);
        return new double[][]{
            {cosZ * cosY, cosZ * sinY * sinX - sinZ * cosX, cosZ * sinY * cosX + sinZ * sinX},
            {sinZ * cosY, sinZ * sinY * sinX + cosZ * cosX, sinZ * sinY * cosX - cosZ * sinX},
            {-sinY, cosY * sinX, cosY * cosX}
        };
    }

    private static void addBbCube(JsonObject source, CustomDefinitions.MobBoneDefinition bone,
                                  float[] parentOrigin, Set<String> usedNames,
                                  Map<String, String> boneNames, boolean flipY, Path file) {
        if (source == null) {
            return;
        }
        if (!"cube".equals(stringValue(source, "type", "cube"))) {
            throw invalid(file, "Only cuboid elements are supported; found element type '"
                + stringValue(source, "type", "unknown") + "'.");
        }
        float[] from = vector(source.getAsJsonArray("from"), null);
        float[] to = vector(source.getAsJsonArray("to"), null);
        if (from == null || to == null || from.length != 3 || to.length != 3) {
            throw invalid(file, "Blockbench cubes require three-dimensional from and to values.");
        }
        float inflate = floatValue(source, "inflate", 0.0F);
        CustomDefinitions.MobCubeDefinition cube = new CustomDefinitions.MobCubeDefinition();
        JsonArray sourceRotation = source.getAsJsonArray("rotation");
        float[] absolutePivot = transformPosition(vector(source.getAsJsonArray("origin"),
            new float[]{(from[0] + to[0]) / 2.0F, (from[1] + to[1]) / 2.0F,
                (from[2] + to[2]) / 2.0F}), flipY);
        CustomDefinitions.MobBoneDefinition target = new CustomDefinitions.MobBoneDefinition();
        String cubeUuid = stringValue(source, "uuid", "cube");
        target.name = uniqueName("cube_" + cubeUuid.replace("-", ""), usedNames);
        target.pivot = subtract(absolutePivot, parentOrigin);
        target.rotation = transformRotation(vector(sourceRotation, new float[]{0, 0, 0}), flipY);
        bone.children.add(target);
        if (source.has("uuid")) {
            boneNames.put(source.get("uuid").getAsString(), target.name);
        }
        float[] cubeOrigin = absolutePivot;
        cube.origin = new float[]{from[0] - cubeOrigin[0] - inflate,
            (flipY ? -to[1] - cubeOrigin[1] : from[1] - cubeOrigin[1]) - inflate,
            from[2] - cubeOrigin[2] - inflate};
        cube.size = new float[]{to[0] - from[0] + inflate * 2.0F,
            to[1] - from[1] + inflate * 2.0F, to[2] - from[2] + inflate * 2.0F};
        cube.uv = new int[]{0, 0};
        cube.faceUvs = new HashMap<>();
        JsonObject faces = source.getAsJsonObject("faces");
        if (faces == null) {
            throw invalid(file, "Blockbench cube is missing face UV data.");
        }
        for (String face : List.of("north", "south", "east", "west", "up", "down")) {
            JsonObject faceData = faces.getAsJsonObject(face);
            if (faceData == null || !faceData.has("uv")) {
                continue;
            }
            if (!faceData.has("texture") || faceData.get("texture").isJsonNull()) {
                continue;
            }
            if (faceData.get("texture").getAsInt() != 0) {
                throw invalid(file, "A custom mob texture supports one Blockbench texture at a time.");
            }
            float[] uv = vector(faceData.getAsJsonArray("uv"), null);
            if (uv == null || uv.length != 4) {
                throw invalid(file, "Blockbench face UV must have four values.");
            }
            cube.faceUvs.put(face, new float[]{uv[0], uv[1], uv[2], uv[3],
                floatValue(faceData, "rotation", 0)});
        }
        target.cubes.add(cube);
    }

    private static CustomDefinitions.MobAnimationsDefinition readBbAnimations(
        JsonArray source,
        Map<String, String> boneNames,
        boolean flipY,
        Path file
    ) {
        CustomDefinitions.MobAnimationsDefinition result = new CustomDefinitions.MobAnimationsDefinition();
        if (source == null) {
            return result;
        }
        for (JsonElement animationElement : source) {
            if (!animationElement.isJsonObject()) {
                continue;
            }
            JsonObject animationSource = animationElement.getAsJsonObject();
            String name = stringValue(animationSource, "name", "").toLowerCase(Locale.ROOT);
            if (name.isBlank()) {
                continue;
            }
            CustomDefinitions.MobAnimationDefinition animation = new CustomDefinitions.MobAnimationDefinition();
            animation.loop = isLooping(animationSource.get("loop"));
            animation.lengthTicks = floatValue(animationSource, "animation_length",
                floatValue(animationSource, "length", 1.0F)) * 20.0F;
            JsonObject animatedBones = animationSource.getAsJsonObject("animators");
            if (animatedBones != null) {
                for (Map.Entry<String, JsonElement> entry : animatedBones.entrySet()) {
                    String boneName = boneNames.get(entry.getKey());
                    if (boneName == null || !entry.getValue().isJsonObject()) {
                        continue;
                    }
                    CustomDefinitions.MobBoneAnimationDefinition tracks = readBbBoneTracks(
                        entry.getValue().getAsJsonObject(), flipY, file);
                    animation.bones.put(boneName, tracks);
                }
            }
            if (result.animations.putIfAbsent(name, animation) != null) {
                throw invalid(file, "Duplicate Blockbench animation name '" + name + "'.");
            }
        }
        return result;
    }

    private static CustomDefinitions.MobBoneAnimationDefinition readBbBoneTracks(
        JsonObject source, boolean flipY, Path file) {
        CustomDefinitions.MobBoneAnimationDefinition result = new CustomDefinitions.MobBoneAnimationDefinition();
        readBbTrack(source.getAsJsonArray("keyframes"), result, flipY, file);
        return result;
    }

    private static void readBbTrack(JsonArray keyframes,
                                    CustomDefinitions.MobBoneAnimationDefinition tracks,
                                    boolean flipY,
                                    Path file) {
        if (keyframes == null) {
            return;
        }
        for (JsonElement keyframeElement : keyframes) {
            if (!keyframeElement.isJsonObject()) {
                continue;
            }
            JsonObject keyframe = keyframeElement.getAsJsonObject();
            String channel = stringValue(keyframe, "channel", "");
            List<CustomDefinitions.MobKeyframeDefinition> track = switch (channel) {
                case "position" -> tracks.position;
                case "rotation" -> tracks.rotation;
                case "scale" -> tracks.scale;
                default -> null;
            };
            JsonArray points = keyframe.getAsJsonArray("data_points");
            if (track == null || points == null || points.isEmpty()) {
                continue;
            }
            JsonObject point = points.get(0).getAsJsonObject();
            CustomDefinitions.MobKeyframeDefinition frame = new CustomDefinitions.MobKeyframeDefinition();
            frame.time = floatValue(keyframe, "time", 0.0F) * 20.0F;
            frame.value = new float[]{floatString(point, "x", 0.0F), floatString(point, "y", 0.0F),
                floatString(point, "z", 0.0F)};
            if (flipY) {
                frame.value = switch (channel) {
                    case "position" -> transformPosition(frame.value, true);
                    case "rotation" -> transformRotation(frame.value, true);
                    default -> frame.value;
                };
            }
            frame.interpolation = stringValue(keyframe, "interpolation", "linear");
            frame.bezierLeftTime = scale(vector(keyframe.getAsJsonArray("bezier_left_time"), null), 20.0F);
            frame.bezierLeftValue = transformAnimationValue(
                vector(keyframe.getAsJsonArray("bezier_left_value"), null), channel, flipY);
            frame.bezierRightTime = scale(vector(keyframe.getAsJsonArray("bezier_right_time"), null), 20.0F);
            frame.bezierRightValue = transformAnimationValue(
                vector(keyframe.getAsJsonArray("bezier_right_value"), null), channel, flipY);
            track.add(frame);
        }
    }

    private static boolean hasCubes(List<CustomDefinitions.MobBoneDefinition> bones) {
        for (CustomDefinitions.MobBoneDefinition bone : bones) {
            if (!bone.cubes.isEmpty() || hasCubes(bone.children)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLooping(JsonElement value) {
        if (value == null || value.isJsonNull()) {
            return true;
        }
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
            return value.getAsBoolean();
        }
        return "loop".equalsIgnoreCase(value.getAsString());
    }

    private static void assignGroupNames(JsonArray groups, Map<String, String> names, Set<String> used) {
        for (JsonElement element : groups) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject group = element.getAsJsonObject();
            String uuid = stringValue(group, "uuid", "");
            String name = uniqueName(stringValue(group, "name", "bone"), used);
            names.put(uuid, name);
            JsonArray children = group.getAsJsonArray("children");
            if (children != null) {
                assignGroupNames(children, names, used);
            }
        }
    }

    private static String uniqueName(String name, Set<String> used) {
        String clean = name.replaceAll("[^A-Za-z0-9_]", "_");
        if (clean.isBlank()) {
            clean = "bone";
        }
        if (!Character.isLetter(clean.charAt(0)) && clean.charAt(0) != '_') {
            clean = "_" + clean;
        }
        String candidate = clean;
        int suffix = 2;
        while (!used.add(candidate)) {
            candidate = clean + "_" + suffix++;
        }
        return candidate;
    }

    private static JsonObject read(Path file) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement json = JsonParser.parseReader(reader);
            if (!json.isJsonObject()) {
                throw invalid(file, "Model root must be a JSON object.");
            }
            return json.getAsJsonObject();
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof IllegalStateException state) {
                throw state;
            }
            throw new IllegalStateException("Failed to load Blockbench model from " + file, exception);
        }
    }

    private static IllegalStateException invalid(Path file, String message) {
        return new IllegalStateException("Invalid Blockbench model " + file + ": " + message);
    }

    private static float[] vector(JsonArray array, float[] fallback) {
        if (array == null) {
            return fallback;
        }

        float[] result = new float[array.size()];
        for (int i = 0; i < array.size(); i++) {
            result[i] = array.get(i).getAsFloat();
        }
        return result;
    }

    private static float[] subtract(float[] left, float[] right) {
        return new float[]{left[0] - right[0], left[1] - right[1], left[2] - right[2]};
    }

    private static float[] transformPosition(float[] vector, boolean flipY) {
        if (flipY && vector != null && vector.length == 3) {
            vector[1] = -vector[1];
        }
        return vector;
    }

    private static float[] transformRotation(float[] vector, boolean flipY) {
        if (flipY && vector != null && vector.length == 3) {
            vector[0] = -vector[0];
            vector[2] = -vector[2];
        }
        return vector;
    }

    private static float[] transformAnimationValue(float[] vector, String channel, boolean flipY) {
        return switch (channel) {
            case "position" -> transformPosition(vector, flipY);
            case "rotation" -> transformRotation(vector, flipY);
            default -> vector;
        };
    }

    private static float[] scale(float[] vector, float factor) {
        if (vector == null) {
            return null;
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= factor;
        }
        return vector;
    }

    private static int[] integerVector(JsonArray array, int expected, String description, Path file) {
        if (array == null || array.size() != expected) {
            throw invalid(file, "Expected " + expected + " values for " + description + ".");
        }
        int[] result = new int[expected];
        for (int i = 0; i < expected; i++) {
            result[i] = array.get(i).getAsInt();
        }
        return result;
    }

    private static int intValue(JsonObject object, String key, int fallback) {
        return object.has(key) ? object.get(key).getAsInt() : fallback;
    }

    private static float floatValue(JsonObject object, String key, float fallback) {
        return object.has(key) ? object.get(key).getAsFloat() : fallback;
    }

    private static float floatString(JsonObject object, String key, float fallback) {
        if (!object.has(key)) {
            return fallback;
        }
        try {
            return Float.parseFloat(object.get(key).getAsString());
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("Unsupported Blockbench animation expression for " + key + ".", exception);
        }
    }

    private static String stringValue(JsonObject object, String key, String fallback) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : fallback;
    }

    record ImportedModel(CustomDefinitions.MobModelDefinition model,
                         CustomDefinitions.MobAnimationsDefinition animations) {
    }
}
