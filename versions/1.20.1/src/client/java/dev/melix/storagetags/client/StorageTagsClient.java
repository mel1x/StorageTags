package dev.melix.storagetags.client;

import dev.melix.storagetags.StorageTagsNetwork;
import dev.melix.storagetags.StorageTagsNetwork.TagRecord;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.ContainerTagOverlay;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.math.BlockPos;

import java.util.List;

public final class StorageTagsClient implements ClientModInitializer {
    private final StorageTagWorldRenderer worldRenderer = new StorageTagWorldRenderer();

    @Override
    public void onInitializeClient() {
        StorageTagsConfig.get().load();

        worldRenderer.register();
        ContainerTagOverlay.register();

        ClientPlayNetworking.registerGlobalReceiver(StorageTagsNetwork.SYNC_ALL_ID,
                (client, handler, buf, sender) -> {
                    List<TagRecord> tags = StorageTagsNetwork.decodeSyncAll(buf);
                    client.execute(() -> StorageTagStore.get().applyServerSnapshot(client, tags));
                });

        ClientPlayNetworking.registerGlobalReceiver(StorageTagsNetwork.TAG_UPDATE_ID,
                (client, handler, buf, sender) -> {
                    String dim = buf.readString(128);
                    BlockPos pos = buf.readBlockPos();
                    boolean present = buf.readBoolean();
                    String itemId = present ? buf.readString(128) : "";
                    int rgb = present ? (buf.readInt() & 0x00FFFFFF) : 0;
                    client.execute(() -> StorageTagStore.get().applyRemoteUpdate(client, dim, pos, present, itemId, rgb));
                });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                StorageTagStore.get().loadForCurrentWorld(client));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                StorageTagStore.get().unload());
    }
}
