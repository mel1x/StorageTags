package dev.melix.storagetags.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class VersionedScreen extends Screen {
    private int lastMouseX;
    private int lastMouseY;
    private float lastPartialTick;

    protected VersionedScreen(Component title) {
        super(title);
    }

    protected abstract void extractContent(GuiGraphicsExtractor graphics);

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        this.lastPartialTick = partialTick;
        extractContent(graphics);
    }

    protected void extractSuperWidgets(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics, lastMouseX, lastMouseY, lastPartialTick);
    }
}
