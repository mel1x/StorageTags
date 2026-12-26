package dev.melix.storagetags.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public final class TagShapeRenderer {
    public static final int GRID_W = 7;
    public static final int GRID_H = 10;
    public static final float ASPECT = (float) GRID_H / (float) GRID_W;
    public static final float SIDE_DEPTH_RATIO = 0.0855F;

    private static final ResourceLocation TAG_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("storagetags", "textures/misc/tag_base.png");
    public static final RenderType TAG_FACE_RENDER_TYPE = RenderType.entityCutoutNoCull(TAG_TEXTURE);

    private static final boolean[][] INSIDE = new boolean[GRID_H][GRID_W];
    private static final boolean[][] BORDER = new boolean[GRID_H][GRID_W];
    private static final int[][] SHADE = new int[GRID_H][GRID_W];

    static {
        for (int y = 0; y < GRID_H; y++) {
            int inset = Math.max(0, y - 6);
            int minX = inset;
            int maxX = GRID_W - 1 - inset;
            for (int x = 0; x < GRID_W; x++) {
                INSIDE[y][x] = x >= minX && x <= maxX;
            }
        }
        for (int y = 0; y < GRID_H; y++) {
            for (int x = 0; x < GRID_W; x++) {
                if (!INSIDE[y][x]) continue;
                boolean edge = y == 0 || y == GRID_H - 1 || x == 0 || x == GRID_W - 1
                        || !INSIDE[y - 1][x] || !INSIDE[y + 1][x] || !INSIDE[y][x - 1] || !INSIDE[y][x + 1];
                BORDER[y][x] = edge;
                if (edge) {
                    SHADE[y][x] = (y == 0 || x == 0) ? 158 : (y == GRID_H - 1 || x == GRID_W - 1 ? 132 : 146);
                } else {
                    SHADE[y][x] = (x + y <= 4) ? 255 : (x + y >= 10 ? 228 : 244);
                }
            }
        }
    }

    private TagShapeRenderer() {}

    public static boolean isPixelInside(int x, int y) {
        return x >= 0 && x < GRID_W && y >= 0 && y < GRID_H && INSIDE[y][x];
    }

    public static boolean isPixelBorder(int x, int y) {
        return isPixelInside(x, y) && BORDER[y][x];
    }

    public static int pixelShade(int x, int y) {
        return isPixelInside(x, y) ? SHADE[y][x] : 0;
    }

    public static void renderTagBadge(PoseStack poseStack, MultiBufferSource buffers,
                                      float tagWidth, int colorRgb, int packedLight) {
        float halfW = tagWidth * 0.5F;
        float tagHeight = tagWidth * ASPECT;
        float halfH = tagHeight * 0.5F;
        float px = tagWidth / GRID_W;
        float py = tagHeight / GRID_H;
        float depth = tagWidth * SIDE_DEPTH_RATIO;

        int baseR = (colorRgb >> 16) & 0xFF;
        int baseG = (colorRgb >> 8) & 0xFF;
        int baseB = colorRgb & 0xFF;

        VertexConsumer vc = buffers.getBuffer(TAG_FACE_RENDER_TYPE);
        PoseStack.Pose pose = poseStack.last();
        Matrix4f mat = pose.pose();
        org.joml.Matrix3f normalMat = pose.normal();

        // Front face
        vc.vertex(mat, -halfW, halfH, depth).color(baseR, baseG, baseB, 255).uv(0.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normalMat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, -halfW, -halfH, depth).color(baseR, baseG, baseB, 255).uv(0.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normalMat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfW, -halfH, depth).color(baseR, baseG, baseB, 255).uv(1.0F, 1.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normalMat, 0.0F, 0.0F, 1.0F).endVertex();
        vc.vertex(mat, halfW, halfH, depth).color(baseR, baseG, baseB, 255).uv(1.0F, 0.0F)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(packedLight).normal(normalMat, 0.0F, 0.0F, 1.0F).endVertex();

        // Extruded side walls
        int sr = Math.round(baseR * 0.52F);
        int sg = Math.round(baseG * 0.52F);
        int sb = Math.round(baseB * 0.52F);
        float u = 0.05F, v = 0.05F;
        for (int y = 0; y < GRID_H; y++) {
            for (int x = 0; x < GRID_W; x++) {
                if (!INSIDE[y][x]) continue;
                float x0 = -halfW + x * px;
                float x1 = x0 + px;
                float y1 = halfH - y * py;
                float y0 = y1 - py;
                if (y == 0 || !INSIDE[y - 1][x]) {
                    sideQuad(vc, mat, normalMat, x0, y1, 0, x0, y1, depth, x1, y1, depth, x1, y1, 0, 0, 1, 0, sr, sg, sb, packedLight, u, v);
                }
                if (y == GRID_H - 1 || !INSIDE[y + 1][x]) {
                    sideQuad(vc, mat, normalMat, x0, y0, depth, x0, y0, 0, x1, y0, 0, x1, y0, depth, 0, -1, 0, sr, sg, sb, packedLight, u, v);
                }
                if (x == 0 || !INSIDE[y][x - 1]) {
                    sideQuad(vc, mat, normalMat, x0, y1, 0, x0, y0, 0, x0, y0, depth, x0, y1, depth, -1, 0, 0, sr, sg, sb, packedLight, u, v);
                }
                if (x == GRID_W - 1 || !INSIDE[y][x + 1]) {
                    sideQuad(vc, mat, normalMat, x1, y1, depth, x1, y0, depth, x1, y0, 0, x1, y1, 0, 1, 0, 0, sr, sg, sb, packedLight, u, v);
                }
            }
        }
    }

    private static void sideQuad(VertexConsumer vc, Matrix4f mat, org.joml.Matrix3f normalMat,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3,
                                 float nx, float ny, float nz, int r, int g, int b, int light, float u, float v) {
        vc.vertex(mat, x0, y0, z0).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMat, nx, ny, nz).endVertex();
        vc.vertex(mat, x1, y1, z1).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMat, nx, ny, nz).endVertex();
        vc.vertex(mat, x2, y2, z2).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMat, nx, ny, nz).endVertex();
        vc.vertex(mat, x3, y3, z3).color(r, g, b, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normalMat, nx, ny, nz).endVertex();
    }
}
