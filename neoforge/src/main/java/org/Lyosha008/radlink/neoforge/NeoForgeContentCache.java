package org.Lyosha008.radlink.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.UUID;

final class NeoForgeContentCache {
    private static final Logger LOGGER = LogManager.getLogger();
    private static Path downloadedDirectory;
    private static String contentHash = "";
    private static String selectedAddress = "";

    private NeoForgeContentCache() {
    }

    static void loadBeforeRegistries() {
        downloadedDirectory = null;
        contentHash = "";
        if (FMLEnvironment.dist != Dist.CLIENT) {
            selectedAddress = "";
            return;
        }
        selectedAddress = NeoForgeCustomContentRegistry.getConfiguredServerAddress();
        if (selectedAddress.isBlank()) return;

        Path gameDirectory = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
        if (NeoForgeCustomContentRegistry.getConfiguredLocalWorld(gameDirectory, selectedAddress) != null) return;

        Path cacheDirectory = cacheDirectory(selectedAddress);
        Path contentDirectory = cacheDirectory.resolve("content");
        Path runtimeDirectory = cacheDirectory.resolve("runtime");
        Path hashFile = cacheDirectory.resolve("manifest.sha256");
        if (!Files.isDirectory(contentDirectory) || !Files.isRegularFile(hashFile)
            || Files.isSymbolicLink(contentDirectory) || Files.isSymbolicLink(hashFile)) {
            return;
        }

        try {
            String savedHash = Files.readString(hashFile, StandardCharsets.US_ASCII).trim();
            String actualHash = NeoForgeContentSync.calculateDirectoryHash(contentDirectory);
            if (!savedHash.matches("[a-f0-9]{64}") || !savedHash.equals(actualHash)) {
                LOGGER.warn("[RadLink] Ignoring invalid NeoForge content cache for '{}'.", selectedAddress);
                return;
            }
            rebuildRuntimeDirectory(contentDirectory, runtimeDirectory);
            downloadedDirectory = runtimeDirectory;
            contentHash = actualHash;
            LOGGER.info("[RadLink] Loaded verified NeoForge content cache for '{}' (hash={}).",
                selectedAddress, actualHash);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("[RadLink] Could not verify NeoForge content cache for '{}'.", selectedAddress, exception);
        }
    }

    static Path getDownloadedDirectory() {
        return downloadedDirectory;
    }

    static boolean isRemoteTargetSelected() {
        return !selectedAddress.isBlank()
            && (NeoForgeCustomContentRegistry.getConfiguredLocalWorld(
                FMLPaths.GAMEDIR.get().toAbsolutePath().normalize(), selectedAddress) == null);
    }

    static String getContentHash() {
        return contentHash;
    }

    static Path createStagingDirectory(String serverAddress, UUID transferId) throws IOException {
        Path cacheRoot = cacheRoot();
        Files.createDirectories(cacheRoot);
        Path serverCache = cacheDirectory(serverAddress);
        Files.createDirectories(serverCache);
        return Files.createTempDirectory(serverCache, ".incoming-" + transferId + "-");
    }

    static void publish(String serverAddress, String hash, Path stagingDirectory) throws IOException {
        Path serverCache = cacheDirectory(serverAddress);
        Path cacheRoot = cacheRoot();
        if (!stagingDirectory.normalize().startsWith(cacheRoot) || Files.isSymbolicLink(stagingDirectory)) {
            throw new IOException("NeoForge content staging directory is outside the cache root.");
        }
        Files.createDirectories(serverCache);
        Path contentDirectory = serverCache.resolve("content");
        Path previousDirectory = serverCache.resolve(".previous-content");
        Path hashFile = serverCache.resolve("manifest.sha256");
        Path temporaryHash = Files.createTempFile(serverCache, ".manifest-", ".tmp");
        boolean previousMoved = false;
        boolean newContentMoved = false;
        try {
            deleteTree(previousDirectory);
            if (Files.exists(contentDirectory)) {
                move(contentDirectory, previousDirectory);
                previousMoved = true;
            }
            move(stagingDirectory, contentDirectory);
            newContentMoved = true;
            Files.writeString(temporaryHash, hash, StandardCharsets.US_ASCII);
            move(temporaryHash, hashFile);
            try {
                deleteTree(previousDirectory);
            } catch (IOException exception) {
                LOGGER.warn("[RadLink] Could not remove the previous NeoForge content cache {}.",
                    previousDirectory, exception);
            }
        } catch (IOException | RuntimeException exception) {
            if (newContentMoved) deleteTree(contentDirectory);
            if (previousMoved && Files.exists(previousDirectory)) move(previousDirectory, contentDirectory);
            throw exception;
        } finally {
            Files.deleteIfExists(temporaryHash);
            if (Files.exists(stagingDirectory)) deleteTree(stagingDirectory);
        }
    }

    static void discard(Path stagingDirectory) {
        if (stagingDirectory == null) return;
        try {
            if (stagingDirectory.normalize().startsWith(cacheRoot())) deleteTree(stagingDirectory);
        } catch (IOException exception) {
            LOGGER.warn("[RadLink] Could not remove incomplete NeoForge content staging directory {}.",
                stagingDirectory, exception);
        }
    }

    private static Path cacheRoot() {
        return FMLPaths.GAMEDIR.get().toAbsolutePath().normalize().resolve("radlink").resolve("cache");
    }

    private static Path cacheDirectory(String address) {
        return cacheRoot().resolve(addressHash(address));
    }

    private static String addressHash(String address) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(address.trim().toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static void move(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void rebuildRuntimeDirectory(Path source, Path target) throws IOException {
        if (Files.isSymbolicLink(source) || Files.isSymbolicLink(target)) {
            throw new IOException("NeoForge content cache directories cannot be symbolic links.");
        }
        Path temporary = Files.createTempDirectory(target.getParent(), ".runtime-");
        Path previous = target.resolveSibling(".previous-runtime");
        boolean previousMoved = false;
        boolean newRuntimeMoved = false;
        try {
            try (var stream = Files.walk(source)) {
                for (Path entry : stream.toList()) {
                    if (Files.isSymbolicLink(entry)) throw new IOException("Symbolic link in NeoForge content cache.");
                    Path destination = temporary.resolve(source.relativize(entry)).normalize();
                    if (!destination.startsWith(temporary)) throw new IOException("Invalid cache path.");
                    if (Files.isDirectory(entry)) {
                        Files.createDirectories(destination);
                    } else if (Files.isRegularFile(entry)) {
                        Files.createDirectories(destination.getParent());
                        Files.copy(entry, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
            deleteTree(previous);
            if (Files.exists(target)) {
                move(target, previous);
                previousMoved = true;
            }
            move(temporary, target);
            newRuntimeMoved = true;
            try {
                deleteTree(previous);
            } catch (IOException exception) {
                LOGGER.warn("[RadLink] Could not remove the previous NeoForge runtime content directory {}.",
                    previous, exception);
            }
        } catch (IOException | RuntimeException exception) {
            if (newRuntimeMoved) deleteTree(target);
            if (previousMoved && Files.exists(previous)) move(previous, target);
            throw exception;
        } finally {
            if (Files.exists(temporary)) deleteTree(temporary);
        }
    }

    private static void deleteTree(Path path) throws IOException {
        if (Files.notExists(path)) return;
        try (var stream = Files.walk(path)) {
            for (Path entry : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
        }
    }
}