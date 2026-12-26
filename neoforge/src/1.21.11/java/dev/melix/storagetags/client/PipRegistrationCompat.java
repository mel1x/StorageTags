package dev.melix.storagetags.client;

import dev.melix.storagetags.client.gui.preview.ChestTagPreviewRenderer;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewState;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;

public final class PipRegistrationCompat {
    private PipRegistrationCompat() {
    }

    public static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(ChestTagPreviewState.class, buffers -> new ChestTagPreviewRenderer(buffers, Minecraft.getInstance()));
    }
}
