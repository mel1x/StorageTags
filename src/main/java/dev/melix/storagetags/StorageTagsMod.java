package dev.melix.storagetags;

import dev.melix.storagetags.StorageTagsNetwork.RemoveTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SetTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SyncAllPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagUpdatePayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Common/server entrypoint: registers Storage Tags sync packets and keeps shared tags
 * persisted per server world so every player with the mod sees the same tags in real time.
 */
public final class StorageTagsMod implements ModInitializer {
    private static final double MAX_EDIT_DIST_SQ = 32.0D * 32.0D;
    private static final ServerTagStore SERVER_STORE = new ServerTagStore();

    @Override
    public void onInitialize() {
        StorageTagsNetwork.registerTypes();

        ServerLifecycleEvents.SERVER_STARTING.register(SERVER_STORE::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SERVER_STORE.clear());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (ServerPlayNetworking.canSend(player, SyncAllPayload.TYPE)) {
                ServerPlayNetworking.send(player, new SyncAllPayload(SERVER_STORE.snapshot()));
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(SetTagPayload.TYPE, (payload, context) ->
                context.server().execute(() -> handleSetTag(context.server(), context.player(), payload)));

        ServerPlayNetworking.registerGlobalReceiver(RemoveTagPayload.TYPE, (payload, context) ->
                context.server().execute(() -> handleRemoveTag(context.server(), context.player(), payload)));
    }

    private static void handleSetTag(MinecraftServer server, ServerPlayer player, SetTagPayload payload) {
        String playerDim = player.level().dimension().identifier().toString();
        if (!playerDim.equals(payload.dimension())) {
            return;
        }
        BlockPos pos = payload.pos();
        if (!isWithinRange(player, pos) || !player.level().hasChunkAt(pos)) {
            return;
        }
        Identifier itemId = Identifier.tryParse(payload.itemId());
        if (itemId == null) {
            return;
        }
        Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(Items.AIR);
        if (item == Items.AIR) {
            return;
        }
        String canonicalItemId = BuiltInRegistries.ITEM.getKey(item).toString();
        int rgb = payload.colorRgb() & 0x00FFFFFF;

        SERVER_STORE.setTag(playerDim, pos, canonicalItemId, rgb);
        broadcast(server, new TagUpdatePayload(playerDim, pos.immutable(), true, canonicalItemId, rgb));
    }

    private static void handleRemoveTag(MinecraftServer server, ServerPlayer player, RemoveTagPayload payload) {
        String playerDim = player.level().dimension().identifier().toString();
        if (!playerDim.equals(payload.dimension())) {
            return;
        }
        BlockPos pos = payload.pos();
        if (!isWithinRange(player, pos)) {
            return;
        }
        if (SERVER_STORE.removeTag(playerDim, pos)) {
            broadcast(server, new TagUpdatePayload(playerDim, pos.immutable(), false, "", 0));
        }
    }

    private static boolean isWithinRange(ServerPlayer player, BlockPos pos) {
        double dx = (pos.getX() + 0.5D) - player.getX();
        double dy = (pos.getY() + 0.5D) - player.getY();
        double dz = (pos.getZ() + 0.5D) - player.getZ();
        return dx * dx + dy * dy + dz * dz <= MAX_EDIT_DIST_SQ;
    }

    private static void broadcast(MinecraftServer server, TagUpdatePayload update) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, TagUpdatePayload.TYPE)) {
                ServerPlayNetworking.send(p, update);
            }
        }
    }
}
