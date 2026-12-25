package dev.melix.storagetags;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Network protocol for syncing storage tags between server and modded clients.
 */
public final class StorageTagsNetwork {
    private static boolean registered;

    private StorageTagsNetwork() {
    }

    public static void registerTypes() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.serverboundPlay().register(SetTagPayload.TYPE, SetTagPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(RemoveTagPayload.TYPE, RemoveTagPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().registerLarge(SyncAllPayload.TYPE, SyncAllPayload.CODEC, 1_048_576);
        PayloadTypeRegistry.clientboundPlay().register(TagUpdatePayload.TYPE, TagUpdatePayload.CODEC);
    }

    public record TagRecord(String dimension, BlockPos pos, String itemId, int colorRgb) {
        public static final StreamCodec<RegistryFriendlyByteBuf, TagRecord> CODEC = StreamCodec.of(
                (buf, r) -> {
                    buf.writeUtf(r.dimension(), 128);
                    buf.writeBlockPos(r.pos());
                    buf.writeUtf(r.itemId(), 128);
                    buf.writeInt(r.colorRgb() & 0x00FFFFFF);
                },
                buf -> new TagRecord(
                        buf.readUtf(128),
                        buf.readBlockPos(),
                        buf.readUtf(128),
                        buf.readInt() & 0x00FFFFFF
                )
        );
    }

    public record SetTagPayload(String dimension, BlockPos pos, String itemId, int colorRgb)
            implements CustomPacketPayload {
        public static final Type<SetTagPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath("storagetags", "set_tag"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetTagPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.dimension(), 128);
                    buf.writeBlockPos(p.pos());
                    buf.writeUtf(p.itemId(), 128);
                    buf.writeInt(p.colorRgb() & 0x00FFFFFF);
                },
                buf -> new SetTagPayload(
                        buf.readUtf(128),
                        buf.readBlockPos(),
                        buf.readUtf(128),
                        buf.readInt() & 0x00FFFFFF
                )
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record RemoveTagPayload(String dimension, BlockPos pos) implements CustomPacketPayload {
        public static final Type<RemoveTagPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath("storagetags", "remove_tag"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RemoveTagPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.dimension(), 128);
                    buf.writeBlockPos(p.pos());
                },
                buf -> new RemoveTagPayload(buf.readUtf(128), buf.readBlockPos())
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SyncAllPayload(List<TagRecord> tags) implements CustomPacketPayload {
        public static final Type<SyncAllPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath("storagetags", "sync_all"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncAllPayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.tags().size());
                    for (TagRecord r : p.tags()) {
                        TagRecord.CODEC.encode(buf, r);
                    }
                },
                buf -> {
                    int count = Math.min(Math.max(0, buf.readVarInt()), 50_000);
                    List<TagRecord> list = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        list.add(TagRecord.CODEC.decode(buf));
                    }
                    return new SyncAllPayload(list);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record TagUpdatePayload(String dimension, BlockPos pos, boolean present, String itemId, int colorRgb)
            implements CustomPacketPayload {
        public static final Type<TagUpdatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath("storagetags", "tag_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, TagUpdatePayload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.dimension(), 128);
                    buf.writeBlockPos(p.pos());
                    buf.writeBoolean(p.present());
                    if (p.present()) {
                        buf.writeUtf(p.itemId(), 128);
                        buf.writeInt(p.colorRgb() & 0x00FFFFFF);
                    }
                },
                buf -> {
                    String dim = buf.readUtf(128);
                    BlockPos pos = buf.readBlockPos();
                    boolean present = buf.readBoolean();
                    if (present) {
                        return new TagUpdatePayload(dim, pos, true, buf.readUtf(128), buf.readInt() & 0x00FFFFFF);
                    }
                    return new TagUpdatePayload(dim, pos, false, "", 0);
                }
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
