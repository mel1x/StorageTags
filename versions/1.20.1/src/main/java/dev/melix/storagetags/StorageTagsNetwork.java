package dev.melix.storagetags;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.20.1 Fabric Networking v1 channel IDs and PacketByteBuf serializers.
 */
public final class StorageTagsNetwork {
    public static final Identifier SET_TAG_ID = new Identifier("storagetags", "set_tag");
    public static final Identifier REMOVE_TAG_ID = new Identifier("storagetags", "remove_tag");
    public static final Identifier SYNC_ALL_ID = new Identifier("storagetags", "sync_all");
    public static final Identifier TAG_UPDATE_ID = new Identifier("storagetags", "tag_update");

    private StorageTagsNetwork() {
    }

    public static PacketByteBuf encodeSetTag(String dimension, BlockPos pos, String itemId, int colorRgb) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(dimension, 128);
        buf.writeBlockPos(pos);
        buf.writeString(itemId, 128);
        buf.writeInt(colorRgb & 0x00FFFFFF);
        return buf;
    }

    public static PacketByteBuf encodeRemoveTag(String dimension, BlockPos pos) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(dimension, 128);
        buf.writeBlockPos(pos);
        return buf;
    }

    public static PacketByteBuf encodeSyncAll(List<TagRecord> tags) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(tags.size());
        for (TagRecord r : tags) {
            buf.writeString(r.dimension(), 128);
            buf.writeBlockPos(r.pos());
            buf.writeString(r.itemId(), 128);
            buf.writeInt(r.colorRgb() & 0x00FFFFFF);
        }
        return buf;
    }

    public static List<TagRecord> decodeSyncAll(PacketByteBuf buf) {
        int count = Math.min(Math.max(0, buf.readVarInt()), 50_000);
        List<TagRecord> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new TagRecord(
                    buf.readString(128),
                    buf.readBlockPos(),
                    buf.readString(128),
                    buf.readInt() & 0x00FFFFFF
            ));
        }
        return list;
    }

    public static PacketByteBuf encodeTagUpdate(String dimension, BlockPos pos, boolean present,
                                                String itemId, int colorRgb) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(dimension, 128);
        buf.writeBlockPos(pos);
        buf.writeBoolean(present);
        if (present) {
            buf.writeString(itemId, 128);
            buf.writeInt(colorRgb & 0x00FFFFFF);
        }
        return buf;
    }

    public record TagRecord(String dimension, BlockPos pos, String itemId, int colorRgb) {
    }
}
