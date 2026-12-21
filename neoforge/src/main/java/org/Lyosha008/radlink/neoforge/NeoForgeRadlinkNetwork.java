package org.Lyosha008.radlink.neoforge;

import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.NetworkRegistry;
import net.neoforged.neoforge.network.PlayNetworkDirection;
import net.neoforged.neoforge.network.simple.SimpleChannel;
import org.Lyosha008.radlink.RadlinkCommon;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class NeoForgeRadlinkNetwork {
    private static final SimpleChannel CHANNEL = NetworkRegistry.ChannelBuilder
        .named(new ResourceLocation(RadlinkCommon.MOD_ID, "neoforge_content_sync"))
        .networkProtocolVersion(() -> "1")
        .clientAcceptedVersions("1"::equals)
        .serverAcceptedVersions("1"::equals)
        .simpleChannel();

    private NeoForgeRadlinkNetwork() {
    }

    static void register() {
        CHANNEL.messageBuilder(ContentOffer.class, 0, PlayNetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentOffer::encode)
            .decoder(ContentOffer::decode)
            .consumerMainThread((message, context) -> {
                if (FMLEnvironment.dist == Dist.CLIENT) {
                    NeoForgeContentSyncClient.handleOffer(message, context.getNetworkManager());
                }
            })
            .add();
        CHANNEL.messageBuilder(ContentChunk.class, 1, PlayNetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentChunk::encode)
            .decoder(ContentChunk::decode)
            .consumerMainThread((message, context) -> {
                if (FMLEnvironment.dist == Dist.CLIENT) {
                    NeoForgeContentSyncClient.handleChunk(message, context.getNetworkManager());
                }
            })
            .add();
        CHANNEL.messageBuilder(ContentComplete.class, 2, PlayNetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentComplete::encode)
            .decoder(ContentComplete::decode)
            .consumerMainThread((message, context) -> {
                if (FMLEnvironment.dist == Dist.CLIENT) {
                    NeoForgeContentSyncClient.handleComplete(message, context.getNetworkManager());
                }
            })
            .add();
        CHANNEL.messageBuilder(ContentFailure.class, 3, PlayNetworkDirection.PLAY_TO_CLIENT)
            .encoder(ContentFailure::encode)
            .decoder(ContentFailure::decode)
            .consumerMainThread((message, context) -> {
                if (FMLEnvironment.dist == Dist.CLIENT) {
                    NeoForgeContentSyncClient.handleFailure(message, context.getNetworkManager());
                }
            })
            .add();
        CHANNEL.messageBuilder(ContentRequest.class, 4, PlayNetworkDirection.PLAY_TO_SERVER)
            .encoder(ContentRequest::encode)
            .decoder(ContentRequest::decode)
            .consumerMainThread((message, context) -> NeoForgeContentSync.handleRequest(message, context.getNetworkManager()))
            .add();
        CHANNEL.messageBuilder(ContentResult.class, 5, PlayNetworkDirection.PLAY_TO_SERVER)
            .encoder(ContentResult::encode)
            .decoder(ContentResult::decode)
            .consumerMainThread((message, context) -> NeoForgeContentSync.handleResult(message, context.getNetworkManager()))
            .add();
    }

    static void sendToClient(Object message, Connection connection) {
        if (message instanceof ContentOffer offer) {
            CHANNEL.sendTo(offer, connection, PlayNetworkDirection.PLAY_TO_CLIENT);
        } else if (message instanceof ContentChunk chunk) {
            CHANNEL.sendTo(chunk, connection, PlayNetworkDirection.PLAY_TO_CLIENT);
        } else if (message instanceof ContentComplete complete) {
            CHANNEL.sendTo(complete, connection, PlayNetworkDirection.PLAY_TO_CLIENT);
        } else if (message instanceof ContentFailure failure) {
            CHANNEL.sendTo(failure, connection, PlayNetworkDirection.PLAY_TO_CLIENT);
        } else {
            throw new IllegalArgumentException("Unsupported NeoForge clientbound message: " + message.getClass().getName());
        }
    }

    static void sendToServer(Object message, Connection connection) {
        if (message instanceof ContentRequest request) {
            CHANNEL.sendTo(request, connection, PlayNetworkDirection.PLAY_TO_SERVER);
        } else if (message instanceof ContentResult result) {
            CHANNEL.sendTo(result, connection, PlayNetworkDirection.PLAY_TO_SERVER);
        } else {
            throw new IllegalArgumentException("Unsupported NeoForge serverbound message: " + message.getClass().getName());
        }
    }

    private static void writeUuid(FriendlyByteBuf buffer, UUID value) {
        buffer.writeLong(value.getMostSignificantBits());
        buffer.writeLong(value.getLeastSignificantBits());
    }

    private static UUID readUuid(FriendlyByteBuf buffer) {
        return new UUID(buffer.readLong(), buffer.readLong());
    }

    record FileEntry(String path, long size, String sha256) {
    }

    record ContentOffer(UUID transferId, String contentHash, long totalSize, List<FileEntry> files,
                        List<String> requiredItemIds) {
        ContentOffer {
            files = List.copyOf(files);
            requiredItemIds = List.copyOf(requiredItemIds);
        }

        private static void encode(ContentOffer message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeUtf(message.contentHash, 64);
            buffer.writeVarLong(message.totalSize);
            buffer.writeVarInt(message.files.size());
            for (FileEntry file : message.files) {
                buffer.writeUtf(file.path(), 512);
                buffer.writeVarLong(file.size());
                buffer.writeUtf(file.sha256(), 64);
            }
            buffer.writeVarInt(message.requiredItemIds.size());
            message.requiredItemIds.forEach(itemId -> buffer.writeUtf(itemId, 256));
        }

        private static ContentOffer decode(FriendlyByteBuf buffer) {
            UUID transferId = readUuid(buffer);
            String contentHash = buffer.readUtf(64);
            long totalSize = buffer.readVarLong();
            int fileCount = buffer.readVarInt();
            if (!contentHash.matches("[a-f0-9]{64}") || totalSize < 0 || totalSize > NeoForgeContentSync.MAX_TOTAL_SIZE
                || fileCount < 0 || fileCount > NeoForgeContentSync.MAX_FILES) {
                throw new IllegalArgumentException("Invalid RadLink content manifest");
            }
            List<FileEntry> files = new ArrayList<>(fileCount);
            long measuredSize = 0;
            for (int index = 0; index < fileCount; index++) {
                String path = buffer.readUtf(512);
                long size = buffer.readVarLong();
                String hash = buffer.readUtf(64);
                if (size < 0 || size > NeoForgeContentSync.MAX_FILE_SIZE || !hash.matches("[a-f0-9]{64}")) {
                    throw new IllegalArgumentException("Invalid RadLink content entry");
                }
                measuredSize += size;
                if (measuredSize > NeoForgeContentSync.MAX_TOTAL_SIZE) {
                    throw new IllegalArgumentException("RadLink content manifest exceeds size limit");
                }
                files.add(new FileEntry(path, size, hash));
            }
            int itemCount = buffer.readVarInt();
            if (measuredSize != totalSize || itemCount < 0 || itemCount > NeoForgeContentSync.MAX_REQUIRED_ITEM_IDS) {
                throw new IllegalArgumentException("Invalid RadLink content manifest totals");
            }
            List<String> itemIds = new ArrayList<>(itemCount);
            for (int index = 0; index < itemCount; index++) {
                itemIds.add(buffer.readUtf(256));
            }
            return new ContentOffer(transferId, contentHash, totalSize, files, itemIds);
        }
    }

    record ContentChunk(UUID transferId, int fileIndex, long offset, byte[] data) {
        private static void encode(ContentChunk message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeVarInt(message.fileIndex);
            buffer.writeVarLong(message.offset);
            buffer.writeByteArray(message.data);
        }

        private static ContentChunk decode(FriendlyByteBuf buffer) {
            UUID id = readUuid(buffer);
            int fileIndex = buffer.readVarInt();
            long offset = buffer.readVarLong();
            byte[] data = buffer.readByteArray(NeoForgeContentSync.MAX_CHUNK_SIZE);
            if (fileIndex < 0 || offset < 0 || data.length == 0) {
                throw new IllegalArgumentException("Invalid RadLink content chunk");
            }
            return new ContentChunk(id, fileIndex, offset, data);
        }
    }

    record ContentComplete(UUID transferId) {
        private static void encode(ContentComplete message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
        }

        private static ContentComplete decode(FriendlyByteBuf buffer) {
            return new ContentComplete(readUuid(buffer));
        }
    }

    record ContentFailure(UUID transferId, String reason) {
        private static void encode(ContentFailure message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeUtf(message.reason, 256);
        }

        private static ContentFailure decode(FriendlyByteBuf buffer) {
            return new ContentFailure(readUuid(buffer), buffer.readUtf(256));
        }
    }

    record ContentRequest(UUID transferId) {
        private static void encode(ContentRequest message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
        }

        private static ContentRequest decode(FriendlyByteBuf buffer) {
            return new ContentRequest(readUuid(buffer));
        }
    }

    record ContentResult(UUID transferId, boolean restartRequired, String error) {
        private static void encode(ContentResult message, FriendlyByteBuf buffer) {
            writeUuid(buffer, message.transferId);
            buffer.writeBoolean(message.restartRequired);
            buffer.writeUtf(message.error, 256);
        }

        private static ContentResult decode(FriendlyByteBuf buffer) {
            return new ContentResult(readUuid(buffer), buffer.readBoolean(), buffer.readUtf(256));
        }
    }
}