package dev.sonnn.wintertide.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ConfigManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("Wintertide/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir().resolve("wintertide");
    private static final Path CONFIG_FILE = CONFIG_DIR.resolve("wintertide.json");

    private static WintertideConfig instance = new WintertideConfig();

    private ConfigManager() {}

    public static WintertideConfig get() {
        return instance;
    }

    public static Path getConfigDir() {
        return CONFIG_DIR;
    }

    public static Path getMusicDir() {
        return CONFIG_DIR.resolve("music");
    }

    public static void load() {
        try {
            Files.createDirectories(CONFIG_DIR);
            if (Files.exists(CONFIG_FILE)) {
                String json = Files.readString(CONFIG_FILE, StandardCharsets.UTF_8);
                WintertideConfig loaded = GSON.fromJson(json, WintertideConfig.class);
                if (loaded != null) {
                    ensureSubObjects(loaded);
                    instance = loaded;
                }
            } else {
                save();
            }
        } catch (Exception e) {
            LOGGER.error("Failed to load Wintertide config, using defaults", e);
            instance = new WintertideConfig();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_DIR);
            String json = GSON.toJson(instance);
            Files.writeString(CONFIG_FILE, json, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save Wintertide config", e);
        }
    }

    public static void resetToDefaults() {
        instance = new WintertideConfig();
        save();
    }

    private static void ensureSubObjects(WintertideConfig cfg) {
        if (cfg.snow == null) cfg.snow = new WintertideConfig.SnowSettings();
        if (cfg.music == null) cfg.music = new WintertideConfig.MusicSettings();
        if (cfg.tone == null) cfg.tone = new WintertideConfig.ToneSettings();
        if (cfg.ui == null) cfg.ui = new WintertideConfig.InterfaceSettings();
        if (cfg.events == null) cfg.events = new WintertideConfig.EventsSettings();
        if (cfg.menu == null) cfg.menu = new WintertideConfig.MenuAppearanceSettings();
        if (cfg.globalPreset == null) cfg.globalPreset = WintertideConfig.GlobalPreset.BALANCED;
        if (cfg.snow.preset == null) cfg.snow.preset = WintertideConfig.SnowPreset.COZY;
        if (cfg.tone.preset == null) cfg.tone.preset = WintertideConfig.TonePreset.FROSTY_MORNING;
        if (cfg.ui.hudStyle == null) cfg.ui.hudStyle = WintertideConfig.HudStyle.FROST_GLASS;
        if (cfg.ui.inventoryStyle == null) cfg.ui.inventoryStyle = WintertideConfig.HudStyle.FROST_GLASS;
        if (cfg.menu.theme == null) cfg.menu.theme = WintertideConfig.MenuTheme.MIDNIGHT_FROST;
        if (cfg.menu.language == null) cfg.menu.language = WintertideConfig.UiLanguage.AUTO;
        if (cfg.configVersion < 2) {
            cfg.snow.snowCoverRelief = true;
            cfg.snow.snowCoverShoreIce = true;
            cfg.configVersion = 2;
        }
        if (cfg.configVersion < 3) {
            cfg.configVersion = 3;
        }
        if (cfg.music.widgetCorner == null) cfg.music.widgetCorner = WintertideConfig.WidgetCorner.TOP_RIGHT;
        if (cfg.music.disabledBuiltInTracks == null) cfg.music.disabledBuiltInTracks = new java.util.ArrayList<>();
        if (cfg.music.activePlaylist == null || cfg.music.activePlaylist.isBlank()) cfg.music.activePlaylist = "default";
        if (cfg.events.countdownCorner == null) cfg.events.countdownCorner = WintertideConfig.WidgetCorner.TOP_LEFT;
    }
}
