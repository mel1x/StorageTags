package dev.melix.storagetags.client.gui.preview;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.model.ChestBlockModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;

/**
 * Real 3D vanilla ChestBlockModel + StorageTag preview rendered directly into the GUI viewport
 * with studio directional lighting, drag rotation, and scroll zoom (1.21.5–1.21.6).
 */
public final class ChestTagPreviewRenderer {
    private static final Vector3f STUDIO_LIGHT_0 = new Vector3f(-0.40F, 0.50F, 0.77F).normalize();
    private static final Vector3f STUDIO_LIGHT_1 = new Vector3f(0.45F, 0.78F, -0.43F).normalize();

    private static final ItemRenderState ITEM_RENDER_STATE = new ItemRenderState();
    private static ChestBlockModel chestModel;

    private ChestTagPreviewRenderer() {
    }

    public static void renderInGui(DrawContext g, int x0, int y0, int x1, int y1,
                                   float yawDeg, float pitchDeg, float zoom,
                                   int colorRgb, ItemStack iconStack, int scalePercent) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (chestModel == null) {
            chestModel = new ChestBlockModel(client.getLoadedEntityModels().getModelPart(EntityModelLayers.CHEST));
        }

        g.draw();
        g.enableScissor(x0, y0, x1, y1);

        float cx = (x0 + x1) * 0.5F;
        float cy = (y0 + y1) * 0.5F;
        float boxSize = Math.min(x1 - x0, y1 - y0) * 0.58F * Math.max(0.5F, zoom);

        RenderSystem.setShaderLights(STUDIO_LIGHT_0, STUDIO_LIGHT_1);

        MatrixStack matrices = g.getMatrices();
        matrices.push();
        matrices.translate(cx, cy, 120.0F);
        matrices.scale(boxSize, -boxSize, boxSize);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(pitchDeg));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yawDeg));
        matrices.translate(0.0F, 1.0F / 16.0F, 0.0F);

        VertexConsumerProvider.Immediate consumers = client.getBufferBuilders().getEntityVertexConsumers();
        int fullLight = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        SpriteIdentifier sprite = TexturedRenderLayers.CHEST;
        matrices.push();
        matrices.translate(-0.5F, -0.5F, -0.5F);
        chestModel.render(
                matrices,
                sprite.getVertexConsumer(consumers, RenderLayer::getEntityCutout),
                fullLight,
                OverlayTexture.DEFAULT_UV
        );
        matrices.pop();

        float tagWidth = StorageTagWorldRenderer.BASE_TAG_WIDTH * (scalePercent / 100.0F);
        float tagHalfW = tagWidth * 0.5F;
        float tagHalfH = (tagWidth * TagShapeRenderer.GRID_H / (float) TagShapeRenderer.GRID_W) * 0.5F;
        float frontOffset = 7.0F / 16.0F;
        float rightEdge = 7.0F / 16.0F;
        float topEdge = 14.0F / 16.0F - 0.5F;
        float margin = 0.020F;

        matrices.push();
        matrices.translate(rightEdge - margin - tagHalfW, topEdge - margin - tagHalfH, frontOffset + 0.0015F);
        StorageTagWorldRenderer.submitTagAndItem(
                matrices,
                consumers,
                client.getItemModelManager(),
                ITEM_RENDER_STATE,
                client.world,
                iconStack,
                colorRgb,
                tagWidth,
                fullLight,
                fullLight,
                0
        );
        matrices.pop();

        matrices.pop();
        consumers.draw();
        DiffuseLighting.enableGuiDepthLighting();
        g.disableScissor();
    }
}
