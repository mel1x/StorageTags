package dev.melix.storagetags.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.melix.storagetags.client.data.StorageTag;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Renders a compact, low-detail Minecraft-style pixel-art tag (7x10 grid):
 * straight flat top and sides (rows 0..6) with 2 staircase steps converging to a 1px tip (7 -> 5 -> 3 -> 1).
 */
public final class TagShapeRenderer {
    public static final Identifier TAG_TEXTURE =
            Identifier.fromNamespaceAndPath("storagetags", "textures/misc/tag_base.png");
    public static final Identifier WHITE_TEXTURE =
            Identifier.fromNamespaceAndPath("storagetags", "textures/misc/white.png");

    public static final RenderType TAG_FACE_RENDER_TYPE = RenderTypes.entityCutoutCull(TAG_TEXTURE);
    public static final RenderType TAG_SIDE_RENDER_TYPE = RenderTypes.entitySolid(WHITE_TEXTURE);

    public static final int GRID_W = 7;
    public static final int GRID_H = 10;
    public static final float SIDE_DEPTH_RATIO = 0.0855F;

    // Exact CCW outer staircase outline in pixel coordinates (origin top-left (0,0), bottom-right (7,10)).
    private static final int[] STEP_X = {
            0, 0,
            1, 1, 2, 2, 3, 3,
            4, 4, 5, 5, 6, 6,
            7, 7
    };
    private static final int[] STEP_Y = {
            0, 7,
            7, 8, 8, 9, 9, 10,
            10, 9, 9, 8, 8, 7,
            7, 0
    };

    private TagShapeRenderer() {
    }

    /**
     * Submits the colored voxel-pixel tag badge centered at the local origin
     * (facing +Z, +Y up, +X right).
     */
    public static void submitTagBadge(PoseStack poseStack, SubmitNodeCollector collector,
                                      float tagWidth, int colorRgb, int light) {
        float px = tagWidth / GRID_W;
        float halfW = tagWidth * 0.5F;
        float halfH = GRID_H * px * 0.5F;
        float sideDepth = tagWidth * SIDE_DEPTH_RATIO;
        float faceZ = sideDepth + 0.0005F;
        int sideRgb = StorageTag.shadeColor(colorRgb, 0.52F);

        int r = (colorRgb >> 16) & 0xFF;
        int g = (colorRgb >> 8) & 0xFF;
        int b = colorRgb & 0xFF;

        // 1. Subtle stepped voxel side walls following the 1px staircase.
        collector.submitCustomGeometry(poseStack, TAG_SIDE_RENDER_TYPE, (pose, consumer) -> {
            int count = STEP_X.length;
            for (int i = 0; i < count; i++) {
                int next = (i + 1) % count;
                float x1 = STEP_X[i] * px - halfW;
                float y1 = halfH - STEP_Y[i] * px;
                float x2 = STEP_X[next] * px - halfW;
                float y2 = halfH - STEP_Y[next] * px;

                float dx = x2 - x1;
                float dy = y2 - y1;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 1.0E-5F) {
                    continue;
                }
                float nx = dy / len;
                float ny = -dx / len;
                float faceShade = ny < -0.5F ? 0.68F : (ny > 0.5F ? 1.08F : 0.86F);
                int shaded = StorageTag.shadeColor(sideRgb, faceShade);
                int sr = (shaded >> 16) & 0xFF;
                int sg = (shaded >> 8) & 0xFF;
                int sb = shaded & 0xFF;

                sideVertex(pose, consumer, x1, y1, sideDepth, sr, sg, sb, light, nx, ny, 0.0F);
                sideVertex(pose, consumer, x1, y1, 0.0F, sr, sg, sb, light, nx, ny, 0.0F);
                sideVertex(pose, consumer, x2, y2, 0.0F, sr, sg, sb, light, nx, ny, 0.0F);
                sideVertex(pose, consumer, x2, y2, sideDepth, sr, sg, sb, light, nx, ny, 0.0F);
            }
        });

        // 2. Crisp nearest-neighbor 7x10 pixel-art face tinted with the user's color.
        collector.submitCustomGeometry(poseStack, TAG_FACE_RENDER_TYPE, (pose, consumer) -> {
            faceVertex(pose, consumer, -halfW, -halfH, faceZ, r, g, b, 0.0F, 1.0F, light);
            faceVertex(pose, consumer, halfW, -halfH, faceZ, r, g, b, 1.0F, 1.0F, light);
            faceVertex(pose, consumer, halfW, halfH, faceZ, r, g, b, 1.0F, 0.0F, light);
            faceVertex(pose, consumer, -halfW, halfH, faceZ, r, g, b, 0.0F, 0.0F, light);
        });
    }

    public static boolean isPixelInside(int x, int y) {
        if (y < 0 || y >= GRID_H) {
            return false;
        }
        if (y <= 6) {
            return x >= 0 && x < GRID_W;
        }
        int inset = y - 6;
        return x >= inset && x < (GRID_W - inset);
    }

    public static boolean isPixelBorder(int x, int y) {
        if (!isPixelInside(x, y)) {
            return false;
        }
        return !isPixelInside(x - 1, y)
                || !isPixelInside(x + 1, y)
                || !isPixelInside(x, y - 1)
                || !isPixelInside(x, y + 1);
    }

    /**
     * Exact clean brightness factor (0..255) matching {@code tag_base.png}, reused by the 2D GUI preview.
     */
    public static int pixelShade(int x, int y) {
        if (isPixelBorder(x, y)) {
            return y == 0 ? 158 : (y >= 8 ? 132 : 146);
        }
        if (y == 1) {
            return 248;
        }
        if (!isPixelInside(x, y + 2)) {
            return 204;
        }
        if (y >= 7) {
            return 218;
        }
        return 232;
    }

    private static void faceVertex(PoseStack.Pose pose, VertexConsumer consumer,
                                   float x, float y, float z, int r, int g, int b,
                                   float u, float v, int light) {
        consumer.addVertex(pose, x, y, z)
                .setColor(r, g, b, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }

    private static void sideVertex(PoseStack.Pose pose, VertexConsumer consumer,
                                   float x, float y, float z, int r, int g, int b,
                                   int light, float nx, float ny, float nz) {
        consumer.addVertex(pose, x, y, z)
                .setColor(r, g, b, 255)
                .setUv(0.5F, 0.5F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
