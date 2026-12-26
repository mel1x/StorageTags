package dev.melix.storagetags.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.melix.storagetags.client.render.StorageTagWorldRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "submitBlockEntities", at = @At("TAIL"))
    private void storagetags$submitWorldTags(PoseStack poseStack, LevelRenderState levelRenderState,
                                             SubmitNodeCollector collector, CallbackInfo ci) {
        StorageTagWorldRenderer.renderFrame(poseStack, collector);
    }
}
