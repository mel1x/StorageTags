package dev.melix.storagetags.client.gui.preview;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

/**
 * 26.1 version of the real 3D vanilla ChestModel + StorageTag preview renderer.
 */
public final class ChestTagPreviewRenderer extends PictureInPictureRenderer<ChestTagPreviewState> {
    private static final float PREVIEW_FOV = 34.0F;
    private static final float BASE_CAMERA_DISTANCE = 2.55F;
    private static final Vector3f STUDIO_LIGHT_0 = new Vector3f(-0.40F, 0.50F, 0.77F).normalize();
    private static final Vector3f STUDIO_LIGHT_1 = new Vector3f(0.45F, 0.78F, -0.43F).normalize();

    private final Minecraft minecraft;
    private final ItemStackRenderState itemRenderState = new ItemStackRenderState();
    private final Projection previewProjection = new Projection();
    private final ProjectionMatrixBuffer previewProjectionBuffer = new ProjectionMatrixBuffer("storagetags_preview_persp");
    private GpuBuffer previewLightingBuffer;
    private ChestModel chestModel;

    public ChestTagPreviewRenderer(Minecraft minecraft) {
        super(minecraft.renderBuffers().bufferSource());
        this.minecraft = minecraft;
    }

    private void ensurePreviewLighting() {
        if (previewLightingBuffer == null) {
            previewLightingBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "StorageTags Preview Lighting",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
                    Lighting.UBO_SIZE
            );
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer data = Std140Builder.onStack(stack, Lighting.UBO_SIZE)
                        .putVec3(STUDIO_LIGHT_0)
                        .putVec3(STUDIO_LIGHT_1)
                        .get();
                RenderSystem.getDevice().createCommandEncoder().writeToBuffer(previewLightingBuffer.slice(), data);
            }
        }
        RenderSystem.setShaderLights(previewLightingBuffer.slice());
    }

    @Override
    public Class<ChestTagPreviewState> getRenderStateClass() {
        return ChestTagPreviewState.class;
    }

    @Override
    protected void renderToTexture(ChestTagPreviewState state, PoseStack poseStack) {
        ensurePreviewLighting();

        if (chestModel == null) {
            chestModel = new ChestModel(minecraft.getEntityModels().bakeLayer(ModelLayers.CHEST));
        }

        float w = Math.max(1.0F, state.x1() - state.x0());
        float h = Math.max(1.0F, state.y1() - state.y0());
        previewProjection.setupPerspective(0.1F, 20.0F, PREVIEW_FOV, w, h);
        RenderSystem.setProjectionMatrix(previewProjectionBuffer.getBuffer(previewProjection), ProjectionType.PERSPECTIVE);

        poseStack.last().pose().identity();
        poseStack.last().normal().identity();

        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, -BASE_CAMERA_DISTANCE / Math.max(0.5F, state.zoom()));
        poseStack.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(state.pitchDeg())));
        poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(state.yawDeg())));
        poseStack.translate(0.0F, 1.0F / 16.0F, 0.0F);

        FeatureRenderDispatcher dispatcher = minecraft.gameRenderer.getFeatureRenderDispatcher();
        SubmitNodeStorage submitNodes = dispatcher.getSubmitNodeStorage();

        SpriteId sprite = Sheets.CHEST_REGULAR.single();
        int chestLight = LightCoordsUtil.FULL_BRIGHT;
        poseStack.pushPose();
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        submitNodes.submitModel(
                chestModel,
                0.0F,
                poseStack,
                chestLight,
                OverlayTexture.NO_OVERLAY,
                -1,
                sprite,
                minecraft.getAtlasManager(),
                0,
                null
        );
        poseStack.popPose();

        float tagWidth = StorageTagWorldRenderer.BASE_TAG_WIDTH * (state.scalePercent() / 100.0F);
        float tagHalfW = tagWidth * 0.5F;
        float tagHalfH = (tagWidth * TagShapeRenderer.GRID_H / (float) TagShapeRenderer.GRID_W) * 0.5F;
        float frontOffset = 7.0F / 16.0F;
        float rightEdge = 7.0F / 16.0F;
        float topEdge = 14.0F / 16.0F - 0.5F;
        float margin = 0.020F;

        poseStack.pushPose();
        poseStack.translate(rightEdge - margin - tagHalfW, topEdge - margin - tagHalfH, frontOffset + 0.0015F);
        StorageTagWorldRenderer.submitTagAndItem(
                poseStack,
                submitNodes,
                minecraft.getItemModelResolver(),
                itemRenderState,
                minecraft.level,
                state.iconStack(),
                state.colorRgb(),
                tagWidth,
                LightCoordsUtil.FULL_BRIGHT,
                LightCoordsUtil.FULL_BRIGHT,
                0
        );
        poseStack.popPose();

        poseStack.popPose();

        dispatcher.renderAllFeatures();
        this.bufferSource.endBatch();
    }

    @Override
    protected float getTranslateY(int height, int guiScale) {
        return height * 0.5F;
    }

    @Override
    protected String getTextureLabel() {
        return "storagetags_chest_preview";
    }

    @Override
    public void close() {
        super.close();
        previewProjectionBuffer.close();
        if (previewLightingBuffer != null) {
            previewLightingBuffer.close();
            previewLightingBuffer = null;
        }
    }
}
