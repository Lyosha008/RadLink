package org.Lyosha008.radlink.neoforge;

import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.RadlinkCommon;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class NeoForgeContentSync {
    static final int MAX_FILES = 1024;
    static final int MAX_FILE_SIZE = 32 * 1024 * 1024;
    static final long MAX_TOTAL_SIZE = 64L * 1024L * 1024L;
    static final int MAX_CHUNK_SIZE = 24 * 1024;
    static final int MAX_REQUIRED_ITEM_IDS = 4096;
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Set<String> ROOT_CONTENT_FILES = Set.of(
        "armor_item.json", "blocks.json", "effects.json", "global.json", "items.json", "mobs.json",
        "menu_background.json", "pack.mcmeta", "recipes.json"
    );
    private static final ConcurrentMap<Connection, ServerTransfer> SERVER_TRANSFERS = new ConcurrentHashMap<>();

    private NeoForgeContentSync() {
    }

    static void beginSync(Connection connection, Path worldRoot) {
        if (connection.isMemoryConnection()) return;
        try {
            ContentSnapshot snapshot = scanContent(worldRoot);
            LOGGER.info("[RadLink] NeoForge server content scan completed: {} files, {} bytes, hash={}",
                snapshot.files().size(), snapshot.totalSize(), snapshot.contentHash());
            ServerTransfer transfer = new ServerTransfer(worldRoot, snapshot);
            SERVER_TRANSFERS.put(connection, transfer);
            NeoForgeRadlinkNetwork.sendToClient(new NeoForgeRadlinkNetwork.ContentOffer(
                snapshot.transferId(), snapshot.contentHash(), snapshot.totalSize(), snapshot.entries(),
                snapshot.requiredItemIds()), connection);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("[RadLink] Failed to prepare NeoForge server content for synchronization.", exception);
            connection.disconnect(Component.literal("RadLink: The server could not read the world content."));
        }
    }


    static void handleRequest(NeoForgeRadlinkNetwork.ContentRequest request, Connection connection) {
        ServerTransfer transfer = SERVER_TRANSFERS.get(connection);
        if (transfer == null || !transfer.snapshot.transferId().equals(request.transferId()) || transfer.started) {
            disconnect(connection, "RadLink: unknown or repeated content synchronization request.");
            return;
        }
        transfer.started = true;
        try {
            ContentSnapshot current = scanContent(transfer.worldRoot);
            if (!current.contentHash().equals(transfer.snapshot.contentHash())) {
                throw new IOException("World content changed while it was being synchronized.");
            }
            sendContent(connection, current.withTransferId(transfer.snapshot.transferId()));
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("[RadLink] Failed while sending NeoForge server content.", exception);
            SERVER_TRANSFERS.remove(connection, transfer);
            NeoForgeRadlinkNetwork.sendToClient(
                new NeoForgeRadlinkNetwork.ContentFailure(request.transferId(), "ERROR READING WORLD FILES"),
                connection);
        }
    }

    static void handleResult(NeoForgeRadlinkNetwork.ContentResult result, Connection connection) {
        ServerTransfer transfer = SERVER_TRANSFERS.remove(connection);
        if (transfer == null || !transfer.snapshot.transferId().equals(result.transferId())) {
            disconnect(connection, "RadLink: unknown content synchronization response.");
            return;
        }
        if (!result.error().isBlank()) {
            disconnect(connection, "RadLink: synchronization failed (" + result.error() + ").");
        } else if (result.restartRequired()) {
            disconnect(connection, "RadLink: content was saved. Restart Minecraft and reconnect.");
        }
    }

    static void removeTransfer(Connection connection) {
        SERVER_TRANSFERS.remove(connection);
    }

    static String calculateDirectoryHash(Path directory) throws IOException {
        return scanContent(directory).contentHash();
    }

    private static void sendContent(Connection connection, ContentSnapshot snapshot) throws IOException {
        byte[] buffer = new byte[MAX_CHUNK_SIZE];
        for (int fileIndex = 0; fileIndex < snapshot.files().size(); fileIndex++) {
            ContentFile file = snapshot.files().get(fileIndex);
            long offset = 0;
            MessageDigest digest = newSha256();
            try (InputStream input = Files.newInputStream(file.path())) {
                int read;
                while ((read = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                    byte[] data = java.util.Arrays.copyOf(buffer, read);
                    NeoForgeRadlinkNetwork.sendToClient(new NeoForgeRadlinkNetwork.ContentChunk(
                        snapshot.transferId(), fileIndex, offset, data), connection);
                    offset += read;
                }
            }
            if (offset != file.entry().size() || !HexFormat.of().formatHex(digest.digest()).equals(file.entry().sha256())) {
                throw new IOException("Content changed during transfer: " + file.entry().path());
            }
        }
        NeoForgeRadlinkNetwork.sendToClient(new NeoForgeRadlinkNetwork.ContentComplete(snapshot.transferId()), connection);
    }

    private static ContentSnapshot scanContent(Path root) throws IOException {
        if (Files.notExists(root)) return ContentSnapshot.empty();
        if (Files.isSymbolicLink(root)) throw new IOException("The server content root cannot be a symbolic link.");
        List<Path> paths;
        try (var stream = Files.walk(root)) {
            paths = stream.filter(path -> !path.equals(root))
                .filter(path -> !Files.isSymbolicLink(path) && Files.isRegularFile(path))
                .filter(path -> !path.getFileName().toString().equalsIgnoreCase("variables.json"))
                .filter(path -> isSyncablePath(root.relativize(path).toString().replace('\\', '/')))
                .sorted(Comparator.comparing(path -> root.relativize(path).toString().replace('\\', '/')))
                .toList();
        }
        if (paths.size() > MAX_FILES) throw new IOException("Too many files in RadLink content.");

        List<ContentFile> files = new ArrayList<>(paths.size());
        long totalSize = 0;
        for (Path path : paths) {
            String relativePath = root.relativize(path).toString().replace('\\', '/');
            if (!isSafeRelativePath(relativePath)) throw new IOException("Unsafe content path: " + relativePath);
            long size = Files.size(path);
            if (size > MAX_FILE_SIZE) throw new IOException("Content file exceeds size limit: " + relativePath);
            totalSize += size;
            if (totalSize > MAX_TOTAL_SIZE) throw new IOException("Total RadLink content exceeds 64 MiB.");
            files.add(new ContentFile(path,
                new NeoForgeRadlinkNetwork.FileEntry(relativePath, size, hashFile(path))));
        }

        List<String> requiredItems = new ArrayList<>();
        CustomDefinitions.loadItems(root).stream().map(item -> normalizeItemId(item.id()).toString())
            .forEach(requiredItems::add);
        CustomDefinitions.loadArmors(root).stream()
            .map(armor -> new ResourceLocation(RadlinkCommon.MOD_ID, sanitizeId(armor.id())).toString())
            .forEach(requiredItems::add);
        CustomDefinitions.loadBlocks(root).stream()
            .map(block -> new ResourceLocation(RadlinkCommon.MOD_ID, sanitizeId(block.id())).toString())
            .forEach(requiredItems::add);
        requiredItems = requiredItems.stream().distinct().toList();
        if (requiredItems.size() > MAX_REQUIRED_ITEM_IDS) throw new IOException("Too many custom item definitions.");
        List<NeoForgeRadlinkNetwork.FileEntry> entries = files.stream().map(ContentFile::entry).toList();
        return new ContentSnapshot(UUID.randomUUID(), calculateManifestHash(entries), totalSize, files, requiredItems);
    }

    private static ResourceLocation normalizeItemId(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Custom item id cannot be blank.");
        String normalized = id.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        int separator = normalized.indexOf(':');
        if (separator < 0) return new ResourceLocation(RadlinkCommon.MOD_ID, sanitizeId(normalized));
        if (separator != normalized.lastIndexOf(':')) throw new IllegalArgumentException("Invalid custom item id: " + id);
        String namespace = normalized.substring(0, separator).replaceAll("[^a-z0-9_.-]", "");
        String path = sanitizeId(normalized.substring(separator + 1));
        if (namespace.isEmpty() || path.isEmpty()) throw new IllegalArgumentException("Invalid custom item id: " + id);
        return new ResourceLocation(namespace, path);
    }

    private static String sanitizeId(String id) {
        return id.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replaceAll("[^a-z0-9_]", "");
    }

    private static boolean isSyncablePath(String path) {
        return ROOT_CONTENT_FILES.contains(path) || path.startsWith("recipes/")
            || path.startsWith("assets/") || path.startsWith("data/");
    }

    static boolean isValidManifest(NeoForgeRadlinkNetwork.ContentOffer offer) {
        if (offer.files().size() > MAX_FILES || offer.totalSize() > MAX_TOTAL_SIZE
            || !offer.contentHash().matches("[a-f0-9]{64}")) return false;
        Set<String> paths = new HashSet<>();
        long total = 0;
        for (NeoForgeRadlinkNetwork.FileEntry file : offer.files()) {
            if (!isSafeRelativePath(file.path()) || !isSyncablePath(file.path()) || !paths.add(file.path()) || file.size() < 0
                || file.size() > MAX_FILE_SIZE || !file.sha256().matches("[a-f0-9]{64}")) return false;
            total += file.size();
            if (total > MAX_TOTAL_SIZE) return false;
        }
        for (String id : offer.requiredItemIds()) {
            if (ResourceLocation.tryParse(id) == null) return false;
        }
        return total == offer.totalSize() && calculateManifestHash(offer.files()).equals(offer.contentHash());
    }

    static boolean isSafeRelativePath(String value) {
        if (value == null || value.isBlank() || value.length() > 512 || value.startsWith("/")
            || value.contains("\\") || value.contains(":")) return false;
        for (String segment : value.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")
                || segment.chars().anyMatch(Character::isISOControl)) return false;
        }
        try {
            Path path = Path.of(value).normalize();
            return !path.isAbsolute() && !path.startsWith("..");
        } catch (InvalidPathException exception) {
            return false;
        }
    }

    static String calculateManifestHash(List<NeoForgeRadlinkNetwork.FileEntry> entries) {
        MessageDigest digest = newSha256();
        for (NeoForgeRadlinkNetwork.FileEntry entry : entries) {
            digest.update(entry.path().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(ByteBuffer.allocate(Long.BYTES).putLong(entry.size()).array());
            digest.update(HexFormat.of().parseHex(entry.sha256()));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String hashFile(Path path) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream input = new DigestInputStream(Files.newInputStream(path), digest)) {
            input.transferTo(java.io.OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static void disconnect(Connection connection, String message) {
        connection.disconnect(Component.literal(message));
    }

    private record ContentFile(Path path, NeoForgeRadlinkNetwork.FileEntry entry) {
    }

    private record ContentSnapshot(UUID transferId, String contentHash, long totalSize, List<ContentFile> files,
                                   List<String> requiredItemIds) {
        private ContentSnapshot {
            files = List.copyOf(files);
            requiredItemIds = List.copyOf(requiredItemIds);
        }

        private static ContentSnapshot empty() {
            return new ContentSnapshot(UUID.randomUUID(), calculateManifestHash(List.of()), 0, List.of(), List.of());
        }

        private List<NeoForgeRadlinkNetwork.FileEntry> entries() {
            return files.stream().map(ContentFile::entry).toList();
        }

        private ContentSnapshot withTransferId(UUID transferId) {
            return new ContentSnapshot(transferId, contentHash, totalSize, files, requiredItemIds);
        }
    }

    private static final class ServerTransfer {
        private final Path worldRoot;
        private final ContentSnapshot snapshot;
        private boolean started;

        private ServerTransfer(Path worldRoot, ContentSnapshot snapshot) {
            this.worldRoot = worldRoot;
            this.snapshot = snapshot;
        }
    }

}