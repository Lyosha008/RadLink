package org.Lyosha008.radlink;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.resource.PathPackResources;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;

public final class ForgePackCompatibility {
    private ForgePackCompatibility() {}

    public static Pack create(String id, String description, boolean required, Path path, PackType packType,
                              Pack.Position position) {
        try {
            Component title = Component.literal(description);
            PathPackResources resources = new PathPackResources(id, false, path);
            Pack.ResourcesSupplier supplier = createResourcesSupplier(resources);
            Pack.Info info = createInfo(title, packType);
            Method createMethod = findCreateMethod(Pack.class);
            Object[] arguments = createMethod.getParameterTypes()[5] == PackType.class
                ? new Object[] {id, title, required, supplier, info, packType, position, false, PackSource.DEFAULT}
                : new Object[] {id, title, required, supplier, info, position, false, PackSource.DEFAULT};
            return (Pack) createMethod.invoke(null, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to create a RadLink resource pack for this Minecraft version.", e);
        }
    }

    static Pack.ResourcesSupplier createResourcesSupplier(PackResources resources) {
        return (Pack.ResourcesSupplier) Proxy.newProxyInstance(
            Pack.ResourcesSupplier.class.getClassLoader(),
            new Class<?>[] {Pack.ResourcesSupplier.class},
            (proxy, method, arguments) -> {
                if (method.getReturnType() == PackResources.class) return resources;
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "toString" -> "RadLinkPackResourcesSupplier";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == arguments[0];
                        default -> throw new UnsupportedOperationException("Unsupported supplier method: " + method);
                    };
                }
                throw new UnsupportedOperationException("Unsupported supplier method: " + method);
            }
        );
    }

    private static Pack.Info createInfo(Component description, PackType packType) throws ReflectiveOperationException {
        for (Constructor<?> constructor : Pack.Info.class.getDeclaredConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            if (parameters.length == 3 && parameters[0] == Component.class && parameters[1] == int.class) {
                return (Pack.Info) constructor.newInstance(description, packType == PackType.CLIENT_RESOURCES ? 15 : 15,
                    FeatureFlagSet.of());
            }
            if (parameters.length == 5 && parameters[0] == Component.class
                && parameters[1] == PackCompatibility.class) {
                return (Pack.Info) constructor.newInstance(description, PackCompatibility.COMPATIBLE,
                    FeatureFlagSet.of(), List.of(), false);
            }
        }
        throw new NoSuchMethodException("Unsupported Pack.Info constructor.");
    }

    static Method findCreateMethod(Class<?> packClass) throws NoSuchMethodException {
        for (Method method : packClass.getDeclaredMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (method.getReturnType() == Pack.class && Modifier.isStatic(method.getModifiers())
                && parameters.length >= 8 && parameters[0] == String.class
                && parameters[1] == Component.class && parameters[2] == boolean.class
                && parameters[3] == Pack.ResourcesSupplier.class && parameters[4] == Pack.Info.class
                && parameters[parameters.length - 2] == boolean.class
                && parameters[parameters.length - 1] == PackSource.class
                && ((parameters.length == 9 && parameters[5] == PackType.class
                    && parameters[6] == Pack.Position.class)
                    || (parameters.length == 8 && parameters[5] == Pack.Position.class))) {
                return method;
            }
        }
        throw new NoSuchMethodException("Unsupported Pack.create signature.");
    }
}