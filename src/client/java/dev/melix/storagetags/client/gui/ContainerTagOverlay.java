package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.compat.OverlayEvents;
import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.mixin.AbstractContainerScreenAccessor;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws a tiny clickable 7x10 tag on the top-right corner of opened container GUIs.
 * Clicking it opens {@link TagEditorScreen} for that container and returns smoothly to it.
 */
public final class ContainerTagOverlay {
    private static final float TAG_SCALE = 1.75F; // 7x10 -> 12.25x17.5 px compact mini tag
    private static final int TAG_W = Math.round(TagShapeRenderer.GRID_W * TAG_SCALE);
    private static final int TAG_H = Math.round(TagShapeRenderer.GRID_H * TAG_SCALE);
    private static final long OPEN_WINDOW_NANOS = 4_000_000_000L; // 4s window for server latency

    private static Identifier lastDimension;
    private static BlockPos lastStoragePos;
    private static long lastInteractNanos;

    // Active binding for the currently opened container screen (survives returning from TagEditorScreen).
    private static Screen activeScreen;
    private static Identifier activeDimension;
    private static BlockPos activePos;

    private ContainerTagOverlay() {
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            if (!level.isClientSide()) {
                return InteractionResult.PASS;
            }
            BlockPos hitPos = hitResult.getBlockPos();
            BlockState state = level.getBlockState(hitPos);
            if (StorageTargetHelper.isStorageBlock(level, hitPos, state)) {
                lastDimension = level.dimension().identifier();
                lastStoragePos = StorageTargetHelper.canonicalPos(level, hitPos);
                lastInteractNanos = System.nanoTime();
            }
            return InteractionResult.PASS;
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!isEligibleContainer(screen)) {
                return;
            }

            // Re-attaching after closing TagEditorScreen keeps the exact same bound chest.
            final Identifier dim;
            final BlockPos pos;
            if (screen == activeScreen && activeDimension != null && activePos != null) {
                dim = activeDimension;
                pos = activePos;
            } else if (lastStoragePos != null && lastDimension != null
                    && (System.nanoTime() - lastInteractNanos) <= OPEN_WINDOW_NANOS
                    && client.level != null
                    && client.level.dimension().identifier().equals(lastDimension)) {
                dim = lastDimension;
                pos = lastStoragePos;
                activeScreen = screen;
                activeDimension = dim;
                activePos = pos;
                // Consume the pending click so unrelated screens won't inherit it.
                lastStoragePos = null;
                lastDimension = null;
            } else {
                return;
            }

            OverlayEvents.afterExtract(screen, (s, graphics) ->
                    renderTagOnContainer(client, s, graphics, dim, pos));
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) ->
                    onContainerClick(client, s, event, dim, pos));
        });
    }

    private static boolean isEligibleContainer(Screen screen) {
        return screen instanceof AbstractContainerScreen<?>
                && !(screen instanceof InventoryScreen)
                && !(screen instanceof CreativeModeInventoryScreen);
    }

    private static void clearAll() {
        lastDimension = null;
        lastStoragePos = null;
        activeScreen = null;
        activeDimension = null;
        activePos = null;
    }

    private static int[] tagBounds(Screen screen) {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
        int x = acc.storagetags$leftPos() + acc.storagetags$imageWidth() - TAG_W - 8;
        int y = acc.storagetags$topPos() - 3;
        return new int[]{x, y, TAG_W, TAG_H};
    }

    private static boolean isInside(int[] b, double mx, double my) {
        return mx >= b[0] - 1 && mx <= b[0] + b[2] + 1 && my >= b[1] - 1 && my <= b[1] + b[3] + 1;
    }

    private static void renderTagOnContainer(Minecraft mc, Screen screen, GuiGraphicsExtractor g,
                                             Identifier dim, BlockPos pos) {
        if (mc.level == null) {
            return;
        }
        int[] b = tagBounds(screen);
        int ox = b[0];
        int oy = b[1];

        double mx = mc.mouseHandler.getScaledXPos(mc.getWindow());
        double my = mc.mouseHandler.getScaledYPos(mc.getWindow());
        boolean hovered = isInside(b, mx, my);

        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(mc);
        StorageTag tag = store.getTag(dim, pos);

        // Render tag in crisp logical 7x10 coordinates scaled uniformly by TAG_SCALE (no drop shadow)
        g.pose().pushMatrix();
        g.pose().translate(ox, oy);
        g.pose().scale(TAG_SCALE, TAG_SCALE);

        if (tag != null) {
            int colorRgb = tag.colorRgb();
            int baseR = (colorRgb >> 16) & 0xFF;
            int baseG = (colorRgb >> 8) & 0xFF;
            int baseB = colorRgb & 0xFF;
            for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
                for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                    if (!TagShapeRenderer.isPixelInside(tx, ty)) {
                        continue;
                    }
                    float f = TagShapeRenderer.pixelShade(tx, ty) / 255.0F;
                    if (hovered) {
                        f = Math.min(1.0F, f * 1.15F);
                    }
                    int r = Math.min(255, Math.round(baseR * f));
                    int gr = Math.min(255, Math.round(baseG * f));
                    int bl = Math.min(255, Math.round(baseB * f));
                    g.fill(tx, ty, tx + 1, ty + 1, 0xFF000000 | (r << 16) | (gr << 8) | bl);
                }
            }
            g.pose().popMatrix();

            ItemStack stack = tag.itemStack();
            if (!stack.isEmpty()) {
                float scale = (TAG_W * 0.67F) / 16.0F;
                float cx = ox + (TagShapeRenderer.GRID_W * TAG_SCALE) * 0.5F;
                float cy = oy + 3.75F * TAG_SCALE;
                g.pose().pushMatrix();
                g.pose().translate(cx, cy);
                g.pose().scale(scale, scale);
                g.item(stack, -8, -8);
                g.pose().popMatrix();
            }

            if (hovered) {
                g.setTooltipForNextFrame(mc.font, Component.translatable("storagetags.container.edit"), (int) mx, (int) my);
            }
        } else {
            // Subtle muted placeholder tag so users immediately see they can click to add a tag.
            int borderCol = hovered ? 0xFFF0CF72 : 0xCC5A4A3A;
            int fillCol = hovered ? 0xFFE5D5B7 : 0xAA8B7B68;
            for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
                for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                    if (!TagShapeRenderer.isPixelInside(tx, ty)) {
                        continue;
                    }
                    int col = TagShapeRenderer.isPixelBorder(tx, ty) ? borderCol : fillCol;
                    g.fill(tx, ty, tx + 1, ty + 1, col);
                }
            }
            // Tiny crisp '+' sign in center of upper tag body
            int plusCol = hovered ? 0xFF3B2816 : 0xCCEDE2CC;
            g.fill(3, 2, 4, 5, plusCol);
            g.fill(2, 3, 5, 4, plusCol);
            g.pose().popMatrix();

            if (hovered) {
                g.setTooltipForNextFrame(mc.font, Component.translatable("storagetags.container.add"), (int) mx, (int) my);
            }
        }
    }

    private static boolean onContainerClick(Minecraft mc, Screen screen, MouseButtonEvent event,
                                            Identifier dim, BlockPos pos) {
        if (event.button() != 0 || mc.player == null) {
            return true;
        }
        int[] b = tagBounds(screen);
        if (!isInside(b, event.x(), event.y())) {
            return true;
        }
        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(mc);
        StorageTag existing = store.getTag(dim, pos);
        mc.setScreenAndShow(new TagEditorScreen(dim, pos, existing, mc.player.getMainHandItem(), screen));
        return false;
    }
}
