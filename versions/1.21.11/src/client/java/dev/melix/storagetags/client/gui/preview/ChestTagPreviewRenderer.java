package dev.melix.storagetags.client.gui.preview;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.render.SpecialGuiElementRenderer;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.model.ChestBlockModel;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

public final class ChestTagPreviewRenderer extends SpecialGuiElementRenderer<ChestTagPreviewState> {
    private static final float PREVIEW_FOV = 34.0F;
    private static final float BASE_CAMERA_DISTANCE = 2.55F;
    private static final Vector3f STUDIO_LIGHT_0 = new Vector3f(-0.40F, 0.50F, 0.77F).normalize();
    private static final Vector3f STUDIO_LIGHT_1 = new Vector3f(0.45F, 0.78F, -0.43F).normalize();

    private final ItemRenderState itemRenderState = new ItemRenderState();
    private final RawProjectionMatrix projectionMatrix = new RawProjectionMatrix("storagetags_preview_persp");
    private GpuBuffer previewLightingBuffer;
    private ChestBlockModel chestModel;

    public ChestTagPreviewRenderer(VertexConsumerProvider.Immediate vertexConsumers) {
        super(vertexConsumers);
    }

    private void ensurePreviewLighting() {
        if (previewLightingBuffer == null) {
            previewLightingBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "StorageTags Preview Lighting",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    DiffuseLighting.UBO_SIZE
            );
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer data = Std140Builder.onStack(stack, DiffuseLighting.UBO_SIZE)
                        .putVec3(STUDIO_LIGHT_0)
                        .putVec3(STUDIO_LIGHT_1)
                        .get();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(previewLightingBuffer.slice(), data);
            }
        }
        RenderSystem.setShaderLights(previewLightingBuffer.slice());
    }

    @Override
    public Class<ChestTagPreviewState> getElementClass() {
        return ChestTagPreviewState.class;
    }

    @Override
    protected void render(ChestTagPreviewState state, MatrixStack matrices) {
        ensurePreviewLighting();

        MinecraftClient client = MinecraftClient.getInstance();
        if (chestModel == null) {
            chestModel = new ChestBlockModel(client.getLoadedEntityModels().getModelPart(EntityModelLayers.CHEST));
        }

        float w = Math.max(1.0F, state.x2() - state.x1());
        float h = Math.max(1.0F, state.y2() - state.y1());
        Matrix4f persp = new Matrix4f().perspective((float) Math.toRadians(PREVIEW_FOV), w / h, 0.1F, 20.0F);
        RenderSystem.setProjectionMatrix(projectionMatrix.set(persp), ProjectionType.PERSPECTIVE);

        matrices.peek().getPositionMatrix().identity();
        matrices.peek().getNormalMatrix().identity();

        matrices.push();
        matrices.translate(0.0F, 0.0F, -BASE_CAMERA_DISTANCE / Math.max(0.5F, state.zoom()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(state.pitchDeg()));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.yawDeg()));
        matrices.translate(0.0F, 1.0F / 16.0F, 0.0F);

        SpriteIdentifier sprite = TexturedRenderLayers.CHEST;
        int fullLight = LightmapTextureManager.MAX_LIGHT_COORDINATE;
        OrderedRenderCommandQueueImpl commandQueue = client.gameRenderer.getEntityRenderCommandQueue();
        matrices.push();
        matrices.translate(-0.5F, -0.5F, -0.5F);
        chestModel.setAngles(0.0F);
        commandQueue.submitModel(
                chestModel,
                0.0F,
                matrices,
                sprite.getRenderLayer(RenderLayers::entityCutout),
                fullLight,
                OverlayTexture.DEFAULT_UV,
                -1,
                client.getAtlasManager().getSprite(sprite),
                0,
                null
        );
        matrices.pop();

        float tagWidth = StorageTagWorldRenderer.BASE_TAG_WIDTH * (state.scalePercent() / 100.0F);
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
                commandQueue,
                client.getItemModelManager(),
                itemRenderState,
                client.world,
                state.iconStack(),
                state.colorRgb(),
                tagWidth,
                fullLight,
                fullLight,
                0
        );
        matrices.pop();

        matrices.pop();

        client.gameRenderer.getEntityRenderDispatcher().render();
        vertexConsumers.draw();
    }

    @Override
    protected float getYOffset(int height, int guiScale) {
        return height * 0.5F;
    }

    @Override
    protected String getName() {
        return "storagetags_chest_preview";
    }

    @Override
    public void close() {
        super.close();
        projectionMatrix.close();
        if (previewLightingBuffer != null) {
            previewLightingBuffer.close();
            previewLightingBuffer = null;
        }
    }
}
