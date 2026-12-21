package org.Lyosha008.radlink;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.function.Function;

public final class ScriptCalculation {
    private ScriptCalculation() {}

    public static Result evaluate(JsonElement action, Function<String, String> expressionFormatter) {
        if (action == null || !action.isJsonObject()) {
            throw new IllegalArgumentException("Expected a calculate action object.");
        }

        JsonObject options = action.getAsJsonObject();
        String expression = requireString(options.get("expression"), "expression");
        String target = requireString(options.get("store"), "store");
        String formattedExpression = expressionFormatter == null
            ? expression : expressionFormatter.apply(expression);
        return new Result(target, MathExpression.evaluateForStorage(formattedExpression));
    }

    private static String requireString(JsonElement value, String field) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Calculate action requires a string '" + field + "'.");
        }
        String result = value.getAsString().trim();
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Calculate action '" + field + "' must not be empty.");
        }
        return result;
    }

    public record Result(String target, Object value) {}
}