package dev.melix.storagetags.client.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("x")
    int storagetags$leftPos();

    @Accessor("y")
    int storagetags$topPos();

    @Accessor("backgroundWidth")
    int storagetags$imageWidth();
}
