package dev.melix.storagetags.client.compat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class VersionedScreen extends Screen {
    private int lastMouseX;
    private int lastMouseY;
    private float lastPartialTick;

    protected VersionedScreen(Component title) {
        super(title);
    }

    protected abstract void render(GuiGraphics graphics);

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        this.lastPartialTick = partialTick;
        render(graphics);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Avoid calling blur twice per frame when Screen.render also invokes renderBackground.
    }

    protected void renderSuperWidgets(GuiGraphics graphics) {
        super.render(graphics, lastMouseX, lastMouseY, lastPartialTick);
    }
}
