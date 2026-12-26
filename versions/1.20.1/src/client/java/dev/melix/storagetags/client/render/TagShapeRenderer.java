package dev.melix.storagetags.client.render;

import dev.melix.storagetags.client.data.StorageTag;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public final class TagShapeRenderer {
    public static final Identifier TAG_TEXTURE = new Identifier("storagetags", "textures/misc/tag_base.png");
    public static final Identifier WHITE_TEXTURE = new Identifier("storagetags", "textures/misc/white.png");

    public static final RenderLayer TAG_FACE_RENDER_LAYER = RenderLayer.getEntityCutoutNoCull(TAG_TEXTURE);
    public static final RenderLayer TAG_SIDE_RENDER_LAYER = RenderLayer.getEntitySolid(WHITE_TEXTURE);

    public static final int GRID_W = 7;
    public static final int GRID_H = 10;
    public static final float SIDE_DEPTH_RATIO = 0.0855F;

    private static final int[] STEP_X = {0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7};
    private static final int[] STEP_Y = {0, 7, 7, 8, 8, 9, 9, 10, 10, 9, 9, 8, 8, 7, 7, 0};

    private TagShapeRenderer() {
    }

    public static void submitTagBadge(MatrixStack matrices, VertexConsumerProvider consumers,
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

        MatrixStack.Entry entry = matrices.peek();

        VertexConsumer sideConsumer = consumers.getBuffer(TAG_SIDE_RENDER_LAYER);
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

            sideVertex(entry, sideConsumer, x1, y1, sideDepth, sr, sg, sb, light, nx, ny, 0.0F);
            sideVertex(entry, sideConsumer, x1, y1, 0.0F, sr, sg, sb, light, nx, ny, 0.0F);
            sideVertex(entry, sideConsumer, x2, y2, 0.0F, sr, sg, sb, light, nx, ny, 0.0F);
            sideVertex(entry, sideConsumer, x2, y2, sideDepth, sr, sg, sb, light, nx, ny, 0.0F);
        }

        VertexConsumer faceConsumer = consumers.getBuffer(TAG_FACE_RENDER_LAYER);
        faceVertex(entry, faceConsumer, -halfW, -halfH, faceZ, r, g, b, 0.0F, 1.0F, light);
        faceVertex(entry, faceConsumer, halfW, -halfH, faceZ, r, g, b, 1.0F, 1.0F, light);
        faceVertex(entry, faceConsumer, halfW, halfH, faceZ, r, g, b, 1.0F, 0.0F, light);
        faceVertex(entry, faceConsumer, -halfW, halfH, faceZ, r, g, b, 0.0F, 0.0F, light);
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

    private static void faceVertex(MatrixStack.Entry entry, VertexConsumer consumer,
                                   float x, float y, float z, int r, int g, int b,
                                   float u, float v, int light) {
        consumer.vertex(entry.getPositionMatrix(), x, y, z)
                .color(r, g, b, 255)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry.getNormalMatrix(), 0.0F, 0.0F, 1.0F)
                .next();
    }

    private static void sideVertex(MatrixStack.Entry entry, VertexConsumer consumer,
                                   float x, float y, float z, int r, int g, int b,
                                   int light, float nx, float ny, float nz) {
        consumer.vertex(entry.getPositionMatrix(), x, y, z)
                .color(r, g, b, 255)
                .texture(0.5F, 0.5F)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(light)
                .normal(entry.getNormalMatrix(), nx, ny, nz)
                .next();
    }
}
