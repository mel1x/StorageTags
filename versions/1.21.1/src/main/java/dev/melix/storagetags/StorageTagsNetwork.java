package dev.melix.storagetags;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public final class StorageTagsNetwork {
    private static boolean registered;

    private StorageTagsNetwork() {
    }

    public static void registerTypes() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playC2S().register(SetTagPayload.ID, SetTagPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RemoveTagPayload.ID, RemoveTagPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SyncAllPayload.ID, SyncAllPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TagUpdatePayload.ID, TagUpdatePayload.CODEC);
    }

    public record TagRecord(String dimension, BlockPos pos, String itemId, int colorRgb) {
        public static final PacketCodec<RegistryByteBuf, TagRecord> CODEC = PacketCodec.ofStatic(
                (buf, r) -> {
                    buf.writeString(r.dimension(), 128);
                    buf.writeBlockPos(r.pos());
                    buf.writeString(r.itemId(), 128);
                    buf.writeInt(r.colorRgb() & 0x00FFFFFF);
                },
                buf -> new TagRecord(
                        buf.readString(128),
                        buf.readBlockPos(),
                        buf.readString(128),
                        buf.readInt() & 0x00FFFFFF
                )
        );
    }

    public record SetTagPayload(String dimension, BlockPos pos, String itemId, int colorRgb)
            implements CustomPayload {
        public static final Id<SetTagPayload> ID =
                new Id<>(Identifier.of("storagetags", "set_tag"));
        public static final PacketCodec<RegistryByteBuf, SetTagPayload> CODEC = PacketCodec.ofStatic(
                (buf, p) -> {
                    buf.writeString(p.dimension(), 128);
                    buf.writeBlockPos(p.pos());
                    buf.writeString(p.itemId(), 128);
                    buf.writeInt(p.colorRgb() & 0x00FFFFFF);
                },
                buf -> new SetTagPayload(
                        buf.readString(128),
                        buf.readBlockPos(),
                        buf.readString(128),
                        buf.readInt() & 0x00FFFFFF
                )
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record RemoveTagPayload(String dimension, BlockPos pos) implements CustomPayload {
        public static final Id<RemoveTagPayload> ID =
                new Id<>(Identifier.of("storagetags", "remove_tag"));
        public static final PacketCodec<RegistryByteBuf, RemoveTagPayload> CODEC = PacketCodec.ofStatic(
                (buf, p) -> {
                    buf.writeString(p.dimension(), 128);
                    buf.writeBlockPos(p.pos());
                },
                buf -> new RemoveTagPayload(buf.readString(128), buf.readBlockPos())
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record SyncAllPayload(List<TagRecord> tags) implements CustomPayload {
        public static final Id<SyncAllPayload> ID =
                new Id<>(Identifier.of("storagetags", "sync_all"));
        public static final PacketCodec<RegistryByteBuf, SyncAllPayload> CODEC = PacketCodec.ofStatic(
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
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record TagUpdatePayload(String dimension, BlockPos pos, boolean present, String itemId, int colorRgb)
            implements CustomPayload {
        public static final Id<TagUpdatePayload> ID =
                new Id<>(Identifier.of("storagetags", "tag_update"));
        public static final PacketCodec<RegistryByteBuf, TagUpdatePayload> CODEC = PacketCodec.ofStatic(
                (buf, p) -> {
                    buf.writeString(p.dimension(), 128);
                    buf.writeBlockPos(p.pos());
                    buf.writeBoolean(p.present());
                    if (p.present()) {
                        buf.writeString(p.itemId(), 128);
                        buf.writeInt(p.colorRgb() & 0x00FFFFFF);
                    }
                },
                buf -> {
                    String dim = buf.readString(128);
                    BlockPos pos = buf.readBlockPos();
                    boolean present = buf.readBoolean();
                    if (present) {
                        return new TagUpdatePayload(dim, pos, true, buf.readString(128), buf.readInt() & 0x00FFFFFF);
                    }
                    return new TagUpdatePayload(dim, pos, false, "", 0);
                }
        );

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
}
