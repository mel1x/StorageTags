package dev.melix.storagetags.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class StorageTagsConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("StorageTags");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final StorageTagsConfig INSTANCE = new StorageTagsConfig();

    private final Path configPath = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("storagetags")
            .resolve("config.json");

    private boolean enabled = true;
    private boolean rotateWithLid = true;
    private int scalePercent = 110;
    private int renderDistance = 72;
    private boolean fullbright = true;
    private int lastColorRgb = 0xD93838;

    private StorageTagsConfig() {
    }

    public static StorageTagsConfig get() {
        return INSTANCE;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isRotateWithLid() {
        return rotateWithLid;
    }

    public void setRotateWithLid(boolean rotateWithLid) {
        this.rotateWithLid = rotateWithLid;
    }

    public int getScalePercent() {
        return scalePercent;
    }

    public void setScalePercent(int scalePercent) {
        this.scalePercent = Math.max(25, Math.min(200, scalePercent));
    }

    public float getScaleMultiplier() {
        return scalePercent / 100.0F;
    }

    public int getRenderDistance() {
        return renderDistance;
    }

    public void setRenderDistance(int renderDistance) {
        this.renderDistance = Math.max(8, Math.min(512, renderDistance));
    }

    public boolean isFullbright() {
        return fullbright;
    }

    public void setFullbright(boolean fullbright) {
        this.fullbright = fullbright;
    }

    public int getLastColorRgb() {
        return lastColorRgb;
    }

    public void setLastColorRgb(int lastColorRgb) {
        this.lastColorRgb = lastColorRgb & 0x00FFFFFF;
    }

    public void load() {
        if (!Files.exists(configPath)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            Data data = GSON.fromJson(reader, Data.class);
            if (data != null) {
                enabled = data.enabled;
                rotateWithLid = data.rotateWithLid;
                setScalePercent(data.scalePercent);
                setRenderDistance(data.renderDistance);
                fullbright = data.fullbright;
                lastColorRgb = parseRgb(data.lastColor, 0xD93838);
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to load StorageTags config from {}", configPath, e);
        }
    }

    public void save() {
        try {
            Files.createDirectories(configPath.getParent());
            Path temp = configPath.resolveSibling(configPath.getFileName() + ".tmp");
            Data data = new Data();
            data.enabled = enabled;
            data.rotateWithLid = rotateWithLid;
            data.scalePercent = scalePercent;
            data.renderDistance = renderDistance;
            data.fullbright = fullbright;
            data.lastColor = String.format("#%06X", lastColorRgb & 0x00FFFFFF);
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            moveAtomically(temp, configPath);
        } catch (IOException e) {
            LOGGER.warn("Failed to save StorageTags config to {}", configPath, e);
        }
    }

    private static int parseRgb(String hex, int fallback) {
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

    private static final class Data {
        boolean enabled = true;
        boolean rotateWithLid = true;
        int scalePercent = 110;
        int renderDistance = 72;
        boolean fullbright = true;
        String lastColor = "#D93838";
    }
}
