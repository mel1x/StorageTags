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
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Map;

public final class StorageTagWorldRenderer {
    public static final float BASE_TAG_WIDTH = 0.180F;
    public static final float ICON_CENTER_Y_RATIO = 0.175F;
    public static final float ICON_SIZE_RATIO = 0.67F;
    // Flat 2D items in GUI display context are 1 item-pixel thick (1/16 unit space) with baked side walls.
    // Scaling Z by 0.80F gives a crisp visible ~0.8 item-pixel embossed plaque seated flush against the tag face.
    public static final float FLAT_ITEM_Z_SCALE = 0.80F;
    public static final float BLOCK_ITEM_Z_SCALE = 0.14F;

    private final ItemStackRenderState itemRenderState = new ItemStackRenderState();

    public void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> renderAll(
                context.poseStack(),
                WorldRenderCompat.mainCamera(Minecraft.getInstance()),
                context.submitNodeCollector()
        ));
    }

    /**
     * Shared renderer used both in-world and inside the settings screen's real 3D chest preview.
     */
    public static void submitTagAndItem(PoseStack poseStack, SubmitNodeCollector collector,
                                        ItemModelResolver itemModelResolver,
                                        ItemStackRenderState itemRenderState,
                                        Level level, ItemStack stack, int colorRgb,
                                        float tagWidth, int badgeLight, int iconLight, int seed) {
        TagShapeRenderer.submitTagBadge(poseStack, collector, tagWidth, colorRgb, badgeLight);

        if (stack == null || stack.isEmpty()) {
            return;
        }
        itemRenderState.clear();
        itemModelResolver.updateForTopItem(
                itemRenderState,
                stack,
                ItemDisplayContext.GUI,
                level,
                null,
                seed
        );
        if (itemRenderState.isEmpty()) {
            return;
        }

        float sideDepth = tagWidth * TagShapeRenderer.SIDE_DEPTH_RATIO;
        float faceZ = sideDepth + 0.0005F;
        float iconSize = tagWidth * ICON_SIZE_RATIO;
        float iconY = tagWidth * ICON_CENTER_Y_RATIO;
        boolean isBlockModel = itemRenderState.usesBlockLight();
        float zScale = isBlockModel ? BLOCK_ITEM_Z_SCALE : FLAT_ITEM_Z_SCALE;
        // Seat item back face flush onto (0.0002 embedded into) the tag front face: zero floating gap.
        // 2D flat items span [-1/32, +1/32] in Z; 3D block models span up to [-0.50, +0.50] at corners.
        float halfDepthUnits = isBlockModel ? 0.50F : 0.03125F;
        float iconZ = faceZ + halfDepthUnits * iconSize * zScale - (isBlockModel ? 0.0F : 0.0002F);

        poseStack.pushPose();
        poseStack.translate(0.0F, iconY, iconZ);
        poseStack.scale(iconSize, iconSize, iconSize * zScale);
        itemRenderState.submit(poseStack, collector, iconLight, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    private void renderAll(PoseStack poseStack, Camera camera, SubmitNodeCollector collector) {
        StorageTagsConfig config = StorageTagsConfig.get();
        if (!config.isEnabled()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || camera == null) {
            return;
        }

        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(minecraft);
        Identifier dimensionId = level.dimension().identifier();
        Map<BlockPos, StorageTag> tags = store.getTagsInDimension(dimensionId);
        if (tags.isEmpty()) {
            return;
        }

        Vec3 camPos = camera.position();
        double maxDist = resolveEffectiveRenderDistance(minecraft, camera, config.getRenderDistance());
        double maxDistSq = maxDist * maxDist;
        float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float tagWidth = BASE_TAG_WIDTH * config.getScaleMultiplier();
        boolean rotateWithLid = config.isRotateWithLid();
        boolean fullbright = config.isFullbright();
        ItemModelResolver itemModelResolver = minecraft.getItemModelResolver();

        for (Map.Entry<BlockPos, StorageTag> entry : tags.entrySet()) {
            BlockPos pos = entry.getKey();
            double dx = (pos.getX() + 0.5D) - camPos.x;
            double dy = (pos.getY() + 0.5D) - camPos.y;
            double dz = (pos.getZ() + 0.5D) - camPos.z;
            if (dx * dx + dy * dy + dz * dz > maxDistSq) {
                continue;
            }
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!StorageTargetHelper.isStorageBlock(level, pos, state)) {
                continue;
            }

            BlockPos canonical = StorageTargetHelper.canonicalPos(level, pos);
            if (!canonical.equals(pos) && tags.containsKey(canonical)) {
                continue;
            }

            BlockState canonicalState = level.getBlockState(canonical);
            if (isContainerCulled(level, canonical, canonicalState)) {
                continue;
            }

            StorageTag tag = entry.getValue();
            TagPlacement placement = StorageTargetHelper.resolvePlacement(
                    level, canonical, canonicalState, partialTick, rotateWithLid, tagWidth);

            int worldLight = WorldRenderCompat.lightCoords(level, placement.lightPos());
            int badgeLight = fullbright ? boostMinimumLight(worldLight, 11) : worldLight;
            int iconLight = fullbright ? LightCoordsUtil.FULL_BRIGHT : worldLight;

            poseStack.pushPose();
            poseStack.translate(
                    canonical.getX() + 0.5D - camPos.x,
                    canonical.getY() + 0.5D - camPos.y,
                    canonical.getZ() + 0.5D - camPos.z
            );
            poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(placement.yawDegrees())));

            if (placement.hasLid()) {
                poseStack.translate(0.0F, placement.lidPivotY(), placement.lidPivotZ());
                poseStack.mulPose(new Matrix4f().rotation(Axis.XP.rotation(-placement.lidOpenAngle())));
                poseStack.translate(0.0F, -placement.lidPivotY(), -placement.lidPivotZ());
            }

            poseStack.translate(placement.localX(), placement.localY(), placement.localZ());
            submitTagAndItem(
                    poseStack, collector, itemModelResolver, itemRenderState,
                    level, tag.itemStack(), tag.colorRgb(),
                    tagWidth, badgeLight, iconLight, pos.hashCode()
            );
            poseStack.popPose();
        }
    }

    /**
     * Universally scales the tag render distance by active optical camera magnification so tags
     * become visible from farther away while holding any zoom mod key or spyglass (capped at 512).
     */
    private static double resolveEffectiveRenderDistance(Minecraft minecraft, Camera camera, int configuredDistance) {
        double baseFovDeg = Math.max(30.0D, Math.min(110.0D, minecraft.options.fov().get()));
        double activeFovDeg = camera.getFov();
        double zoomFactor = 1.0D;
        if (activeFovDeg > 0.5D && activeFovDeg < baseFovDeg * 0.92D) {
            double baseTan = Math.tan(Math.toRadians(baseFovDeg * 0.5D));
            double activeTan = Math.tan(Math.toRadians(activeFovDeg * 0.5D));
            if (activeTan > 1.0E-4D) {
                zoomFactor = Math.max(1.0D, baseTan / activeTan);
            }
        }
        return Math.min(512.0D, configuredDistance * zoomFactor);
    }

    /**
     * Respects EntityCulling when installed: hides the tag if the storage block entity is culled.
     * For double chests, hides the tag only when both halves are culled.
     */
    private static boolean isContainerCulled(Level level, BlockPos canonical, BlockState canonicalState) {
        if (!EntityCullingCompat.isAvailable()) {
            return false;
        }
        BlockEntity be = level.getBlockEntity(canonical);
        if (!EntityCullingCompat.isCulled(be)) {
            return false;
        }
        BlockPos secondary = StorageTargetHelper.getSecondaryPos(level, canonical, canonicalState);
        if (secondary != null) {
            BlockEntity other = level.getBlockEntity(secondary);
            return EntityCullingCompat.isCulled(other);
        }
        return true;
    }

    private static int boostMinimumLight(int packedLight, int minLevel) {
        int block = Math.max(LightCoordsUtil.block(packedLight), minLevel);
        int sky = Math.max(LightCoordsUtil.sky(packedLight), minLevel);
        return LightCoordsUtil.pack(block, sky);
    }
}
