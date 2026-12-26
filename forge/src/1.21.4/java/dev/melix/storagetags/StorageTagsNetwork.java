package dev.melix.storagetags;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Forge SimpleChannel network protocol for syncing storage tags between server and modded clients.
 */
public final class StorageTagsNetwork {
    public static final SimpleChannel CHANNEL = ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath("storagetags", "sync"))
            .networkProtocolVersion(1)
            .optional()
            .simpleChannel();

    private static boolean registered;

    private StorageTagsNetwork() {
    }

    public static synchronized void register(BiConsumer<SetTagPayload, CustomPayloadEvent.Context> onSetTag,
                                             BiConsumer<RemoveTagPayload, CustomPayloadEvent.Context> onRemoveTag,
                                             BiConsumer<SyncAllPayload, CustomPayloadEvent.Context> onSyncAll,
                                             BiConsumer<TagUpdatePayload, CustomPayloadEvent.Context> onTagUpdate) {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.messageBuilder(SetTagPayload.class, 0)
                .direction(PacketFlow.SERVERBOUND)
                .encoder(SetTagPayload::encode)
                .decoder(SetTagPayload::decode)
                .consumerMainThread(onSetTag)
                .add();
        CHANNEL.messageBuilder(RemoveTagPayload.class, 1)
                .direction(PacketFlow.SERVERBOUND)
                .encoder(RemoveTagPayload::encode)
                .decoder(RemoveTagPayload::decode)
                .consumerMainThread(onRemoveTag)
                .add();
        CHANNEL.messageBuilder(SyncAllPayload.class, 2)
                .direction(PacketFlow.CLIENTBOUND)
                .encoder(SyncAllPayload::encode)
                .decoder(SyncAllPayload::decode)
                .consumerMainThread(onSyncAll)
                .add();
        CHANNEL.messageBuilder(TagUpdatePayload.class, 3)
                .direction(PacketFlow.CLIENTBOUND)
                .encoder(TagUpdatePayload::encode)
                .decoder(TagUpdatePayload::decode)
                .consumerMainThread(onTagUpdate)
                .add();
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(packet, PacketDistributor.PLAYER.with(player));
    }

    public static void sendToServer(Object packet) {
        CHANNEL.send(packet, PacketDistributor.SERVER.noArg());
    }

    public record TagRecord(String dimension, BlockPos pos, String itemId, int colorRgb) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(dimension, 128);
            buf.writeBlockPos(pos);
            buf.writeUtf(itemId, 128);
            buf.writeInt(colorRgb & 0x00FFFFFF);
        }

        public static TagRecord decode(FriendlyByteBuf buf) {
            return new TagRecord(buf.readUtf(128), buf.readBlockPos(), buf.readUtf(128), buf.readInt() & 0x00FFFFFF);
        }
    }

    public record SetTagPayload(String dimension, BlockPos pos, String itemId, int colorRgb) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(dimension, 128);
            buf.writeBlockPos(pos);
            buf.writeUtf(itemId, 128);
            buf.writeInt(colorRgb & 0x00FFFFFF);
        }

        public static SetTagPayload decode(FriendlyByteBuf buf) {
            return new SetTagPayload(buf.readUtf(128), buf.readBlockPos(), buf.readUtf(128), buf.readInt() & 0x00FFFFFF);
        }
    }

    public record RemoveTagPayload(String dimension, BlockPos pos) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(dimension, 128);
            buf.writeBlockPos(pos);
        }

        public static RemoveTagPayload decode(FriendlyByteBuf buf) {
            return new RemoveTagPayload(buf.readUtf(128), buf.readBlockPos());
        }
    }

    public record SyncAllPayload(List<TagRecord> tags) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(tags.size());
            for (TagRecord r : tags) {
                r.encode(buf);
            }
        }

        public static SyncAllPayload decode(FriendlyByteBuf buf) {
            int count = Math.min(Math.max(0, buf.readVarInt()), 50_000);
            List<TagRecord> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(TagRecord.decode(buf));
            }
            return new SyncAllPayload(list);
        }
    }

    public record TagUpdatePayload(String dimension, BlockPos pos, boolean present, String itemId, int colorRgb) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(dimension, 128);
            buf.writeBlockPos(pos);
            buf.writeBoolean(present);
            if (present) {
                buf.writeUtf(itemId, 128);
                buf.writeInt(colorRgb & 0x00FFFFFF);
            }
        }

        public static TagUpdatePayload decode(FriendlyByteBuf buf) {
            String dim = buf.readUtf(128);
            BlockPos pos = buf.readBlockPos();
            boolean present = buf.readBoolean();
            if (present) {
                return new TagUpdatePayload(dim, pos, true, buf.readUtf(128), buf.readInt() & 0x00FFFFFF);
            }
            return new TagUpdatePayload(dim, pos, false, "", 0);
        }
    }
}
