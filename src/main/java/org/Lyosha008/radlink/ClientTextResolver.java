package org.Lyosha008.radlink;

import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ClientTextResolver {
    private static final Pattern VARIABLE_PATTERN = Pattern.compile("\\$[{\\(]([^}\\)]+)[}\\)]");

    private ClientTextResolver() {}

    public static String resolve(String text, Player player) {
        if (text == null || !text.contains("$")) return text;

        Matcher matcher = VARIABLE_PATTERN.matcher(text);
        Map<String, Object> vars = Radlink.loadWorldVariables();
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String key = matcher.group(1).trim();
            Object value = null;
            if (key.startsWith("global_")) {
                value = vars.get(key);
            } else {
                if (player != null) value = vars.get(key + "_" + player.getUUID());
                if (value == null && vars.containsKey("global_" + key)) value = vars.get("global_" + key);
                if (value == null && vars.containsKey(key)) value = vars.get(key);
            }

            if (value == null) value = 0;
            matcher.appendReplacement(result, Matcher.quoteReplacement(String.valueOf(value)));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
