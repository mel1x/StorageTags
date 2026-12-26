package dev.melix.storagetags;

import dev.melix.storagetags.StorageTagsNetwork.RemoveTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SetTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SyncAllPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagUpdatePayload;
import dev.melix.storagetags.client.StorageTagsClient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("storagetags")
public final class StorageTagsMod {
    private static final double MAX_EDIT_DIST_SQ = 32.0D * 32.0D;
    private static final ServerTagStore SERVER_STORE = new ServerTagStore();

    public StorageTagsMod(FMLJavaModLoadingContext context) {
        StorageTagsNetwork.register(
                StorageTagsMod::handleSetTag,
                StorageTagsMod::handleRemoveTag,
                (payload, ctx) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        StorageTagsClient.onSyncAll(payload);
                    }
                },
                (payload, ctx) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        StorageTagsClient.onTagUpdate(payload);
                    }
                }
        );

        MinecraftForge.EVENT_BUS.addListener((ServerStartingEvent event) -> SERVER_STORE.load(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> SERVER_STORE.clear());
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player
                    && StorageTagsNetwork.CHANNEL.isRemotePresent(player.connection.getConnection())) {
                StorageTagsNetwork.sendToPlayer(player, new SyncAllPayload(SERVER_STORE.snapshot()));
            }
        });

        if (FMLEnvironment.dist == Dist.CLIENT) {
            StorageTagsClient.init(context);
        }
    }

    private static void handleSetTag(SetTagPayload payload, CustomPayloadEvent.Context ctx) {
        ServerPlayer player = ctx.getSender();
        if (player == null) return;
        MinecraftServer server = player.level().getServer();
        String playerDim = player.level().dimension().location().toString();
        if (!playerDim.equals(payload.dimension())) return;
        BlockPos pos = payload.pos();
        if (!isWithinRange(player, pos) || !player.level().hasChunkAt(pos)) return;
        ResourceLocation itemId = ResourceLocation.tryParse(payload.itemId());
        if (itemId == null) return;
        Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(Items.AIR);
        String canonicalItemId = (item == Items.AIR) ? "minecraft:air" : BuiltInRegistries.ITEM.getKey(item).toString();
        int rgb = payload.colorRgb() & 0x00FFFFFF;

        SERVER_STORE.setTag(playerDim, pos, canonicalItemId, rgb);
        broadcast(server, new TagUpdatePayload(playerDim, pos.immutable(), true, canonicalItemId, rgb));
    }

    private static void handleRemoveTag(RemoveTagPayload payload, CustomPayloadEvent.Context ctx) {
        ServerPlayer player = ctx.getSender();
        if (player == null) return;
        MinecraftServer server = player.level().getServer();
        String playerDim = player.level().dimension().location().toString();
        if (!playerDim.equals(payload.dimension())) return;
        BlockPos pos = payload.pos();
        if (!isWithinRange(player, pos)) return;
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
            if (StorageTagsNetwork.CHANNEL.isRemotePresent(p.connection.getConnection())) {
                StorageTagsNetwork.sendToPlayer(p, update);
            }
        }
    }
}
