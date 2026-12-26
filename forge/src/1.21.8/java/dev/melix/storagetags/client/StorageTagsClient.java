package dev.melix.storagetags.client;

import dev.melix.storagetags.StorageTagsNetwork.SyncAllPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagUpdatePayload;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.ContainerTagOverlay;
import dev.melix.storagetags.client.gui.StorageTagsConfigScreen;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewRenderer;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterPictureInPictureRendererEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

public final class StorageTagsClient {
    private StorageTagsClient() {}

    public static void init(FMLJavaModLoadingContext context) {
        StorageTagsConfig.get().load();
        new StorageTagWorldRenderer().register();
        ContainerTagOverlay.register();

        RegisterPictureInPictureRendererEvent.BUS.addListener(event ->
                event.register(new ChestTagPreviewRenderer(Minecraft.getInstance().renderBuffers().bufferSource(), Minecraft.getInstance())));

        context.registerExtensionPoint(
                ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new StorageTagsConfigScreen(parent))
        );

        ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(event ->
                StorageTagStore.get().loadForCurrentWorld(Minecraft.getInstance()));
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event ->
                StorageTagStore.get().unload());
    }

    public static void onSyncAll(SyncAllPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        StorageTagStore.get().applyServerSnapshot(mc, payload.tags());
    }

    public static void onTagUpdate(TagUpdatePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        StorageTagStore.get().applyRemoteUpdate(
                mc, payload.dimension(), payload.pos(), payload.present(), payload.itemId(), payload.colorRgb());
    }
}
