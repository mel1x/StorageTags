package dev.melix.storagetags.client.render;

import dev.melix.storagetags.client.compat.EntityCullingCompat;
import dev.melix.storagetags.client.config.StorageTagsConfig;
import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.mixin.GameRendererAccessor;
import dev.melix.storagetags.client.util.StorageTargetHelper;
import dev.melix.storagetags.client.util.StorageTargetHelper.TagPlacement;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Map;

public final class StorageTagWorldRenderer {
    public static final float BASE_TAG_WIDTH = 0.180F;
    public static final float ICON_CENTER_Y_RATIO = 0.175F;
    public static final float ICON_SIZE_RATIO = 0.67F;
    public static final float FLAT_ITEM_Z_SCALE = 0.80F;
    public static final float BLOCK_ITEM_Z_SCALE = 0.14F;

    private final ItemRenderState itemRenderState = new ItemRenderState();

    public void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(context -> renderAll(
                context.matrixStack(),
                context.camera(),
                context.consumers()
        ));
    }

    public static void submitTagAndItem(MatrixStack matrices, VertexConsumerProvider consumers,
                                        ItemModelManager itemModelManager,
                                        ItemRenderState itemRenderState,
                                        World world, ItemStack stack, int colorRgb,
                                        float tagWidth, int badgeLight, int iconLight, int seed) {
        TagShapeRenderer.submitTagBadge(matrices, consumers, tagWidth, colorRgb, badgeLight);

        if (stack == null || stack.isEmpty()) {
            return;
        }
        itemRenderState.clear();
        itemModelManager.update(itemRenderState, stack, ItemDisplayContext.GUI, world, null, seed);
        if (itemRenderState.isEmpty()) {
            return;
        }

        float sideDepth = tagWidth * TagShapeRenderer.SIDE_DEPTH_RATIO;
        float faceZ = sideDepth + 0.0005F;
        float iconSize = tagWidth * ICON_SIZE_RATIO;
        float iconY = tagWidth * ICON_CENTER_Y_RATIO;
        boolean isBlockModel = itemRenderState.isSideLit();
        float zScale = isBlockModel ? BLOCK_ITEM_Z_SCALE : FLAT_ITEM_Z_SCALE;
        float halfDepthUnits = isBlockModel ? 0.50F : 0.03125F;
        float iconZ = faceZ + halfDepthUnits * iconSize * zScale - (isBlockModel ? 0.0F : 0.0002F);

        matrices.push();
        matrices.translate(0.0F, iconY, iconZ);
        matrices.scale(iconSize, iconSize, iconSize * zScale);
        itemRenderState.render(matrices, consumers, iconLight, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    private void renderAll(MatrixStack matrices, Camera camera, VertexConsumerProvider consumers) {
        if (matrices == null || consumers == null || camera == null) {
            return;
        }
        StorageTagsConfig config = StorageTagsConfig.get();
        if (!config.isEnabled()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null) {
            return;
        }

        StorageTagStore store = StorageTagStore.get();
        store.ensureLoaded(client);
        Identifier dimensionId = world.getRegistryKey().getValue();
        Map<BlockPos, StorageTag> tags = store.getTagsInDimension(dimensionId);
        if (tags.isEmpty()) {
            return;
        }

        Vec3d camPos = camera.getPos();
        double maxDist = resolveEffectiveRenderDistance(client, camera, config.getRenderDistance());
        double maxDistSq = maxDist * maxDist;
        float partialTick = client.getRenderTickCounter().getTickProgress(false);
        float tagWidth = BASE_TAG_WIDTH * config.getScaleMultiplier();
        boolean rotateWithLid = config.isRotateWithLid();
        boolean fullbright = config.isFullbright();
        ItemModelManager itemModelManager = client.getItemModelManager();

        for (Map.Entry<BlockPos, StorageTag> entry : tags.entrySet()) {
            BlockPos pos = entry.getKey();
            double dx = (pos.getX() + 0.5D) - camPos.x;
            double dy = (pos.getY() + 0.5D) - camPos.y;
            double dz = (pos.getZ() + 0.5D) - camPos.z;
            if (dx * dx + dy * dy + dz * dz > maxDistSq) {
                continue;
            }
            if (!world.isChunkLoaded(pos)) {
                continue;
            }
            BlockState state = world.getBlockState(pos);
            if (!StorageTargetHelper.isStorageBlock(world, pos, state)) {
                continue;
            }

            BlockPos canonical = StorageTargetHelper.canonicalPos(world, pos);
            if (!canonical.equals(pos) && tags.containsKey(canonical)) {
                continue;
            }

            BlockState canonicalState = world.getBlockState(canonical);
            if (isContainerCulled(world, canonical, canonicalState)) {
                continue;
            }

            StorageTag tag = entry.getValue();
            TagPlacement placement = StorageTargetHelper.resolvePlacement(
                    world, canonical, canonicalState, partialTick, rotateWithLid, tagWidth);

            int worldLight = WorldRenderer.getLightmapCoordinates(world, placement.lightPos());
            int badgeLight = fullbright ? boostMinimumLight(worldLight, 11) : worldLight;
            int iconLight = fullbright ? LightmapTextureManager.MAX_LIGHT_COORDINATE : worldLight;

            matrices.push();
            matrices.translate(
                    canonical.getX() + 0.5D - camPos.x,
                    canonical.getY() + 0.5D - camPos.y,
                    canonical.getZ() + 0.5D - camPos.z
            );
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(placement.yawDegrees()));

            if (placement.hasLid()) {
                matrices.translate(0.0F, placement.lidPivotY(), placement.lidPivotZ());
                matrices.multiply(RotationAxis.POSITIVE_X.rotation(-placement.lidOpenAngle()));
                matrices.translate(0.0F, -placement.lidPivotY(), -placement.lidPivotZ());
            }

            matrices.translate(placement.localX(), placement.localY(), placement.localZ());
            submitTagAndItem(
                    matrices, consumers, itemModelManager, itemRenderState,
                    world, tag.itemStack(), tag.colorRgb(),
                    tagWidth, badgeLight, iconLight, pos.hashCode()
            );
            matrices.pop();
        }
    }

    private static double resolveEffectiveRenderDistance(MinecraftClient client, Camera camera, int configuredDistance) {
        double baseFovDeg = Math.max(30.0D, Math.min(110.0D, client.options.getFov().getValue()));
        double activeFovDeg = ((GameRendererAccessor) client.gameRenderer).storagetags$getFov(
                camera, client.getRenderTickCounter().getTickProgress(false), true);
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

    private static boolean isContainerCulled(World world, BlockPos canonical, BlockState canonicalState) {
        if (!EntityCullingCompat.isAvailable()) {
            return false;
        }
        BlockEntity be = world.getBlockEntity(canonical);
        if (!EntityCullingCompat.isCulled(be)) {
            return false;
        }
        BlockPos secondary = StorageTargetHelper.getSecondaryPos(world, canonical, canonicalState);
        if (secondary != null) {
            BlockEntity other = world.getBlockEntity(secondary);
            return EntityCullingCompat.isCulled(other);
        }
        return true;
    }

    private static int boostMinimumLight(int packedLight, int minLevel) {
        int block = Math.max(LightmapTextureManager.getBlockLightCoordinates(packedLight), minLevel);
        int sky = Math.max(LightmapTextureManager.getSkyLightCoordinates(packedLight), minLevel);
        return LightmapTextureManager.pack(block, sky);
    }
}
