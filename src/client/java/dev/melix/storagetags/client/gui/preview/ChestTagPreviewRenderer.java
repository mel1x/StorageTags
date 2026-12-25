package dev.melix.storagetags.client.gui.preview;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import dev.melix.storagetags.client.render.TagShapeRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.util.LightCoordsUtil;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;

/**
 * Renders a real 3D vanilla ChestModel with the exact StorageTags badge geometry and 0.2px item icon
 * using a natural narrow-FOV perspective (34°, no fisheye and no inverted ortho flare) and dedicated
 * studio view-space lighting (top brightest, front clear, side softly shaded).
 */
public final class ChestTagPreviewRenderer extends PictureInPictureRenderer<ChestTagPreviewState> {
    private static final float PREVIEW_FOV = 34.0F;
    private static final float BASE_CAMERA_DISTANCE = 2.55F;
    // View-space studio directional lights: works identically on TitleScreen, Overworld, Nether, and End.
    private static final Vector3f STUDIO_LIGHT_0 = new Vector3f(-0.40F, 0.50F, 0.77F).normalize();
    private static final Vector3f STUDIO_LIGHT_1 = new Vector3f(0.45F, 0.78F, -0.43F).normalize();

    private final Minecraft minecraft;
    private final ItemStackRenderState itemRenderState = new ItemStackRenderState();
    private final Projection previewProjection = new Projection();
    private final ProjectionMatrixBuffer previewProjectionBuffer = new ProjectionMatrixBuffer("storagetags_preview_persp");
    private GpuBuffer previewLightingBuffer;
    private ChestModel chestModel;

    public ChestTagPreviewRenderer(Minecraft minecraft) {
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
    protected void renderToTexture(ChestTagPreviewState state, PoseStack poseStack, SubmitNodeCollector collector) {
        // Dedicated studio view-space lighting: top lid brightest (~1.0), front clear (~0.8), side shaded (~0.63).
        ensurePreviewLighting();

        if (chestModel == null) {
            chestModel = new ChestModel(minecraft.getEntityModels().bakeLayer(ModelLayers.CHEST));
        }

        // Replace default ortho PIP projection with gentle natural 34° perspective (no fisheye).
        float w = Math.max(1.0F, state.x1() - state.x0());
        float h = Math.max(1.0F, state.y1() - state.y0());
        previewProjection.setupPerspective(0.1F, 20.0F, PREVIEW_FOV, w, h);
        RenderSystem.setProjectionMatrix(previewProjectionBuffer.getBuffer(previewProjection), ProjectionType.PERSPECTIVE);

        // Reset PoseStack to clean world-space camera at origin looking down -Z (+X right, +Y up, +Z toward viewer).
        poseStack.last().pose().identity();
        poseStack.last().normal().identity();

        poseStack.pushPose();
        // Push chest back by camera distance / zoom
        poseStack.translate(0.0F, 0.0F, -BASE_CAMERA_DISTANCE / Math.max(0.5F, state.zoom()));
        // Screen-natural grab-and-spin orientation: +pitch tilts top lid toward viewer, -yaw reveals right side.
        poseStack.mulPose(new Matrix4f().rotation(Axis.XP.rotationDegrees(state.pitchDeg())));
        poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(state.yawDeg())));
        // Center chest vertical bounds [0..14/16] around y = 0 while keeping block-center coordinates identical to world.
        poseStack.translate(0.0F, 1.0F / 16.0F, 0.0F);

        // 1. Real 3D vanilla chest model in block-center coordinates (x/z: -7/16..+7/16, y: -8/16..+6/16).
        SpriteId sprite = Sheets.CHEST_REGULAR.single();
        int chestLight = LightCoordsUtil.FULL_BRIGHT;
        poseStack.pushPose();
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        collector.submitModel(
                chestModel,
                0.0F,
                poseStack,
                chestLight,
                OverlayTexture.NO_OVERLAY,
                -1,
                sprite,
                minecraft.getAtlasManager(),
                0
        );
        poseStack.popPose();

        // 2. Real Storage Tag + 0.2px extruded item icon using the EXACT world top-right corner formula.
        float tagWidth = StorageTagWorldRenderer.BASE_TAG_WIDTH * (state.scalePercent() / 100.0F);
        float tagHalfW = tagWidth * 0.5F;
        float tagHalfH = (tagWidth * TagShapeRenderer.GRID_H / (float) TagShapeRenderer.GRID_W) * 0.5F;

        float frontOffset = 7.0F / 16.0F;
        float rightEdge = 7.0F / 16.0F;
        float topEdge = 14.0F / 16.0F - 0.5F; // +6/16, matching StorageTargetHelper exactly!
        float marginRight = 0.020F;
        float marginTop = 0.020F;

        float localX = rightEdge - marginRight - tagHalfW;
        float localY = topEdge - marginTop - tagHalfH;
        float localZ = frontOffset + 0.0015F;

        int badgeLight = LightCoordsUtil.FULL_BRIGHT;
        int iconLight = LightCoordsUtil.FULL_BRIGHT;

        poseStack.pushPose();
        poseStack.translate(localX, localY, localZ);
        StorageTagWorldRenderer.submitTagAndItem(
                poseStack,
                collector,
                minecraft.getItemModelResolver(),
                itemRenderState,
                minecraft.level,
                state.iconStack(),
                state.colorRgb(),
                tagWidth,
                badgeLight,
                iconLight,
                0
        );
        poseStack.popPose();

        poseStack.popPose();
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
