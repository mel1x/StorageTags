package dev.melix.storagetags.client;

import dev.melix.storagetags.StorageTagsNetwork.SyncAllPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagUpdatePayload;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.ContainerTagOverlay;
import dev.melix.storagetags.client.gui.StorageTagsConfigScreen;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewRenderer;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewState;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class StorageTagsClient {
    private static final StorageTagWorldRenderer WORLD_RENDERER = new StorageTagWorldRenderer();

    private StorageTagsClient() {
    }

    public static void init(IEventBus modBus) {
        StorageTagsConfig.get().load();

        WORLD_RENDERER.register();
        ContainerTagOverlay.register();

        modBus.addListener(PipRegistrationCompat::register);

        ModLoadingContext.get().registerExtensionPoint(
                IConfigScreenFactory.class,
                () -> (container, parent) -> new StorageTagsConfigScreen(parent)
        );

        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) ->
                StorageTagStore.get().loadForCurrentWorld(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
                StorageTagStore.get().unload());
    }

    public static void onSyncAll(SyncAllPayload payload, IPayloadContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> StorageTagStore.get().applyServerSnapshot(mc, payload.tags()));
    }

    public static void onTagUpdate(TagUpdatePayload payload, IPayloadContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> StorageTagStore.get().applyRemoteUpdate(
                mc,
                payload.dimension(),
                payload.pos(),
                payload.present(),
                payload.itemId(),
                payload.colorRgb()
        ));
    }
}
