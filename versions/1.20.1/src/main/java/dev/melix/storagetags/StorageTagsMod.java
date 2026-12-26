package dev.melix.storagetags;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class StorageTagsMod implements ModInitializer {
    private static final double MAX_EDIT_DIST_SQ = 32.0D * 32.0D;
    private static final ServerTagStore SERVER_STORE = new ServerTagStore();

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTING.register(SERVER_STORE::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SERVER_STORE.clear());

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            if (ServerPlayNetworking.canSend(player, StorageTagsNetwork.SYNC_ALL_ID)) {
                ServerPlayNetworking.send(player, StorageTagsNetwork.SYNC_ALL_ID,
                        StorageTagsNetwork.encodeSyncAll(SERVER_STORE.snapshot()));
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(StorageTagsNetwork.SET_TAG_ID,
                (server, player, handler, buf, sender) -> {
                    String dim = buf.readString(128);
                    BlockPos pos = buf.readBlockPos();
                    String itemStr = buf.readString(128);
                    int rgb = buf.readInt() & 0x00FFFFFF;
                    server.execute(() -> handleSetTag(server, player, dim, pos, itemStr, rgb));
                });

        ServerPlayNetworking.registerGlobalReceiver(StorageTagsNetwork.REMOVE_TAG_ID,
                (server, player, handler, buf, sender) -> {
                    String dim = buf.readString(128);
                    BlockPos pos = buf.readBlockPos();
                    server.execute(() -> handleRemoveTag(server, player, dim, pos));
                });
    }

    private static void handleSetTag(MinecraftServer server, ServerPlayerEntity player,
                                     String dim, BlockPos pos, String itemStr, int rgb) {
        String playerDim = player.getWorld().getRegistryKey().getValue().toString();
        if (!playerDim.equals(dim) || !isWithinRange(player, pos) || !player.getWorld().isChunkLoaded(pos)) {
            return;
        }
        Identifier itemId = Identifier.tryParse(itemStr);
        if (itemId == null) {
            return;
        }
        Item item = Registries.ITEM.getOrEmpty(itemId).orElse(Items.AIR);
        if (item == Items.AIR) {
            return;
        }
        String canonicalItemId = Registries.ITEM.getId(item).toString();
        SERVER_STORE.setTag(playerDim, pos, canonicalItemId, rgb);
        broadcast(server, playerDim, pos.toImmutable(), true, canonicalItemId, rgb);
    }

    private static void handleRemoveTag(MinecraftServer server, ServerPlayerEntity player,
                                        String dim, BlockPos pos) {
        String playerDim = player.getWorld().getRegistryKey().getValue().toString();
        if (!playerDim.equals(dim) || !isWithinRange(player, pos)) {
            return;
        }
        if (SERVER_STORE.removeTag(playerDim, pos)) {
            broadcast(server, playerDim, pos.toImmutable(), false, "", 0);
        }
    }

    private static boolean isWithinRange(ServerPlayerEntity player, BlockPos pos) {
        double dx = (pos.getX() + 0.5D) - player.getX();
        double dy = (pos.getY() + 0.5D) - player.getY();
        double dz = (pos.getZ() + 0.5D) - player.getZ();
        return dx * dx + dy * dy + dz * dz <= MAX_EDIT_DIST_SQ;
    }

    private static void broadcast(MinecraftServer server, String dim, BlockPos pos,
                                  boolean present, String itemId, int colorRgb) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            if (ServerPlayNetworking.canSend(p, StorageTagsNetwork.TAG_UPDATE_ID)) {
                ServerPlayNetworking.send(p, StorageTagsNetwork.TAG_UPDATE_ID,
                        StorageTagsNetwork.encodeTagUpdate(dim, pos, present, itemId, colorRgb));
            }
        }
    }
}
