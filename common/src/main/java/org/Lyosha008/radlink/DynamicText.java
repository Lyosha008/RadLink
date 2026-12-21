package org.Lyosha008.radlink;

import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import java.util.regex.Pattern;

public final class DynamicText {
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$[{\\(][^}\\)]+[}\\)]");

    private DynamicText() {}

    public static Component itemName(String name, String fallbackTranslationKey) {
        return name == null || name.isBlank()
            ? Component.translatable(fallbackTranslationKey)
            : Component.literal(resolveForClient(name));
    }

    public static String resolveForClient(String text) {
        String resolved = DistExecutor.unsafeCallWhenOn(
            Dist.CLIENT,
            () -> () -> RadlinkClient.resolveTextForCurrentPlayer(text)
        );
        return resolved == null ? text : resolved;
    }

    public static boolean hasPlaceholders(String text) {
        return text != null && PLACEHOLDER_PATTERN.matcher(text).find();
    }
}