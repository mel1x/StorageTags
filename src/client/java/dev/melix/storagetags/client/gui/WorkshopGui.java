package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.platform.InputConstants;

/**
 * Handcrafted warm workshop / chest-labeling Minecraft pixel-art GUI primitives:
 * beveled oak/spruce wood frame with brass corner rivets, warm parchment inner surface,
 * recessed wood-taupe slots, mini chest-corner preview, and beveled tactile buttons/sliders.
 */
final class WorkshopGui {
    // Frame (warm spruce wood)
    static final int BLACK = 0xFF1A1109;
    static final int WOOD_DARK = 0xFF4B321C;
    static final int WOOD_MID = 0xFF6E4B2B;
    static final int WOOD_LIGHT = 0xFF8F653D;
    static final int WOOD_PLANK_LINE = 0xFF5A3D22;

    // Brass corner rivets
    static final int BRASS_DARK = 0xFF8A6520;
    static final int BRASS_MID = 0xFFC99D3E;
    static final int BRASS_LIGHT = 0xFFF0CF72;

    // Inner surface (warm parchment)
    static final int PARCHMENT_BORDER_DARK = 0xFFB09B7A;
    static final int PARCHMENT_BORDER_LIGHT = 0xFFF2E6CE;
    static final int PARCHMENT_BG = 0xFFE5D5B7;
    static final int PARCHMENT_SHADE = 0xFFD9C6A3;

    // Recessed slot wells (warm dark taupe so bright/dark items both pop)
    static final int SLOT_SHADOW = 0xFF3E2D1E;
    static final int SLOT_BG = 0xFF7D6750;
    static final int SLOT_BG_DARK = 0xFF6A5642;
    static final int SLOT_HIGHLIGHT = 0xFFF3E7CF;

    // Ink text on parchment
    static final int INK = 0xFF3B2816;
    static final int INK_MUTED = 0xFF6B533B;

    private WorkshopGui() {
    }

