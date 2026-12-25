package dev.melix.storagetags.client.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.melix.storagetags.StorageTagsNetwork.RemoveTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.SetTagPayload;
import dev.melix.storagetags.StorageTagsNetwork.TagRecord;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;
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

    public boolean isServerSynced() {
        return serverSynced;
    }

    public String getActiveScope() {
        return activeScope;
    }

    public void loadForCurrentWorld(Minecraft minecraft) {
        String scope = resolveScope(minecraft);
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

    public void applyServerSnapshot(Minecraft minecraft, java.util.List<TagRecord> records) {
        ensureLoaded(minecraft);
        serverSynced = true;
        tagsByDimension.clear();
        for (TagRecord r : records) {
            if (r.dimension() == null || r.dimension().isBlank() || r.itemId() == null || r.itemId().isBlank()) {
                continue;
            }
            tagsByDimension
                    .computeIfAbsent(r.dimension(), k -> new HashMap<>())
                    .put(r.pos().immutable(), new StorageTag(r.itemId(), r.colorRgb()));
        }
    }

    public void applyRemoteUpdate(Minecraft minecraft, String dimension, BlockPos pos,
                                  boolean present, String itemId, int colorRgb) {
        ensureLoaded(minecraft);
        if (present) {
            tagsByDimension
                    .computeIfAbsent(dimension, k -> new HashMap<>())
                    .put(pos.immutable(), new StorageTag(itemId, colorRgb));
        } else {
            Map<BlockPos, StorageTag> map = tagsByDimension.get(dimension);
            if (map != null && map.remove(pos) != null && map.isEmpty()) {
                tagsByDimension.remove(dimension);
            }
        }
    }

    public void setTag(Minecraft minecraft, Identifier dimensionId, BlockPos pos, StorageTag tag) {
        ensureLoaded(minecraft);
        String dimKey = dimensionId.toString();
        BlockPos immutable = pos.immutable();
        tagsByDimension.computeIfAbsent(dimKey, k -> new HashMap<>()).put(immutable, tag);
        if (serverSynced && ClientPlayNetworking.canSend(SetTagPayload.TYPE)) {
            ClientPlayNetworking.send(new SetTagPayload(dimKey, immutable, tag.itemId(), tag.colorRgb()));
        } else {
            save();
        }
    }

    public void removeTag(Minecraft minecraft, Identifier dimensionId, BlockPos pos) {
        ensureLoaded(minecraft);
        String dimKey = dimensionId.toString();
        BlockPos immutable = pos.immutable();
        Map<BlockPos, StorageTag> map = tagsByDimension.get(dimKey);
        if (map != null && map.remove(immutable) != null) {
            if (map.isEmpty()) {
                tagsByDimension.remove(dimKey);
            }
            if (serverSynced && ClientPlayNetworking.canSend(RemoveTagPayload.TYPE)) {
                ClientPlayNetworking.send(new RemoveTagPayload(dimKey, immutable));
            } else {
                save();
            }
        }
    }

    public void ensureLoaded(Minecraft minecraft) {
        if (activeScope == null) {
            loadForCurrentWorld(minecraft);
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

    private static String resolveScope(Minecraft minecraft) {
        IntegratedServer singleplayer = minecraft.getSingleplayerServer();
        if (singleplayer != null) {
            try {
                Path worldDir = singleplayer.getWorldPath(LevelResource.ROOT).normalize();
                Path folderName = worldDir.getFileName();
                if (folderName != null) {
                    return "sp_" + sanitize(folderName.toString());
                }
            } catch (Exception ignored) {
            }
            return "sp_" + sanitize(singleplayer.getWorldData().getLevelName());
        }
        ServerData serverData = minecraft.getCurrentServer();
        if (serverData != null && serverData.ip != null && !serverData.ip.isBlank()) {
            return "mp_" + sanitize(serverData.ip);
        }
        return "local_default";
    }

    private static String sanitize(String input) {
        String lower = input.toLowerCase(Locale.ROOT).trim();
        String cleaned = lower.replaceAll("[^a-z0-9._-]", "_");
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
