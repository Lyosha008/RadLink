package org.Lyosha008.radlink;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class RadlinkNetwork {
    public static final int MAX_FILES = 1024;
    public static final int MAX_FILE_SIZE = 32 * 1024 * 1024;
    public static final long MAX_TOTAL_SIZE = 64L * 1024L * 1024L;
    public static final int MAX_CHUNK_SIZE = 24 * 1024;
    private static final int MAX_REQUIRED_ITEM_IDS = 4096;
    private static final String PROTOCOL_VERSION = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Radlink.MOD_ID, "content_sync"),
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals
    );

    private RadlinkNetwork() {}

    public static void register() {
        register(0, ContentOffer.class, ContentOffer::encode, ContentOffer::decode, NetworkDirection.PLAY_TO_CLIENT,
            (message, context) -> RadlinkContentSync.handleOffer(message, context.getNetworkManager()));
        register(1, ContentChunk.class, ContentChunk::encode, ContentChunk::decode, NetworkDirection.PLAY_TO_CLIENT,
            (message, context) -> RadlinkContentSync.handleChunk(message, context.getNetworkManager()));
        register(2, ContentComplete.class, ContentComplete::encode, ContentComplete::decode, NetworkDirection.PLAY_TO_CLIENT,
            (message, context) -> RadlinkContentSync.handleComplete(message, context.getNetworkManager()));
        register(3, ContentFailure.class, ContentFailure::encode, ContentFailure::decode, NetworkDirection.PLAY_TO_CLIENT,
            (message, context) -> RadlinkContentSync.handleFailure(message, context.getNetworkManager()));
        register(4, ContentRequest.class, ContentRequest::encode, ContentRequest::decode, NetworkDirection.PLAY_TO_SERVER,
            (message, context) -> RadlinkContentSync.handleRequest(message, context.getNetworkManager()));
        register(5, ContentResult.class, ContentResult::encode, ContentResult::decode, NetworkDirection.PLAY_TO_SERVER,
            (message, context) -> RadlinkContentSync.handleResult(message, context.getNetworkManager()));
        register(6, ContentResult.ClientResourceReload.class, ContentResult.ClientResourceReload::encode,
            ContentResult.ClientResourceReload::decode, NetworkDirection.PLAY_TO_CLIENT,
            (message, context) -> RadlinkClient.reloadResources());
        register(7, KeyPressMessage.class, KeyPressMessage::encode, KeyPressMessage::decode,
            NetworkDirection.PLAY_TO_SERVER,
            (message, context) -> KeyPressTracker.updateKeyPress(context.getSender(), message.key(), message.pressed()));
        register(8, GuiOpenMessage.class, GuiOpenMessage::encode, GuiOpenMessage::decode,
            NetworkDirection.PLAY_TO_SERVER,
            (message, context) -> GuiOpenTriggerHandler.handleMessage(message, context.getSender()));
    }

    private static <T> void register(int id, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
                                     Function<FriendlyByteBuf, T> decoder, NetworkDirection direction,
                                     BiConsumer<T, NetworkEvent.Context> handler) {
        CHANNEL.messageBuilder(type, id, direction)
            .encoder(encoder)
            .decoder(decoder)
            .consumerMainThread((message, context) -> handler.accept(message, context.get()))
            .add();
    }

    static void send(Object message, Connection connection) {
        CHANNEL.sendTo(message, connection, directionFor(message));
    }

    private static NetworkDirection directionFor(Object message) {
        if (message instanceof ContentOffer || message instanceof ContentChunk || message instanceof ContentComplete
            || message instanceof ContentFailure || message instanceof ContentResult.ClientResourceReload) {
            return NetworkDirection.PLAY_TO_CLIENT;
        }
        return NetworkDirection.PLAY_TO_SERVER;
    }

    static void sendClientResourceReload(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new ContentResult.ClientResourceReload());
    }

    public static void sendKeyPressToServer(String key, boolean pressed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        CHANNEL.sendToServer(new KeyPressMessage(mc.player.getUUID(), key, pressed));
    }

    public static void sendGuiOpenToServer() { CHANNEL.sendToServer(new GuiOpenMessage()); }

    public record KeyPressMessage(UUID playerUUID, String key, boolean pressed) {
        private static void encode(KeyPressMessage message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.playerUUID);
            buffer.writeUtf(message.key, 32);
            buffer.writeBoolean(message.pressed);
        }

        private static KeyPressMessage decode(FriendlyByteBuf buffer) {
            UUID playerUUID = readUuid(buffer);
            String key = buffer.readUtf(32);
            boolean pressed = buffer.readBoolean();
            return new KeyPressMessage(playerUUID, key, pressed);
        }
    }

    public record GuiOpenMessage() {
        private static void encode(GuiOpenMessage message, FriendlyByteBuf buffer) {}

        private static GuiOpenMessage decode(FriendlyByteBuf buffer) { return new GuiOpenMessage(); }
    }

    public record FileEntry(String path, long size, String sha256) {}

    public record ContentOffer(UUID transferId, String contentHash, long totalSize, List<FileEntry> files,
                               List<String> requiredItemIds) {
        public ContentOffer {
            files = List.copyOf(files);
            requiredItemIds = List.copyOf(requiredItemIds);
        }

        public static void encode(ContentOffer message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeUtf(message.contentHash, 64);
            buffer.writeVarLong(message.totalSize);
            buffer.writeVarInt(message.files.size());
            for (FileEntry file : message.files) {
                buffer.writeUtf(file.path, 512);
                buffer.writeVarLong(file.size);
                buffer.writeUtf(file.sha256, 64);
            }
            buffer.writeVarInt(message.requiredItemIds.size());
            for (String itemId : message.requiredItemIds) {
                buffer.writeUtf(itemId, 256);
            }
        }

        public static ContentOffer decode(FriendlyByteBuf buffer) {
            UUID transferId = readUuid(buffer);
            String contentHash = buffer.readUtf(64);
            long totalSize = buffer.readVarLong();
            int fileCount = buffer.readVarInt();
            if (!contentHash.matches("[a-f0-9]{64}") || totalSize < 0
                || totalSize > MAX_TOTAL_SIZE || fileCount < 0 || fileCount > MAX_FILES) {
                throw new IllegalArgumentException("Invalid RadLink content manifest");
            }

            List<FileEntry> files = new ArrayList<>(fileCount);
            long measuredTotal = 0;
            for (int i = 0; i < fileCount; i++) {
                String path = buffer.readUtf(512);
                long size = buffer.readVarLong();
                String hash = buffer.readUtf(64);
                if (size < 0 || size > MAX_FILE_SIZE || !hash.matches("[a-f0-9]{64}")) {
                    throw new IllegalArgumentException("Invalid RadLink content file entry");
                }
                measuredTotal += size;
                if (measuredTotal > MAX_TOTAL_SIZE) {
                    throw new IllegalArgumentException("RadLink content manifest exceeds size limit");
                }
                files.add(new FileEntry(path, size, hash));
            }
            if (measuredTotal != totalSize) {
                throw new IllegalArgumentException("RadLink content manifest size mismatch");
            }
            int requiredItemCount = buffer.readVarInt();
            if (requiredItemCount < 0 || requiredItemCount > MAX_REQUIRED_ITEM_IDS) {
                throw new IllegalArgumentException("Invalid RadLink required item list");
            }
            List<String> requiredItemIds = new ArrayList<>(requiredItemCount);
            for (int i = 0; i < requiredItemCount; i++) {
                String itemId = buffer.readUtf(256);
                if (ResourceLocation.tryParse(itemId) == null) {
                    throw new IllegalArgumentException("Invalid required RadLink item ID");
                }
                requiredItemIds.add(itemId);
            }
            return new ContentOffer(transferId, contentHash, totalSize, files, requiredItemIds);
        }
    }

    public record ContentChunk(UUID transferId, int fileIndex, long offset, byte[] data) {
        public static void encode(ContentChunk message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeVarInt(message.fileIndex);
            buffer.writeVarLong(message.offset);
            buffer.writeByteArray(message.data);
        }

        public static ContentChunk decode(FriendlyByteBuf buffer) {
            UUID transferId = readUuid(buffer);
            int fileIndex = buffer.readVarInt();
            long offset = buffer.readVarLong();
            byte[] data = buffer.readByteArray(MAX_CHUNK_SIZE);
            if (fileIndex < 0 || offset < 0 || data.length == 0) {
                throw new IllegalArgumentException("Invalid RadLink content chunk");
            }
            return new ContentChunk(transferId, fileIndex, offset, data);
        }
    }

    public record ContentComplete(UUID transferId) {
        public static void encode(ContentComplete message, FriendlyByteBuf buffer) { writeUuid(buffer, message.transferId); }

        public static ContentComplete decode(FriendlyByteBuf buffer) { return new ContentComplete(readUuid(buffer)); }
    }

    public record ContentFailure(UUID transferId, String reason) {
        public static void encode(ContentFailure message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeUtf(message.reason, 256);
        }

        public static ContentFailure decode(FriendlyByteBuf buffer) {
            return new ContentFailure(readUuid(buffer), buffer.readUtf(256));
        }
    }

    public record ContentRequest(UUID transferId) {
        public static void encode(ContentRequest message, FriendlyByteBuf buffer) { writeUuid(buffer, message.transferId); }

        public static ContentRequest decode(FriendlyByteBuf buffer) { return new ContentRequest(readUuid(buffer)); }
    }

    public record ContentResult(UUID transferId, boolean restartRequired, String error) {
        public static void encode(ContentResult message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeBoolean(message.restartRequired);
            buffer.writeUtf(message.error, 256);
        }

        public record ClientResourceReload() {
            private static void encode(ClientResourceReload message, FriendlyByteBuf buffer) {}

            private static ClientResourceReload decode(FriendlyByteBuf buffer) { return new ClientResourceReload(); }
        }

        public static ContentResult decode(FriendlyByteBuf buffer) {
            return new ContentResult(readUuid(buffer), buffer.readBoolean(), buffer.readUtf(256));
        }
    }

    private static void writeUuid(FriendlyByteBuf buffer, UUID value) {
        buffer.writeLong(value.getMostSignificantBits());
        buffer.writeLong(value.getLeastSignificantBits());
    }

    private static UUID readUuid(FriendlyByteBuf buffer) { return new UUID(buffer.readLong(), buffer.readLong()); }
}