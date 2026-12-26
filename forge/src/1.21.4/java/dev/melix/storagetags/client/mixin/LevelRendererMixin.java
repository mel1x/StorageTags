package dev.melix.storagetags.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderBlockEntities", at = @At("TAIL"))
    private void storagetags$renderWorldTags(PoseStack poseStack,
                                             MultiBufferSource.BufferSource bufferSource,
                                             MultiBufferSource.BufferSource crumblingBufferSource,
                                             Camera camera,
                                             float partialTick,
                                             Frustum frustum,
                                             CallbackInfoReturnable<Boolean> cir) {
        StorageTagWorldRenderer.renderFrame(poseStack, camera, bufferSource);
    }
}
