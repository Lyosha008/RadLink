package org.Lyosha008.radlink;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.resource.PathPackResources;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.List;

public final class ForgePackCompatibility {
    private ForgePackCompatibility() {}

    public static Pack create(String id, String description, boolean required, Path path, PackType packType,
                              Pack.Position position) {
        try {
            Component title = Component.literal(description);
            PathPackResources resources = new PathPackResources(id, false, path);
            Pack.ResourcesSupplier supplier = (Pack.ResourcesSupplier) Proxy.newProxyInstance(
                Pack.ResourcesSupplier.class.getClassLoader(),
                new Class<?>[] {Pack.ResourcesSupplier.class},
                (proxy, method, arguments) -> method.getName().startsWith("open") ? resources : null
            );
            Pack.Info info = createInfo(title, packType);
            Method createMethod = findCreateMethod();
            Object[] arguments = createMethod.getParameterCount() == 9
                ? new Object[] {id, title, required, supplier, info, packType, position, false, PackSource.DEFAULT}
                : new Object[] {id, title, required, supplier, info, position, false, PackSource.DEFAULT};
            return (Pack) createMethod.invoke(null, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to create a RadLink resource pack for this Minecraft version.", e);
        }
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

    private static Method findCreateMethod() throws NoSuchMethodException {
        for (Method method : Pack.class.getDeclaredMethods()) {
            if (method.getName().equals("create") && Modifier.isStatic(method.getModifiers())
                && (method.getParameterCount() == 8 || method.getParameterCount() == 9)) {
                return method;
            }
        }
        throw new NoSuchMethodException("Unsupported Pack.create signature.");
    }
}