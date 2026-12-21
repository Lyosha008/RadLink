package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public final class RadlinkConfigValidator {
    private static final Set<String> SCRIPT_ACTIONS = Set.of(
        "add", "add_energy", "calculate", "case", "command", "damage", "delay", "effect", "else", "equip",
        "explosion", "for", "for_each_block", "for_each_entity", "grant_privilege", "ignite", "if", "message",
        "move", "on_enter", "on_leave", "onattack", "ontakedamage", "particle", "pause", "push",
        "remove_item", "replace_inventory_items", "revoke_privilege", "run", "say", "set", "sound",
        "animation", "shoot", "stop_sound", "summon", "teleport", "then", "tp", "unequip", "velocity",
        "wait", "while", "dowhile", "break", "continue", "call"
    );
    private static final Set<String> ACTION_OPTIONS = Set.of("animation_speed");
    private static final List<String> ARRAY_DEFINITION_FILES = List.of(
        "global.json", "items.json", "blocks.json", "armor_item.json", "effects.json", "mobs.json"
    );
    private static final Map<String, Class<?>> DEFINITION_TYPES = Map.of(
        "items.json", CustomDefinitions.CustomItemDefinition.class,
        "blocks.json", CustomDefinitions.CustomBlockDefinition.class,
        "armor_item.json", CustomDefinitions.CustomArmorDefinition.class,
        "effects.json", CustomDefinitions.CustomEffectDefinition.class,
        "mobs.json", CustomDefinitions.CustomMobDefinition.class
    );
    private final Path root;
    private final List<ValidationError> errors = new ArrayList<>();
    private final Map<String, Set<String>> functionParameters = new LinkedHashMap<>();

    private RadlinkConfigValidator(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    public static List<ValidationError> validate(Path root) {
        if (root == null) return List.of();
        return new RadlinkConfigValidator(root).validate();
    }

    private List<ValidationError> validate() {
        if (!Files.isDirectory(root)) return List.of();

        validateFunctions();
        for (String fileName : ARRAY_DEFINITION_FILES) {
            Path file = resolveConfigFile(fileName);
            JsonElement json = readJson(file);
            if (json == null) continue;
            if (!json.isJsonArray()) {
                add(file, "$", "expected an array of JSON objects");
                continue;
            }
            validateDefinitionArray(file, json.getAsJsonArray(), fileName);
        }

        validateCustomScripts();
        validateRecipesFile();
        validateIndividualRecipes();
        validateCommands();
        validateRawFile("menu_background.json", JsonObject.class);
        return List.copyOf(errors);
    }

    private void validateFunctions() {
        Path file = resolveConfigFile("variables.json");
        JsonElement json = readJson(file);
        if (json == null) return;
        if (!json.isJsonObject()) {
            add(file, "$", "expected a JSON object");
            return;
        }

        JsonObject rootObject = json.getAsJsonObject();
        if (!rootObject.has("functions")) return;
        JsonElement functionsElement = rootObject.get("functions");
        if (!functionsElement.isJsonObject()) {
            add(file, "$.functions", "expected an object of function definitions");
            return;
        }

        JsonObject functions = functionsElement.getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : functions.entrySet()) {
            String functionPath = "$.functions." + entry.getKey();
            if (!entry.getKey().matches("[A-Za-z_][A-Za-z0-9_]*")) {
                add(file, functionPath, "function names must use letters, digits, and underscores");
            }
            if (!entry.getValue().isJsonObject()) {
                add(file, functionPath, "expected a function object");
                continue;
            }

            JsonObject definition = entry.getValue().getAsJsonObject();
            Set<String> parameters = new HashSet<>();
            if (definition.has("params")) {
                JsonElement params = definition.get("params");
                if (!params.isJsonArray()) {
                    add(file, functionPath + ".params", "expected an array of parameter names");
                } else {
                    JsonArray parameterArray = params.getAsJsonArray();
                    for (int index = 0; index < parameterArray.size(); index++) {
                        JsonElement parameter = parameterArray.get(index);
                        String parameterPath = functionPath + ".params[" + index + "]";
                        if (!isString(parameter)) {
                            add(file, parameterPath, "expected a parameter name string");
                            continue;
                        }
                        String name = parameter.getAsString();
                        if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                            add(file, parameterPath, "parameter names must use letters, digits, and underscores");
                        }
                        if (!parameters.add(name)) add(file, parameterPath, "duplicate parameter '" + name + "'");
                    }
                }
            }
            functionParameters.put(entry.getKey(), parameters);
        }

        for (Map.Entry<String, JsonElement> entry : functions.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            String functionPath = "$.functions." + entry.getKey();
            JsonObject definition = entry.getValue().getAsJsonObject();
            for (String field : definition.keySet()) {
                if (!field.equals("params") && !field.equals("actions")) {
                    add(file, functionPath + "." + field, "unknown function field '" + field + "'");
                }
            }
            if (!definition.has("actions")) {
                add(file, functionPath + ".actions", "missing function action list");
            } else {
                validateActions(file, functionPath + ".actions", definition.get("actions"));
            }
        }
    }

    private void validateFunctionCall(Path file, String path, JsonElement call, int actionCount) {
        if (actionCount != 1) add(file, path, "call must be the only action in its object");
        String functionName;
        JsonObject arguments = new JsonObject();
        if (isString(call)) {
            functionName = call.getAsString();
        } else if (call.isJsonObject()) {
            JsonObject callObject = call.getAsJsonObject();
            functionName = stringField(file, path, callObject, "function", true);
            if (callObject.has("args")) {
                if (!callObject.get("args").isJsonObject()) {
                    add(file, path + ".args", "expected an object of named arguments");
                } else {
                    arguments = callObject.getAsJsonObject("args");
                }
            }
            for (String option : callObject.keySet()) {
                if (!option.equals("function") && !option.equals("args")) {
                    add(file, path + "." + option, "unknown call option '" + option + "'");
                }
            }
        } else {
            add(file, path, "expected a function name or a call object");
            return;
        }

        if (functionName == null) return;
        Set<String> expected = functionParameters.get(functionName);
        if (expected == null) {
            add(file, path, "unknown function '" + functionName + "'");
            return;
        }
        for (String parameter : expected) {
            if (!arguments.has(parameter)) add(file, path + ".args." + parameter, "missing function argument");
        }
        for (String argument : arguments.keySet()) {
            if (!expected.contains(argument)) add(file, path + ".args." + argument, "unknown function argument");
        }
    }

    private void validateDefinitionArray(Path file, JsonArray definitions, String fileName) {
        Set<String> ids = new HashSet<>();
        for (int index = 0; index < definitions.size(); index++) {
            JsonElement element = definitions.get(index);
            String path = "$[" + index + "]";
            if (!element.isJsonObject()) {
                add(file, path, "expected an object");
                continue;
            }
            JsonObject definition = element.getAsJsonObject();
            if ("global.json".equals(fileName)) {
                validateScript(file, path, definition);
            } else if (DEFINITION_TYPES.containsKey(fileName)) {
                validateDefinition(file, path, definition, ids, fileName, DEFINITION_TYPES.get(fileName));
            }
        }
    }

    private void validateDefinition(Path file, String path, JsonObject definition, Set<String> ids, String fileName,
                                    Class<?> definitionType) {
        validateUnknownFields(file, path, definition, definitionType);

        String id = stringField(file, path, definition, "id", true);
        if (id != null && !ids.add(id)) add(file, path + ".id", "duplicate id '" + id + "'");

        for (String field : List.of("name", "texture", "slot", "material", "type")) {
            stringField(file, path, definition, field, false);
        }
        if (!"mobs.json".equals(fileName)) stringField(file, path, definition, "trigger", false);
        for (String field : List.of("maxStackSize", "durability", "defense", "protection", "nutrition",
            "hardness", "resistance", "stages", "lightLevel")) {
            numberField(file, path, definition, field);
        }

        if (definition.has("if")) validateCondition(file, path + ".if", definition.get("if"));
        if (definition.has("then")) validateActions(file, path + ".then", definition.get("then"));
        if (definition.has("energy")) validateEnergy(file, path + ".energy", definition.get("energy"));
    }

    private void validateScript(Path file, String path, JsonObject script) {
        stringField(file, path, script, "id", false);
        stringField(file, path, script, "trigger", false);
        if (script.has("if")) validateCondition(file, path + ".if", script.get("if"));
        if (!script.has("then")) {
            add(file, path + ".then", "missing action list");
        } else {
            validateActions(file, path + ".then", script.get("then"));
        }
    }

    private void validateCondition(Path file, String path, JsonElement condition) {
        if (!condition.isJsonObject()) {
            add(file, path, "expected an object condition");
            return;
        }
        JsonObject object = condition.getAsJsonObject();
        for (String field : List.of("who", "trigger", "keyPress", "var")) {
            stringField(file, path, object, field, false);
        }
        for (String field : List.of("entity", "block")) {
            if (object.has(field) && !(object.get(field).isJsonObject() || object.get(field).isJsonArray()
                || isString(object.get(field)))) {
                add(file, path + "." + field, "expected an object, array, or string selector");
            }
        }
        for (String field : List.of("query", "timeCycles", "calc", "was_hit")) {
            if (object.has(field) && !(object.get(field).isJsonObject() || object.get(field).isJsonArray())) {
                add(file, path + "." + field, "expected an object or array");
            }
        }
        if (object.has("energy") && !(object.get("energy").isJsonObject()
            || object.get("energy").isJsonPrimitive() && object.getAsJsonPrimitive("energy").isNumber())) {
            add(file, path + ".energy", "expected a numeric amount or an energy comparison object");
        }
    }

    private void validateActions(Path file, String path, JsonElement actions) {
        validateActions(file, path, actions, 0);
    }

    private void validateActions(Path file, String path, JsonElement actions, int loopDepth) {
        if (actions.isJsonArray()) {
            JsonArray array = actions.getAsJsonArray();
            for (int index = 0; index < array.size(); index++) {
                validateActions(file, path + "[" + index + "]", array.get(index), loopDepth);
            }
            return;
        }
        if (!actions.isJsonObject()) {
            add(file, path, "expected an action object or array of action objects");
            return;
        }

        JsonObject object = actions.getAsJsonObject();
        if (object.size() == 0) {
            add(file, path, "action object is empty");
            return;
        }
        for (var entry : object.entrySet()) {
            String key = entry.getKey();
            String actionPath = path + "." + key;
            String normalizedKey = key.toLowerCase(Locale.ROOT);
            if (!SCRIPT_ACTIONS.contains(normalizedKey)) {
                if (!ACTION_OPTIONS.contains(normalizedKey)) {
                    add(file, actionPath, "unknown action '" + key + "'");
                }
                continue;
            }
            JsonElement value = entry.getValue();
            switch (normalizedKey) {
                case "calculate" -> validateCalculate(file, actionPath, value);
                case "call" -> validateFunctionCall(file, actionPath, value, object.size());
                case "if" -> validateCondition(file, actionPath, value);
                case "then", "else", "run", "on_enter", "on_leave" ->
                    validateActions(file, actionPath, value, loopDepth);
                case "case" -> validateCase(file, actionPath, value, loopDepth);
                case "for" -> validateFor(file, actionPath, value, loopDepth);
                case "for_each_entity", "for_each_block" -> validateLoop(file, actionPath, value, loopDepth);
                case "while" -> validateWhile(file, actionPath, value, "while", loopDepth);
                case "dowhile" -> validateWhile(file, actionPath, value, "doWhile", loopDepth);
                case "break", "continue" -> {
                    if (loopDepth == 0) add(file, actionPath, key + " is only valid inside a loop");
                    if (object.size() != 1) add(file, actionPath, key + " must be the only action in its object");
                    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()
                        || !value.getAsBoolean()) {
                        add(file, actionPath, "expected true");
                    }
                }
                case "equip", "unequip", "onattack", "ontakedamage" -> {
                    if (value.isJsonObject() || value.isJsonArray()) {
                        validateActions(file, actionPath, value, loopDepth);
                    }
                }
                case "wait", "delay", "pause" -> {
                    if (!(value.isJsonPrimitive() || value.isJsonObject())) {
                        add(file, actionPath, "expected a duration or wait options object");
                    }
                }
                case "command", "say", "message" -> {
                    if (!(value.isJsonPrimitive() || value.isJsonObject() || value.isJsonArray())) {
                        add(file, actionPath, "expected text");
                    }
                }
                default -> {
                }
            }
        }
    }

    private void validateCalculate(Path file, String path, JsonElement value) {
        if (!value.isJsonObject()) {
            add(file, path, "expected an object with expression and store strings");
            return;
        }
        JsonObject options = value.getAsJsonObject();
        stringField(file, path, options, "expression", true);
        stringField(file, path, options, "store", true);
    }

    private void validateCase(Path file, String path, JsonElement value, int loopDepth) {
        if (!value.isJsonArray()) {
            add(file, path, "expected an array of If/Then branches");
            return;
        }
        JsonArray branches = value.getAsJsonArray();
        for (int index = 0; index < branches.size(); index++) {
            JsonElement branch = branches.get(index);
            String branchPath = path + "[" + index + "]";
            if (!branch.isJsonObject()) {
                add(file, branchPath, "expected an object with If and Then");
                continue;
            }
            JsonObject branchObject = branch.getAsJsonObject();
            if (branchObject.has("If")) validateCondition(file, branchPath + ".If", branchObject.get("If"));
            if (branchObject.has("Then")) {
                validateActions(file, branchPath + ".Then", branchObject.get("Then"), loopDepth);
            }
            if (!branchObject.has("If") || !branchObject.has("Then")) {
                add(file, branchPath, "case branch requires If and Then");
            }
        }
    }

    private void validateLoop(Path file, String path, JsonElement value, int loopDepth) {
        if (!value.isJsonObject()) {
            add(file, path, "expected an object with loop options and actions");
            return;
        }
        JsonObject loop = value.getAsJsonObject();
        if (loop.has("if")) validateCondition(file, path + ".if", loop.get("if"));
        JsonElement actions = loop.has("actions") ? loop.get("actions") : loop.get("do");
        if (actions != null) {
            validateActions(file, path + (loop.has("actions") ? ".actions" : ".do"), actions, loopDepth + 1);
        }
    }

    private void validateFor(Path file, String path, JsonElement value, int loopDepth) {
        if (!value.isJsonObject()) {
            add(file, path, "expected a loop object");
            return;
        }
        JsonObject loop = value.getAsJsonObject();
        stringField(file, path, loop, "var", true);
        if (!loop.has("range")) add(file, path + ".range", "required range is missing");
        JsonElement actions = loop.has("actions") ? loop.get("actions") : loop.get("do");
        if (actions == null) {
            add(file, path + ".actions", "missing loop actions");
        } else {
            validateActions(file, path + (loop.has("actions") ? ".actions" : ".do"), actions, loopDepth + 1);
        }
    }

    private void validateWhile(Path file, String path, JsonElement value, String loopName, int loopDepth) {
        if (!value.isJsonObject()) {
            add(file, path, "expected a loop object with condition and loop actions");
            return;
        }

        JsonObject loop = value.getAsJsonObject();
        String actionsKey = loop.has("actions") ? "actions" : loop.has("do") ? "do" : null;
        if (actionsKey == null || (loop.has("actions") && loop.has("do"))) {
            add(file, path, "requires actions or do");
        }

        JsonElement conditionElement = loop.get("condition");
        if (conditionElement == null || !conditionElement.isJsonArray()) {
            add(file, path + ".condition", "expected an array starting with a logical operator type");
        } else {
            JsonArray conditions = conditionElement.getAsJsonArray();
            if (conditions.size() < 2) {
                add(file, path + ".condition", "requires a logical operator and at least one variable comparison");
            } else {
                JsonElement typeElement = conditions.get(0);
                String operator = null;
                if (typeElement.isJsonObject() && typeElement.getAsJsonObject().size() == 1
                    && isString(typeElement.getAsJsonObject().get("type"))) {
                    operator = typeElement.getAsJsonObject().get("type").getAsString().toLowerCase(Locale.ROOT);
                }
                boolean validType = operator != null
                    && Set.of("and", "or", "not", "xor", "nand", "nor", "xnor").contains(operator);
                if (!validType) {
                    add(file, path + ".condition[0]", "expected a logical operator: and, or, not, xor, nand, nor, or xnor");
                } else if (operator.equals("not") && conditions.size() != 2) {
                    add(file, path + ".condition", "not requires exactly one variable comparison");
                }

                for (int index = 1; index < conditions.size(); index++) {
                    String comparisonPath = path + ".condition[" + index + "]";
                    JsonElement comparisonElement = conditions.get(index);
                    if (!comparisonElement.isJsonObject()) {
                        add(file, comparisonPath, "expected a variable comparison object");
                        continue;
                    }
                    JsonObject comparison = comparisonElement.getAsJsonObject();
                    stringField(file, comparisonPath, comparison, "variable", true);
                    JsonElement expected = comparison.get("equals");
                    if (expected == null || !expected.isJsonPrimitive()
                        || !expected.getAsJsonPrimitive().isBoolean()) {
                        add(file, comparisonPath + ".equals", "expected a boolean");
                    }
                    for (String key : comparison.keySet()) {
                        if (!key.equals("variable") && !key.equals("equals")) {
                            add(file, comparisonPath + "." + key, "unknown variable comparison field");
                        }
                    }
                    if (comparison.size() != 2) {
                        add(file, comparisonPath, "requires exactly variable and equals fields");
                    }
                }
            }
        }

        for (String key : loop.keySet()) {
            if (!key.equals("condition") && !key.equals("actions") && !key.equals("do")) {
                add(file, path + "." + key, "unknown " + loopName + " field");
            }
        }

        if (actionsKey == null) return;
        JsonElement actions = loop.get(actionsKey);
        if (!(actions.isJsonArray() || actions.isJsonObject())) {
            add(file, path + "." + actionsKey, "expected an action object or array of actions");
        } else {
            validateActions(file, path + "." + actionsKey, actions, loopDepth + 1);
            if (containsAction(actions, Set.of("wait", "delay", "pause"))) {
                add(file, path + "." + actionsKey,
                    "wait, delay, and pause are not supported inside " + loopName);
            }
        }
    }

    private boolean containsAction(JsonElement element, Set<String> actionNames) {
        if (element == null || element.isJsonNull()) return false;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (containsAction(child, actionNames)) return true;
            }
        } else if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                if (actionNames.contains(entry.getKey().toLowerCase(Locale.ROOT))
                    || containsAction(entry.getValue(), actionNames)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void validateEnergy(Path file, String path, JsonElement value) {
        if (!value.isJsonObject()) {
            add(file, path, "expected an energy settings object");
            return;
        }
        JsonObject energy = value.getAsJsonObject();
        stringField(file, path, energy, "type", false);
        for (String field : List.of("capacity", "maxReceive", "maxExtract", "initialEnergy")) {
            numberField(file, path, energy, field);
        }
        for (String field : List.of("inputSide", "outputSide")) {
            if (!energy.has(field)) continue;
            JsonElement side = energy.get(field);
            if (isString(side)) continue;
            if (!side.isJsonArray()) {
                add(file, path + "." + field, "expected a side name or array of side names");
                continue;
            }
            JsonArray sides = side.getAsJsonArray();
            for (int index = 0; index < sides.size(); index++) {
                if (!isString(sides.get(index))) {
                    add(file, path + "." + field + "[" + index + "]", "expected a string side name");
                }
            }
        }
    }

    private void validateCustomScripts() {
        Path directory = root.resolve("custom");
        if (!Files.exists(directory)) return;
        if (!Files.isDirectory(directory)) {
            add(directory, "$", "expected a directory");
            return;
        }
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                .sorted()
                .forEach(this::validateScriptFile);
        } catch (IOException e) {
            add(directory, "$", "could not read directory: " + safeMessage(e));
        }
    }

    private void validateScriptFile(Path file) {
        JsonElement json = readJson(file);
        if (json == null) return;
        if (!json.isJsonArray()) {
            add(file, "$", "expected an array of script objects");
            return;
        }
        validateDefinitionArray(file, json.getAsJsonArray(), "global.json");
    }

    private void validateRecipesFile() {
        Path file = root.resolve("recipes.json");
        JsonElement json = readJson(file);
        if (json == null) return;
        if (!json.isJsonArray()) {
            add(file, "$", "expected an array of recipe definitions");
            return;
        }
        JsonArray recipes = json.getAsJsonArray();
        for (int index = 0; index < recipes.size(); index++) {
            validateRecipe(file, "$[" + index + "]", recipes.get(index));
        }
    }

    private void validateIndividualRecipes() {
        Path directory = root.resolve("recipes");
        if (!Files.exists(directory)) return;
        if (!Files.isDirectory(directory)) {
            add(directory, "$", "expected a directory of individual recipe files");
            return;
        }
        try (Stream<Path> files = Files.walk(directory)) {
            files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                .sorted()
                .forEach(this::validateRecipeFile);
        } catch (IOException e) {
            add(directory, "$", "could not read recipe files: " + safeMessage(e));
        }
    }

    private void validateRecipeFile(Path file) {
        JsonElement json = readJson(file);
        if (json != null) validateRecipe(file, "$", json);
    }

    private void validateRecipe(Path file, String path, JsonElement recipe) {
        if (!recipe.isJsonObject()) {
            add(file, path, "expected a recipe object");
            return;
        }
        try {
            CraftingRecipeDefinitions.toVanillaRecipe(recipe.getAsJsonObject());
        } catch (RuntimeException e) {
            add(file, path, "invalid recipe: " + safeMessage(e));
        }
    }

    private void validateCommands() {
        Path directory = root.resolve("data").resolve(RadlinkCommon.MOD_ID).resolve("commands");
        if (!Files.exists(directory)) return;
        if (!Files.isDirectory(directory)) {
            add(directory, "$", "expected a directory of command JSON files");
            return;
        }
        try (Stream<Path> files = Files.walk(directory)) {
            files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                .sorted()
                .forEach(file -> {
                    JsonElement json = readJson(file);
                    if (json == null) return;
                    if (!json.isJsonObject()) {
                        add(file, "$", "expected a command object");
                    } else {
                        JsonObject command = json.getAsJsonObject();
                        if (!command.has("actions")) {
                            add(file, "$.actions", "missing command actions");
                        } else {
                            JsonElement actions = command.get("actions");
                            if (!actions.isJsonArray() && !actions.isJsonObject()) {
                                add(file, "$.actions", "expected an action object or array of action objects");
                            }
                        }
                        numberField(file, "$", command, "permission_level");
                    }
                });
        } catch (IOException e) {
            add(directory, "$", "could not read command files: " + safeMessage(e));
        }
    }

    private void validateRawFile(String fileName, Class<?> expectedType) {
        Path file = resolveConfigFile(fileName);
        JsonElement json = readJson(file);
        if (json != null && expectedType == JsonObject.class && !json.isJsonObject()) {
            add(file, "$", "expected a JSON object");
        }
    }

    private void validateUnknownFields(Path file, String path, JsonObject object, Class<?> definitionType) {
        Set<String> allowedFields = new HashSet<>();
        for (Field field : definitionType.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            SerializedName serializedName = field.getAnnotation(SerializedName.class);
            if (serializedName == null) {
                allowedFields.add(field.getName());
            } else {
                allowedFields.add(serializedName.value());
                allowedFields.addAll(List.of(serializedName.alternate()));
            }
        }
        for (String field : object.keySet()) {
            if (allowedFields.contains(field)) continue;
            String suggestion = closestField(field, allowedFields);
            String message = "unknown field '" + field + "'";
            if (suggestion != null) message += "; did you mean '" + suggestion + "'?";
            add(file, path + "." + field, message);
        }
    }

    private String closestField(String field, Set<String> candidates) {
        String closest = null;
        int minimumDistance = Integer.MAX_VALUE;
        boolean ambiguous = false;
        for (String candidate : candidates) {
            int distance = editDistance(field.toLowerCase(Locale.ROOT), candidate.toLowerCase(Locale.ROOT));
            if (distance < minimumDistance) {
                minimumDistance = distance;
                closest = candidate;
                ambiguous = false;
            } else if (distance == minimumDistance) {
                ambiguous = true;
            }
        }
        return minimumDistance <= 2 && !ambiguous ? closest : null;
    }

    private int editDistance(String left, String right) {
        int[] previous = new int[right.length() + 1];
        for (int index = 0; index <= right.length(); index++) previous[index] = index;
        for (int leftIndex = 1; leftIndex <= left.length(); leftIndex++) {
            int[] current = new int[right.length() + 1];
            current[0] = leftIndex;
            for (int rightIndex = 1; rightIndex <= right.length(); rightIndex++) {
                int substitutionCost = left.charAt(leftIndex - 1) == right.charAt(rightIndex - 1) ? 0 : 1;
                current[rightIndex] = Math.min(
                    Math.min(current[rightIndex - 1] + 1, previous[rightIndex] + 1),
                    previous[rightIndex - 1] + substitutionCost
                );
            }
            previous = current;
        }
        return previous[right.length()];
    }

    private JsonElement readJson(Path file) {
        if (!Files.exists(file)) return null;
        if (!Files.isRegularFile(file)) {
            add(file, "$", "expected a regular JSON file");
            return null;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader);
        } catch (RuntimeException | IOException e) {
            add(file, "$", "invalid JSON: " + safeMessage(e));
            return null;
        }
    }

    private Path resolveConfigFile(String fileName) {
        Path rootFile = root.resolve(fileName);
        if (Files.exists(rootFile)) return rootFile;
        return root.resolve("assets").resolve(RadlinkCommon.MOD_ID).resolve(fileName);
    }

    private String stringField(Path file, String path, JsonObject object, String field, boolean required) {
        if (!object.has(field) || object.get(field).isJsonNull()) {
            if (required) add(file, path + "." + field, "required string is missing");
            return null;
        }
        JsonElement value = object.get(field);
        if (!isString(value)) {
            add(file, path + "." + field, "expected a string");
            return null;
        }
        String result = value.getAsString().trim();
        if (required && result.isEmpty()) add(file, path + "." + field, "must not be empty");
        return result.isEmpty() ? null : result;
    }

    private void numberField(Path file, String path, JsonObject object, String field) {
        if (!object.has(field) || object.get(field).isJsonNull()) return;
        JsonElement value = object.get(field);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            add(file, path + "." + field, "expected a number");
        }
    }

    private boolean isString(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString();
    }

    private void add(Path file, String jsonPath, String message) {
        errors.add(new ValidationError(displayPath(file), jsonPath, message));
    }

    private String displayPath(Path file) {
        Path normalized = file.toAbsolutePath().normalize();
        if (normalized.startsWith(root)) return root.relativize(normalized).toString().replace('\\', '/');
        return normalized.toString();
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return error.getClass().getSimpleName();
        return message.replace('\n', ' ').replace('\r', ' ');
    }

    public record ValidationError(String file, String path, String message) {
        public String format() {
            return file + " " + path + ": " + message;
        }
    }
}