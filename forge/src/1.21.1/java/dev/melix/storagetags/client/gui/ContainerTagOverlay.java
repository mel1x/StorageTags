package dev.melix.storagetags.client.gui;

import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.mixin.AbstractContainerScreenAccessor;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

public final class ContainerTagOverlay {
    private static final float TAG_SCALE = 1.75F;
    private static final int TAG_W = Math.round(TagShapeRenderer.GRID_W * TAG_SCALE);
    private static final int TAG_H = Math.round(TagShapeRenderer.GRID_H * TAG_SCALE);
    private static final long OPEN_WINDOW_NANOS = 4_000_000_000L;

    private static ResourceLocation lastDimension;
    private static BlockPos lastStoragePos;
    private static long lastInteractNanos;

    private static Screen activeScreen;
    private static ResourceLocation activeDimension;
    private static BlockPos activePos;

    private ContainerTagOverlay() {
    }

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (!event.getLevel().isClientSide()) {
                return;
            }
            BlockPos hitPos = event.getPos();
            BlockState state = event.getLevel().getBlockState(hitPos);
            if (StorageTargetHelper.isStorageBlock(event.getLevel(), hitPos, state)) {
                lastDimension = event.getLevel().dimension().location();
                lastStoragePos = StorageTargetHelper.canonicalPos(event.getLevel(), hitPos);
                lastInteractNanos = System.nanoTime();
            }
        });

        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> clearAll());

        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            Screen screen = event.getScreen();
            if (!isEligibleContainer(screen)) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (screen == activeScreen && activeDimension != null && activePos != null) {
                return;
            }
            if (lastStoragePos != null && lastDimension != null
                    && (System.nanoTime() - lastInteractNanos) <= OPEN_WINDOW_NANOS
                    && mc.level != null
                    && mc.level.dimension().location().equals(lastDimension)) {
                activeScreen = screen;
                activeDimension = lastDimension;
                activePos = lastStoragePos;
                lastStoragePos = null;
                lastDimension = null;
            }
        });

        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.Render.Post event) -> {
            Screen screen = event.getScreen();
            if (screen == activeScreen && activeDimension != null && activePos != null) {
                renderTagOnContainer(Minecraft.getInstance(), screen, event.getGuiGraphics(), activeDimension, activePos);
            }
        });

        MinecraftForge.EVENT_BUS.addListener((ScreenEvent.MouseButtonPressed.Pre event) -> {
            Screen screen = event.getScreen();
            if (screen == activeScreen && activeDimension != null && activePos != null && event.getButton() == 0) {
                Minecraft mc = Minecraft.getInstance();
                int[] b = tagBounds(screen);
                if (mc.player != null && isInside(b, event.getMouseX(), event.getMouseY())) {
                    StorageTagStore store = StorageTagStore.get();
                    store.ensureLoaded(mc);
                    StorageTag existing = store.getTag(activeDimension, activePos);
                    mc.setScreen(new TagEditorScreen(activeDimension, activePos, existing, mc.player.getMainHandItem(), screen));
                    event.setCanceled(true);
                }
            }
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

    private static void renderTagOnContainer(Minecraft mc, Screen screen, GuiGraphics g,
                                             ResourceLocation dim, BlockPos pos) {
        if (mc.level == null) {
            return;
        }
        int[] b = tagBounds(screen);
        int ox = b[0];
        int oy = b[1];

        double mx = mc.mouseHandler.xpos() * (double) mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double my = mc.mouseHandler.ypos() * (double) mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        boolean hovered = isInside(b, mx, my);

        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(mc);
        StorageTag tag = store.getTag(dim, pos);

        g.pose().pushPose();
        g.pose().translate(ox, oy, 0.0F);
        g.pose().scale(TAG_SCALE, TAG_SCALE, 1.0F);

        if (tag != null) {
            int colorRgb = tag.colorRgb();
            int baseR = (colorRgb >> 16) & 0xFF;
            int baseG = (colorRgb >> 8) & 0xFF;
            int baseB = colorRgb & 0xFF;
            for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
                for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                    if (!TagShapeRenderer.isPixelInside(tx, ty)) continue;
                    float f = TagShapeRenderer.pixelShade(tx, ty) / 255.0F;
                    if (hovered) f = Math.min(1.0F, f * 1.15F);
                    int r = Math.min(255, Math.round(baseR * f));
                    int gr = Math.min(255, Math.round(baseG * f));
                    int bl = Math.min(255, Math.round(baseB * f));
                    g.fill(tx, ty, tx + 1, ty + 1, 0xFF000000 | (r << 16) | (gr << 8) | bl);
                }
            }
            g.pose().popPose();

            ItemStack stack = tag.itemStack();
            if (!stack.isEmpty()) {
                float scale = (TAG_W * 0.67F) / 16.0F;
                float cx = ox + (TagShapeRenderer.GRID_W * TAG_SCALE) * 0.5F;
                float cy = oy + 3.75F * TAG_SCALE;
                g.pose().pushPose();
                g.pose().translate(cx, cy, 200.0F);
                g.pose().scale(scale, scale, 1.0F);
                g.renderItem(stack, -8, -8);
                g.pose().popPose();
            }

            if (hovered) {
                g.renderTooltip(mc.font, Component.translatable("storagetags.container.edit"), (int) mx, (int) my);
            }
        } else {
            int borderCol = hovered ? 0xFFF0CF72 : 0xCC5A4A3A;
            int fillCol = hovered ? 0xFFE5D5B7 : 0xAA8B7B68;
            for (int ty = 0; ty < TagShapeRenderer.GRID_H; ty++) {
                for (int tx = 0; tx < TagShapeRenderer.GRID_W; tx++) {
                    if (!TagShapeRenderer.isPixelInside(tx, ty)) continue;
                    int col = TagShapeRenderer.isPixelBorder(tx, ty) ? borderCol : fillCol;
                    g.fill(tx, ty, tx + 1, ty + 1, col);
                }
            }
            int plusCol = hovered ? 0xFF3B2816 : 0xCCEDE2CC;
            g.fill(3, 2, 4, 5, plusCol);
            g.fill(2, 3, 5, 4, plusCol);
            g.pose().popPose();

            if (hovered) {
                g.renderTooltip(mc.font, Component.translatable("storagetags.container.add"), (int) mx, (int) my);
            }
        }
    }
}
