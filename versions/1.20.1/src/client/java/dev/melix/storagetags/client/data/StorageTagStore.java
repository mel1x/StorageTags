package dev.melix.storagetags.client.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.melix.storagetags.StorageTagsNetwork;
import dev.melix.storagetags.StorageTagsNetwork.TagRecord;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StorageTagStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("StorageTags");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type FILE_TYPE = new TypeToken<Map<String, Map<String, TagEntry>>>() {}.getType();
    private static final StorageTagStore INSTANCE = new StorageTagStore();

    private final Path tagsDir = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("storagetags")
            .resolve("tags");

    private final Map<String, Map<BlockPos, StorageTag>> tagsByDimension = new HashMap<>();
    private String activeScope;
    private boolean serverSynced;

    private StorageTagStore() {
    }

    public static StorageTagStore get() {
        return INSTANCE;
    }

    public void loadForCurrentWorld(MinecraftClient client) {
        String scope = resolveScope(client);
        if (scope.equals(activeScope)) {
            return;
        }
        activeScope = scope;
        serverSynced = false;
        tagsByDimension.clear();

        Path file = scopeFile(scope);
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, Map<String, TagEntry>> raw = GSON.fromJson(reader, FILE_TYPE);
            if (raw == null) {
                return;
            }
            for (Map.Entry<String, Map<String, TagEntry>> dimEntry : raw.entrySet()) {
                Map<BlockPos, StorageTag> posMap = new HashMap<>();
                if (dimEntry.getValue() != null) {
                    for (Map.Entry<String, TagEntry> tagEntry : dimEntry.getValue().entrySet()) {
                        BlockPos pos = parsePos(tagEntry.getKey());
                        TagEntry value = tagEntry.getValue();
                        if (pos == null || value == null || value.item == null || value.item.isBlank()) {
                            continue;
                        }
                        Integer color = StorageTag.parseHex(value.color);
                        posMap.put(pos, new StorageTag(value.item, color != null ? color : 0xD93838));
                    }
                }
                if (!posMap.isEmpty()) {
                    tagsByDimension.put(dimEntry.getKey(), posMap);
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to load storage tags for scope {} from {}", scope, file, e);
        }
    }

    public void unload() {
        activeScope = null;
        serverSynced = false;
        tagsByDimension.clear();
    }

    public StorageTag getTag(Identifier dimensionId, BlockPos pos) {
        if (dimensionId == null || pos == null) {
            return null;
        }
        Map<BlockPos, StorageTag> map = tagsByDimension.get(dimensionId.toString());
        return map == null ? null : map.get(pos);
    }

    public Map<BlockPos, StorageTag> getTagsInDimension(Identifier dimensionId) {
        if (dimensionId == null) {
            return Collections.emptyMap();
        }
        Map<BlockPos, StorageTag> map = tagsByDimension.get(dimensionId.toString());
        return map == null ? Collections.emptyMap() : map;
    }

    public void applyServerSnapshot(MinecraftClient client, List<TagRecord> records) {
        ensureLoaded(client);
        serverSynced = true;
        tagsByDimension.clear();
        for (TagRecord r : records) {
            if (r.dimension() == null || r.dimension().isBlank() || r.itemId() == null || r.itemId().isBlank()) {
                continue;
            }
            tagsByDimension
                    .computeIfAbsent(r.dimension(), k -> new HashMap<>())
                    .put(r.pos().toImmutable(), new StorageTag(r.itemId(), r.colorRgb()));
        }
    }

    public void applyRemoteUpdate(MinecraftClient client, String dimension, BlockPos pos,
                                  boolean present, String itemId, int colorRgb) {
        ensureLoaded(client);
        if (present) {
            tagsByDimension
                    .computeIfAbsent(dimension, k -> new HashMap<>())
                    .put(pos.toImmutable(), new StorageTag(itemId, colorRgb));
        } else {
            Map<BlockPos, StorageTag> map = tagsByDimension.get(dimension);
            if (map != null && map.remove(pos) != null && map.isEmpty()) {
                tagsByDimension.remove(dimension);
            }
        }
    }

    public void setTag(MinecraftClient client, Identifier dimensionId, BlockPos pos, StorageTag tag) {
        ensureLoaded(client);
        String dimKey = dimensionId.toString();
        BlockPos immutable = pos.toImmutable();
        tagsByDimension.computeIfAbsent(dimKey, k -> new HashMap<>()).put(immutable, tag);
        if (serverSynced && ClientPlayNetworking.canSend(StorageTagsNetwork.SET_TAG_ID)) {
            ClientPlayNetworking.send(StorageTagsNetwork.SET_TAG_ID,
                    StorageTagsNetwork.encodeSetTag(dimKey, immutable, tag.itemId(), tag.colorRgb()));
        } else {
            save();
        }
    }

    public void removeTag(MinecraftClient client, Identifier dimensionId, BlockPos pos) {
        ensureLoaded(client);
        String dimKey = dimensionId.toString();
        BlockPos immutable = pos.toImmutable();
        Map<BlockPos, StorageTag> map = tagsByDimension.get(dimKey);
        if (map != null && map.remove(immutable) != null) {
            if (map.isEmpty()) {
                tagsByDimension.remove(dimKey);
            }
            if (serverSynced && ClientPlayNetworking.canSend(StorageTagsNetwork.REMOVE_TAG_ID)) {
                ClientPlayNetworking.send(StorageTagsNetwork.REMOVE_TAG_ID,
                        StorageTagsNetwork.encodeRemoveTag(dimKey, immutable));
            } else {
                save();
            }
        }
    }

    public void ensureLoaded(MinecraftClient client) {
        if (activeScope == null) {
            loadForCurrentWorld(client);
        }
    }

    private void save() {
        if (activeScope == null) {
            return;
        }
        Path file = scopeFile(activeScope);
        try {
            if (tagsByDimension.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(tagsDir);
            Map<String, Map<String, TagEntry>> raw = new LinkedHashMap<>();
            for (Map.Entry<String, Map<BlockPos, StorageTag>> dimEntry : tagsByDimension.entrySet()) {
                Map<String, TagEntry> serialized = new LinkedHashMap<>();
                for (Map.Entry<BlockPos, StorageTag> tagEntry : dimEntry.getValue().entrySet()) {
                    BlockPos pos = tagEntry.getKey();
                    StorageTag tag = tagEntry.getValue();
                    serialized.put(pos.getX() + "," + pos.getY() + "," + pos.getZ(),
                            new TagEntry(tag.itemId(), tag.colorHex()));
                }
                if (!serialized.isEmpty()) {
                    raw.put(dimEntry.getKey(), serialized);
                }
            }
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(raw, writer);
            }
            moveAtomically(temp, file);
        } catch (IOException e) {
            LOGGER.warn("Failed to save storage tags for scope {} to {}", activeScope, file, e);
        }
    }

    private Path scopeFile(String scope) {
        return tagsDir.resolve(scope + ".json");
    }

    private static String resolveScope(MinecraftClient client) {
        IntegratedServer singleplayer = client.getServer();
        if (singleplayer != null) {
            try {
                Path worldDir = singleplayer.getSavePath(WorldSavePath.ROOT).normalize();
                Path folderName = worldDir.getFileName();
                if (folderName != null) {
                    return "sp_" + sanitize(folderName.toString());
                }
            } catch (Exception ignored) {
            }
            return "sp_" + sanitize(singleplayer.getSaveProperties().getLevelName());
        }
        ServerInfo info = client.getCurrentServerEntry();
        if (info != null && info.address != null && !info.address.isBlank()) {
            return "mp_" + sanitize(info.address);
        }
        return "local_default";
    }

    private static String sanitize(String input) {
        String cleaned = input.toLowerCase(Locale.ROOT).trim().replaceAll("[^a-z0-9._-]", "_");
        if (cleaned.isEmpty()) {
            return "unknown";
        }
        return cleaned.length() > 80 ? cleaned.substring(0, 80) : cleaned;
    }

    private static BlockPos parsePos(String key) {
        if (key == null) {
            return null;
        }
        String[] parts = key.split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new BlockPos(
                    Integer.parseInt(parts[0].trim()),
                    Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[2].trim())
            );
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static final class TagEntry {
        final String item;
        final String color;

        TagEntry(String item, String color) {
            this.item = item;
            this.color = color;
        }
    }
}
