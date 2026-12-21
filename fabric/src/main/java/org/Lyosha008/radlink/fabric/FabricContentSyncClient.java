package org.Lyosha008.radlink.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.FriendlyByteBuf;
import org.Lyosha008.radlink.fabric.config.FabricRadlinkConfigScreen;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

public final class FabricContentSyncClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricSync");
    private static final int RESULT_READY = 0;
    private static final int RESULT_RESTART = 1;
    private static final int RESULT_ERROR = 2;
    private static ClientTransfer activeTransfer;

    public FabricContentSyncClient() {}

    @Override
    public void onInitializeClient() {
        registerClient();
        FabricDynamicText.installClientPlayerSupplier(() -> Minecraft.getInstance().player);
        FabricScriptNetworkingClient.registerClient();
        FabricRadlinkConfigScreen.register();
        FabricHudOverlay.register();
        org.Lyosha008.radlink.fabric.content.mob.FabricCustomMobRendering.register();
    }

    public static void registerClient() {
        ClientPlayNetworking.registerGlobalReceiver(FabricContentSync.OFFER,
            (client, handler, buffer, responseSender) -> {
                FabricContentSync.Snapshot offer;
                try {
                    offer = FabricContentSync.readOffer(buffer);
                } catch (RuntimeException exception) {
                    LOGGER.error("Rejected invalid server content offer.", exception);
                    client.execute(() -> sendResult(new UUID(0, 0), RESULT_ERROR, "Invalid content manifest."));
                    return;
                }
                client.execute(() -> handleOffer(client, handler, offer));
            });

        ClientPlayNetworking.registerGlobalReceiver(FabricContentSync.CHUNK,
            (client, handler, buffer, responseSender) -> {
                UUID transferId;
                int fileIndex;
                long offset;
                byte[] bytes;
                try {
                    transferId = buffer.readUUID();
                    fileIndex = buffer.readVarInt();
                    offset = buffer.readLong();
                    int length = buffer.readVarInt();
                    if (length < 1 || length > FabricContentSync.MAX_CHUNK_SIZE || buffer.readableBytes() != length) {
                        throw new IllegalArgumentException("Invalid content chunk length.");
                    }
                    bytes = new byte[length];
                    buffer.readBytes(bytes);
                } catch (RuntimeException exception) {
                    client.execute(() -> failActiveTransfer("Invalid content chunk."));
                    return;
                }
                client.execute(() -> acceptChunk(transferId, fileIndex, offset, bytes));
            });

        ClientPlayNetworking.registerGlobalReceiver(FabricContentSync.COMPLETE,
            (client, handler, buffer, responseSender) -> {
                UUID transferId;
                try {
                    transferId = buffer.readUUID();
                } catch (RuntimeException exception) {
                    client.execute(() -> failActiveTransfer("Invalid transfer completion packet."));
                    return;
                }
                client.execute(() -> finishTransfer(transferId));
            });

        ClientPlayNetworking.registerGlobalReceiver(FabricContentSync.FAILURE,
            (client, handler, buffer, responseSender) -> {
                UUID transferId;
                try {
                    transferId = buffer.readUUID();
                } catch (RuntimeException exception) {
                    client.execute(() -> failActiveTransfer("The server could not send content."));
                    return;
                }
                client.execute(() -> {
                    if (activeTransfer != null && activeTransfer.offer.transferId().equals(transferId)) {
                        failActiveTransfer("The server could not send content.");
                    }
                });
            });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientTransfer transfer = activeTransfer;
            activeTransfer = null;
            if (transfer != null) {
                FabricContentSync.discardStagingDirectory(transfer.stagingDirectory);
            }
        });

        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            String address = FabricContentConfig.getServerAddress();
            Path contentDirectory = address.isBlank()
                ? FabricContentConfig.getConfiguredContentDirectory()
                : FabricContentSync.getCachedContentDirectory(address);
            if (contentDirectory == null) {
                return;
            }
            try {
                if (FabricClientContentPacks.activateResources(client, contentDirectory, address)) {
                    LOGGER.info("RadLink resources were installed or updated; restart Minecraft to load them.");
                }
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Could not activate synchronized RadLink resource pack.", exception);
            }
        });
    }

    private static void handleOffer(Minecraft client, net.minecraft.client.multiplayer.ClientPacketListener handler,
                                    FabricContentSync.Snapshot offer) {
        String address = getConnectedAddress(client, handler);
        if (address.isBlank()) {
            sendResult(offer.transferId(), RESULT_ERROR, "Could not determine the connected server address.");
            return;
        }
        if (activeTransfer != null) {
            FabricContentSync.discardStagingDirectory(activeTransfer.stagingDirectory);
            activeTransfer = null;
        }

        String configuredAddress = FabricContentConfig.getServerAddress();
        String cachedHash = FabricContentSync.getCachedContentHash(address);
        if (cachedHash.equals(offer.contentHash())) {
            Path cachedContent = FabricContentSync.getCachedContentDirectory(address);
            boolean packChanged;
            try {
                packChanged = FabricClientContentPacks.activateResources(client, cachedContent, address);
            } catch (IOException | RuntimeException exception) {
                LOGGER.error("Could not activate synchronized RadLink resource pack.", exception);
                sendResult(offer.transferId(), RESULT_ERROR, "Could not activate the server resource pack.");
                return;
            }
            if (!addressesMatch(configuredAddress, address)) {
                try {
                    FabricContentConfig.setServerAddress(address);
                } catch (IOException exception) {
                    LOGGER.error("Could not save the selected Fabric server address.", exception);
                    sendResult(offer.transferId(), RESULT_ERROR, "Could not save the server address.");
                    return;
                }
                sendResult(offer.transferId(), RESULT_RESTART, "Server cache selection changed; restart required.");
            } else {
                LOGGER.info("Fabric server content cache is current (hash {}).", offer.contentHash());
                if (packChanged) {
                    sendResult(offer.transferId(), RESULT_RESTART, "Server resources were activated; restart Minecraft.");
                } else {
                    sendResult(offer.transferId(), RESULT_READY, "");
                }
            }
            return;
        }

        try {
            Path staging = FabricContentSync.createStagingDirectory(address, offer.transferId());
            try {
                activeTransfer = new ClientTransfer(address, offer, staging);
            } catch (IOException | RuntimeException exception) {
                FabricContentSync.discardStagingDirectory(staging);
                throw exception;
            }
            LOGGER.info("Receiving {} RadLink files ({} bytes) from {}.", offer.files().size(), offer.totalSize(), address);
            FriendlyByteBuf request = PacketByteBufs.create();
            request.writeUUID(offer.transferId());
            ClientPlayNetworking.send(FabricContentSync.REQUEST, request);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not prepare client cache for Fabric server content.", exception);
            sendResult(offer.transferId(), RESULT_ERROR, "Could not prepare the content cache.");
        }
    }

    private static void acceptChunk(UUID transferId, int fileIndex, long offset, byte[] bytes) {
        ClientTransfer transfer = activeTransfer;
        if (transfer == null || !transfer.offer.transferId().equals(transferId)) {
            failActiveTransfer("Unexpected content chunk.");
            return;
        }
        try {
            transfer.accept(fileIndex, offset, bytes);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not save synchronized content chunk.", exception);
            failActiveTransfer("The downloaded content could not be verified or saved.");
        }
    }

    private static void finishTransfer(UUID transferId) {
        ClientTransfer transfer = activeTransfer;
        if (transfer == null || !transfer.offer.transferId().equals(transferId)) {
            failActiveTransfer("Unexpected content transfer completion.");
            return;
        }
        try {
            transfer.finish();
            FabricContentSync.publishStagingDirectory(transfer.address, transferId,
                transfer.offer.contentHash(), transfer.stagingDirectory);
            Path cachedContent = FabricContentSync.getCachedContentDirectory(transfer.address);
            FabricClientContentPacks.activateResources(Minecraft.getInstance(), cachedContent, transfer.address);
            FabricContentConfig.setServerAddress(transfer.address);
            activeTransfer = null;
            LOGGER.info("Downloaded and verified the server's RadLink content (hash {}). Minecraft must be restarted.",
                transfer.offer.contentHash());
            sendResult(transferId, RESULT_RESTART, "Server content was downloaded; restart Minecraft.");
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not verify or publish synchronized server content.", exception);
            failActiveTransfer("Downloaded server content failed verification.");
        }
    }

    private static void failActiveTransfer(String reason) {
        ClientTransfer transfer = activeTransfer;
        if (transfer == null) {
            return;
        }
        activeTransfer = null;
        FabricContentSync.discardStagingDirectory(transfer.stagingDirectory);
        sendResult(transfer.offer.transferId(), RESULT_ERROR, reason);
    }

    private static void sendResult(UUID transferId, int status, String reason) {
        if (!ClientPlayNetworking.canSend(FabricContentSync.RESULT)) {
            return;
        }
        FriendlyByteBuf result = PacketByteBufs.create();
        result.writeUUID(transferId);
        result.writeByte(status);
        result.writeUtf(reason.length() > 256 ? reason.substring(0, 256) : reason, 256);
        ClientPlayNetworking.send(FabricContentSync.RESULT, result);
    }

    private static String getConnectedAddress(Minecraft client,
                                               net.minecraft.client.multiplayer.ClientPacketListener handler) {
        ServerData serverData = client.getCurrentServer();
        if (serverData != null && serverData.ip != null && !serverData.ip.isBlank()) {
            return serverData.ip.trim();
        }
        SocketAddress remoteAddress = handler.getConnection().getRemoteAddress();
        if (remoteAddress instanceof InetSocketAddress inetAddress) {
            String host = inetAddress.getHostString();
            return host + ":" + inetAddress.getPort();
        }
        return "";
    }

    private static boolean addressesMatch(String first, String second) {
        if (first == null || second == null || first.isBlank() || second.isBlank()) {
            return false;
        }
        String left = first.trim().toLowerCase(java.util.Locale.ROOT);
        String right = second.trim().toLowerCase(java.util.Locale.ROOT);
        if (left.equals(right)) {
            return true;
        }
        return stripDefaultPort(left).equals(stripDefaultPort(right));
    }

    private static String stripDefaultPort(String address) {
        if (address.endsWith(":25565")) {
            return address.substring(0, address.length() - 6);
        }
        return address;
    }

    private static final class ClientTransfer {
        private final String address;
        private final FabricContentSync.Snapshot offer;
        private final Path stagingDirectory;
        private int currentFileIndex;
        private long currentFileOffset;

        private ClientTransfer(String address, FabricContentSync.Snapshot offer, Path stagingDirectory)
            throws IOException {
            this.address = address;
            this.offer = offer;
            this.stagingDirectory = stagingDirectory;
            for (FabricContentSync.FileEntry file : offer.files()) {
                Path destination = resolveDestination(file.path());
                Files.createDirectories(destination.getParent());
                Files.createFile(destination);
            }
            skipEmptyFiles();
        }

        private void accept(int fileIndex, long offset, byte[] bytes) throws IOException {
            skipEmptyFiles();
            if (fileIndex != currentFileIndex || offset != currentFileOffset || bytes.length == 0
                || bytes.length > FabricContentSync.MAX_CHUNK_SIZE) {
                throw new IOException("Unexpected chunk position.");
            }
            FabricContentSync.FileEntry entry = offer.files().get(currentFileIndex);
            if (currentFileOffset + bytes.length > entry.size()) {
                throw new IOException("Content chunk exceeds the announced file size.");
            }

            Path destination = resolveDestination(entry.path());
            try (FileChannel channel = FileChannel.open(destination, StandardOpenOption.WRITE)) {
                channel.position(currentFileOffset);
                ByteBuffer data = ByteBuffer.wrap(bytes);
                while (data.hasRemaining()) {
                    channel.write(data);
                }
            }
            currentFileOffset += bytes.length;
            if (currentFileOffset == entry.size()) {
                String actualHash = hashFile(destination);
                if (!actualHash.equals(entry.sha256())) {
                    throw new IOException("Downloaded file hash mismatch: " + entry.path());
                }
                currentFileIndex++;
                currentFileOffset = 0;
                skipEmptyFiles();
            }
        }

        private void finish() throws IOException {
            skipEmptyFiles();
            if (currentFileIndex != offer.files().size() || currentFileOffset != 0) {
                throw new IOException("The server ended the content transfer before all files arrived.");
            }
        }

        private void skipEmptyFiles() throws IOException {
            while (currentFileIndex < offer.files().size()
                && offer.files().get(currentFileIndex).size() == 0) {
                FabricContentSync.FileEntry entry = offer.files().get(currentFileIndex);
                if (!hashFile(resolveDestination(entry.path())).equals(entry.sha256())) {
                    throw new IOException("Empty file hash mismatch: " + entry.path());
                }
                currentFileIndex++;
            }
        }

        private Path resolveDestination(String relativePath) throws IOException {
            if (!FabricContentSync.isSafeContentPathForSync(relativePath)) {
                throw new IOException("Unsafe or unsupported server path: " + relativePath);
            }
            Path destination = stagingDirectory.resolve(relativePath).normalize();
            if (!destination.startsWith(stagingDirectory)) {
                throw new IOException("Server path escapes the staging directory.");
            }
            return destination;
        }

        private String hashFile(Path path) throws IOException {
            return FabricContentSync.hashFile(path);
        }
    }
}