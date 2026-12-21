package org.Lyosha008.radlink.fabric;

import net.minecraft.world.entity.player.Player;
import org.Lyosha008.radlink.ClientTextResolver;
import org.Lyosha008.radlink.ScriptRuntimeServices;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class FabricDynamicText {
    private static final long VARIABLE_CACHE_NANOS = 250_000_000L;
    private static volatile Supplier<Player> clientPlayerSupplier;
    private static volatile Map<String, Object> cachedVariables = Map.of();
    private static volatile long variablesCachedAt;

    private FabricDynamicText() {}

    public static void installClientPlayerSupplier(Supplier<Player> supplier) {
        clientPlayerSupplier = supplier;
        cachedVariables = Map.of();
        variablesCachedAt = 0L;
    }

    public static String resolve(String text) {
        if (text == null || !text.contains("$")) return text;
        Supplier<Player> supplier = clientPlayerSupplier;
        if (supplier == null) return text;
        return ClientTextResolver.resolve(text, supplier.get(), loadVariables());
    }

    private static Map<String, Object> loadVariables() {
        long now = System.nanoTime();
        if (now - variablesCachedAt < VARIABLE_CACHE_NANOS) return cachedVariables;
        synchronized (FabricDynamicText.class) {
            now = System.nanoTime();
            if (now - variablesCachedAt >= VARIABLE_CACHE_NANOS) {
                cachedVariables = new LinkedHashMap<>(ScriptRuntimeServices.loadWorldVariables());
                variablesCachedAt = now;
            }
            return cachedVariables;
        }
    }
}