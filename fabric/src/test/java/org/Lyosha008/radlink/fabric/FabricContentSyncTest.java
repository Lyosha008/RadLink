package org.Lyosha008.radlink.fabric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricContentSyncTest {
    @TempDir
    Path contentDirectory;

    @Test
    void syncsSupportedFilesButNeverVariablesOrUnrelatedFiles() throws IOException {
        Files.writeString(contentDirectory.resolve("global.json"), "[]");
        Files.writeString(contentDirectory.resolve("items.json"), "[]");
        Files.writeString(contentDirectory.resolve("recipes.json"), "[]");
        Files.writeString(contentDirectory.resolve("variables.json"), "{\"private_value\": 1}");
        Files.writeString(contentDirectory.resolve("server.properties"), "secret=value");
        Files.createDirectories(contentDirectory.resolve("custom"));
        Files.writeString(contentDirectory.resolve("custom/example.json"), "{}");
        Files.createDirectories(contentDirectory.resolve("recipes"));
        Files.writeString(contentDirectory.resolve("recipes/example.json"), "{}");
        Files.createDirectories(contentDirectory.resolve("data/radlink/recipes"));
        Files.writeString(contentDirectory.resolve("data/radlink/recipes/example.json"), "{}");

        FabricContentSync.Snapshot snapshot = FabricContentSync.scanContent(contentDirectory);

        assertEquals(6, snapshot.files().size());
        assertTrue(snapshot.files().stream().anyMatch(file -> file.path().equals("items.json")));
        assertTrue(snapshot.files().stream().anyMatch(file -> file.path().equals("global.json")));
        assertTrue(snapshot.files().stream().anyMatch(file -> file.path().equals("recipes.json")));
        assertTrue(snapshot.files().stream().anyMatch(file -> file.path().equals("custom/example.json")));
        assertTrue(snapshot.files().stream().anyMatch(file -> file.path().equals("recipes/example.json")));
        assertTrue(snapshot.files().stream().anyMatch(file -> file.path().equals("data/radlink/recipes/example.json")));
        assertTrue(FabricContentSync.isValidManifest(snapshot.files(), snapshot.totalSize(), snapshot.contentHash()));
    }

    @Test
    void manifestHashIsStableAndRejectsTraversalPaths() throws IOException {
        Files.writeString(contentDirectory.resolve("blocks.json"), "[]");

        FabricContentSync.Snapshot first = FabricContentSync.scanContent(contentDirectory);
        FabricContentSync.Snapshot second = FabricContentSync.scanContent(contentDirectory);

        assertEquals(first.contentHash(), second.contentHash());
        assertFalse(FabricContentSync.isSafeRelativePath("../outside.json"));
        assertFalse(FabricContentSync.isSafeRelativePath("C:/outside.json"));
        assertFalse(FabricContentSync.isSafeContentPathForSync("server.properties"));
        assertTrue(FabricContentSync.isSafeContentPathForSync("assets/radlink/models/item/example.json"));
    }
}