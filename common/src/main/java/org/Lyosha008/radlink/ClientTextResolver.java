package org.Lyosha008.radlink;

import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ClientTextResolver {
    private static final Pattern VARIABLE_PATTERN = Pattern.compile("\\$[{\\(]([^}\\)]+)[}\\)]");

    private ClientTextResolver() {}

    public static String resolve(String text, Player player, Map<String, Object> vars) {
        if (text == null || !text.contains("$")) return text;

        Matcher matcher = VARIABLE_PATTERN.matcher(text);
        Map<String, Object> variables = vars == null ? Map.of() : vars;
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String key = matcher.group(1).trim();
            boolean explicitVariable = key.regionMatches(true, 0, "var:", 0, "var:".length());
            String variableName = VariableKeyResolver.normalize(key);
            String builtInValue = explicitVariable ? null : resolvePlayerPlaceholder(key, player);
            if (builtInValue != null) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(builtInValue));
                continue;
            }
            if (PlayerTextPlaceholders.isPlayerPlaceholder(key)) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group()));
                continue;
            }

            Object value = null;
            if (variables.containsKey(variableName)) {
                value = variables.get(variableName);
            } else if (VariableKeyResolver.isExplicitlyShared(key)) {
                value = variables.get(variableName);
            } else {
                if (player != null) value = variables.get(variableName + "_" + player.getUUID());
                if (value == null && variables.containsKey("global_" + variableName)) {
                    value = variables.get("global_" + variableName);
                }
            }

            if (value == null) value = 0;
            matcher.appendReplacement(result, Matcher.quoteReplacement(String.valueOf(value)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String resolvePlayerPlaceholder(String key, Player player) {
        PlayerTextPlaceholders.Selector selector = PlayerTextPlaceholders.parseSelector(key);
        if (selector != null) {
            Player selectedPlayer = findPlayer(player, selector.playerName());
            return PlayerTextPlaceholders.resolve(selector, selectedPlayer);
        }
        return PlayerTextPlaceholders.resolveProperty(player, key);
    }

    private static Player findPlayer(Player contextPlayer, String playerName) {
        if (contextPlayer == null || playerName == null) return null;
        for (Player candidate : contextPlayer.level().players()) {
            if (candidate.getName().getString().equalsIgnoreCase(playerName)) return candidate;
        }
        return null;
    }
}
