package org.Lyosha008.radlink;

import net.minecraft.SharedConstants;
import net.minecraft.WorldVersion;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.storage.DataVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ForgePackCompatibilityTest {
    @TempDir
    Path tempDirectory;

    @Test
    void findsObfuscated1201CreateSignature() throws NoSuchMethodException {
        Method method = ForgePackCompatibility.findCreateMethod(ObfuscatedPackFactory1201.class);

        assertEquals("m_10526_", method.getName());
        assertEquals(9, method.getParameterCount());
    }

    @Test
    void findsObfuscated1202CreateSignature() throws NoSuchMethodException {
        Method method = ForgePackCompatibility.findCreateMethod(ObfuscatedPackFactory1202.class);

        assertEquals("m_245512_", method.getName());
        assertEquals(8, method.getParameterCount());
    }

    @Test
    void opensResourcesForSrgMappedSupplierMethods() throws Throwable {
        PackResources resources = new net.minecraftforge.resource.PathPackResources("radlink_test", false, tempDirectory);
        Pack.ResourcesSupplier supplier = ForgePackCompatibility.createResourcesSupplier(resources);
        InvocationHandler handler = Proxy.getInvocationHandler(supplier);

        assertSame(resources, handler.invoke(supplier,
            ObfuscatedResourcesSupplier.class.getMethod("m_293078_", String.class),
            new Object[] {"radlink_test"}));
        assertSame(resources, handler.invoke(supplier,
            ObfuscatedResourcesSupplier.class.getMethod("m_247679_", String.class, Pack.Info.class),
            new Object[] {"radlink_test", null}));
    }

    @Test
    void createsPackUsingCurrentMinecraftApi() {
        SharedConstants.setVersion(new WorldVersion() {
            @Override
            public DataVersion getDataVersion() {
                return new DataVersion(0);
            }

            @Override
            public String getId() {
                return "test";
            }

            @Override
            public String getName() {
                return "test";
            }

            @Override
            public int getProtocolVersion() {
                return 0;
            }

            @Override
            public int getPackVersion(PackType type) {
                return 15;
            }

            @Override
            public Date getBuildTime() {
                return new Date(0);
            }

            @Override
            public boolean isStable() {
                return true;
            }
        });

        Pack pack = ForgePackCompatibility.create("radlink_test", "RadLink test", false, tempDirectory,
            PackType.CLIENT_RESOURCES, Pack.Position.TOP);

        assertNotNull(pack);
        assertEquals("radlink_test", pack.getId());
        PackResources openedResources = pack.open();
        assertNotNull(openedResources);
        openedResources.close();
    }

    private static final class ObfuscatedPackFactory1201 {
        private static Pack m_10526_(String id, Component title, boolean required, Pack.ResourcesSupplier resources,
                                     Pack.Info info, PackType type, Pack.Position position, boolean fixed,
                                     PackSource source) {
            return null;
        }
    }

    private static final class ObfuscatedPackFactory1202 {
        private static Pack m_245512_(String id, Component title, boolean required, Pack.ResourcesSupplier resources,
                                      Pack.Info info, Pack.Position position, boolean fixed, PackSource source) {
            return null;
        }
    }

    private interface ObfuscatedResourcesSupplier {
        PackResources m_293078_(String id);

        PackResources m_247679_(String id, Pack.Info info);
    }
}