package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.mixin.AbstractContainerScreenAccessor;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class ContainerTagOverlay {
    private static final float TAG_SCALE = 1.75F;
    private static final int TAG_W = Math.round(TagShapeRenderer.GRID_W * TAG_SCALE);
    private static final int TAG_H = Math.round(TagShapeRenderer.GRID_H * TAG_SCALE);
    private static final long OPEN_WINDOW_NANOS = 4_000_000_000L;

    private static Identifier lastDimension;
    private static BlockPos lastStoragePos;
    private static long lastInteractNanos;

    private static Screen activeScreen;
    private static Identifier activeDimension;
    private static BlockPos activePos;

    private ContainerTagOverlay() {
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClient()) {
                return ActionResult.PASS;
            }
            BlockPos hitPos = hitResult.getBlockPos();
            BlockState state = world.getBlockState(hitPos);
            if (StorageTargetHelper.isStorageBlock(world, hitPos, state)) {
                lastDimension = world.getRegistryKey().getValue();
                lastStoragePos = StorageTargetHelper.canonicalPos(world, hitPos);
                lastInteractNanos = System.nanoTime();
            }
            return ActionResult.PASS;
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!isEligibleContainer(screen)) {
                return;
            }

            final Identifier dim;
            final BlockPos pos;
            if (screen == activeScreen && activeDimension != null && activePos != null) {
                dim = activeDimension;
                pos = activePos;
            } else if (lastStoragePos != null && lastDimension != null
                    && (System.nanoTime() - lastInteractNanos) <= OPEN_WINDOW_NANOS
                    && client.world != null
                    && client.world.getRegistryKey().getValue().equals(lastDimension)) {
                dim = lastDimension;
                pos = lastStoragePos;
                activeScreen = screen;
                activeDimension = dim;
                activePos = pos;
                lastStoragePos = null;
                lastDimension = null;
            } else {
                return;
            }

            ScreenEvents.afterRender(screen).register((s, graphics, mouseX, mouseY, tickDelta) ->
                    renderTagOnContainer(client, s, graphics, mouseX, mouseY, dim, pos));
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) ->
                    onContainerClick(client, s, click, dim, pos));
        });
    }

    private static boolean isEligibleContainer(Screen screen) {
        return screen instanceof HandledScreen<?>
                && !(screen instanceof InventoryScreen)
                && !(screen instanceof CreativeInventoryScreen);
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

    private static void renderTagOnContainer(MinecraftClient mc, Screen screen, DrawContext g,
                                             int mx, int my, Identifier dim, BlockPos pos) {
        if (mc.world == null) {
            return;
        }
        int[] b = tagBounds(screen);
        int ox = b[0];
        int oy = b[1];
        boolean hovered = isInside(b, mx, my);

        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(mc);
        StorageTag tag = store.getTag(dim, pos);

        g.getMatrices().pushMatrix();
        g.getMatrices().translate(ox, oy);
        g.getMatrices().scale(TAG_SCALE, TAG_SCALE);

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
            g.getMatrices().popMatrix();

            ItemStack stack = tag.itemStack();
            if (!stack.isEmpty()) {
                float scale = (TAG_W * 0.67F) / 16.0F;
                float cx = ox + (TagShapeRenderer.GRID_W * TAG_SCALE) * 0.5F;
                float cy = oy + 3.75F * TAG_SCALE;
                g.getMatrices().pushMatrix();
                g.getMatrices().translate(cx, cy);
                g.getMatrices().scale(scale, scale);
                g.drawItem(stack, -8, -8);
                g.getMatrices().popMatrix();
            }

            if (hovered) {
                g.drawTooltip(mc.textRenderer, Text.translatable("storagetags.container.edit"), mx, my);
            }
        } else {
            int borderCol = hovered ? 0xFFF0CF72 : 0xCC5A4A3A;
            int fillCol = hovered ? 0xFFE5D5B7 : 0xAA8B7B68;
            for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
                for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                    if (!TagShapeRenderer.isPixelInside(tx, ty)) {
                        continue;
                    }
                    g.fill(tx, ty, tx + 1, ty + 1, TagShapeRenderer.isPixelBorder(tx, ty) ? borderCol : fillCol);
                }
            }
            int plusCol = hovered ? 0xFF3B2816 : 0xCCEDE2CC;
            g.fill(3, 2, 4, 5, plusCol);
            g.fill(2, 3, 5, 4, plusCol);
            g.getMatrices().popMatrix();

            if (hovered) {
                g.drawTooltip(mc.textRenderer, Text.translatable("storagetags.container.add"), mx, my);
            }
        }
    }

    private static boolean onContainerClick(MinecraftClient mc, Screen screen, Click click,
                                            Identifier dim, BlockPos pos) {
        if (click.button() != 0 || mc.player == null) {
            return true;
        }
        int[] b = tagBounds(screen);
        if (!isInside(b, click.x(), click.y())) {
            return true;
        }
        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(mc);
        StorageTag existing = store.getTag(dim, pos);
        mc.setScreen(new TagEditorScreen(dim, pos, existing, mc.player.getMainHandStack(), screen));
        return false;
    }
}
