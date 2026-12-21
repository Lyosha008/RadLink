package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public class LoreParser {

    public static void parseLore(JsonArray loreArray, List<Component> tooltip, UnaryOperator<String> textResolver) {
        if (loreArray == null || loreArray.isEmpty()) return;
        UnaryOperator<String> resolver = textResolver == null ? UnaryOperator.identity() : textResolver;

        for (JsonElement element : loreArray) {
            if (element == null || element.isJsonNull()) continue;

            if (element.isJsonPrimitive()) {
                tooltip.add(Component.literal(resolver.apply(element.getAsString())));
                continue;
            }

            if (element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if (obj.has("text")) {
                    JsonElement textElem = obj.get("text");

                    if (textElem.isJsonArray()) {
                        boolean lineItalic = false;

                        for (JsonElement part : textElem.getAsJsonArray()) {
                            if (part.isJsonObject() && part.getAsJsonObject().has("italic")) {
                                lineItalic = Boolean.parseBoolean(part.getAsJsonObject().get("italic").getAsString());
                            }
                        }

                        List<TextRun> lineRuns = new java.util.ArrayList<>();
                        int leadingSymbolsToRemove = 0;
                        for (JsonElement part : textElem.getAsJsonArray()) {
                            if (part.isJsonPrimitive()) {
                                leadingSymbolsToRemove = appendTextRun(
                                    lineRuns,
                                    resolver.apply(part.getAsString()),
                                    ChatFormatting.WHITE,
                                    lineItalic,
                                    leadingSymbolsToRemove
                                );
                                continue;
                            }
                            if (!part.isJsonObject()) continue;
                            JsonObject partObj = part.getAsJsonObject();
                            if (partObj.has("RemSym")) {
                                int symbolsToRemove = TextJoiner.getRemSymCount(partObj.get("RemSym"));
                                if (lineRuns.isEmpty()) {
                                    leadingSymbolsToRemove = (int) Math.min(
                                        Integer.MAX_VALUE,
                                        (long) leadingSymbolsToRemove + symbolsToRemove
                                    );
                                } else {
                                    removeTrailingText(lineRuns, symbolsToRemove);
                                }
                                continue;
                            }

                            for (Map.Entry<String, JsonElement> entry : partObj.entrySet()) {
                                String key = entry.getKey();
                                if (!entry.getValue().isJsonPrimitive()) continue;
                                String val = resolver.apply(entry.getValue().getAsString());

                                if ("italic".equalsIgnoreCase(key)) continue;

                                if ("\n".equals(val)) {
                                    tooltip.add(buildLineComponent(lineRuns, lineItalic));
                                    lineRuns.clear();
                                    continue;
                                }

                                ChatFormatting color = "text".equalsIgnoreCase(key)
                                    ? ChatFormatting.WHITE
                                    : parseColor(key);
                                leadingSymbolsToRemove = appendTextRun(
                                    lineRuns,
                                    val,
                                    color,
                                    lineItalic,
                                    leadingSymbolsToRemove
                                );
                            }
                        }

                        MutableComponent lineComponent = buildLineComponent(lineRuns, lineItalic);
                        if (!lineComponent.getString().isEmpty()) tooltip.add(lineComponent);
                    } else if (textElem.isJsonPrimitive()) {
                        tooltip.add(Component.literal(resolver.apply(textElem.getAsString())));
                    } else if (textElem.isJsonObject() && (textElem.getAsJsonObject().has("text")
                        || textElem.getAsJsonObject().has("unite"))) {
                        tooltip.add(Component.literal(TextJoiner.join(textElem, resolver)));
                    }
                }
            }
        }
    }

    private static ChatFormatting parseColor(String colorName) {
        try {                                 return ChatFormatting.valueOf(colorName.toUpperCase());
        } catch (IllegalArgumentException e) {return ChatFormatting.WHITE;}
    }

    private static int appendTextRun(
        List<TextRun> runs,
        String text,
        ChatFormatting color,
        boolean italic,
        int leadingSymbolsToRemove
    ) {
        int removableSymbols = Math.min(
            leadingSymbolsToRemove,
            text.codePointCount(0, text.length())
        );
        int startIndex = text.offsetByCodePoints(0, removableSymbols);
        String remainingText = text.substring(startIndex);
        if (!remainingText.isEmpty()) runs.add(new TextRun(remainingText, color, italic));
        return leadingSymbolsToRemove - removableSymbols;
    }

    private static void removeTrailingText(List<TextRun> runs, int symbolsToRemove) {
        int remainingToRemove = symbolsToRemove;
        while (remainingToRemove > 0 && !runs.isEmpty()) {
            int lastIndex = runs.size() - 1;
            TextRun lastRun = runs.get(lastIndex);
            int codePointCount = lastRun.text.codePointCount(0, lastRun.text.length());
            int removableSymbols = Math.min(remainingToRemove, codePointCount);
            if (removableSymbols == codePointCount) {
                runs.remove(lastIndex);
            } else {
                int endIndex = lastRun.text.offsetByCodePoints(lastRun.text.length(), -removableSymbols);
                lastRun.text = lastRun.text.substring(0, endIndex);
            }
            remainingToRemove -= removableSymbols;
        }
    }

    private static MutableComponent buildLineComponent(List<TextRun> runs, boolean italic) {
        MutableComponent line = Component.empty();
        for (TextRun run : runs) {
            ChatFormatting color = run.color;
            boolean runItalic = run.italic || italic;
            line.append(Component.literal(run.text).withStyle(style -> style.withColor(color).withItalic(runItalic)));
        }
        return line;
    }

    private static final class TextRun {
        private String text;
        private final ChatFormatting color;
        private final boolean italic;

        private TextRun(String text, ChatFormatting color, boolean italic) {
            this.text = text;
            this.color = color;
            this.italic = italic;
        }
    }
}