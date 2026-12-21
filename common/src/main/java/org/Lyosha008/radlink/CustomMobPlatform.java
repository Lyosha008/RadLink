package org.Lyosha008.radlink;

import net.minecraft.world.entity.EntityType;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;

public final class CustomMobPlatform {
    private static volatile Function<EntityType<?>, CustomDefinitions.CustomMobDefinition> definitionResolver = type -> null;
    private static volatile UnaryOperator<String> nameResolver = UnaryOperator.identity();

    private CustomMobPlatform() {
    }

    public static void install(Function<EntityType<?>, CustomDefinitions.CustomMobDefinition> resolver,
                               UnaryOperator<String> textResolver) {
        definitionResolver = Objects.requireNonNull(resolver, "resolver");
        nameResolver = Objects.requireNonNull(textResolver, "textResolver");
    }

    public static CustomDefinitions.CustomMobDefinition getDefinition(EntityType<?> entityType) {
        return definitionResolver.apply(entityType);
    }

    public static String resolveName(String name) {
        return nameResolver.apply(name);
    }
}
