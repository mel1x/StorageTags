package dev.melix.storagetags.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.melix.storagetags.client.compat.EntityCullingCompat;
import dev.melix.storagetags.client.compat.WorldRenderCompat;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import dev.melix.storagetags.client.util.StorageTargetHelper.TagPlacement;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Map;

public final class StorageTagWorldRenderer {
    public static final float BASE_TAG_WIDTH = 0.180F;
    public static final float ICON_CENTER_Y_RATIO = 0.175F;
    public static final float ICON_SIZE_RATIO = 0.67F;
    public static final float FLAT_ITEM_Z_SCALE = 0.80F;
    public static final float BLOCK_ITEM_Z_SCALE = 0.14F;

    public void register() {
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
            renderAll(
                    event.getPoseStack(),
                    WorldRenderCompat.mainCamera(Minecraft.getInstance()),
                    Minecraft.getInstance().renderBuffers().bufferSource()
            );
        });
    }

    public static void renderTagAndItem(PoseStack poseStack, MultiBufferSource buffers,
                                        Level level, ItemStack stack, int colorRgb,
                                        float tagWidth, int badgeLight, int iconLight, int seed) {
        TagShapeRenderer.renderTagBadge(poseStack, buffers, tagWidth, colorRgb, badgeLight);
        if (stack == null || stack.isEmpty()) return;

        float sideDepth = tagWidth * TagShapeRenderer.SIDE_DEPTH_RATIO;
        float faceZ = sideDepth + 0.0005F;
        float iconSize = tagWidth * ICON_SIZE_RATIO;
        float iconY = tagWidth * ICON_CENTER_Y_RATIO;
        float iconZ = faceZ + 0.03125F * iconSize * FLAT_ITEM_Z_SCALE - 0.0002F;

        poseStack.pushPose();
        poseStack.translate(0.0F, iconY, iconZ);
        poseStack.scale(iconSize, iconSize, iconSize * FLAT_ITEM_Z_SCALE);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack, ItemDisplayContext.GUI, iconLight, OverlayTexture.NO_OVERLAY,
                poseStack, buffers, level, seed
        );
        poseStack.popPose();
    }

    private void renderAll(PoseStack poseStack, Camera camera, MultiBufferSource.BufferSource buffers) {
        StorageTagsConfig config = StorageTagsConfig.get();
        if (!config.isEnabled()) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || camera == null) return;

        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(minecraft);
        ResourceLocation dimensionId = level.dimension().location();
        Map<BlockPos, StorageTag> tags = store.getTagsInDimension(dimensionId);
        if (tags.isEmpty()) return;

        Vec3 camPos = camera.getPosition();
        double maxDist = config.getRenderDistance();
        double maxDistSq = maxDist * maxDist;
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float tagWidth = BASE_TAG_WIDTH * config.getScaleMultiplier();
        boolean rotateWithLid = config.isRotateWithLid();
        boolean fullbright = config.isFullbright();

        for (Map.Entry<BlockPos, StorageTag> entry : tags.entrySet()) {
            BlockPos pos = entry.getKey();
            double dx = (pos.getX() + 0.5D) - camPos.x;
            double dy = (pos.getY() + 0.5D) - camPos.y;
            double dz = (pos.getZ() + 0.5D) - camPos.z;
            if (dx * dx + dy * dy + dz * dz > maxDistSq || !level.hasChunkAt(pos)) continue;

            BlockState state = level.getBlockState(pos);
            if (!StorageTargetHelper.isStorageBlock(level, pos, state)) continue;
            BlockPos canonical = StorageTargetHelper.canonicalPos(level, pos);
            if (!canonical.equals(pos) && tags.containsKey(canonical)) continue;
            BlockState canonicalState = level.getBlockState(canonical);
            if (isContainerCulled(level, canonical, canonicalState)) continue;

            StorageTag tag = entry.getValue();
            TagPlacement placement = StorageTargetHelper.resolvePlacement(
                    level, canonical, canonicalState, partialTick, rotateWithLid, tagWidth);
            int worldLight = WorldRenderCompat.lightCoords(level, placement.lightPos());
            int badgeLight = fullbright ? boostMinimumLight(worldLight, 11) : worldLight;
            int iconLight = fullbright ? 15728880 : worldLight;

            poseStack.pushPose();
            poseStack.translate(canonical.getX() + 0.5D - camPos.x, canonical.getY() + 0.5D - camPos.y, canonical.getZ() + 0.5D - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(placement.yawDegrees()));
            if (placement.hasLid()) {
                poseStack.translate(0.0F, placement.lidPivotY(), placement.lidPivotZ());
                poseStack.mulPose(Axis.XP.rotation(-placement.lidOpenAngle()));
                poseStack.translate(0.0F, -placement.lidPivotY(), -placement.lidPivotZ());
            }
            poseStack.translate(placement.localX(), placement.localY(), placement.localZ());
            renderTagAndItem(poseStack, buffers, level, tag.itemStack(), tag.colorRgb(), tagWidth, badgeLight, iconLight, pos.hashCode());
            poseStack.popPose();
        }
        buffers.endBatch();
    }

    private static boolean isContainerCulled(Level level, BlockPos canonical, BlockState canonicalState) {
        if (!EntityCullingCompat.isAvailable()) return false;
        BlockEntity be = level.getBlockEntity(canonical);
        if (!EntityCullingCompat.isCulled(be)) return false;
        BlockPos secondary = StorageTargetHelper.getSecondaryPos(level, canonical, canonicalState);
        return secondary == null || EntityCullingCompat.isCulled(level.getBlockEntity(secondary));
    }

    private static int boostMinimumLight(int packedLight, int minLevel) {
        return LightTexture.pack(Math.max(LightTexture.block(packedLight), minLevel), Math.max(LightTexture.sky(packedLight), minLevel));
    }
}
