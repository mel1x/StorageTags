package dev.melix.storagetags.client.compat;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;

public final class WorldRenderCompat {
    private WorldRenderCompat() {
    }

    public static Camera mainCamera(Minecraft mc) {
        return mc.gameRenderer.getMainCamera();
    }

    public static int lightCoords(ClientLevel level, BlockPos pos) {
        return LevelRenderer.getLightCoords(level, pos);
    }
}