    static void drawWorkshopPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        // Outer dark wood/ink outline with 1px notched corners
        g.fill(x + 1, y, x + w - 1, y + 1, BLACK);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, BLACK);
        g.fill(x, y + 1, x + 1, y + h - 1, BLACK);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, BLACK);

        // Beveled wooden frame (6px thick)
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, WOOD_MID);
        // Subtle horizontal grain lines in frame
        for (int gy = y + 3; gy < y + h - 2; gy += 6) {
            g.fill(x + 2, gy, x + w - 2, gy + 1, WOOD_PLANK_LINE);
        }
        // Top & left light bevel
        g.fill(x + 1, y + 1, x + w - 2, y + 2, WOOD_LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 2, WOOD_LIGHT);
        // Bottom & right dark bevel
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, WOOD_DARK);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, WOOD_DARK);

        // Recessed inner parchment sheet
        int px = x + 6;
        int py = y + 6;
        int pw = w - 12;
        int ph = h - 12;
        g.fill(px, py, px + pw, py + ph, PARCHMENT_BG);
        // Subtle woven parchment border shading
        g.fill(px, py, px + pw, py + 1, PARCHMENT_BORDER_DARK);
        g.fill(px, py, px + 1, py + ph, PARCHMENT_BORDER_DARK);
        g.fill(px, py + ph - 1, px + pw, py + ph, PARCHMENT_BORDER_LIGHT);
        g.fill(px + pw - 1, py, px + pw, py + ph, PARCHMENT_BORDER_LIGHT);
        // Soft bottom parchment tone
        g.fill(px + 1, py + ph - 3, px + pw - 1, py + ph - 1, PARCHMENT_SHADE);

        // Subtle brass rivets in the 4 wooden corners
        drawRivet(g, x + 2, y + 2);
        drawRivet(g, x + w - 5, y + 2);
        drawRivet(g, x + 2, y + h - 5);
        drawRivet(g, x + w - 5, y + h - 5);
    }

    static void drawRivet(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, BRASS_DARK);
        g.fill(x, y, x + 2, y + 2, BRASS_MID);
        g.fill(x, y, x + 1, y + 1, BRASS_LIGHT);
    }

    static void drawRecessedSlot(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, SLOT_BG);
        g.fill(x, y, x + w - 1, y + 1, SLOT_SHADOW);
        g.fill(x, y, x + 1, y + h - 1, SLOT_SHADOW);
        g.fill(x + 1, y + h - 1, x + w, y + h, SLOT_HIGHLIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h, SLOT_HIGHLIGHT);
        g.fill(x + w - 1, y, x + w, y + 1, SLOT_BG_DARK);
        g.fill(x, y + h - 1, x + 1, y + h, SLOT_BG_DARK);
    }

    static void drawDyeSwatch(GuiGraphicsExtractor g, int x, int y, int size, int rgb, boolean selected) {
        // Dark crisp frame around dye square
        g.fill(x, y, x + size, y + size, BLACK);
        int inner = 0xFF000000 | rgb;
        int top = 0xFF000000 | StorageTag.mixColor(rgb, 0xFFFFFF, 0.22F);
        int bot = 0xFF000000 | StorageTag.shadeColor(rgb, 0.72F);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, inner);
        // Subtle wax/dye highlight and shadow pixels
        g.fill(x + 1, y + 1, x + size - 2, y + 2, top);
        g.fill(x + 1, y + 1, x + 2, y + size - 2, top);
        g.fill(x + 2, y + size - 2, x + size - 1, y + size - 1, bot);
        g.fill(x + size - 2, y + 2, x + size - 1, y + size - 1, bot);
        if (selected) {
            drawOutline(g, x - 1, y - 1, size + 2, size + 2, BRASS_LIGHT);
            drawOutline(g, x, y, size, size, 0xFFFFFFFF);
        }
    }

    static void drawChestPreviewWell(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                     int colorRgb, ItemStack iconStack, int scalePercent) {
        // Clean recessed warm workshop preview well (no chest backdrop)
        drawRecessedSlot(g, x, y, w, h);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF5A4837);
        // Subtle inner vignette border for depth
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF4A3B2D);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, 0xFF4A3B2D);

        // Draw our exact 7x10 pixel-art tag centered in the well
        float scaleFactor = Math.max(0.25F, Math.min(2.0F, scalePercent / 100.0F));
        int px = Math.max(1, Math.min(4, Math.round(3.0F * scaleFactor)));
        int drawW = TagShapeRenderer.GRID_W * px;
        int drawH = TagShapeRenderer.GRID_H * px;
        int originX = x + (w - drawW) / 2;
        int originY = y + (h - drawH) / 2;

        // Crisp drop shadow onto preview well
        for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
            for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                if (TagShapeRenderer.isPixelInside(tx, ty)) {
                    g.fill(
                            originX + tx * px + 2,
                            originY + ty * px + 2,
                            originX + (tx + 1) * px + 2,
                            originY + (ty + 1) * px + 2,
                            0x55000000
                    );
                }
            }
        }

        int baseR = (colorRgb >> 16) & 0xFF;
        int baseG = (colorRgb >> 8) & 0xFF;
        int baseB = colorRgb & 0xFF;
        for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
            for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                if (!TagShapeRenderer.isPixelInside(tx, ty)) {
                    continue;
                }
                float f = TagShapeRenderer.pixelShade(tx, ty) / 255.0F;
                int r = Math.min(255, Math.round(baseR * f));
                int gr = Math.min(255, Math.round(baseG * f));
                int b = Math.min(255, Math.round(baseB * f));
                g.fill(
                        originX + tx * px,
                        originY + ty * px,
                        originX + (tx + 1) * px,
                        originY + (ty + 1) * px,
                        0xFF000000 | (r << 16) | (gr << 8) | b
                );
            }
        }

        if (!iconStack.isEmpty()) {
            float iconScale = (drawW * 0.67F) / 16.0F;
            float iconCenterX = originX + drawW * 0.5F;
            float iconCenterY = originY + 3.75F * px;
            g.pose().pushMatrix();
            g.pose().translate(iconCenterX, iconCenterY);
            g.pose().scale(iconScale, iconScale);
            g.item(iconStack, -8, -8);
            g.pose().popMatrix();
        }
    }

    static void drawSearchIcon(GuiGraphicsExtractor g, int x, int y) {
        // Crisp 1:1 square pixel-art magnifying glass (6x6 outer ring, 4x4 glass lens, diagonal handle)
        int ring = INK_MUTED;
        g.fill(x + 1, y, x + 5, y + 1, ring);
        g.fill(x + 1, y + 5, x + 5, y + 6, ring);
        g.fill(x, y + 1, x + 1, y + 5, ring);
        g.fill(x + 5, y + 1, x + 6, y + 5, ring);
        g.fill(x + 1, y + 1, x + 5, y + 5, 0xFFEDE2CC);
        // Subtle top-left glass glint
        g.fill(x + 1, y + 1, x + 3, y + 2, 0xFFFFFFFF);
        g.fill(x + 1, y + 2, x + 2, y + 3, 0xFFFFFFFF);
        // Crisp diagonal handle
        g.fill(x + 5, y + 5, x + 7, y + 7, INK);
        g.fill(x + 6, y + 6, x + 8, y + 8, INK);
    }

    private static final String[] GEAR_PATTERN = {
            "....###....",
            ".##.###.##.",
            ".#########.",
            "..#######..",
            "####...####",
            "####...####",
            "####...####",
            "..#######..",
            ".#########.",
            ".##.###.##.",
            "....###...."
    };

    static void drawGearIcon(GuiGraphicsExtractor g, int x, int y, float scale, int color, int shadowColor) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        // 1px dark drop shadow
        for (int row = 0; row < GEAR_PATTERN.length; row++) {
            String line = GEAR_PATTERN[row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) == '#') {
                    g.fill(col, row + 1, col + 1, row + 2, shadowColor);
                }
            }
        }
        // Main crisp pixel gear
        for (int row = 0; row < GEAR_PATTERN.length; row++) {
            String line = GEAR_PATTERN[row];
            for (int col = 0; col < line.length(); col++) {
                if (line.charAt(col) == '#') {
                    g.fill(col, row, col + 1, row + 1, color);
                }
            }
        }
        g.pose().popMatrix();
    }

    static void drawScrollbar(GuiGraphicsExtractor g, int x, int y, int w, int h, int thumbY, int thumbH, boolean active) {
        drawRecessedSlot(g, x, y, w, h);
        int tx = x + 1;
        int tw = w - 2;
        if (!active) {
            g.fill(tx, thumbY, tx + tw, thumbY + thumbH, 0xFF6B5946);
            return;
        }
        // Brass/wood beveled thumb
        g.fill(tx, thumbY, tx + tw, thumbY + thumbH, BRASS_MID);
        g.fill(tx, thumbY, tx + tw - 1, thumbY + 1, BRASS_LIGHT);
        g.fill(tx, thumbY, tx + 1, thumbY + thumbH - 1, BRASS_LIGHT);
        g.fill(tx + 1, thumbY + thumbH - 1, tx + tw, thumbY + thumbH, BRASS_DARK);
        g.fill(tx + tw - 1, thumbY + 1, tx + tw, thumbY + thumbH, BRASS_DARK);
        for (int gy = thumbY + 4; gy <= thumbY + thumbH - 5; gy += 3) {
            g.fill(tx + 2, gy, tx + tw - 2, gy + 1, BRASS_DARK);
            g.fill(tx + 2, gy + 1, tx + tw - 2, gy + 2, BRASS_LIGHT);
        }
    }

    static void drawOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    enum Tone {
        WOOD,
        EMERALD,
        TERRACOTTA
    }

    static final class WorkshopButton extends AbstractWidget {
        private final OnPress onPress;
        private final Tone tone;
        private final IconDrawer iconDrawer;

        WorkshopButton(int x, int y, int width, int height, Component message, Tone tone, OnPress onPress) {
            this(x, y, width, height, message, tone, null, onPress);
        }

        WorkshopButton(int x, int y, int width, int height, Component message, Tone tone,
                       IconDrawer iconDrawer, OnPress onPress) {
            super(x, y, width, height, message);
            this.tone = tone;
            this.iconDrawer = iconDrawer;
            this.onPress = onPress;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (active) {
                playDownSound(Minecraft.getInstance().getSoundManager());
                onPress.onPress(this);
            }
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
            boolean hover = active && (isHovered() || isFocused());
            int fill;
            int top;
            int bot;
            int text;

            if (!active) {
                fill = 0xFFC8B89C;
                top = 0xFFD9CAAF;
                bot = 0xFFA9977B;
                text = 0xFF8C7A62;
            } else {
                switch (tone) {
                    case EMERALD -> {
                        fill = hover ? 0xFF569E45 : 0xFF478939;
                        top = hover ? 0xFF88D174 : 0xFF72BA61;
                        bot = 0xFF28551F;
                        text = 0xFFFFFFFF;
                    }
                    case TERRACOTTA -> {
                        fill = hover ? 0xFFB85442 : 0xFF9E4434;
                        top = hover ? 0xFFE07D6A : 0xFFC96857;
                        bot = 0xFF63261B;
                        text = 0xFFFFFFFF;
                    }
                    default -> {
                        fill = hover ? 0xFF9B7249 : 0xFF825D3A;
                        top = hover ? 0xFFC4986B : 0xFFAC8155;
                        bot = 0xFF4D341E;
                        text = 0xFFFFF8EC;
                    }
                }
            }

            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            g.fill(x, y, x + w, y + h, active ? BLACK : 0xFF8F7D63);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            g.fill(x + 1, y + 1, x + w - 2, y + 2, top);
            g.fill(x + 1, y + 1, x + 2, y + h - 2, top);
            g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, bot);
            g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, bot);

            if (iconDrawer != null) {
                iconDrawer.draw(g, x, y, w, h, text, active);
            } else {
                Font font = Minecraft.getInstance().font;
                int tx = x + (w - font.width(getMessage())) / 2;
                int ty = y + Math.max(1, (h - 8) / 2);
                g.text(font, getMessage(), tx, ty, text, active);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }

        @FunctionalInterface
        interface OnPress {
            void onPress(WorkshopButton button);
        }

        @FunctionalInterface
        interface IconDrawer {
            void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int color, boolean active);
        }
    }

    /**
     * Exact integer-stepped slider in the warm wood & brass workshop style.
     */
    static final class WorkshopIntSlider extends AbstractWidget {
        private final int min;
        private final int max;
        private final String labelKey;
        private final IntConsumer onChange;
        private int currentValue;
        private boolean dragging;

        WorkshopIntSlider(int x, int y, int width, int height,
                          int min, int max, int initialValue, String labelKey, IntConsumer onChange) {
            super(x, y, width, height, Component.empty());
            this.min = min;
            this.max = max;
            this.labelKey = labelKey;
            this.onChange = onChange;
            this.currentValue = clamp(initialValue);
            updateMessage();
        }

        int value() {
            return currentValue;
        }

        void setIntValue(int newValue) {
            int clamped = clamp(newValue);
            if (clamped != currentValue) {
                currentValue = clamped;
                updateMessage();
                onChange.accept(currentValue);
            }
        }

        private int clamp(int v) {
            return Math.max(min, Math.min(max, v));
        }

        private void updateMessage() {
            setMessage(Component.translatable(labelKey, currentValue));
        }

        private void updateFromMouse(double mouseX) {
            int usable = Math.max(1, getWidth() - 10);
            double ratio = Math.max(0.0D, Math.min(1.0D, (mouseX - (getX() + 5)) / usable));
            setIntValue((int) Math.round(min + ratio * (max - min)));
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            dragging = true;
            updateFromMouse(event.x());
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double deltaX, double deltaY) {
            if (dragging) {
                updateFromMouse(event.x());
            }
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            if (dragging) {
                dragging = false;
                playDownSound(Minecraft.getInstance().getSoundManager());
            }
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.key() == InputConstants.KEY_LEFT) {
                setIntValue(currentValue - 1);
                return true;
            }
            if (event.key() == InputConstants.KEY_RIGHT) {
                setIntValue(currentValue + 1);
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor g) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            drawRecessedSlot(g, x, y, w, h);

            // Subtle progress tint fill inside track
            float ratio = (currentValue - min) / (float) Math.max(1, max - min);
            int handleW = 8;
            int handleX = x + 1 + Math.round((w - 2 - handleW) * ratio);
            if (handleX > x + 1) {
                g.fill(x + 1, y + 1, handleX, y + h - 1, 0xFF9C7A4F);
            }

            // Brass handle
            boolean hi = isHovered() || isFocused() || dragging;
            g.fill(handleX, y + 1, handleX + handleW, y + h - 1, hi ? BRASS_LIGHT : BRASS_MID);
            g.fill(handleX, y + 1, handleX + handleW - 1, y + 2, 0xFFFFE79B);
            g.fill(handleX, y + 1, handleX + 1, y + h - 2, 0xFFFFE79B);
            g.fill(handleX + 1, y + h - 2, handleX + handleW, y + h - 1, BRASS_DARK);
            g.fill(handleX + handleW - 1, y + 2, handleX + handleW, y + h - 1, BRASS_DARK);

            Font font = Minecraft.getInstance().font;
            int tx = x + (w - font.width(getMessage())) / 2;
            int ty = y + Math.max(1, (h - 8) / 2);
            g.text(font, getMessage(), tx, ty, 0xFFFFF8EC, true);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }

        @FunctionalInterface
        interface IntConsumer {
            void accept(int value);
        }
    }
}
