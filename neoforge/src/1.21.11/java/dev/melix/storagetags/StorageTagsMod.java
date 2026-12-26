package dev.melix.storagetags;

import dev.melix.storagetags.StorageTagsNetwork.RemoveTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SetTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SyncAllPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagUpdatePayload;
import dev.melix.storagetags.client.StorageTagsClient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * NeoForge entrypoint for Storage Tags.
 */
@Mod("storagetags")
public final class StorageTagsMod {
    private static final double MAX_EDIT_DIST_SQ = 32.0D * 32.0D;
    private static final ServerTagStore SERVER_STORE = new ServerTagStore();

    public StorageTagsMod(IEventBus modBus) {
        modBus.addListener(this::onRegisterPayloads);

        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> SERVER_STORE.load(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> SERVER_STORE.clear());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player
                    && player.connection.hasChannel(SyncAllPayload.TYPE)) {
                PacketDistributor.sendToPlayer(player, new SyncAllPayload(SERVER_STORE.snapshot()));
            }
        });

        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            StorageTagsClient.init(modBus);
        }
    }

    private void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        StorageTagsNetwork.registerPayloads(
                event,
                StorageTagsMod::handleSetTag,
                StorageTagsMod::handleRemoveTag,
                (payload, ctx) -> {
                    if (FMLEnvironment.getDist() == Dist.CLIENT) {
                        StorageTagsClient.onSyncAll(payload, ctx);
                    }
                },
                (payload, ctx) -> {
                    if (FMLEnvironment.getDist() == Dist.CLIENT) {
                        StorageTagsClient.onTagUpdate(payload, ctx);
                    }
                }
        );
    }

    private static void handleSetTag(SetTagPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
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
        String canonicalItemId = (item == Items.AIR) ? "minecraft:air" : BuiltInRegistries.ITEM.getKey(item).toString();
        int rgb = payload.colorRgb() & 0x00FFFFFF;

        SERVER_STORE.setTag(playerDim, pos, canonicalItemId, rgb);
        broadcast(server, new TagUpdatePayload(playerDim, pos.immutable(), true, canonicalItemId, rgb));
    }

    private static void handleRemoveTag(RemoveTagPayload payload, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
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
            if (p.connection.hasChannel(TagUpdatePayload.TYPE)) {
                PacketDistributor.sendToPlayer(p, update);
            }
        }
    }
}
