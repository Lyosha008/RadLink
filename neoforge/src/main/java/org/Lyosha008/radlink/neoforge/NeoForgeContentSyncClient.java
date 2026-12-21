package org.Lyosha008.radlink.neoforge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

final class NeoForgeContentSyncClient {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final ConcurrentMap<Connection, ClientTransfer> CLIENT_TRANSFERS = new ConcurrentHashMap<>();

    private NeoForgeContentSyncClient() {
    }

    static void handleOffer(NeoForgeRadlinkNetwork.ContentOffer offer, Connection connection) {
        if (!NeoForgeContentSync.isValidManifest(offer)) {
            disconnect(connection, "RadLink: a corrupted content manifest was received.");
            return;
        }
        String serverAddress = NeoForgeCustomContentRegistry.getConfiguredServerAddress();
        if (serverAddress.isBlank()) {
            disconnect(connection, "RadLink: Set the server address in Options -> RadLink before connecting.");
            return;
        }
        ServerData currentServer = Minecraft.getInstance().getCurrentServer();
        if (currentServer != null && !addressesMatch(serverAddress, currentServer.ip)) {
            disconnect(connection, "RadLink: The configured server address does not match this server.");
            return;
        }

        String cachedHash = NeoForgeContentCache.getContentHash();
        if (offer.contentHash().equals(cachedHash)
            || (cachedHash.isBlank() && offer.files().isEmpty() && offer.requiredItemIds().isEmpty())) {
            var missingItems = offer.requiredItemIds().stream()
                .filter(id -> {
                    ResourceLocation location = ResourceLocation.tryParse(id);
                    return location == null || !BuiltInRegistries.ITEM.containsKey(location);
                })
                .toList();
            if (!missingItems.isEmpty()) {
                String summary = String.join(", ", missingItems.subList(0, Math.min(3, missingItems.size())));
                sendResult(connection, offer.transferId(), false, "Required items are not registered: " + summary);
                return;
            }
            NeoForgeRadlinkNetwork.sendToServer(
                new NeoForgeRadlinkNetwork.ContentResult(offer.transferId(), false, ""), connection);
            return;
        }

        try {
            Path staging = NeoForgeContentCache.createStagingDirectory(serverAddress, offer.transferId());
            ClientTransfer transfer = new ClientTransfer(serverAddress, offer, staging);
            ClientTransfer previous = CLIENT_TRANSFERS.put(connection, transfer);
            if (previous != null) previous.discard();
            NeoForgeRadlinkNetwork.sendToServer(new NeoForgeRadlinkNetwork.ContentRequest(offer.transferId()), connection);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("[RadLink] Could not prepare NeoForge content download.", exception);
            sendResult(connection, offer.transferId(), false, "Failed to prepare download location.");
        }
    }

    static void handleChunk(NeoForgeRadlinkNetwork.ContentChunk chunk, Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.get(connection);
        if (transfer == null || !transfer.offer.transferId().equals(chunk.transferId())) {
            disconnect(connection, "RadLink: an unexpected content chunk was received.");
            return;
        }
        try {
            transfer.accept(chunk);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("[RadLink] Could not save NeoForge content chunk.", exception);
            failClientTransfer(connection, transfer, "Failed to save server content.");
        }
    }

    static void handleComplete(NeoForgeRadlinkNetwork.ContentComplete complete, Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.get(connection);
        if (transfer == null || !transfer.offer.transferId().equals(complete.transferId())) {
            disconnect(connection, "RadLink: an unexpected content transfer termination was received.");
            return;
        }
        try {
            transfer.finish();
            CLIENT_TRANSFERS.remove(connection, transfer);
            NeoForgeContentCache.publish(transfer.serverAddress, transfer.offer.contentHash(), transfer.stagingDirectory);
            transfer.stagingDirectory = null;
            LOGGER.info("[RadLink] NeoForge server content verified and cached; restart Minecraft before reconnecting.");
            NeoForgeRadlinkNetwork.sendToServer(
                new NeoForgeRadlinkNetwork.ContentResult(complete.transferId(), true, ""), connection);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("[RadLink] Could not verify or publish NeoForge server content.", exception);
            failClientTransfer(connection, transfer, "Server content verification failed.");
        }
    }

    static void handleFailure(NeoForgeRadlinkNetwork.ContentFailure failure, Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.remove(connection);
        if (transfer != null) transfer.discard();
        disconnect(connection, "RadLink: the server could not transfer content (" + failure.reason() + ").");
    }

    static void removeTransfer(Connection connection) {
        ClientTransfer transfer = CLIENT_TRANSFERS.remove(connection);
        if (transfer != null) transfer.discard();
    }

    private static boolean addressesMatch(String configured, String actual) {
        String configuredHost = host(configured);
        String actualHost = host(actual);
        if (!configuredHost.equalsIgnoreCase(actualHost)) return false;
        String configuredPort = port(configured);
        return configuredPort.isEmpty() || configuredPort.equals(port(actual).isEmpty() ? "25565" : port(actual));
    }

