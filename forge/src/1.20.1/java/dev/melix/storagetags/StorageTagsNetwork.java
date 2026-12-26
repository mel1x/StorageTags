package dev.melix.storagetags;

import net.minecraft.core.BlockPos;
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
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Forge 1.20.1 SimpleChannel network protocol for syncing storage tags between server and modded clients.
 */
public final class StorageTagsNetwork {
    private static final String PROTOCOL_VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("storagetags", "sync"),
            () -> PROTOCOL_VERSION,
            NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION),
            NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION)
    );

    private static boolean registered;

    private StorageTagsNetwork() {
    }

    public static synchronized void register(BiConsumer<SetTagPayload, NetworkEvent.Context> onSetTag,
                                             BiConsumer<RemoveTagPayload, NetworkEvent.Context> onRemoveTag,
                                             BiConsumer<SyncAllPayload, NetworkEvent.Context> onSyncAll,
                                             BiConsumer<TagUpdatePayload, NetworkEvent.Context> onTagUpdate) {
        if (registered) {
            return;
        }
        registered = true;
        CHANNEL.registerMessage(0, SetTagPayload.class, SetTagPayload::encode, SetTagPayload::decode,
                (msg, ctxSupplier) -> {
                    NetworkEvent.Context ctx = ctxSupplier.get();
                    ctx.enqueueWork(() -> onSetTag.accept(msg, ctx));
                    ctx.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, RemoveTagPayload.class, RemoveTagPayload::encode, RemoveTagPayload::decode,
                (msg, ctxSupplier) -> {
                    NetworkEvent.Context ctx = ctxSupplier.get();
                    ctx.enqueueWork(() -> onRemoveTag.accept(msg, ctx));
                    ctx.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(2, SyncAllPayload.class, SyncAllPayload::encode, SyncAllPayload::decode,
                (msg, ctxSupplier) -> {
                    NetworkEvent.Context ctx = ctxSupplier.get();
                    ctx.enqueueWork(() -> onSyncAll.accept(msg, ctx));
                    ctx.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(3, TagUpdatePayload.class, TagUpdatePayload::encode, TagUpdatePayload::decode,
                (msg, ctxSupplier) -> {
                    NetworkEvent.Context ctx = ctxSupplier.get();
                    ctx.enqueueWork(() -> onTagUpdate.accept(msg, ctx));
                    ctx.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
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
