package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.gui.WorkshopGui.Tone;
import dev.melix.storagetags.client.gui.WorkshopGui.WorkshopButton;
import dev.melix.storagetags.client.gui.WorkshopGui.WorkshopIntSlider;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;

public final class StorageTagsConfigScreen extends Screen {
    private static final int PANEL_W = 256, PANEL_H = 226;
    private static final int PREVIEW_W = 124, PREVIEW_H = 76;

    private final Screen parent;
    private final StorageTagsConfig config = StorageTagsConfig.get();
    private ItemStack previewIcon;

    private int leftPos, topPos, previewX, previewY;
    private WorkshopIntSlider scaleSlider;

    private float previewYaw = -26.0F;
    private float previewPitch = 20.0F;
    private float previewZoom = 1.0F;
    private boolean draggingPreview;

    public StorageTagsConfigScreen(Screen parent) {
        super(Text.translatable("storagetags.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        leftPos = (width - PANEL_W) / 2;
        topPos = Math.max(2, (height - PANEL_H) / 2);
        previewX = leftPos + (PANEL_W - PREVIEW_W) / 2;
        previewY = topPos + 22;

        int innerX = leftPos + 16, innerW = PANEL_W - 32;
        int y = previewY + PREVIEW_H + 6;

        addDrawableChild(new WorkshopButton(innerX, y, innerW, 16, enabledLabel(), Tone.WOOD, b -> {
            config.setEnabled(!config.isEnabled());
            b.setMessage(enabledLabel());
        }));
        y += 19;
        addDrawableChild(new WorkshopButton(innerX, y, innerW, 16, lidLabel(), Tone.WOOD, b -> {
            config.setRotateWithLid(!config.isRotateWithLid());
            b.setMessage(lidLabel());
        }));
        y += 19;
        addDrawableChild(new WorkshopButton(innerX, y, innerW, 16, brightLabel(), Tone.WOOD, b -> {
            config.setFullbright(!config.isFullbright());
            b.setMessage(brightLabel());
        }));
        y += 19;

        addDrawableChild(new WorkshopButton(innerX, y, 20, 16, Text.literal("-"), Tone.WOOD, b ->
                scaleSlider.setIntValue(config.getScalePercent() - 1)));
        scaleSlider = addDrawableChild(new WorkshopIntSlider(innerX + 23, y, innerW - 46, 16,
                25, 200, config.getScalePercent(), "storagetags.config.scale", config::setScalePercent));
        addDrawableChild(new WorkshopButton(innerX + innerW - 20, y, 20, 16, Text.literal("+"), Tone.WOOD, b ->
                scaleSlider.setIntValue(config.getScalePercent() + 1)));
        y += 19;

        addDrawableChild(new WorkshopIntSlider(innerX, y, innerW, 16,
                8, 512, config.getRenderDistance(), "storagetags.config.distance", config::setRenderDistance));
        y += 21;

        addDrawableChild(new WorkshopButton(innerX, y, innerW, 18, ScreenTexts.DONE, Tone.EMERALD, b -> close()));
    }


    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        // Rendered manually before the workshop panel to prevent vanilla blur from covering it.
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float deltaTicks) {
        renderInGameBackground(g);
        WorkshopGui.drawWorkshopPanel(g, leftPos, topPos, PANEL_W, PANEL_H);
        g.drawText(textRenderer, title, leftPos + (PANEL_W - textRenderer.getWidth(title)) / 2, topPos + 9, WorkshopGui.INK, false);

        WorkshopGui.drawRecessedSlot(g, previewX, previewY, PREVIEW_W, PREVIEW_H);
        g.fill(previewX + 1, previewY + 1, previewX + PREVIEW_W - 1, previewY + PREVIEW_H - 1, 0xFF47392C);
        g.fill(previewX + 1, previewY + 1, previewX + PREVIEW_W - 1, previewY + 2, 0xFF3A2E23);
        g.fill(previewX + 1, previewY + 1, previewX + 2, previewY + PREVIEW_H - 1, 0xFF3A2E23);

        if (previewIcon == null && client != null && client.world != null) {
            previewIcon = new ItemStack(Items.DIAMOND);
        }
        ItemStack iconToShow = previewIcon != null ? previewIcon : ItemStack.EMPTY;
        g.state.addSpecialElement(new ChestTagPreviewState(
                previewX + 2, previewY + 2, previewX + PREVIEW_W - 2, previewY + PREVIEW_H - 2,
                previewYaw, previewPitch, previewZoom, config.getLastColorRgb(),
                iconToShow, config.getScalePercent(), config.isFullbright(), g.scissorStack.peekLast()
        ));

        super.render(g, mouseX, mouseY, deltaTicks);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= previewX && mouseX < previewX + PREVIEW_W
                && mouseY >= previewY && mouseY < previewY + PREVIEW_H) {
            draggingPreview = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (draggingPreview) {
            previewYaw = (previewYaw + (float) deltaX * 1.1F) % 360.0F;
            previewPitch = Math.max(-55.0F, Math.min(60.0F, previewPitch + (float) deltaY * 0.9F));
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseX >= previewX && mouseX < previewX + PREVIEW_W && mouseY >= previewY && mouseY < previewY + PREVIEW_H) {
            previewZoom = Math.max(0.75F, Math.min(2.4F, previewZoom + (float) verticalAmount * 0.14F));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingPreview && button == 0) {
            draggingPreview = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void close() {
        config.save();
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private Text enabledLabel() { return Text.translatable("storagetags.config.enabled", onOff(config.isEnabled())); }
    private Text lidLabel() { return Text.translatable("storagetags.config.rotate_with_lid", onOff(config.isRotateWithLid())); }
    private Text brightLabel() { return Text.translatable("storagetags.config.fullbright", onOff(config.isFullbright())); }
    private static Text onOff(boolean value) { return value ? ScreenTexts.ON : ScreenTexts.OFF; }
}
