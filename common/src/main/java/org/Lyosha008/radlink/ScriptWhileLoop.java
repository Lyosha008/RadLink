package org.Lyosha008.radlink;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ScriptWhileLoop {
    enum Operator {
        AND,
        OR,
        NOT,
        XOR,
        NAND,
        NOR,
        XNOR
    }

    record Condition(String variable, boolean expected) {
    }

    record Definition(Operator operator, List<Condition> conditions, JsonElement actions) {
    }

    private ScriptWhileLoop() {
    }

    static Definition parse(JsonElement element) {
        if (element == null || !element.isJsonObject()) return null;

        JsonObject object = element.getAsJsonObject();
        String actionsKey = object.has("actions") ? "actions" : object.has("do") ? "do" : null;
        if (actionsKey == null || (object.has("actions") && object.has("do")) || !object.has("condition")
            || object.size() != 2) return null;

        JsonElement actions = object.get(actionsKey);
        if (actions == null || !(actions.isJsonArray() || actions.isJsonObject())) return null;

        JsonElement conditionElement = object.get("condition");
        if (conditionElement == null || !conditionElement.isJsonArray()) return null;
        var conditionArray = conditionElement.getAsJsonArray();
        if (conditionArray.size() < 2) return null;
        Operator operator = parseOperator(conditionArray.get(0));
        if (operator == null || (operator == Operator.NOT && conditionArray.size() != 2)) return null;

        List<Condition> conditions = new ArrayList<>();
        for (int i = 1; i < conditionArray.size(); i++) {
            JsonElement item = conditionArray.get(i);
            if (item == null || !item.isJsonObject()) return null;
            JsonObject comparison = item.getAsJsonObject();
            JsonElement variableElement = comparison.get("variable");
            JsonElement expectedElement = comparison.get("equals");
            if (comparison.size() != 2 || variableElement == null || !variableElement.isJsonPrimitive()
                || !variableElement.getAsJsonPrimitive().isString() || expectedElement == null
                || !expectedElement.isJsonPrimitive() || !expectedElement.getAsJsonPrimitive().isBoolean()) {
                return null;
            }
            String variable = VariableKeyResolver.normalize(variableElement.getAsString());
            if (variable.isBlank()) return null;
            conditions.add(new Condition(variable, expectedElement.getAsBoolean()));
        }

        return new Definition(operator, List.copyOf(conditions), actions.deepCopy());
    }

    private static Operator parseOperator(JsonElement element) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject type = element.getAsJsonObject();
        JsonElement value = type.get("type");
        if (type.size() != 1 || value == null || !value.isJsonPrimitive()
            || !value.getAsJsonPrimitive().isString()) return null;
        try {
            return Operator.valueOf(value.getAsString().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    static boolean isEnabled(Definition definition, Map<String, Object> variables) {
        if (definition == null || variables == null) return false;
        int matches = 0;
        for (Condition condition : definition.conditions()) {
            if (Boolean.valueOf(condition.expected()).equals(variables.get(condition.variable()))) matches++;
        }
        return switch (definition.operator()) {
            case AND -> matches == definition.conditions().size();
            case OR -> matches > 0;
            case NOT -> matches == 0;
            case XOR -> matches % 2 == 1;
            case NAND -> matches < definition.conditions().size();
            case NOR -> matches == 0;
            case XNOR -> matches % 2 == 0;
        };
    }
}