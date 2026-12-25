package dev.melix.storagetags.client.gui.preview;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.world.item.ItemStack;

public record ChestTagPreviewState(
        int x0,
        int y0,
        int x1,
        int y1,
        float scale,
        float yawDeg,
        float pitchDeg,
        float zoom,
        int colorRgb,
        ItemStack iconStack,
        int scalePercent,
        boolean fullbright,
        ScreenRectangle scissorArea,
        ScreenRectangle bounds
) implements PictureInPictureRenderState {
    public ChestTagPreviewState(int x0, int y0, int x1, int y1,
                                float yawDeg, float pitchDeg, float zoom,
                                int colorRgb, ItemStack iconStack,
                                int scalePercent, boolean fullbright,
                                ScreenRectangle scissorArea) {
        this(
                x0, y0, x1, y1,
                1.0F,
                yawDeg, pitchDeg, zoom, colorRgb, iconStack, scalePercent, fullbright,
                scissorArea,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea)
        );
    }
}
