package dev.melix.storagetags.client.gui.preview;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.ChestModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.Material;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

public final class ChestTagPreviewRenderer {
    private static ChestModel cachedChestModel;

    private ChestTagPreviewRenderer() {
    }

    public static void render(GuiGraphics graphics, int x, int y, int width, int height,
                              float yawDeg, float pitchDeg, float zoom,
                              int colorRgb, ItemStack iconStack, int scalePercent) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        if (cachedChestModel == null) {
            cachedChestModel = new ChestModel(minecraft.getEntityModels().bakeLayer(ModelLayers.CHEST));
        }

        graphics.enableScissor(x, y, x + width, y + height);
        PoseStack poseStack = graphics.pose();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();

        poseStack.pushPose();
        float cx = x + width * 0.5F;
        float cy = y + height * 0.5F;
        float size = Math.min(width, height) * 0.68F * zoom;

        poseStack.translate(cx, cy, 120.0F);
        poseStack.scale(size, -size, size);
        poseStack.mulPose(Axis.XP.rotationDegrees(pitchDeg));
        poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));
        poseStack.translate(-0.5F, -0.5F, -0.5F);

        Lighting.setupForEntityInInventory();
        Material chestMaterial = Sheets.CHEST_LOCATION;
        cachedChestModel.renderToBuffer(
                poseStack,
                chestMaterial.buffer(buffers, RenderType::entitySolid),
                15728880,
                OverlayTexture.NO_OVERLAY
        );
        buffers.endBatch();

        float tagWidth = StorageTagWorldRenderer.BASE_TAG_WIDTH * (scalePercent / 100.0F);
        float margin = 0.020F;
        float localX = 0.4375F - margin - tagWidth * 0.5F;
        float localY = 0.375F - margin - tagWidth * 0.5F;
        float localZ = 0.4375F + 0.0005F;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(180.0F)));
        poseStack.translate(localX, localY, localZ);
        StorageTagWorldRenderer.renderTagAndItem(
                poseStack, buffers,
                minecraft.level, iconStack, colorRgb,
                tagWidth, 15728880, 15728880, 0
        );
        poseStack.popPose();

        buffers.endBatch();
        Lighting.setupFor3DItems();
        poseStack.popPose();
        graphics.disableScissor();
    }
}
