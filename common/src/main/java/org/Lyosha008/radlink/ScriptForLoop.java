package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

final class ScriptForLoop {
    static final int MAX_ITERATIONS = 1000;

    private ScriptForLoop() {
    }

    static int iterationCount(double range) {
        if (!Double.isFinite(range) || range > Integer.MAX_VALUE || range != Math.rint(range)) {
            throw new IllegalArgumentException("for range must be an integer");
        }
        if (range <= 0) return 0;
        return (int) range;
    }

    static JsonArray repeat(JsonElement actions, String variable, int iterations) {
        JsonArray expanded = new JsonArray();
        int boundedIterations = Math.min(iterations, MAX_ITERATIONS);
        for (int index = 0; index < boundedIterations; index++) {
            actionsForIteration(actions, variable, index).forEach(expanded::add);
        }
        return expanded;
    }

    static JsonArray actionsForIteration(JsonElement actions, String variable, int index) {
        JsonArray expanded = new JsonArray();
        JsonElement current = substitute(actions, variable, index);
        if (current == null || current.isJsonNull()) return expanded;
        if (current.isJsonArray()) {
            current.getAsJsonArray().forEach(expanded::add);
        } else {
            expanded.add(current);
        }
        return expanded;
    }

    static JsonElement substitute(JsonElement element, String variable, int value) {
        if (element == null || element.isJsonNull()) return element;
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (!primitive.isString()) return primitive.deepCopy();
            String text = primitive.getAsString();
            String replacement = Integer.toString(value);
            return new JsonPrimitive(text.replace("${" + variable + "}", replacement)
                .replace("$(" + variable + ")", replacement));
        }
        if (element.isJsonArray()) {
            JsonArray copy = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) {
                copy.add(substitute(child, variable, value));
            }
            return copy;
        }
        JsonObject copy = new JsonObject();
        for (var entry : element.getAsJsonObject().entrySet()) {
            String key = entry.getKey().replace("${" + variable + "}", Integer.toString(value))
                .replace("$(" + variable + ")", Integer.toString(value));
            copy.add(key, substitute(entry.getValue(), variable, value));
        }
        return copy;
    }
}