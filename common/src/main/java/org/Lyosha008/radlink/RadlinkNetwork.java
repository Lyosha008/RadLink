package org.Lyosha008.radlink;

import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class RadlinkNetwork {
    public static final int MAX_FILES = 1024;
    public static final int MAX_FILE_SIZE = 32 * 1024 * 1024;
    public static final long MAX_TOTAL_SIZE = 64L * 1024L * 1024L;
    public static final int MAX_CHUNK_SIZE = 24 * 1024;
    private static final int MAX_REQUIRED_ITEM_IDS = 4096;
    private static final SimpleChannel CHANNEL = ChannelBuilder
        .named(new ResourceLocation(Radlink.MOD_ID, "content_sync"))
        .networkProtocolVersion(2)
        .clientAcceptedVersions(Channel.VersionTest.exact(2))
        .serverAcceptedVersions(Channel.VersionTest.exact(2))
        .simpleChannel();

    private RadlinkNetwork() {}

    public static void register() {
        CHANNEL.messageBuilder(ContentOffer.class, 0, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentOffer::encode)
            .decoder(ContentOffer::decode)
            .consumerMainThread((message, context) -> RadlinkContentSync.handleOffer(message, context.getConnection()))
            .add();
        CHANNEL.messageBuilder(ContentChunk.class, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentChunk::encode)
            .decoder(ContentChunk::decode)
            .consumerMainThread((message, context) -> RadlinkContentSync.handleChunk(message, context.getConnection()))
            .add();
        CHANNEL.messageBuilder(ContentComplete.class, 2, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentComplete::encode)
            .decoder(ContentComplete::decode)
            .consumerMainThread((message, context) -> RadlinkContentSync.handleComplete(message, context.getConnection()))
            .add();
        CHANNEL.messageBuilder(ContentFailure.class, 3, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentFailure::encode)
            .decoder(ContentFailure::decode)
            .consumerMainThread((message, context) -> RadlinkContentSync.handleFailure(message, context.getConnection()))
            .add();
        CHANNEL.messageBuilder(ContentRequest.class, 4, NetworkDirection.PLAY_TO_SERVER)
            .encoder(ContentRequest::encode)
            .decoder(ContentRequest::decode)
            .consumerMainThread((message, context) -> RadlinkContentSync.handleRequest(message, context.getConnection()))
            .add();
        CHANNEL.messageBuilder(ContentResult.class, 5, NetworkDirection.PLAY_TO_SERVER)
            .encoder(ContentResult::encode)
            .decoder(ContentResult::decode)
            .consumerMainThread((message, context) -> RadlinkContentSync.handleResult(message, context.getConnection()))
            .add();
        CHANNEL.messageBuilder(ContentResult.ClientResourceReload.class, 6, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentResult.ClientResourceReload::encode)
            .decoder(ContentResult.ClientResourceReload::decode)
            .consumerMainThread((message, context) -> RadlinkClient.reloadResources())
            .add();
        CHANNEL.messageBuilder(KeyPressMessage.class, 7, NetworkDirection.PLAY_TO_SERVER)
            .encoder(KeyPressMessage::encode)
            .decoder(KeyPressMessage::decode)
            .consumerMainThread((message, context) -> KeyPressTracker.updateKeyPress(context.getSender(),
                message.key(), message.pressed()))
            .add();
        CHANNEL.messageBuilder(GuiOpenMessage.class, 8, NetworkDirection.PLAY_TO_SERVER)
            .encoder(GuiOpenMessage::encode)
            .decoder(GuiOpenMessage::decode)
            .consumerMainThread((message, context) -> GuiOpenTriggerHandler.handleMessage(message, context.getSender()))
            .add();
    }

    static void send(Object message, Connection connection) { CHANNEL.send(message, connection); }

    static void sendClientResourceReload(ServerPlayer player) {
        CHANNEL.send(new ContentResult.ClientResourceReload(), PacketDistributor.PLAYER.with(player));
    }

    public static void sendKeyPressToServer(String key, boolean pressed) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        CHANNEL.send(new KeyPressMessage(mc.player.getUUID(), key, pressed), PacketDistributor.SERVER.noArg());
    }

    public static void sendGuiOpenToServer() {CHANNEL.send(new GuiOpenMessage(), PacketDistributor.SERVER.noArg());}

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
        public static void encode(ContentComplete message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
        }

        public static ContentComplete decode(FriendlyByteBuf buffer) {return new ContentComplete(readUuid(buffer));}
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
        public static void encode(ContentRequest message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
        }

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