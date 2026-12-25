package dev.melix.storagetags;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.melix.storagetags.StorageTagsNetwork.TagRecord;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Authoritative server-side tag storage saved inside the world folder at {@code <world>/storagetags/tags.json}.
 * Automatically migrates legacy client singleplayer tags on first load if no server file exists yet.
 */
public final class ServerTagStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("StorageTags");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type FILE_TYPE = new TypeToken<Map<String, Map<String, TagEntry>>>() {}.getType();

    private final Map<String, Map<BlockPos, TagEntry>> tagsByDimension = new HashMap<>();
    private Path storageFile;

    public synchronized void load(MinecraftServer server) {
        tagsByDimension.clear();
        Path worldDir = server.getWorldPath(LevelResource.ROOT).normalize();
        storageFile = worldDir.resolve("storagetags").resolve("tags.json");

        Path source = storageFile;
        boolean migrated = false;
        if (!Files.exists(source) && !server.isDedicatedServer()) {
            // Migrate existing singleplayer client tags seamlessly on first launch.
            Path folderName = worldDir.getFileName();
            if (folderName != null) {
                String scope = "sp_" + sanitize(folderName.toString());
                Path legacy = FabricLoader.getInstance()
                        .getConfigDir()
                        .resolve("storagetags")
                        .resolve("tags")
                        .resolve(scope + ".json");
                if (Files.exists(legacy)) {
                    source = legacy;
                    migrated = true;
                }
            }
        }

        if (!Files.exists(source)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(source, StandardCharsets.UTF_8)) {
            Map<String, Map<String, TagEntry>> raw = GSON.fromJson(reader, FILE_TYPE);
            if (raw != null) {
                for (Map.Entry<String, Map<String, TagEntry>> dimEntry : raw.entrySet()) {
                    if (dimEntry.getValue() == null) {
                        continue;
                    }
                    Map<BlockPos, TagEntry> posMap = new HashMap<>();
                    for (Map.Entry<String, TagEntry> e : dimEntry.getValue().entrySet()) {
                        BlockPos pos = parsePos(e.getKey());
                        TagEntry val = e.getValue();
                        if (pos == null || val == null || val.item == null || val.item.isBlank()) {
                            continue;
                        }
                        int rgb = parseHex(val.color, 0xD93838);
                        posMap.put(pos, new TagEntry(val.item, formatHex(rgb)));
                    }
                    if (!posMap.isEmpty()) {
                        tagsByDimension.put(dimEntry.getKey(), posMap);
                    }
                }
            }
            if (migrated && !tagsByDimension.isEmpty()) {
                LOGGER.info("Migrated legacy singleplayer Storage Tags into {}", storageFile);
                save();
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to load server Storage Tags from {}", source, e);
        }
    }

    public synchronized void clear() {
        tagsByDimension.clear();
        storageFile = null;
    }

    public synchronized void setTag(String dimension, BlockPos pos, String itemId, int colorRgb) {
        if (dimension == null || dimension.isBlank() || pos == null || itemId == null || itemId.isBlank()) {
            return;
        }
        tagsByDimension
                .computeIfAbsent(dimension, k -> new HashMap<>())
                .put(pos.immutable(), new TagEntry(itemId, formatHex(colorRgb & 0x00FFFFFF)));
        save();
    }

    public synchronized boolean removeTag(String dimension, BlockPos pos) {
        if (dimension == null || pos == null) {
            return false;
        }
        Map<BlockPos, TagEntry> map = tagsByDimension.get(dimension);
        if (map == null || map.remove(pos) == null) {
            return false;
        }
        if (map.isEmpty()) {
            tagsByDimension.remove(dimension);
        }
        save();
        return true;
    }

    public synchronized List<TagRecord> snapshot() {
        List<TagRecord> list = new ArrayList<>();
        for (Map.Entry<String, Map<BlockPos, TagEntry>> dimEntry : tagsByDimension.entrySet()) {
            String dim = dimEntry.getKey();
            for (Map.Entry<BlockPos, TagEntry> tagEntry : dimEntry.getValue().entrySet()) {
                TagEntry val = tagEntry.getValue();
                list.add(new TagRecord(dim, tagEntry.getKey(), val.item, parseHex(val.color, 0xD93838)));
            }
        }
        return list;
    }

    private void save() {
        if (storageFile == null) {
            return;
        }
        try {
            if (tagsByDimension.isEmpty()) {
                Files.deleteIfExists(storageFile);
                return;
            }
            Files.createDirectories(storageFile.getParent());
            Map<String, Map<String, TagEntry>> raw = new LinkedHashMap<>();
            for (Map.Entry<String, Map<BlockPos, TagEntry>> dimEntry : tagsByDimension.entrySet()) {
                Map<String, TagEntry> serialized = new LinkedHashMap<>();
                for (Map.Entry<BlockPos, TagEntry> tagEntry : dimEntry.getValue().entrySet()) {
                    BlockPos pos = tagEntry.getKey();
                    serialized.put(pos.getX() + "," + pos.getY() + "," + pos.getZ(), tagEntry.getValue());
                }
                if (!serialized.isEmpty()) {
                    raw.put(dimEntry.getKey(), serialized);
                }
            }
            Path temp = storageFile.resolveSibling(storageFile.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(raw, writer);
            }
            moveAtomically(temp, storageFile);
        } catch (IOException e) {
            LOGGER.warn("Failed to save server Storage Tags to {}", storageFile, e);
        }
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

    private static String formatHex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0x00FFFFFF);
    }

    private static int parseHex(String hex, int fallback) {
        if (hex == null) {
            return fallback;
        }
        String clean = hex.startsWith("#") ? hex.substring(1) : hex;
        if (clean.length() != 6) {
            return fallback;
        }
        try {
            return Integer.parseInt(clean, 16) & 0x00FFFFFF;
        } catch (NumberFormatException ignored) {
            return fallback;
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