    private static String host(String address) {
        String value = address.trim();
        if (value.startsWith("[")) {
            int closing = value.indexOf(']');
            return closing < 0 ? value : value.substring(1, closing);
        }
        int colon = value.lastIndexOf(':');
        return colon > 0 && value.indexOf(':') == colon && value.substring(colon + 1).matches("\\d+")
            ? value.substring(0, colon) : value;
    }

    private static String port(String address) {
        String value = address.trim();
        if (value.startsWith("[")) {
            int closing = value.indexOf(']');
            return closing >= 0 && closing + 1 < value.length() && value.charAt(closing + 1) == ':'
                ? value.substring(closing + 2) : "";
        }
        int colon = value.lastIndexOf(':');
        return colon > 0 && value.indexOf(':') == colon && value.substring(colon + 1).matches("\\d+")
            ? value.substring(colon + 1) : "";
    }

    private static void sendResult(Connection connection, UUID transferId, boolean restart, String error) {
        if (error.length() > 240) error = error.substring(0, 237) + "...";
        NeoForgeRadlinkNetwork.sendToServer(
            new NeoForgeRadlinkNetwork.ContentResult(transferId, restart, error), connection);
    }

    private static void failClientTransfer(Connection connection, ClientTransfer transfer, String message) {
        CLIENT_TRANSFERS.remove(connection, transfer);
        transfer.discard();
        sendResult(connection, transfer.offer.transferId(), false, message);
    }

    private static void disconnect(Connection connection, String message) {
        connection.disconnect(Component.literal(message));
    }

    private static final class ClientTransfer {
        private final String serverAddress;
        private final NeoForgeRadlinkNetwork.ContentOffer offer;
        private Path stagingDirectory;
        private int currentFileIndex;
        private long receivedFromCurrentFile;
        private long totalReceived;
        private MessageDigest currentFileDigest = NeoForgeContentSync.newSha256();

        private ClientTransfer(String serverAddress, NeoForgeRadlinkNetwork.ContentOffer offer, Path stagingDirectory) {
            this.serverAddress = serverAddress;
            this.offer = offer;
            this.stagingDirectory = stagingDirectory;
        }

        private void accept(NeoForgeRadlinkNetwork.ContentChunk chunk) throws IOException {
            skipEmptyFiles();
            if (currentFileIndex >= offer.files().size() || chunk.fileIndex() != currentFileIndex
                || chunk.offset() != receivedFromCurrentFile || chunk.data().length > NeoForgeContentSync.MAX_CHUNK_SIZE) {
                throw new IOException("Out-of-order or oversized content chunk.");
            }
            NeoForgeRadlinkNetwork.FileEntry entry = offer.files().get(currentFileIndex);
            if (chunk.data().length > entry.size() - receivedFromCurrentFile) {
                throw new IOException("Content chunk exceeds the declared file size.");
            }
            Path file = resolveFile(entry.path());
            Files.createDirectories(file.getParent());
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                channel.position(receivedFromCurrentFile);
                ByteBuffer data = ByteBuffer.wrap(chunk.data());
                while (data.hasRemaining()) channel.write(data);
            }
            currentFileDigest.update(chunk.data());
            receivedFromCurrentFile += chunk.data().length;
            totalReceived += chunk.data().length;
            if (receivedFromCurrentFile == entry.size()) finishCurrentFile(entry);
        }

        private void finish() throws IOException {
            skipEmptyFiles();
            if (currentFileIndex != offer.files().size() || totalReceived != offer.totalSize()) {
                throw new IOException("Content transfer ended before all files were received.");
            }
        }

        private void skipEmptyFiles() throws IOException {
            while (currentFileIndex < offer.files().size() && offer.files().get(currentFileIndex).size() == 0) {
                NeoForgeRadlinkNetwork.FileEntry entry = offer.files().get(currentFileIndex);
                if (!entry.sha256().equals(HexFormat.of().formatHex(NeoForgeContentSync.newSha256().digest()))) {
                    throw new IOException("Invalid empty file digest.");
                }
                Path file = resolveFile(entry.path());
                Files.createDirectories(file.getParent());
                Files.createFile(file);
                currentFileIndex++;
                currentFileDigest = NeoForgeContentSync.newSha256();
            }
        }

        private void finishCurrentFile(NeoForgeRadlinkNetwork.FileEntry entry) throws IOException {
            if (!HexFormat.of().formatHex(currentFileDigest.digest()).equals(entry.sha256())) {
                throw new IOException("Content file digest mismatch: " + entry.path());
            }
            currentFileIndex++;
            receivedFromCurrentFile = 0;
            currentFileDigest = NeoForgeContentSync.newSha256();
            skipEmptyFiles();
        }

        private Path resolveFile(String relativePath) throws IOException {
            if (!NeoForgeContentSync.isSafeRelativePath(relativePath)) {
                throw new IOException("Unsafe content path: " + relativePath);
            }
            Path root = stagingDirectory.toAbsolutePath().normalize();
            Path file = root.resolve(relativePath).normalize();
            if (!file.startsWith(root)) throw new IOException("Content path escapes staging directory.");
            return file;
        }

        private void discard() {
            NeoForgeContentCache.discard(stagingDirectory);
            stagingDirectory = null;
        }
    }
}