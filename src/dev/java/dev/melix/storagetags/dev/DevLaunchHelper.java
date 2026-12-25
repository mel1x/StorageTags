package dev.melix.storagetags.dev;

import dev.melix.storagetags.client.data.StorageTag;
import dev.melix.storagetags.client.data.StorageTagStore;
import dev.melix.storagetags.client.gui.StorageTagsConfigScreen;
import dev.melix.storagetags.client.gui.TagEditorScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dev-only helper (excluded from release JAR) that:
 * 1) Automatically clicks "I know what I'm doing!" (selectWorld.backupJoinSkipButton) on experimental world warnings.
 * 2) Optionally captures quick verification screenshots when -Dstoragetags.verify=true is set, then leaves the game open.
 */
public final class DevLaunchHelper implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("StorageTagsDev");
    private static final boolean VERIFY = Boolean.getBoolean("storagetags.verify");

    private Screen lastBypassedScreen;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
    }

    private void onEndTick(Minecraft mc) {
        Screen screen = mc.gui.screen();
        if (screen instanceof BackupConfirmScreen && screen != lastBypassedScreen) {
            for (GuiEventListener child : screen.children()) {
                if (child instanceof Button button
                        && button.getMessage().getContents() instanceof TranslatableContents tc
                        && "selectWorld.backupJoinSkipButton".equals(tc.getKey())) {
                    lastBypassedScreen = screen;
                    LOGGER.info("Auto-bypassing experimental world warning screen");
                    button.onPress(null);
                    return;
                }
            }
        } else if (!(screen instanceof BackupConfirmScreen)) {
            lastBypassedScreen = null;
        }

        if (!VERIFY || mc.level == null || mc.player == null) {
            return;
        }
    }

    private static void takeShot(Minecraft mc, String fileName) {
        Screenshot.grab(mc.gameDirectory, fileName, mc.gameRenderer.mainRenderTarget(), 1, msg ->
                LOGGER.info("Saved dev verification screenshot {}: {}", fileName, msg.getString()));
    }
}
