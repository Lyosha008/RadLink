package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ScriptFunctionExpander {
    static final int MAX_CALL_DEPTH = 16;
    static final int MAX_EXPANDED_NODES = 10_000;
    private static final Pattern PARAMETER = Pattern.compile("\\$[{\\(]([A-Za-z_][A-Za-z0-9_]*)[}\\)]");

    private static Path cachedFile;
    private static long cachedModified = Long.MIN_VALUE;
    private static long cachedSize = Long.MIN_VALUE;
    private static JsonObject cachedDefinitions = new JsonObject();

    private ScriptFunctionExpander() {
    }

    static synchronized void invalidateCache() {
        cachedFile = null;
        cachedModified = Long.MIN_VALUE;
        cachedSize = Long.MIN_VALUE;
        cachedDefinitions = new JsonObject();
    }

    static synchronized JsonObject loadDefinitions(Path worldDirectory) {
        if (worldDirectory == null) return new JsonObject();
        Path file = worldDirectory.resolve("variables.json").toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            cachedFile = file;
            cachedModified = Long.MIN_VALUE;
            cachedSize = Long.MIN_VALUE;
            cachedDefinitions = new JsonObject();
            return new JsonObject();
        }

        try {
            long modified = Files.getLastModifiedTime(file).toMillis();
            long size = Files.size(file);
            if (file.equals(cachedFile) && modified == cachedModified && size == cachedSize) {
                return cachedDefinitions.deepCopy();
            }
            JsonObject definitions = readDefinitions(file);
            cachedFile = file;
            cachedModified = modified;
            cachedSize = size;
            cachedDefinitions = definitions;
            return definitions.deepCopy();
        } catch (IOException | RuntimeException exception) {
            return new JsonObject();
        }
    }

    static JsonObject readDefinitions(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return new JsonObject();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return new JsonObject();
            JsonElement functions = root.getAsJsonObject().get("functions");
            return functions != null && functions.isJsonObject() ? functions.getAsJsonObject().deepCopy()
                : new JsonObject();
        }
    }

    static JsonObject preserveFunctions(JsonObject variables, JsonElement existingFile) {
        JsonObject result = variables.deepCopy();
        if (existingFile != null && existingFile.isJsonObject()
            && existingFile.getAsJsonObject().has("functions")) {
            result.add("functions", existingFile.getAsJsonObject().get("functions").deepCopy());
        }
        return result;
    }

    static JsonElement expand(JsonElement actions, JsonObject definitions) {
        if (actions == null || actions.isJsonNull()) return actions;
        State state = new State(definitions == null ? new JsonObject() : definitions);
        return state.expand(actions, new ArrayDeque<>());
    }

    private static final class State {
        private final JsonObject definitions;
        private int expandedNodes;

        private State(JsonObject definitions) {
            this.definitions = definitions;
        }

        private JsonElement expand(JsonElement element, Deque<String> callStack) {
            if (element == null || element.isJsonNull()) return element;
            if (element.isJsonArray()) {
                JsonArray result = new JsonArray();
                for (JsonElement child : element.getAsJsonArray()) {
                    JsonElement expanded = expand(child, callStack);
                    if (expanded.isJsonArray() && child.isJsonObject()
                        && child.getAsJsonObject().has("call")) {
                        expanded.getAsJsonArray().forEach(result::add);
                    } else {
                        result.add(expanded);
                    }
                }
                return result;
            }
            if (!element.isJsonObject()) return element.deepCopy();

            JsonObject object = element.getAsJsonObject();
            if (object.has("call")) return expandCall(object, callStack);
            if (!callStack.isEmpty()) countNode();

            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                result.add(entry.getKey(), expand(entry.getValue(), callStack));
            }
            return result;
        }

        private JsonArray expandCall(JsonObject action, Deque<String> callStack) {
            if (action.size() != 1) throw new IllegalArgumentException("call must be the only action in its object");
            JsonElement call = action.get("call");
            String functionName;
            JsonObject suppliedArguments = new JsonObject();
            if (call.isJsonPrimitive() && call.getAsJsonPrimitive().isString()) {
                functionName = call.getAsString();
            } else if (call.isJsonObject()) {
                JsonObject callObject = call.getAsJsonObject();
                if (!callObject.has("function") || !callObject.get("function").isJsonPrimitive()
                    || !callObject.getAsJsonPrimitive("function").isString()) {
                    throw new IllegalArgumentException("call.function must be a function name");
                }
                functionName = callObject.get("function").getAsString();
                if (callObject.has("args")) {
                    if (!callObject.get("args").isJsonObject()) {
                        throw new IllegalArgumentException("call.args must be an object");
                    }
                    suppliedArguments = callObject.getAsJsonObject("args");
                }
                for (String key : callObject.keySet()) {
                    if (!key.equals("function") && !key.equals("args")) {
                        throw new IllegalArgumentException("unknown call option '" + key + "'");
                    }
                }
            } else {
                throw new IllegalArgumentException("call must be a function name or an object");
            }

            JsonElement definitionElement = definitions.get(functionName);
            if (definitionElement == null || !definitionElement.isJsonObject()) {
                throw new IllegalArgumentException("function '" + functionName + "' is not defined");
            }
            if (callStack.size() >= MAX_CALL_DEPTH) {
                throw new IllegalArgumentException("function call depth exceeds " + MAX_CALL_DEPTH);
            }
            if (callStack.contains(functionName)) {
                throw new IllegalArgumentException("recursive function call: " + functionName);
            }

            JsonObject definition = definitionElement.getAsJsonObject();
            for (String field : definition.keySet()) {
                if (!field.equals("params") && !field.equals("actions")) {
                    throw new IllegalArgumentException("unknown function field '" + field + "'");
                }
            }
            if (definition.has("params") && !definition.get("params").isJsonArray()) {
                throw new IllegalArgumentException("function parameters must be an array");
            }
            JsonArray parameters = definition.has("params") ? definition.getAsJsonArray("params") : new JsonArray();
            JsonElement body = definition.get("actions");
            if (body == null || !(body.isJsonArray() || body.isJsonObject())) {
                throw new IllegalArgumentException("function '" + functionName + "' has no action list");
            }

            Map<String, JsonElement> arguments = new HashMap<>();
            Set<String> declaredParameters = new HashSet<>();
            for (JsonElement parameter : parameters) {
                if (!parameter.isJsonPrimitive() || !parameter.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("function parameters must be strings");
                }
                String parameterName = parameter.getAsString();
                if (!parameterName.matches("[A-Za-z_][A-Za-z0-9_]*") || !declaredParameters.add(parameterName)) {
                    throw new IllegalArgumentException("invalid or duplicate parameter '" + parameterName + "'");
                }
                if (!suppliedArguments.has(parameterName)) {
                    throw new IllegalArgumentException("missing argument '" + parameterName + "'");
                }
                arguments.put(parameterName, suppliedArguments.get(parameterName));
            }
            for (String argument : suppliedArguments.keySet()) {
                if (!declaredParameters.contains(argument)) {
                    throw new IllegalArgumentException("unknown argument '" + argument + "'");
                }
            }

            JsonElement substitutedBody = substitute(body, arguments);
            callStack.push(functionName);
            try {
                JsonElement expanded = expand(substitutedBody, callStack);
                JsonArray result = new JsonArray();
                if (expanded.isJsonArray()) {
                    expanded.getAsJsonArray().forEach(result::add);
                } else {
                    result.add(expanded);
                }
                return result;
            } finally {
                callStack.pop();
            }
        }

        private void countNode() {
            expandedNodes++;
            if (expandedNodes > MAX_EXPANDED_NODES) {
                throw new IllegalArgumentException("function expansion exceeds " + MAX_EXPANDED_NODES + " nodes");
            }
        }
    }

    private static JsonElement substitute(JsonElement element, Map<String, JsonElement> arguments) {
        if (element == null || element.isJsonNull()) return element;
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (!primitive.isString()) return primitive.deepCopy();

            String text = primitive.getAsString();
            Matcher exact = PARAMETER.matcher(text);
            if (exact.matches() && arguments.containsKey(exact.group(1))) {
                return arguments.get(exact.group(1)).deepCopy();
            }

            Matcher matcher = PARAMETER.matcher(text);
            StringBuffer result = new StringBuffer();
            while (matcher.find()) {
                JsonElement argument = arguments.get(matcher.group(1));
                if (argument == null) continue;
                matcher.appendReplacement(result, Matcher.quoteReplacement(argumentToString(argument)));
            }
            matcher.appendTail(result);
            return new JsonPrimitive(result.toString());
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) result.add(substitute(child, arguments));
            return result;
        }

        JsonObject result = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            String key = substituteString(entry.getKey(), arguments);
            result.add(key, substitute(entry.getValue(), arguments));
        }
        return result;
    }

    private static String substituteString(String text, Map<String, JsonElement> arguments) {
        Matcher matcher = PARAMETER.matcher(text);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            JsonElement argument = arguments.get(matcher.group(1));
            if (argument == null) continue;
            matcher.appendReplacement(result, Matcher.quoteReplacement(argumentToString(argument)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String argumentToString(JsonElement argument) {
        if (argument.isJsonPrimitive()) return argument.getAsString();
        return argument.toString();
    }
}