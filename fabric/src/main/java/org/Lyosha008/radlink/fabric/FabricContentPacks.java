package org.Lyosha008.radlink.fabric;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelResource;
import org.Lyosha008.radlink.CraftingRecipeDefinitions;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class FabricContentPacks {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricPacks");
    private static final String MARKER_FILE = ".radlink-managed-pack";
    private static final String MARKER_VALUE = "RadLink managed pack v1";
    private static final String MANAGED_PACK_PREFIX = "radlink-managed-";
    private static final int MAX_FILES = 512;
    private static final long MAX_PACK_SIZE = 64L * 1024 * 1024;

    private FabricContentPacks() {}

    public static void registerServer() {
        ServerLifecycleEvents.SERVER_STARTED.register(FabricContentPacks::activateServerDataPack);
    }

    static InstallResult installPack(Path contentDirectory, String contentFolder, Path target, int packFormat,
                                     String description) throws IOException {
        Path source = contentDirectory == null ? null : contentDirectory.resolve(contentFolder);
        List<Path> files = collectPackFiles(source);
        if (files.isEmpty()) {
            return new InstallResult(false, removeManagedPack(target));
        }

        byte[] metadata = readOrCreateMetadata(contentDirectory, packFormat, description);
        if (isManagedPack(target) && packMatches(source, files, target, metadata)) {
            return new InstallResult(true, false);
        }

        removeManagedPack(target);
        Files.createDirectories(target.getParent());
        Files.createDirectory(target);
        Files.writeString(target.resolve(MARKER_FILE), MARKER_VALUE, StandardCharsets.UTF_8);
        try {
            for (Path file : files) {
                Path relative = source.relativize(file);
                Path destination = target.resolve(contentFolder).resolve(relative).normalize();
                if (!destination.startsWith(target)) {
                    throw new IOException("RadLink pack file escapes its destination.");
                }
                Files.createDirectories(destination.getParent());
                Files.copy(file, destination, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.write(target.resolve("pack.mcmeta"), metadata);
        } catch (IOException | RuntimeException exception) {
            removeManagedPack(target);
            throw exception;
        }
        return new InstallResult(true, true);
    }

    static boolean isManagedPackId(String id) {
        return id != null && id.startsWith("file/" + MANAGED_PACK_PREFIX);
    }

    static String serverPackName(Path contentDirectory) {
        return MANAGED_PACK_PREFIX + "data-" + hash(contentDirectory.toAbsolutePath().normalize().toString()).substring(0, 12);
    }

    static String clientPackName(String serverAddress) {
        return MANAGED_PACK_PREFIX + "client-" + addressHash(serverAddress);
    }

    private static void activateServerDataPack(MinecraftServer server) {
        Path contentDirectory = FabricContentConfig.getConfiguredContentDirectory();
        if (contentDirectory == null) {
            return;
        }
        reloadServerDataPack(server).whenComplete((unused, failure) -> {
            if (failure != null) LOGGER.error("Could not activate RadLink data pack from {}.", contentDirectory, failure);
        });
    }

    public static CompletableFuture<Void> reloadServerDataPack(MinecraftServer server) {
        Path contentDirectory = FabricContentConfig.getConfiguredContentDirectory();
        if (contentDirectory == null) return CompletableFuture.completedFuture(null);

        try {
            String packName = serverPackName(contentDirectory);
            String packId = "file/" + packName;
            Path dataPacksDirectory = server.getWorldPath(LevelResource.DATAPACK_DIR).toAbsolutePath().normalize();
            Path target = dataPacksDirectory.resolve(packName).normalize();
            if (!target.startsWith(dataPacksDirectory)) {
                throw new IOException("Invalid RadLink data pack destination.");
            }
            CraftingRecipeDefinitions.generate(contentDirectory);
            InstallResult installed = installPack(contentDirectory, "data", target,
                SharedConstants.DATA_PACK_FORMAT, "RadLink server data");
            PackRepository repository = server.getPackRepository();
            Set<String> selected = new LinkedHashSet<>(repository.getSelectedIds());
            repository.reload();
            selected.addAll(repository.getSelectedIds());
            selected.removeIf(id -> !repository.isAvailable(id));
            if (installed.available() && repository.isAvailable(packId)) selected.add(packId);
            else selected.remove(packId);
            repository.setSelected(selected);
            return server.reloadResources(selected).thenRun(() -> {
                if (installed.available()) {
                    LOGGER.info("Activated RadLink data pack '{}' for world {}.", target,
                        server.getWorldPath(LevelResource.ROOT).getFileName());
                }
            });
        } catch (IOException | RuntimeException exception) {
            return CompletableFuture.failedFuture(exception);
        }
    }

    private static List<Path> collectPackFiles(Path source) throws IOException {
        if (source == null || Files.notExists(source) || Files.isSymbolicLink(source)
            || !Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        List<Path> files;
        try (var stream = Files.walk(source)) {
            files = stream.filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                .sorted(Comparator.comparing(path -> source.relativize(path).toString().replace('\\', '/')))
                .toList();
        }
        if (files.size() > MAX_FILES) {
            throw new IOException("RadLink pack contains too many files (maximum " + MAX_FILES + ").");
        }
        long totalSize = 0;
        for (Path file : files) {
            totalSize += Files.size(file);
            if (totalSize > MAX_PACK_SIZE) {
                throw new IOException("RadLink pack exceeds the 64 MiB size limit.");
            }
        }
        return files;
    }

    private static byte[] readOrCreateMetadata(Path contentDirectory, int packFormat, String description)
        throws IOException {
        Path metadata = contentDirectory == null ? null : contentDirectory.resolve("pack.mcmeta");
        if (metadata != null && Files.isRegularFile(metadata, LinkOption.NOFOLLOW_LINKS)
            && !Files.isSymbolicLink(metadata)) {
            if (Files.size(metadata) > 1024 * 1024) {
                throw new IOException("RadLink pack.mcmeta exceeds the 1 MiB size limit.");
            }
            return Files.readAllBytes(metadata);
        }
        String json = "{\"pack\":{\"pack_format\":" + packFormat + ",\"description\":\""
            + description + "\"}}";
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private static boolean isManagedPack(Path target) {
        Path marker = target.resolve(MARKER_FILE);
        try {
            return Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(target)
                && Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(marker)
                && Files.readString(marker, StandardCharsets.UTF_8).equals(MARKER_VALUE);
        } catch (IOException exception) {
            return false;
        }
    }

    private static boolean packMatches(Path source, List<Path> sourceFiles, Path target, byte[] metadata)
        throws IOException {
        if (!isManagedPack(target) || !Files.isRegularFile(target.resolve("pack.mcmeta"))
            || !java.util.Arrays.equals(Files.readAllBytes(target.resolve("pack.mcmeta")), metadata)) {
            return false;
        }
        List<Path> targetFiles;
        try (var stream = Files.walk(target.resolve(source.getFileName()))) {
            targetFiles = stream.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                .sorted(Comparator.comparing(path -> target.resolve(source.getFileName()).relativize(path)
                    .toString().replace('\\', '/')))
                .toList();
        } catch (IOException | RuntimeException exception) {
            return false;
        }
        if (sourceFiles.size() != targetFiles.size()) {
            return false;
        }
        for (int index = 0; index < sourceFiles.size(); index++) {
            if (!source.relativize(sourceFiles.get(index)).equals(target.resolve(source.getFileName()).relativize(targetFiles.get(index)))
                || Files.mismatch(sourceFiles.get(index), targetFiles.get(index)) != -1) {
                return false;
            }
        }
        return true;
    }

    private static boolean removeManagedPack(Path target) throws IOException {
        if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        if (!isManagedPack(target)) {
            throw new IOException("Refusing to overwrite an unmanaged pack at " + target);
        }
        try (var stream = Files.walk(target)) {
            for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
        return true;
    }

    private static String addressHash(String value) {
        String normalized = value == null || value.isBlank() ? "local" : value.trim().toLowerCase(java.util.Locale.ROOT);
        return hash(normalized).substring(0, 12);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    record InstallResult(boolean available, boolean changed) {}
}