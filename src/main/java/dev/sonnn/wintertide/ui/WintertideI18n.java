package dev.sonnn.wintertide.ui;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Instant live multi-language dictionary for Wintertide's web UI and HUD widgets.
 * Supports one-click in-menu switching between Auto (Minecraft's active language),
 * Russian (ru_ru), English (en_us), Ukrainian (uk_ua), and German (de_de) without resource reloads.
 */
public final class WintertideI18n {
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();
    private static final Map<WintertideConfig.UiLanguage, Map<String, String>> DICTIONARIES =
            new EnumMap<>(WintertideConfig.UiLanguage.class);
    private static boolean loaded = false;

    private WintertideI18n() {}

    private static synchronized void ensureLoaded() {
        if (loaded) return;
        DICTIONARIES.put(WintertideConfig.UiLanguage.RU, loadLangJson("ru_ru"));
        DICTIONARIES.put(WintertideConfig.UiLanguage.EN, loadLangJson("en_us"));
        DICTIONARIES.put(WintertideConfig.UiLanguage.UK, loadLangJson("uk_ua"));
        DICTIONARIES.put(WintertideConfig.UiLanguage.DE, loadLangJson("de_de"));
        loaded = true;
    }

    private static Map<String, String> loadLangJson(String code) {
        String path = "/assets/wintertide/lang/" + code + ".json";
        try (InputStream in = WintertideI18n.class.getResourceAsStream(path)) {
            if (in == null) return Collections.emptyMap();
            Map<String, String> parsed = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), MAP_TYPE);
            return parsed != null ? parsed : Collections.emptyMap();
        } catch (Exception ignored) {
            return Collections.emptyMap();
        }
    }

    public static WintertideConfig.UiLanguage resolveActiveLanguage() {
        WintertideConfig.UiLanguage sel = ConfigManager.get().menu.language;
        if (sel != null && sel != WintertideConfig.UiLanguage.AUTO) {
            return sel;
        }
        Minecraft mc = Minecraft.getInstance();
        String mcCode = "en_us";
        if (mc != null && mc.getLanguageManager() != null && mc.getLanguageManager().getSelected() != null) {
            mcCode = mc.getLanguageManager().getSelected().toLowerCase(Locale.ROOT);
        }
        if (mcCode.startsWith("ru") || mcCode.startsWith("be") || mcCode.startsWith("kk")) {
            return WintertideConfig.UiLanguage.RU;
        }
        if (mcCode.startsWith("uk")) {
            return WintertideConfig.UiLanguage.UK;
        }
        if (mcCode.startsWith("de")) {
            return WintertideConfig.UiLanguage.DE;
        }
        return WintertideConfig.UiLanguage.EN;
    }

    public static String tr(String key) {
        ensureLoaded();
        WintertideConfig.UiLanguage lang = resolveActiveLanguage();
        Map<String, String> dict = DICTIONARIES.get(lang);
        if (dict != null) {
            String val = dict.get(key);
            if (val != null) return val;
        }
        // Fallback to RU or EN dictionary before Minecraft Component
        Map<String, String> en = DICTIONARIES.get(WintertideConfig.UiLanguage.EN);
        if (en != null && en.containsKey(key)) {
            return en.get(key);
        }
        return Component.translatable(key).getString();
    }

    public static String shortBadge(WintertideConfig.UiLanguage lang) {
        return switch (lang) {
            case AUTO -> "AUTO";
            case RU -> "RU";
            case EN -> "EN";
            case UK -> "UA";
            case DE -> "DE";
        };
    }

    public static WintertideConfig.UiLanguage nextLanguage(WintertideConfig.UiLanguage current) {
        WintertideConfig.UiLanguage[] vals = WintertideConfig.UiLanguage.values();
        int idx = current == null ? 0 : (current.ordinal() + 1) % vals.length;
        return vals[idx];
    }
}
