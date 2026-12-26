package dev.melix.storagetags.client.gui.preview;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.chest.ChestModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.Material;
import org.joml.Matrix4f;

public final class ChestTagPreviewRenderer extends PictureInPictureRenderer<ChestTagPreviewState> {
    private final Minecraft minecraft;
    private ChestModel chestModel;
    private final ItemStackRenderState itemRenderState = new ItemStackRenderState();

    public ChestTagPreviewRenderer(MultiBufferSource.BufferSource buffers, Minecraft minecraft) {
        super(buffers);
        this.minecraft = minecraft;
        // Lazy-initialized in renderToTexture after EntityModelSet reloads.
    }

    @Override
    public Class<ChestTagPreviewState> getRenderStateClass() {
        return ChestTagPreviewState.class;
    }

    @Override
    protected void renderToTexture(ChestTagPreviewState state, PoseStack poseStack) {
        if (minecraft.level == null) {
            return;
        }
        if (chestModel == null) {
            chestModel = new ChestModel(minecraft.getEntityModels().bakeLayer(ModelLayers.CHEST));
        }
        minecraft.gameRenderer.getLighting().setupFor(Lighting.Entry.ENTITY_IN_UI);

        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, 0.0F);
        // Y axis matches vanilla ChestModel upright orientation in PiP ortho
        float zoomScale = 42.0F * state.zoom();
        poseStack.scale(zoomScale, zoomScale, zoomScale);
        poseStack.mulPose(Axis.XP.rotationDegrees(state.pitchDeg()));
        poseStack.mulPose(Axis.YP.rotationDegrees(state.yawDeg() + 180.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.translate(-0.5F, -0.5F, -0.5F);

        Material chestMaterial = Sheets.CHEST_LOCATION;
        var dispatcher = minecraft.gameRenderer.getFeatureRenderDispatcher();
        SubmitNodeCollector collector = dispatcher.getSubmitNodeStorage();

        chestModel.renderToBuffer(
                poseStack,
                chestMaterial.buffer(minecraft.getAtlasManager(), bufferSource, RenderTypes::entitySolid),
                15728880,
                OverlayTexture.NO_OVERLAY
        );
        bufferSource.endBatch();

        float tagWidth = StorageTagWorldRenderer.BASE_TAG_WIDTH * (state.scalePercent() / 100.0F);
        float margin = 0.020F;
        float localX = 0.4375F - margin - tagWidth * 0.5F;
        float localY = 0.375F - margin - tagWidth * 0.5F;
        float localZ = 0.4375F + 0.0005F;

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        // Tag sits on front face (+Z) next to the latch.
        poseStack.translate(localX, localY, localZ);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        StorageTagWorldRenderer.submitTagAndItem(
                poseStack, collector, minecraft.getItemModelResolver(), itemRenderState,
                minecraft.level, state.iconStack(), state.colorRgb(),
                tagWidth, 15728880, 15728880, 0
        );
        poseStack.popPose();

        dispatcher.renderAllFeatures();
        bufferSource.endBatch();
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
}
