package org.Lyosha008.radlink;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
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
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiConsumer;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RadlinkContentSync {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Set<String> ROOT_CONTENT_FILES = Set.of(
        "armor_item.json",
        "blocks.json",
        "effects.json",
        "global.json",
        "items.json",
        "mobs.json",
        "menu_background.json",
        "pack.mcmeta",
        "recipes.json"
    );
    private static final ConcurrentMap<Connection, ServerTransfer> SERVER_TRANSFERS = new ConcurrentHashMap<>();
    private static final ConcurrentMap<Connection, ClientTransfer> CLIENT_TRANSFERS = new ConcurrentHashMap<>();
    private static volatile BiConsumer<Object, Connection> packetSender = RadlinkNetwork::send;
    private static int cleanupTicks;
    private static int clientCleanupTicks;

    private RadlinkContentSync() {}

    public static void setPacketSender(BiConsumer<Object, Connection> sender) {
        packetSender = Objects.requireNonNull(sender);
    }

    private static void sendPacket(Object message, Connection connection) {
        packetSender.accept(message, connection);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        Connection connection = ForgeConnectionAccess.get(player);
        if (connection.isMemoryConnection()) {
            return;
        }

        var server = player.getServer();
        if (server == null) {
            return;
        }

        Path worldRoot = server.getWorldPath(LevelResource.ROOT).resolve("radlink");
        try {
            LOGGER.info("[RadLink] Server content scan started: {}.", worldRoot.toAbsolutePath());
            ContentSnapshot snapshot = scanContent(worldRoot);
            if (!snapshot.files.isEmpty()) {
                LOGGER.info("[RadLink] Server content scan complete: {} files, {} bytes, hash={}.",
                    snapshot.files.size(), snapshot.totalSize, snapshot.contentHash);
                snapshot.files.forEach(file -> LOGGER.info("[RadLink] Server pack file: {} ({} bytes).",
                    file.entry.path(), file.entry.size()));
                startTransfer(connection, worldRoot, snapshot, () -> {});
            } else {
                LOGGER.warn("[RadLink] Server content scan found no syncable files; client will receive no custom resources.");
            }
        } catch (IOException e) {
            LOGGER.error("[RadLink] Failed to prepare server content for synchronization.", e);
            disconnect(connection, "RadLink: The server could not read the world files.");
        }
    }

    public static void beginNeoForgeSync(Connection connection, Path worldRoot) {
        if (connection.isMemoryConnection()) return;
        try {
            LOGGER.info("[RadLink] NeoForge server content scan started: {}.", worldRoot.toAbsolutePath());
            ContentSnapshot snapshot = scanContent(worldRoot);
            LOGGER.info("[RadLink] NeoForge server content scan complete: {} files, {} bytes, hash={}",
                snapshot.files.size(), snapshot.totalSize, snapshot.contentHash);
            snapshot.files.forEach(file -> LOGGER.info("[RadLink] Server pack file: {} ({} bytes).",
                file.entry.path(), file.entry.size()));
            startTransfer(connection, worldRoot, snapshot.withTransferId(UUID.randomUUID()), () -> {});
        } catch (IOException exception) {
            LOGGER.error("[RadLink] Failed to prepare NeoForge server content for synchronization.", exception);
            disconnect(connection, "RadLink: The server could not read the world files.");
        }
    }

    public static void removeTransfer(Connection connection) {
        SERVER_TRANSFERS.remove(connection);
        ClientTransfer clientTransfer = CLIENT_TRANSFERS.remove(connection);
        if (clientTransfer != null) clientTransfer.discard();
    }

    @SubscribeEvent
    public static void cleanupDisconnectedTransfers(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++cleanupTicks < 200) {
            return;
        }
        cleanupTicks = 0;
        SERVER_TRANSFERS.keySet().removeIf(connection -> !connection.isConnected());
        CLIENT_TRANSFERS.keySet().removeIf(connection -> !connection.isConnected());
    }

    @SubscribeEvent
    public static void cleanupDisconnectedClientTransfers(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++clientCleanupTicks < 20) {
            return;
        }
        clientCleanupTicks = 0;
        CLIENT_TRANSFERS.entrySet().removeIf(entry -> {
            if (entry.getKey().isConnected()) {
                return false;
            }
            entry.getValue().discard();
            return true;
        });
    }

    public static void handleOffer(RadlinkNetwork.ContentOffer offer, Connection connection) {
        if (!isValidManifest(offer)) {
            LOGGER.error("[RadLink] Client rejected invalid content manifest from server.");
            disconnect(connection, "RadLink: a corrupted content manifest was received.");
            return;
        }

        String serverAddress = StartupContentPack.getConfiguredServerAddress();
        if (serverAddress.isBlank()) {
            LOGGER.error("[RadLink] Content offer received, but serverOrWorldName is blank.");
            disconnect(connection,
                "RadLink: Specify the server address in config/radlink-client.toml (serverOrWorldName), restart the game and connect again.");
            return;
        }

        ServerData currentServer = Minecraft.getInstance().getCurrentServer();
        if (currentServer != null
            && !StartupContentPack.addressesMatch(serverAddress, currentServer.ip)) {
            LOGGER.error("[RadLink] Content offer address mismatch: configured='{}', connected='{}'.",
                serverAddress, currentServer.ip);
            disconnect(connection,
                "RadLink: serverOrWorldName must match the address of the selected server (the port is optional). Correct the config and connect again..");
            return;
        }

        if (offer.contentHash().equals(StartupContentPack.getManifestHash())) {
            List<String> missingItems = findMissingRegisteredItems(offer.requiredItemIds());
            if (!missingItems.isEmpty()) {
                LOGGER.error("[RadLink] Client is missing required item registrations: {}.", missingItems);
                String missingSummary = String.join(", ", missingItems.subList(0, Math.min(3, missingItems.size())));
                if (missingItems.size() > 3) {
                    missingSummary += " and " + (missingItems.size() - 3) + " more";
                }
                String error = "Required items are not registered: " + missingSummary
                    + ". Check the server content cache and restart Minecraft.";
                if (error.length() > 240) {
                    error = error.substring(0, 237) + "...";
                }
                sendPacket(
                    new RadlinkNetwork.ContentResult(offer.transferId(), false, error), connection);
                return;
            }

            LOGGER.info("[RadLink] Server content is already cached and verified (hash={}); skipping transfer.",
                offer.contentHash());
            sendPacket(new RadlinkNetwork.ContentResult(offer.transferId(), false, ""), connection);
            return;
        }

        try {
            LOGGER.info("[RadLink] Client accepted content offer: {} files, {} bytes, hash={}, transfer={}.",
                offer.files().size(), offer.totalSize(), offer.contentHash(), offer.transferId());
            offer.files().forEach(file -> LOGGER.info("[RadLink] Offered server file: {} ({} bytes).",
                file.path(), file.size()));
            ClientTransfer transfer = new ClientTransfer(serverAddress, offer);
            ClientTransfer previous = CLIENT_TRANSFERS.put(connection, transfer);
            if (previous != null) {
                previous.discard();
            }
            sendPacket(new RadlinkNetwork.ContentRequest(offer.transferId()), connection);
            LOGGER.info("[RadLink] Client staging directory prepared; requested server content.");
        } catch (IOException e) {
            LOGGER.error("[RadLink] Failed to create client staging directory.", e);
            sendPacket(
                new RadlinkNetwork.ContentResult(offer.transferId(), false, "Failed to prepare download location."),
                connection
            );
        }
    }

    public static void handleChunk(RadlinkNetwork.ContentChunk chunk, Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.get(connection);
        if (transfer == null || !transfer.offer.transferId().equals(chunk.transferId())) {
            disconnect(connection, "RadLink: unexpected piece of content.");
            return;
        }

        try {
            transfer.accept(chunk);
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[RadLink] Failed while receiving server content chunk (fileIndex={}, offset={}).",
                chunk.fileIndex(), chunk.offset(), e);
            failClientTransfer(connection, transfer, "Failed to save server content.");
        }
    }

    public static void handleComplete(RadlinkNetwork.ContentComplete complete, Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.get(connection);
        if (transfer == null || !transfer.offer.transferId().equals(complete.transferId())) {
            disconnect(connection, "RadLink: An unexpected transfer termination was received.");
            return;
        }

        try {
            transfer.finish();
            CLIENT_TRANSFERS.remove(connection, transfer);
            sendPacket(new RadlinkNetwork.ContentResult(complete.transferId(), true, ""), connection);
            LOGGER.info("[RadLink] Client verified and saved server content; a full Minecraft restart is required" +
                                                                           "before custom registries and models load.");
        } catch (IOException | RuntimeException e) {
            LOGGER.error("[RadLink] Client failed to verify or publish downloaded server content.", e);
            failClientTransfer(connection, transfer, "Server content verification failed..");
        }
    }

    public static void handleFailure(RadlinkNetwork.ContentFailure failure, Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.remove(connection);
        if (transfer != null) {
            transfer.discard();
        }
        disconnect(connection, "RadLink: the server was unable to transfer the content (" + failure.reason() + ").");
    }

    public static void handleRequest(RadlinkNetwork.ContentRequest request, Connection connection) {
        ServerTransfer transfer = SERVER_TRANSFERS.get(connection);
        if (transfer == null || !transfer.snapshot.transferId.equals(request.transferId())) {
            disconnect(connection, "RadLink: unknown synchronization request.");
            return;
        }

        if (transfer.started) {
            disconnect(connection, "RadLink: re-synchronization request.");
            return;
        }
        transfer.started = true;
        LOGGER.info("[RadLink] Server began sending {} content files ({} bytes) to a client.",
            transfer.snapshot.files.size(), transfer.snapshot.totalSize);

        try {
            ContentSnapshot current = scanContent(transfer.worldRoot);
            if (!current.contentHash.equals(transfer.snapshot.contentHash)) {
                throw new IOException("The world content changed during synchronization.");
            }
            sendContent(connection, current.withTransferId(transfer.snapshot.transferId));
        } catch (IOException e) {
            LOGGER.error("[RadLink] Server failed while sending content to a client.", e);
            SERVER_TRANSFERS.remove(connection, transfer);
            sendPacket(
                new RadlinkNetwork.ContentFailure(request.transferId(), "ERROR READING WORLD FILES"),
                connection
            );
        }
    }

    public static void handleResult(RadlinkNetwork.ContentResult result, Connection connection) {
        ServerTransfer transfer = SERVER_TRANSFERS.get(connection);
        if (transfer == null || !transfer.snapshot.transferId.equals(result.transferId())) {
            disconnect(connection, "RadLink: unknown synchronization response.");
            return;
        }

        SERVER_TRANSFERS.remove(connection, transfer);
        if (!result.error().isBlank()) {
            LOGGER.error("[RadLink] Client reported content synchronization failure: {}.", result.error());
            disconnect(connection, "RadLink: synchronization not completed (" + result.error() + ").");
        } else if (result.restartRequired()) {
            LOGGER.info("[RadLink] Client downloaded a different content pack; disconnecting for required restart.");
            disconnect(connection,
                "RadLink: The server content has been saved. Please restart Minecraft and reconnect to the server..");
        } else {
            LOGGER.info("[RadLink] Client already has the current content pack; continuing login.");
            transfer.continueAfterSync.run();
        }
    }

    private static void startTransfer(Connection connection, Path worldRoot, ContentSnapshot snapshot,
                                      Runnable continueAfterSync) {
        ServerTransfer transfer = new ServerTransfer(continueAfterSync, worldRoot, snapshot);
        SERVER_TRANSFERS.put(connection, transfer);
        sendPacket(new RadlinkNetwork.ContentOffer(
            snapshot.transferId,
            snapshot.contentHash,
            snapshot.totalSize,
            snapshot.entries(),
            snapshot.requiredItemIds
        ), connection);
    }

    private static void sendContent(Connection connection, ContentSnapshot snapshot) throws IOException {
        byte[] buffer = new byte[RadlinkNetwork.MAX_CHUNK_SIZE];
        for (int fileIndex = 0; fileIndex < snapshot.files.size(); fileIndex++) {
            ContentFile file = snapshot.files.get(fileIndex);
            LOGGER.info("[RadLink] Sending file {}/{}: {} ({} bytes).",
                fileIndex + 1, snapshot.files.size(), file.entry.path(), file.entry.size());
            long offset = 0;
            MessageDigest digest = newSha256();

            try (InputStream input = Files.newInputStream(file.path)) {
                int read;
                while ((read = input.read(buffer)) != -1) {
                    digest.update(buffer, 0, read);
                    byte[] data = java.util.Arrays.copyOf(buffer, read);
                    sendPacket(
                        new RadlinkNetwork.ContentChunk(snapshot.transferId, fileIndex, offset, data),
                        connection
                    );
                    offset += read;
                }
            }

            if (offset != file.entry.size()
                || !HexFormat.of().formatHex(digest.digest()).equals(file.entry.sha256())) {
                throw new IOException("The file has changed since the manifest was prepared.: " + file.entry.path());
            }
        }
        sendPacket(new RadlinkNetwork.ContentComplete(snapshot.transferId), connection);
        LOGGER.info("[RadLink] Server finished sending content transfer {}.", snapshot.transferId);
    }

    private static ContentSnapshot scanContent(Path root) throws IOException {
        if (Files.notExists(root)) {
            return ContentSnapshot.empty();
        }
        if (Files.isSymbolicLink(root)) {
            throw new IOException("Folder radlink there should not be a symbolic link on the server");
        }

        List<Path> paths;
        try (var stream = Files.walk(root)) {
            paths = stream
                .filter(path -> !path.equals(root))
                .filter(path -> !Files.isSymbolicLink(path) && Files.isRegularFile(path))
                .filter(path -> !path.getFileName().toString().equalsIgnoreCase("variables.json"))
                .filter(path -> isSyncableContentPath(root.relativize(path).toString().replace('\\', '/')))
                .sorted(Comparator.comparing(path -> root.relativize(path).toString()))
                .toList();
        }

        if (paths.size() > RadlinkNetwork.MAX_FILES) {
            throw new IOException("Too many files RadLink: " + paths.size());
        }

        List<ContentFile> files = new ArrayList<>(paths.size());
        long totalSize = 0;
        for (Path path : paths) {
            String relativePath = root.relativize(path).toString().replace('\\', '/');
            if (!isSafeRelativePath(relativePath)) {
                throw new IOException("Invalid file path RadLink: " + relativePath);
            }

            long size = Files.size(path);
            if (size > RadlinkNetwork.MAX_FILE_SIZE) {
                throw new IOException("RadLink file exceeds size limit: " + relativePath);
            }
            totalSize += size;
            if (totalSize > RadlinkNetwork.MAX_TOTAL_SIZE) {
                throw new IOException("The total size of RadLink files exceeds 64 MiB.");
            }

            String fileHash = hashFile(path);
            files.add(new ContentFile(path, new RadlinkNetwork.FileEntry(relativePath, size, fileHash)));
        }

        List<RadlinkNetwork.FileEntry> entries = files.stream().map(file -> file.entry).toList();
        List<String> requiredItemIds = new ArrayList<>();
        CustomDefinitions.loadItems(root).stream()
            .map(item -> Radlink.normalizeItemId(item.id()).toString())
            .forEach(requiredItemIds::add);
        CustomDefinitions.loadArmors(root).stream()
            .map(armor -> new ResourceLocation(Radlink.MOD_ID, Radlink.sanitizeId(armor.id())).toString())
            .forEach(requiredItemIds::add);
        CustomDefinitions.loadBlocks(root).stream()
            .map(block -> new ResourceLocation(Radlink.MOD_ID, Radlink.sanitizeId(block.id())).toString())
            .forEach(requiredItemIds::add);
        requiredItemIds = requiredItemIds.stream().distinct().toList();
        if (requiredItemIds.size() > 4096) {
            throw new IOException("Too many custom item definitions for login validation: " + requiredItemIds.size());
        }
        return new ContentSnapshot(UUID.randomUUID(), calculateManifestHash(entries), totalSize, files,
            requiredItemIds);
    }

    private static List<String> findMissingRegisteredItems(List<String> requiredItemIds) {
        return requiredItemIds.stream()
            .filter(itemId -> {
                ResourceLocation location = ResourceLocation.tryParse(itemId);
                return location == null || !BuiltInRegistries.ITEM.containsKey(location);
            })
            .toList();
    }

    private static boolean isValidManifest(RadlinkNetwork.ContentOffer offer) {
        if (offer.totalSize() > RadlinkNetwork.MAX_TOTAL_SIZE
            || offer.files().size() > RadlinkNetwork.MAX_FILES) {
            return false;
        }

        Set<String> seenPaths = new HashSet<>();
        long measuredSize = 0;
        for (RadlinkNetwork.FileEntry file : offer.files()) {
            if (!isSafeRelativePath(file.path()) || !seenPaths.add(file.path())
                || file.size() < 0 || file.size() > RadlinkNetwork.MAX_FILE_SIZE
                || !file.sha256().matches("[a-f0-9]{64}")) {
                return false;
            }
            measuredSize += file.size();
            if (measuredSize > RadlinkNetwork.MAX_TOTAL_SIZE) {
                return false;
            }
        }
        return measuredSize == offer.totalSize()
            && calculateManifestHash(offer.files()).equals(offer.contentHash());
    }

    private static boolean isSafeRelativePath(String value) {
        if (value == null || value.isBlank() || value.length() > 512
            || value.startsWith("/") || value.contains("\\") || value.contains(":")) {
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
        } catch (InvalidPathException e) {
            return false;
        }
    }

    private static boolean isSyncableContentPath(String relativePath) {
        return ROOT_CONTENT_FILES.contains(relativePath)
            || relativePath.startsWith("recipes/")
            || relativePath.startsWith("assets/")
            || relativePath.startsWith("data/");
    }

    private static String calculateManifestHash(List<RadlinkNetwork.FileEntry> entries) {
        MessageDigest digest = newSha256();
        for (RadlinkNetwork.FileEntry entry : entries) {
            digest.update(entry.path().getBytes(StandardCharsets.UTF_8));
            digest.update((byte) 0);
            digest.update(ByteBuffer.allocate(Long.BYTES).putLong(entry.size()).array());
            digest.update(HexFormat.of().parseHex(entry.sha256()));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static String hashFile(Path path) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[RadlinkNetwork.MAX_CHUNK_SIZE];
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
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static void failClientTransfer(Connection connection, ClientTransfer transfer, String message) {
        CLIENT_TRANSFERS.remove(connection, transfer);
        transfer.discard();
        sendPacket(
            new RadlinkNetwork.ContentResult(transfer.offer.transferId(), false, message),
            connection
        );
    }

    private static void disconnect(Connection connection, String message) {
        connection.disconnect(Component.literal(message));
    }

    private record ContentFile(Path path, RadlinkNetwork.FileEntry entry) {}

    private static final class ContentSnapshot {
        private final UUID transferId;
        private final String contentHash;
        private final long totalSize;
        private final List<ContentFile> files;
        private final List<String> requiredItemIds;

        private ContentSnapshot(UUID transferId, String contentHash, long totalSize, List<ContentFile> files,
                                List<String> requiredItemIds) {
            this.transferId = transferId;
            this.contentHash = contentHash;
            this.totalSize = totalSize;
            this.files = List.copyOf(files);
            this.requiredItemIds = List.copyOf(requiredItemIds);
        }

        private static ContentSnapshot empty() {
            return new ContentSnapshot(UUID.randomUUID(), calculateManifestHash(List.of()), 0, List.of(), List.of());
        }

        private List<RadlinkNetwork.FileEntry> entries() {return files.stream().map(file -> file.entry).toList();}

        private ContentSnapshot withTransferId(UUID transferId) {
            return new ContentSnapshot(transferId, contentHash, totalSize, files, requiredItemIds);
        }
    }


    private static final class ServerTransfer {
        private final Runnable continueAfterSync;
        private final Path worldRoot;
        private final ContentSnapshot snapshot;
        private boolean started;

        private ServerTransfer(Runnable continueAfterSync, Path worldRoot, ContentSnapshot snapshot) {
            this.continueAfterSync = continueAfterSync;
            this.worldRoot = worldRoot;
            this.snapshot = snapshot;
        }
    }

    private static final class ClientTransfer {
        private final String serverAddress;
        private final RadlinkNetwork.ContentOffer offer;
        private final Path stagingDirectory;
        private int currentFileIndex;
        private long currentFileOffset;
        private long receivedBytes;

        private ClientTransfer(String serverAddress, RadlinkNetwork.ContentOffer offer) throws IOException {
            this.serverAddress = serverAddress;
            this.offer = offer;
            this.stagingDirectory = StartupContentPack.createStagingDirectory(serverAddress, offer.transferId());
            LOGGER.info("[RadLink] Client staging content under {}.", stagingDirectory.toAbsolutePath());
            try {
                prepareFiles();
                skipEmptyFiles();
            } catch (IOException | RuntimeException e) {
                discard();
                throw e;
            }
        }

        private void prepareFiles() throws IOException {
            Path normalizedRoot = stagingDirectory.toAbsolutePath().normalize();
            for (RadlinkNetwork.FileEntry file : offer.files()) {
                Path destination = normalizedRoot.resolve(file.path()).normalize();
                if (!destination.startsWith(normalizedRoot)) {
                    throw new IOException("The file path is outside the package scope.: " + file.path());
                }
                Files.createDirectories(destination.getParent());
                Files.createFile(destination);
            }
        }

        private void accept(RadlinkNetwork.ContentChunk chunk) throws IOException {
            skipEmptyFiles();
            if (currentFileIndex >= offer.files().size() || chunk.fileIndex() != currentFileIndex
                || chunk.offset() != currentFileOffset) {
                throw new IOException("The order of file fragments is violated");
            }

            RadlinkNetwork.FileEntry file = offer.files().get(currentFileIndex);
            if (chunk.data().length > RadlinkNetwork.MAX_CHUNK_SIZE
                || currentFileOffset + chunk.data().length > file.size()) {
                throw new IOException("The fragment exceeds the file size");
            }

            Path destination = stagingDirectory.resolve(file.path()).normalize();
            try (FileChannel channel = FileChannel.open(destination, StandardOpenOption.WRITE)) {
                channel.position(currentFileOffset);
                ByteBuffer data = ByteBuffer.wrap(chunk.data());
                while (data.hasRemaining()) {
                    channel.write(data);
                }
            }

            currentFileOffset += chunk.data().length;
            receivedBytes += chunk.data().length;
            skipEmptyFiles();
        }

        private void finish() throws IOException {
            skipEmptyFiles();
            if (currentFileIndex != offer.files().size() || receivedBytes != offer.totalSize()) {
                throw new IOException("Not all RadLink package received");
            }

            for (RadlinkNetwork.FileEntry file : offer.files()) {
                Path path = stagingDirectory.resolve(file.path()).normalize();
                long actualSize = Files.size(path);
                String actualHash = hashFile(path);
                if (actualSize != file.size() || !actualHash.equals(file.sha256())) {
                    throw new IOException("The file checksum does not match.: " + file.path());
                }
                LOGGER.info("[RadLink] Client file verified: {} ({} bytes, SHA-256 OK).",
                    file.path(), actualSize);
            }

            StartupContentPack.publishDownloadedPack(
                serverAddress,
                offer.transferId(),
                offer.contentHash(),
                stagingDirectory
            );
        }

        private void skipEmptyFiles() {
            while (currentFileIndex < offer.files().size()
                && offer.files().get(currentFileIndex).size() == currentFileOffset) {
                currentFileIndex++;
                currentFileOffset = 0;
            }
        }

        private void discard() {deleteTree(stagingDirectory);}
    }

    private static void deleteTree(Path root) {
        if (root == null || Files.notExists(root)) {
            return;
        }
        try (var paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException e) {
                    System.err.println("[RadLink] Failed to delete temporary file " + path + ": " + e.getMessage());
                }
            });
        } catch (IOException e) {
            System.err.println("[RadLink] Failed to clear temporary cache: " + e.getMessage());
        }
    }
}
