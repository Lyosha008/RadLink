package org.Lyosha008.radlink.fabric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricContentPacksTest {
    @TempDir
    Path directory;

    @Test
    void installsResourceAndDataTreesAsSeparatePacks() throws IOException {
        Path content = directory.resolve("content");
        Files.createDirectories(content.resolve("assets/example/textures/item"));
        Files.createDirectories(content.resolve("data/example/functions"));
        Files.writeString(content.resolve("assets/example/textures/item/icon.png"), "texture");
        Files.writeString(content.resolve("data/example/functions/test.mcfunction"), "say hello");

        Path resourcePack = directory.resolve("resourcepack");
        FabricContentPacks.InstallResult resourceResult = FabricContentPacks.installPack(
            content, "assets", resourcePack, 18, "RadLink client resources");

        assertTrue(resourceResult.available());
        assertTrue(resourceResult.changed());
        assertEquals("texture", Files.readString(resourcePack.resolve("assets/example/textures/item/icon.png")));
        assertFalse(Files.exists(resourcePack.resolve("data")));
        assertTrue(Files.readString(resourcePack.resolve("pack.mcmeta")).contains("\"pack_format\":18"));

        Path dataPack = directory.resolve("datapack");
        FabricContentPacks.InstallResult dataResult = FabricContentPacks.installPack(
            content, "data", dataPack, 18, "RadLink server data");

        assertTrue(dataResult.available());
        assertTrue(dataResult.changed());
        assertEquals("say hello", Files.readString(dataPack.resolve("data/example/functions/test.mcfunction")));
        assertFalse(Files.exists(dataPack.resolve("assets")));
    }

    @Test
    void updatesManagedPackAndRemovesFilesDeletedFromSource() throws IOException {
        Path content = directory.resolve("content");
        Path assets = content.resolve("assets/example");
        Files.createDirectories(assets);
        Files.writeString(assets.resolve("old.txt"), "old");
        Path target = directory.resolve("managed-pack");

        FabricContentPacks.installPack(content, "assets", target, 18, "RadLink resources");
        Files.delete(assets.resolve("old.txt"));
        Files.writeString(assets.resolve("new.txt"), "new");

        FabricContentPacks.InstallResult updated = FabricContentPacks.installPack(
            content, "assets", target, 18, "RadLink resources");

        assertTrue(updated.available());
        assertTrue(updated.changed());
        assertFalse(Files.exists(target.resolve("assets/example/old.txt")));
        assertEquals("new", Files.readString(target.resolve("assets/example/new.txt")));
        assertFalse(FabricContentPacks.installPack(content, "assets", target, 18, "RadLink resources").changed());
    }

    @Test
    void refusesToReplaceUnmanagedFolderAndRemovesAnEmptyManagedPack() throws IOException {
        Path content = directory.resolve("content");
        Files.createDirectories(content.resolve("assets/example"));
        Files.writeString(content.resolve("assets/example/icon.png"), "texture");
        Path target = directory.resolve("pack");
        Files.createDirectories(target);
        Files.writeString(target.resolve("keep.txt"), "user content");

        assertThrows(IOException.class,
            () -> FabricContentPacks.installPack(content, "assets", target, 18, "RadLink resources"));
        assertEquals("user content", Files.readString(target.resolve("keep.txt")));

        Files.delete(target.resolve("keep.txt"));
        Files.delete(target);
        FabricContentPacks.installPack(content, "assets", target, 18, "RadLink resources");
        Files.delete(content.resolve("assets/example/icon.png"));

        FabricContentPacks.InstallResult removed = FabricContentPacks.installPack(
            content, "assets", target, 18, "RadLink resources");

        assertFalse(removed.available());
        assertTrue(removed.changed());
        assertFalse(Files.exists(target));
    }
}