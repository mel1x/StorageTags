package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.compat.VersionedScreen;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.gui.WorkshopGui.Tone;
import dev.melix.storagetags.client.gui.WorkshopGui.WorkshopButton;
import dev.melix.storagetags.client.gui.WorkshopGui.WorkshopIntSlider;
import dev.melix.storagetags.client.gui.preview.ChestTagPreviewState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Wooden workshop settings screen with a real draggable 3D chest + tag PictureInPicture preview
 * and exact 1% precision tag size slider + fine +/- buttons.
 */
public final class StorageTagsConfigScreen extends VersionedScreen {
    private static final int PANEL_W = 256;
    private static final int PANEL_H = 226;
    private static final int PREVIEW_W = 124;
    private static final int PREVIEW_H = 76;

    private static Field GUI_RENDER_STATE_FIELD;
    private static Field SCISSOR_STACK_FIELD;
    private static Method SCISSOR_PEEK_METHOD;

    static {
        try {
            GUI_RENDER_STATE_FIELD = GuiGraphics.class.getDeclaredField("guiRenderState");
            GUI_RENDER_STATE_FIELD.setAccessible(true);
            SCISSOR_STACK_FIELD = GuiGraphics.class.getDeclaredField("scissorStack");
            SCISSOR_STACK_FIELD.setAccessible(true);
            SCISSOR_PEEK_METHOD = SCISSOR_STACK_FIELD.getType().getDeclaredMethod("peek");
            SCISSOR_PEEK_METHOD.setAccessible(true);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private final Screen parent;
    private final StorageTagsConfig config = StorageTagsConfig.get();
    private ItemStack previewIcon;

    private int leftPos;
    private int topPos;
    private int previewX;
    private int previewY;
    private WorkshopIntSlider scaleSlider;

    private float previewYaw = -26.0F;
    private float previewPitch = 20.0F;
    private float previewZoom = 1.0F;
    private boolean draggingPreview;

    public StorageTagsConfigScreen(Screen parent) {
        super(Component.translatable("storagetags.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        leftPos = (width - PANEL_W) / 2;
        topPos = Math.max(2, (height - PANEL_H) / 2);

        previewX = leftPos + (PANEL_W - PREVIEW_W) / 2;
        previewY = topPos + 22;

        int innerX = leftPos + 16;
        int innerW = PANEL_W - 32;
        int y = previewY + PREVIEW_H + 6;

        // Full-width toggle buttons so Russian and English labels never clip
        addRenderableWidget(new WorkshopButton(innerX, y, innerW, 16, enabledLabel(), Tone.WOOD, b -> {
            config.setEnabled(!config.isEnabled());
            b.setMessage(enabledLabel());
        }));
        y += 19;
        addRenderableWidget(new WorkshopButton(innerX, y, innerW, 16, lidLabel(), Tone.WOOD, b -> {
            config.setRotateWithLid(!config.isRotateWithLid());
            b.setMessage(lidLabel());
        }));
        y += 19;

        addRenderableWidget(new WorkshopButton(innerX, y, innerW, 16, brightLabel(), Tone.WOOD, b -> {
            config.setFullbright(!config.isFullbright());
            b.setMessage(brightLabel());
        }));
        y += 19;

        // Exact 1% precision tag size slider with -1% and +1% fine-tune buttons
        addRenderableWidget(new WorkshopButton(innerX, y, 20, 16, Component.literal("-"), Tone.WOOD, b ->
                scaleSlider.setIntValue(config.getScalePercent() - 1)));
        scaleSlider = addRenderableWidget(new WorkshopIntSlider(
                innerX + 23, y, innerW - 46, 16,
                25, 200, config.getScalePercent(),
                "storagetags.config.scale",
                config::setScalePercent
        ));
        addRenderableWidget(new WorkshopButton(innerX + innerW - 20, y, 20, 16, Component.literal("+"), Tone.WOOD, b ->
                scaleSlider.setIntValue(config.getScalePercent() + 1)));
        y += 19;

        // Render distance slider (8..512 blocks, 1-block precision)
        addRenderableWidget(new WorkshopIntSlider(
                innerX, y, innerW, 16,
                8, 512, config.getRenderDistance(),
                "storagetags.config.distance",
                config::setRenderDistance
        ));
        y += 21;

        // Emerald Done button
        addRenderableWidget(new WorkshopButton(innerX, y, innerW, 18, CommonComponents.GUI_DONE, Tone.EMERALD, b -> onClose()));
    }

    @Override
    protected void render(GuiGraphics graphics) {
        renderBackground(graphics, 0, 0, 0.0F);
        WorkshopGui.drawWorkshopPanel(graphics, leftPos, topPos, PANEL_W, PANEL_H);

        graphics.drawString(font, title, leftPos + (PANEL_W - font.width(title)) / 2, topPos + 9, WorkshopGui.INK, false);

        // Recessed viewport backdrop for the real 3D chest + tag preview
        WorkshopGui.drawRecessedSlot(graphics, previewX, previewY, PREVIEW_W, PREVIEW_H);
        graphics.fill(previewX + 1, previewY + 1, previewX + PREVIEW_W - 1, previewY + PREVIEW_H - 1, 0xFF47392C);
        graphics.fill(previewX + 1, previewY + 1, previewX + PREVIEW_W - 1, previewY + 2, 0xFF3A2E23);
        graphics.fill(previewX + 1, previewY + 1, previewX + 2, previewY + PREVIEW_H - 1, 0xFF3A2E23);

        // Submit the REAL 3D ChestModel + real StorageTag + 0.2px item icon preview
        if (previewIcon == null && minecraft != null && minecraft.level != null) {
            previewIcon = new ItemStack(Items.DIAMOND);
        }
        ItemStack iconToShow = previewIcon != null ? previewIcon : ItemStack.EMPTY;
        if (GUI_RENDER_STATE_FIELD != null) {
            try {
                GuiRenderState renderState = (GuiRenderState) GUI_RENDER_STATE_FIELD.get(graphics);
                ScreenRectangle scissor = null;
                if (SCISSOR_STACK_FIELD != null && SCISSOR_PEEK_METHOD != null) {
                    Object stack = SCISSOR_STACK_FIELD.get(graphics);
                    if (stack != null) {
                        scissor = (ScreenRectangle) SCISSOR_PEEK_METHOD.invoke(stack);
                    }
                }
                renderState.submitPicturesInPictureState(new ChestTagPreviewState(
                        previewX + 2,
                        previewY + 2,
                        previewX + PREVIEW_W - 2,
                        previewY + PREVIEW_H - 2,
                        previewYaw,
                        previewPitch,
                        previewZoom,
                        config.getLastColorRgb(),
                        iconToShow,
                        config.getScalePercent(),
                        config.isFullbright(),
                        scissor
                ));
            } catch (ReflectiveOperationException ignored) {
            }
        }

        renderSuperWidgets(graphics);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0
                && event.x() >= previewX && event.x() < previewX + PREVIEW_W
                && event.y() >= previewY && event.y() < previewY + PREVIEW_H) {
            draggingPreview = true;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingPreview) {
            previewYaw = (previewYaw + (float) deltaX * 1.1F) % 360.0F;
            previewPitch = Math.max(-55.0F, Math.min(60.0F, previewPitch + (float) deltaY * 0.9F));
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= previewX && mouseX < previewX + PREVIEW_W
                && mouseY >= previewY && mouseY < previewY + PREVIEW_H) {
            previewZoom = Math.max(0.75F, Math.min(2.4F, previewZoom + (float) scrollY * 0.14F));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingPreview && event.button() == 0) {
            draggingPreview = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        config.save();
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Component enabledLabel() {
        return Component.translatable("storagetags.config.enabled", onOff(config.isEnabled()));
    }

    private Component lidLabel() {
        return Component.translatable("storagetags.config.rotate_with_lid", onOff(config.isRotateWithLid()));
    }

    private Component brightLabel() {
        return Component.translatable("storagetags.config.fullbright", onOff(config.isFullbright()));
    }

    private static Component onOff(boolean value) {
        return value ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
    }
}
