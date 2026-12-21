package org.Lyosha008.radlink.fabric;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class FabricContentSync {
    public static final ResourceLocation OFFER = new ResourceLocation(RadlinkCommon.MOD_ID, "content_offer");
    public static final ResourceLocation REQUEST = new ResourceLocation(RadlinkCommon.MOD_ID, "content_request");
    public static final ResourceLocation CHUNK = new ResourceLocation(RadlinkCommon.MOD_ID, "content_chunk");
    public static final ResourceLocation COMPLETE = new ResourceLocation(RadlinkCommon.MOD_ID, "content_complete");
    public static final ResourceLocation RESULT = new ResourceLocation(RadlinkCommon.MOD_ID, "content_result");
    public static final ResourceLocation FAILURE = new ResourceLocation(RadlinkCommon.MOD_ID, "content_failure");

    public static final int MAX_CHUNK_SIZE = 32 * 1024;
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricSync");
    private static final int MAX_FILES = 512;
    private static final long MAX_FILE_SIZE = 16L * 1024 * 1024;
    private static final long MAX_TOTAL_SIZE = 64L * 1024 * 1024;
    private static final int MAX_PATH_LENGTH = 512;
    private static final Set<String> ROOT_CONTENT_FILES = Set.of(
        "armor_item.json", "blocks.json", "effects.json", "global.json", "items.json", "mobs.json",
        "menu_background.json", "pack.mcmeta", "recipes.json"
    );
    private static final ConcurrentMap<UUID, ServerTransfer> TRANSFERS = new ConcurrentHashMap<>();

    private FabricContentSync() {}

    public static void registerServer() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!server.isDedicatedServer()) {
                return;
            }

            ServerPlayer player = handler.player;
            try {
                Snapshot snapshot = scanContent(FabricContentConfig.getConfiguredContentDirectory());
                if (!ServerPlayNetworking.canSend(player, OFFER)) {
                    if (!snapshot.files().isEmpty()) {
                        player.connection.disconnect(Component.literal(
                            "RadLink server content requires the RadLink Fabric client."));
                    }
                    return;
                }

                TRANSFERS.put(player.getUUID(), new ServerTransfer(snapshot));
                ServerPlayNetworking.send(player, OFFER, createOfferPacket(snapshot));
                LOGGER.info("Offered {} RadLink files ({} bytes, hash {}) to {}.", snapshot.files().size(),
                    snapshot.totalSize(), snapshot.contentHash(), player.getGameProfile().getName());
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Unable to prepare Fabric content synchronization for {}.",
                    player.getGameProfile().getName(), exception);
                player.connection.disconnect(Component.literal("RadLink could not read server content files."));
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            TRANSFERS.remove(handler.player.getUUID()));

        ServerPlayNetworking.registerGlobalReceiver(REQUEST, (server, player, handler, buffer, responseSender) -> {
            UUID transferId;
            try {
                transferId = buffer.readUUID();
            } catch (RuntimeException exception) {
                server.execute(() -> disconnect(player, "RadLink received an invalid content request."));
                return;
            }
            server.execute(() -> sendContent(player, transferId));
        });

        ServerPlayNetworking.registerGlobalReceiver(RESULT, (server, player, handler, buffer, responseSender) -> {
            UUID transferId;
            int status;
            String reason;
            try {
                transferId = buffer.readUUID();
                status = buffer.readUnsignedByte();
                reason = buffer.readUtf(256);
            } catch (RuntimeException exception) {
                server.execute(() -> disconnect(player, "RadLink received an invalid synchronization response."));
                return;
            }
            server.execute(() -> handleResult(player, transferId, status, reason));
        });
    }

    public static Path getCachedContentDirectory(String address) {
        try {
            Path cacheRoot = getServerCacheRoot(address);
            if (Files.isSymbolicLink(cacheRoot) || Files.isSymbolicLink(cacheRoot.getParent())
                || Files.isSymbolicLink(cacheRoot.getParent().getParent())) {
                return null;
            }
            Path currentFile = cacheRoot.resolve("current.txt");
            if (!Files.isRegularFile(currentFile) || Files.isSymbolicLink(currentFile)) {
                return null;
            }
            String hash = Files.readString(currentFile, StandardCharsets.UTF_8).trim();
            if (!hash.matches("[a-f0-9]{64}")) {
                return null;
            }
            Path contentDirectory = cacheRoot.resolve("pack-" + hash).normalize();
            Path marker = contentDirectory.resolve(".radlink-content-hash");
            if (!contentDirectory.startsWith(cacheRoot) || !Files.isDirectory(contentDirectory)
                || Files.isSymbolicLink(contentDirectory) || !Files.isRegularFile(marker)
                || Files.isSymbolicLink(marker) || !Files.readString(marker, StandardCharsets.UTF_8).trim().equals(hash)) {
                return null;
            }
            return contentDirectory;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Unable to read Fabric server content cache for '{}'.", address, exception);
            return null;
        }
    }

    public static String getCachedContentHash(String address) {
        Path contentDirectory = getCachedContentDirectory(address);
        if (contentDirectory == null) {
            return "";
        }
        try {
            return Files.readString(contentDirectory.resolve(".radlink-content-hash"), StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            return "";
        }
    }

    static Snapshot readOffer(FriendlyByteBuf buffer) {
        UUID transferId = buffer.readUUID();
        String contentHash = buffer.readUtf(64);
        long totalSize = buffer.readLong();
        int fileCount = buffer.readVarInt();
        if (fileCount < 0 || fileCount > MAX_FILES) {
            throw new IllegalArgumentException("Invalid RadLink file count.");
        }

        List<FileEntry> files = new ArrayList<>(fileCount);
        for (int index = 0; index < fileCount; index++) {
            files.add(new FileEntry(buffer.readUtf(MAX_PATH_LENGTH), buffer.readLong(), buffer.readUtf(64)));
        }
        if (!isValidManifest(files, totalSize, contentHash)) {
            throw new IllegalArgumentException("Invalid RadLink file manifest.");
        }
        return new Snapshot(transferId, contentHash, totalSize, files);
    }


    static FriendlyByteBuf createChunkPacket(UUID transferId, int fileIndex, long offset, byte[] bytes) {
        FriendlyByteBuf buffer = PacketByteBufs.create();
        buffer.writeUUID(transferId);
        buffer.writeVarInt(fileIndex);
        buffer.writeLong(offset);
        buffer.writeVarInt(bytes.length);
        buffer.writeBytes(bytes);
        return buffer;
    }

    static Snapshot scanContent(Path root) throws IOException {
        if (root == null || Files.notExists(root)) {
            return Snapshot.empty();
        }
        if (Files.isSymbolicLink(root)) {
            throw new IOException("The configured RadLink content folder cannot be a symbolic link.");
        }

        List<Path> paths;
        try (var stream = Files.walk(root)) {
            paths = stream
                .filter(path -> !path.equals(root))
                .filter(path -> !Files.isSymbolicLink(path) && Files.isRegularFile(path))
                .filter(path -> !path.getFileName().toString().equalsIgnoreCase("variables.json"))
                .filter(path -> isSyncablePath(root.relativize(path).toString().replace('\\', '/')))
                .sorted(Comparator.comparing(path -> root.relativize(path).toString().replace('\\', '/')))
                .toList();
        }

        if (paths.size() > MAX_FILES) {
            throw new IOException("Too many files in the RadLink content folder (maximum " + MAX_FILES + ").");
        }

        List<FileEntry> files = new ArrayList<>(paths.size());
        long totalSize = 0;
        for (Path path : paths) {
            String relativePath = root.relativize(path).toString().replace('\\', '/');
            if (!isSafeRelativePath(relativePath)) {
                throw new IOException("Invalid RadLink content path: " + relativePath);
            }
            long size = Files.size(path);
            if (size > MAX_FILE_SIZE) {
                throw new IOException("RadLink file exceeds the per-file size limit: " + relativePath);
            }
            totalSize += size;
            if (totalSize > MAX_TOTAL_SIZE) {
                throw new IOException("RadLink files exceed the total transfer limit of 64 MiB.");
            }
            files.add(new FileEntry(relativePath, size, hashFile(path)));
        }
        return new Snapshot(UUID.randomUUID(), calculateManifestHash(files), totalSize, files);
    }

    static boolean isValidManifest(List<FileEntry> files, long totalSize, String contentHash) {
        if (totalSize < 0 || totalSize > MAX_TOTAL_SIZE || files.size() > MAX_FILES
            || contentHash == null || !contentHash.matches("[a-f0-9]{64}")) {
            return false;
        }
        Set<String> seenPaths = new HashSet<>();
        long measuredSize = 0;
        for (FileEntry file : files) {
            if (!isSafeRelativePath(file.path()) || !seenPaths.add(file.path())
                || file.size() < 0 || file.size() > MAX_FILE_SIZE || !file.sha256().matches("[a-f0-9]{64}")) {
                return false;
            }
            measuredSize += file.size();
            if (measuredSize > MAX_TOTAL_SIZE) {
                return false;
            }
        }
        return measuredSize == totalSize && calculateManifestHash(files).equals(contentHash);
    }

    static boolean isSafeRelativePath(String value) {
        if (value == null || value.isBlank() || value.length() > MAX_PATH_LENGTH || value.startsWith("/")
            || value.contains("\\") || value.contains(":")) {
            return false;
        }
        for (String segment : value.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")
                || segment.chars().anyMatch(Character::isISOControl)) {
                return false;
            }
        }
        try {
            Path path = Path.of(value).normalize();
            return !path.isAbsolute() && !path.startsWith("..");
        } catch (InvalidPathException exception) {
            return false;
        }
    }

    private static boolean isSyncablePath(String path) {
        return ROOT_CONTENT_FILES.contains(path) || path.startsWith("recipes/") || path.startsWith("custom/")
            || path.startsWith("assets/") || path.startsWith("data/");
    }

    private static void sendContent(ServerPlayer player, UUID transferId) {
        ServerTransfer transfer = TRANSFERS.get(player.getUUID());
        if (transfer == null || transfer.requested || !transfer.snapshot.transferId().equals(transferId)) {
            disconnect(player, "RadLink received an unexpected content request.");
            return;
        }
        transfer.requested = true;
        try {
            Snapshot current = scanContent(FabricContentConfig.getConfiguredContentDirectory());
            if (!current.contentHash().equals(transfer.snapshot.contentHash())) {
                throw new IOException("Server content changed during synchronization.");
            }
            for (int fileIndex = 0; fileIndex < transfer.snapshot.files().size(); fileIndex++) {
                FileEntry entry = transfer.snapshot.files().get(fileIndex);
                Path filePath = transfer.root.resolve(entry.path()).normalize();
                if (!filePath.startsWith(transfer.root)) {
                    throw new IOException("Invalid server content path.");
                }
                MessageDigest digest = newSha256();
                long offset = 0;
                try (InputStream input = Files.newInputStream(filePath)) {
                    byte[] chunk = new byte[MAX_CHUNK_SIZE];
                    int read;
                    while ((read = input.read(chunk)) != -1) {
                        byte[] bytes = java.util.Arrays.copyOf(chunk, read);
                        digest.update(bytes);
                        ServerPlayNetworking.send(player, CHUNK,
                            createChunkPacket(transferId, fileIndex, offset, bytes));
                        offset += read;
                    }
                }
                if (offset != entry.size() || !HexFormat.of().formatHex(digest.digest()).equals(entry.sha256())) {
                    throw new IOException("A RadLink file changed while being transferred: " + entry.path());
                }
            }
            FriendlyByteBuf complete = PacketByteBufs.create();
            complete.writeUUID(transferId);
            ServerPlayNetworking.send(player, COMPLETE, complete);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Failed to send RadLink files to {}.", player.getGameProfile().getName(), exception);
            ServerPlayNetworking.send(player, FAILURE, PacketByteBufs.create().writeUUID(transferId));
        }
    }

    private static void handleResult(ServerPlayer player, UUID transferId, int status, String reason) {
        ServerTransfer transfer = TRANSFERS.get(player.getUUID());
        if (transfer == null || !transfer.snapshot.transferId().equals(transferId) || status < 0 || status > 2) {
            disconnect(player, "RadLink received an unexpected synchronization response.");
            return;
        }
        TRANSFERS.remove(player.getUUID(), transfer);
        if (status == 1) {
            disconnect(player, "RadLink server files were saved. Restart Minecraft, then reconnect.");
        } else if (status == 2) {
            String message = reason == null || reason.isBlank() ? "content transfer failed" : reason;
            disconnect(player, "RadLink content synchronization failed: " + message);
        } else {
            LOGGER.info("RadLink content is current for {}.", player.getGameProfile().getName());
        }
    }

    private static void disconnect(ServerPlayer player, String message) {
        TRANSFERS.remove(player.getUUID());
        player.connection.disconnect(Component.literal(message));
    }

    private static String calculateManifestHash(List<FileEntry> files) {
        MessageDigest digest = newSha256();
        for (FileEntry file : files) {
            digest.update(file.path().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(ByteBuffer.allocate(Long.BYTES).putLong(file.size()).array());
            digest.update(HexFormat.of().parseHex(file.sha256()));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static String hashFile(Path path) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[MAX_CHUNK_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private static FriendlyByteBuf createOfferPacket(Snapshot snapshot) {
        FriendlyByteBuf buffer = PacketByteBufs.create();
        buffer.writeUUID(snapshot.transferId());
        buffer.writeUtf(snapshot.contentHash(), 64);
        buffer.writeLong(snapshot.totalSize());
        buffer.writeVarInt(snapshot.files().size());
        for (FileEntry file : snapshot.files()) {
            buffer.writeUtf(file.path(), MAX_PATH_LENGTH);
            buffer.writeLong(file.size());
            buffer.writeUtf(file.sha256(), 64);
        }
        return buffer;
    }

    private static Path getServerCacheRoot(String address) {
        String normalized = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        if (normalized.isBlank() || normalized.length() > 512) {
            throw new IllegalArgumentException("Invalid server address.");
        }
        String slug = normalized.replaceAll("[^a-z0-9_-]", "_");
        if (slug.length() > 64) {
            slug = slug.substring(0, 64);
        }
        String addressHash = HexFormat.of().formatHex(newSha256().digest(normalized.getBytes(StandardCharsets.UTF_8)))
            .substring(0, 12);
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("radlink").resolve("servers")
            .resolve(slug + "-" + addressHash).normalize();
    }

    static Path createStagingDirectory(String address, UUID transferId) throws IOException {
        Path cacheRoot = getServerCacheRoot(address);
        Files.createDirectories(cacheRoot);
        if (Files.isSymbolicLink(cacheRoot) || Files.isSymbolicLink(cacheRoot.getParent())
            || Files.isSymbolicLink(cacheRoot.getParent().getParent())) {
            throw new IOException("The RadLink server cache cannot contain symbolic links.");
        }
        Path staging = cacheRoot.resolve(".staging-" + transferId).normalize();
        if (!staging.startsWith(cacheRoot)) {
            throw new IOException("Invalid RadLink staging directory.");
        }
        deleteTree(staging);
        Files.createDirectory(staging);
        return staging;
    }

    static void publishStagingDirectory(String address, UUID transferId, String contentHash, Path staging)
        throws IOException {
        Path cacheRoot = getServerCacheRoot(address);
        Path normalizedStaging = staging.toAbsolutePath().normalize();
        if (!normalizedStaging.startsWith(cacheRoot.toAbsolutePath().normalize())
            || !normalizedStaging.getFileName().toString().equals(".staging-" + transferId)
            || Files.isSymbolicLink(normalizedStaging)) {
            throw new IOException("Invalid RadLink staging path.");
        }

        Files.writeString(normalizedStaging.resolve(".radlink-content-hash"), contentHash, StandardCharsets.UTF_8,
            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        Path pack = cacheRoot.resolve("pack-" + contentHash).normalize();
        if (!pack.startsWith(cacheRoot)) {
            throw new IOException("Invalid RadLink cache destination.");
        }
        if (Files.exists(pack)) {
            deleteTree(pack);
        }
        try {
            Files.move(normalizedStaging, pack, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
            Files.move(normalizedStaging, pack);
        }

        Path pointer = cacheRoot.resolve("current.txt");
        Path temporaryPointer = cacheRoot.resolve("current-" + transferId + ".tmp");
        Files.writeString(temporaryPointer, contentHash, StandardCharsets.UTF_8,
            StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        try {
            Files.move(temporaryPointer, pointer, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
            Files.move(temporaryPointer, pointer, StandardCopyOption.REPLACE_EXISTING);
        }
        pruneCache(cacheRoot, pack);
    }

    static void discardStagingDirectory(Path staging) {
        deleteTree(staging);
    }

    static boolean isSafeContentPathForSync(String path) {
        return isSafeRelativePath(path) && isSyncablePath(path);
    }

    private static void pruneCache(Path cacheRoot, Path currentPack) {
        try (var stream = Files.list(cacheRoot)) {
            List<Path> oldPacks = stream
                .filter(path -> path.getFileName().toString().matches("pack-[a-f0-9]{64}"))
                .filter(path -> !path.equals(currentPack))
                .sorted(Comparator.comparingLong(FabricContentSync::lastModified).reversed())
                .toList();
            for (int index = 2; index < oldPacks.size(); index++) {
                deleteTree(oldPacks.get(index));
            }
        } catch (IOException exception) {
            LOGGER.warn("Could not prune old RadLink server caches in {}.", cacheRoot, exception);
        }
    }

    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException exception) {
            return 0;
        }
    }

    private static void deleteTree(Path path) {
        if (path == null || Files.notExists(path)) {
            return;
        }
        try (var stream = Files.walk(path)) {
            for (Path entry : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
        } catch (IOException exception) {
            LOGGER.warn("Could not remove RadLink staging/cache path {}.", path, exception);
        }
    }

    record FileEntry(String path, long size, String sha256) {}

    record Snapshot(UUID transferId, String contentHash, long totalSize, List<FileEntry> files) {
        Snapshot {
            files = List.copyOf(files);
        }

        static Snapshot empty() {
            return new Snapshot(new UUID(0, 0), calculateManifestHash(List.of()), 0, List.of());
        }
    }

    private static final class ServerTransfer {
        private final Snapshot snapshot;
        private final Path root;
        private boolean requested;

        private ServerTransfer(Snapshot snapshot) {
            this.snapshot = snapshot;
            this.root = FabricContentConfig.getConfiguredContentDirectory();
        }
    }
}