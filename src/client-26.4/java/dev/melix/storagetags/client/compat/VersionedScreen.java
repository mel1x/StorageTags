package dev.melix.storagetags.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class VersionedScreen extends Screen {
    protected VersionedScreen(Component title) {
        super(title);
    }

    protected abstract void extractContent(GuiGraphicsExtractor graphics);

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        extractContent(graphics);
    }

    protected void extractSuperWidgets(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
    }
}
