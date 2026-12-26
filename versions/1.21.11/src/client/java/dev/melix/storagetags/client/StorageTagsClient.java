package dev.melix.storagetags.client;

import dev.melix.storagetags.StorageTagsNetwork.SyncAllPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagUpdatePayload;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.ContainerTagOverlay;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewRenderer;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;

public final class StorageTagsClient implements ClientModInitializer {
    private final StorageTagWorldRenderer worldRenderer = new StorageTagWorldRenderer();

    @Override
    public void onInitializeClient() {
        StorageTagsConfig.get().load();

        worldRenderer.register();
        ContainerTagOverlay.register();
        SpecialGuiElementRegistry.register(ctx -> new ChestTagPreviewRenderer(ctx.vertexConsumers()));

        ClientPlayNetworking.registerGlobalReceiver(SyncAllPayload.ID, (payload, context) ->
                context.client().execute(() ->
                        StorageTagStore.get().applyServerSnapshot(context.client(), payload.tags())));

        ClientPlayNetworking.registerGlobalReceiver(TagUpdatePayload.ID, (payload, context) ->
                context.client().execute(() ->
                        StorageTagStore.get().applyRemoteUpdate(
                                context.client(),
                                payload.dimension(),
                                payload.pos(),
                                payload.present(),
                                payload.itemId(),
                                payload.colorRgb()
                        )));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                StorageTagStore.get().loadForCurrentWorld(client));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                StorageTagStore.get().unload());
    }
}
