package dev.melix.storagetags.client.compat;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.BiConsumer;

public final class OverlayEvents {
    private OverlayEvents() {
    }

    public static void afterExtract(Screen screen, BiConsumer<Screen, GuiGraphicsExtractor> callback) {
        ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickDelta) ->
                callback.accept(s, graphics));
    }
}
