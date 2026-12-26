package dev.melix.storagetags.client.gui.preview;

import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import net.minecraft.item.ItemStack;

public record ChestTagPreviewState(
        int x1,
        int y1,
        int x2,
        int y2,
        float scale,
        float yawDeg,
        float pitchDeg,
        float zoom,
        int colorRgb,
        ItemStack iconStack,
        int scalePercent,
        boolean fullbright,
        ScreenRect scissorArea,
        ScreenRect bounds
) implements SpecialGuiElementRenderState {
    public ChestTagPreviewState(int x1, int y1, int x2, int y2,
                                float yawDeg, float pitchDeg, float zoom,
                                int colorRgb, ItemStack iconStack,
                                int scalePercent, boolean fullbright,
                                ScreenRect scissorArea) {
        this(
                x1, y1, x2, y2,
                1.0F,
                yawDeg, pitchDeg, zoom, colorRgb, iconStack, scalePercent, fullbright,
                scissorArea,
                SpecialGuiElementRenderState.createBounds(x1, y1, x2, y2, scissorArea)
        );
    }
}
