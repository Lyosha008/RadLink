package org.Lyosha008.radlink;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;

public final class TextJoiner {
    private TextJoiner() {}

    public static String join(JsonElement text) {
        return join(text, UnaryOperator.identity());
    }

    public static String join(JsonElement text, UnaryOperator<String> resolver) {
        if (text == null || text.isJsonNull()) return "";
        if (text.isJsonPrimitive()) return resolvePrimitive(text.getAsJsonPrimitive(), resolver);
        if (text.isJsonObject()) {
            JsonObject object = text.getAsJsonObject();
            if (object.has("unite")) return join(object.get("unite"), resolver);
            if (object.has("text")) return join(object.get("text"), resolver);
            return "";
        }

        StringBuilder result = new StringBuilder();
        int leadingSymbolsToRemove = 0;
        for (JsonElement part : text.getAsJsonArray()) {
            if (part.isJsonObject() && part.getAsJsonObject().has("RemSym")) {
                int symbolsToRemove = getRemSymCount(part.getAsJsonObject().get("RemSym"));
                if (symbolsToRemove == 0) continue;
                if (result.length() == 0) {
                    leadingSymbolsToRemove = (int) Math.min(
                        Integer.MAX_VALUE,
                        (long) leadingSymbolsToRemove + symbolsToRemove
                    );
                } else {
                    int removableSymbols = Math.min(
                        symbolsToRemove,
                        result.codePointCount(0, result.length())
                    );
                    result.setLength(result.offsetByCodePoints(result.length(), -removableSymbols));
                }
                continue;
            }

            String resolvedPart = resolvePart(part, resolver);
            int removableSymbols = Math.min(
                leadingSymbolsToRemove,
                resolvedPart.codePointCount(0, resolvedPart.length())
            );
            int startIndex = resolvedPart.offsetByCodePoints(0, removableSymbols);
            result.append(resolvedPart, startIndex, resolvedPart.length());
            leadingSymbolsToRemove -= removableSymbols;
        }
        return result.toString();
    }

    static int getRemSymCount(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return 0;
        try {
            BigDecimal count = new BigDecimal(value.getAsString());
            if (count.signum() <= 0) return 0;
            return count.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) >= 0
                ? Integer.MAX_VALUE
                : count.intValue();
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String resolvePart(JsonElement part, UnaryOperator<String> resolver) {
        if (part == null || part.isJsonNull()) return "";
        if (part.isJsonPrimitive()) return resolvePrimitive(part.getAsJsonPrimitive(), resolver);
        if (part.isJsonArray()) return join(part, resolver);
        if (part.isJsonObject()) {
            JsonObject object = part.getAsJsonObject();
            if (object.has("unite")) return join(object.get("unite"), resolver);
            if (object.has("text")) return join(object.get("text"), resolver);
        }
        return "";
    }

    private static String resolvePrimitive(JsonPrimitive value, UnaryOperator<String> resolver) {
        return resolver.apply(value.getAsString());
    }
}
