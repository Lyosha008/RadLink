package org.Lyosha008.radlink.neoforge;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NeoForgeContentSyncTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void acceptsValidManifestAndEmptyContent() {
        NeoForgeRadlinkNetwork.FileEntry file = new NeoForgeRadlinkNetwork.FileEntry(
            "items.json", 2, hash("[]"));
        NeoForgeRadlinkNetwork.ContentOffer offer = new NeoForgeRadlinkNetwork.ContentOffer(
            UUID.randomUUID(), NeoForgeContentSync.calculateManifestHash(List.of(file)), 2,
            List.of(file), List.of("radlink:example_item"));

        assertTrue(NeoForgeContentSync.isValidManifest(offer));
        assertTrue(NeoForgeContentSync.isValidManifest(new NeoForgeRadlinkNetwork.ContentOffer(
            UUID.randomUUID(), NeoForgeContentSync.calculateManifestHash(List.of()), 0, List.of(), List.of())));
    }

    @Test
    void rejectsTraversalAndMalformedRequiredItemIds() {
        NeoForgeRadlinkNetwork.FileEntry traversal = new NeoForgeRadlinkNetwork.FileEntry(
            "../outside.json", 0, hash(""));
        NeoForgeRadlinkNetwork.ContentOffer traversalOffer = new NeoForgeRadlinkNetwork.ContentOffer(
            UUID.randomUUID(), NeoForgeContentSync.calculateManifestHash(List.of(traversal)), 0,
            List.of(traversal), List.of());
        NeoForgeRadlinkNetwork.ContentOffer invalidItemOffer = new NeoForgeRadlinkNetwork.ContentOffer(
            UUID.randomUUID(), NeoForgeContentSync.calculateManifestHash(List.of()), 0,
            List.of(), List.of("bad id"));
        NeoForgeRadlinkNetwork.FileEntry unrelated = new NeoForgeRadlinkNetwork.FileEntry(
            "server.properties", 0, hash(""));
        NeoForgeRadlinkNetwork.ContentOffer unrelatedFileOffer = new NeoForgeRadlinkNetwork.ContentOffer(
            UUID.randomUUID(), NeoForgeContentSync.calculateManifestHash(List.of(unrelated)), 0,
            List.of(unrelated), List.of());

        assertFalse(NeoForgeContentSync.isValidManifest(traversalOffer));
        assertFalse(NeoForgeContentSync.isValidManifest(invalidItemOffer));
        assertFalse(NeoForgeContentSync.isValidManifest(unrelatedFileOffer));
        assertFalse(NeoForgeContentSync.isSafeRelativePath("C:/outside.json"));
        assertFalse(NeoForgeContentSync.isSafeRelativePath("assets/../outside.json"));
        assertTrue(NeoForgeContentSync.isSafeRelativePath("assets/radlink/example.json"));
    }

    @Test
    void generatedRuntimeFilesDoNotChangeTheVerifiedServerCache() throws Exception {
        Path serverContent = temporaryDirectory.resolve("content");
        Path runtimeContent = temporaryDirectory.resolve("runtime");
        Files.createDirectories(serverContent);
        Files.writeString(serverContent.resolve("items.json"), "[]");
        String downloadedHash = NeoForgeContentSync.calculateDirectoryHash(serverContent);

        NeoForgeContentCache.rebuildRuntimeDirectory(serverContent, runtimeContent);
        Path generatedModel = runtimeContent.resolve("assets/radlink/models/item/generated.json");
        Files.createDirectories(generatedModel.getParent());
        Files.writeString(generatedModel, "{}");
        Files.writeString(runtimeContent.resolve("pack.mcmeta"), "{}");

        assertEquals(downloadedHash, NeoForgeContentSync.calculateDirectoryHash(serverContent));
        assertNotEquals(downloadedHash, NeoForgeContentSync.calculateDirectoryHash(runtimeContent));
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}