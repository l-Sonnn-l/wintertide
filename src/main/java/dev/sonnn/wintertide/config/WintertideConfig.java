package dev.sonnn.wintertide.config;

import java.util.ArrayList;
import java.util.List;

/**
 * Full client configuration for Wintertide.
 * Every feature has an explicit enable/disable toggle and human-readable presets.
 */
public class WintertideConfig {

    public int configVersion = 3;

    /** Whether the first-launch onboarding setup screen has been completed or skipped. */
    public boolean onboardingCompleted = false;

    /** Master switch for the entire mod. */
    public boolean modEnabled = true;

    /** Active global profile preset. */
    public GlobalPreset globalPreset = GlobalPreset.BALANCED;

    public SnowSettings snow = new SnowSettings();
    public MusicSettings music = new MusicSettings();
    public ToneSettings tone = new ToneSettings();
    public InterfaceSettings ui = new InterfaceSettings();
    public EventsSettings events = new EventsSettings();
    public MenuAppearanceSettings menu = new MenuAppearanceSettings();

    public enum OnboardingProfile {
        LIGHT,
        BALANCED,
        FULL_IMMERSION
    }

    public enum SnowPreset {
        LIGHT,
        COZY,
        HEAVY,
        BLIZZARD,
        CUSTOM
    }

    public enum TonePreset {
        FROSTY_MORNING,
        COZY_EVENING,
        WINTER_TALE,
        ARCTIC,
        OFF,
        CUSTOM
    }

    public enum HudStyle {
        FROST_GLASS,
        NEW_YEAR,
        PIXEL_ART,
        VANILLA
    }

    public enum MenuTheme {
        MIDNIGHT_FROST,
        NEW_YEAR_SANTA,
        AURORA_NIGHT,
        OBSIDIAN_ICE,
        LIGHT_FROST
    }

    public enum UiLanguage {
        AUTO,
        RU,
        EN,
        UK,
        DE
    }

    public enum WidgetCorner {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    public static class SnowSettings {
        public boolean enabled = true;
        public SnowPreset preset = SnowPreset.COZY;

        /** Falling snow parameters (0.0 - 2.0 normalized or direct ranges). */
        public float amount = 0.90f;       // 0.05 .. 2.0
        public float density = 0.95f;      // 0.1 .. 2.0
        public int renderDistance = 32;    // 10 .. 64 blocks
        public float fallSpeed = 0.70f;    // 0.2 .. 2.0
        public float windStrength = 0.45f; // 0.0 .. 1.5
        public float flakeSize = 1.05f;    // 0.5 .. 2.0

        /** Dynamic weather transitions (clear -> light -> snowfall -> blizzard). */
        public boolean dynamicSnow = true;
        public int dynamicCycleMinutes = 5; // 1 .. 30 min

        /** Client-side full-world snow cover across all loaded chunks & Voxy LODs (OFF by default). */
        public boolean worldSnowCover = false;
        public boolean snowCoverRelief = true;
        public boolean snowCoverShoreIce = true;
        public boolean snowCoverTintFoliage = true;

        public void applyPreset(SnowPreset newPreset) {
            this.preset = newPreset;
            switch (newPreset) {
                case LIGHT -> {
                    this.amount = 0.35f;
                    this.density = 0.45f;
                    this.renderDistance = 26;
                    this.fallSpeed = 0.45f;
                    this.windStrength = 0.18f;
                    this.flakeSize = 0.90f;
                }
                case COZY -> {
                    this.amount = 0.90f;
                    this.density = 0.95f;
                    this.renderDistance = 32;
                    this.fallSpeed = 0.70f;
                    this.windStrength = 0.45f;
                    this.flakeSize = 1.05f;
                }
                case HEAVY -> {
                    this.amount = 1.50f;
                    this.density = 1.45f;
                    this.renderDistance = 38;
                    this.fallSpeed = 1.05f;
                    this.windStrength = 0.80f;
                    this.flakeSize = 1.18f;
                }
                case BLIZZARD -> {
                    this.amount = 1.95f;
                    this.density = 1.90f;
                    this.renderDistance = 36;
                    this.fallSpeed = 1.50f;
                    this.windStrength = 1.35f;
                    this.flakeSize = 1.28f;
                }
                case CUSTOM -> {
                    // Keep user values
                }
            }
        }
    }

    public static class MusicSettings {
        public boolean enabled = true;
        public boolean replaceVanillaMusic = true;
        public float volume = 0.70f;       // 0.0 .. 1.0
        public boolean shuffle = true;
        public boolean loopPlaylist = true;
        public int silenceDelaySeconds = 12; // 0 .. 120

        /** On-screen Apple-style now-playing widget (OFF by default). */
        public boolean showPlayerWidget = false;
        public WidgetCorner widgetCorner = WidgetCorner.TOP_RIGHT;

        /** Winter ambient sounds & footsteps crunch (OFF by default). */
        public boolean ambientSounds = false;
        public float ambientVolume = 0.50f;
        public boolean snowCrunchFootsteps = false;

        /** External platform downloader (yt-dlp) opt-in for Modrinth compliance. */
        public boolean allowExternalDownloader = false;
        public String customYtDlpPath = "";

        public String activePlaylist = "default";
        public List<String> disabledBuiltInTracks = new ArrayList<>();
    }

    public static class ToneSettings {
        public boolean enabled = true;
        public TonePreset preset = TonePreset.FROSTY_MORNING;

        public float intensity = 0.45f;     // 0.0 .. 1.0
        public float temperature = -0.25f;  // -1.0 (cold blue) .. +1.0 (warm gold)
        public float saturation = 0.92f;    // 0.5 .. 1.4
        public float contrast = 1.04f;      // 0.8 .. 1.3
        public float winterFogStrength = 0.25f; // 0.0 .. 1.0
        public boolean respectIrisShaders = true;

        public void applyPreset(TonePreset newPreset) {
            this.preset = newPreset;
            switch (newPreset) {
                case FROSTY_MORNING -> {
                    this.enabled = true;
                    this.intensity = 0.45f;
                    this.temperature = -0.28f;
                    this.saturation = 0.92f;
                    this.contrast = 1.04f;
                    this.winterFogStrength = 0.25f;
                }
                case COZY_EVENING -> {
                    this.enabled = true;
                    this.intensity = 0.50f;
                    this.temperature = 0.22f;
                    this.saturation = 1.05f;
                    this.contrast = 1.06f;
                    this.winterFogStrength = 0.20f;
                }
                case WINTER_TALE -> {
                    this.enabled = true;
                    this.intensity = 0.60f;
                    this.temperature = -0.15f;
                    this.saturation = 1.08f;
                    this.contrast = 1.08f;
                    this.winterFogStrength = 0.35f;
                }
                case ARCTIC -> {
                    this.enabled = true;
                    this.intensity = 0.75f;
                    this.temperature = -0.55f;
                    this.saturation = 0.80f;
                    this.contrast = 1.12f;
                    this.winterFogStrength = 0.50f;
                }
                case OFF -> {
                    this.enabled = false;
                }
                case CUSTOM -> {
                    // Keep user values
                }
            }
        }
    }

    public static class InterfaceSettings {
        public boolean customTitleScreen = true;
        public boolean titleScreenSnow = true;
        public HudStyle hudStyle = HudStyle.FROST_GLASS;
        public HudStyle inventoryStyle = HudStyle.FROST_GLASS;
    }

    public static class EventsSettings {
        /** Core seasonal effects. */
        public boolean breathVapor = true;
        public boolean breathVaporOtherEntities = false;

        public boolean auroraBorealis = true;
        public float auroraIntensity = 0.75f;
        public int auroraPrimaryColor = 0xFF3EF0C2;
        public int auroraSecondaryColor = 0xFF7B61FF;

        public boolean snowFootprints = true;
        public int footprintLifetimeSeconds = 12;

        public boolean screenFreezeInBlizzard = true;
        public float screenFreezeIntensity = 0.70f;

        /** Cozy indoor/fire warmth contrast (ON by default as requested). */
        public boolean cozyWarmthEffect = true;

        /** Optional festive extras (OFF by default as requested). */
        public boolean spruceGarlands = false;
        public boolean santaHats = false;
        public boolean festiveFireworks = false;
        public boolean shootingStars = false;
        public boolean newYearCountdown = false;
        public WidgetCorner countdownCorner = WidgetCorner.TOP_LEFT;
    }

    public static class MenuAppearanceSettings {
        public MenuTheme theme = MenuTheme.MIDNIGHT_FROST;
        public boolean glassBlur = true;
        public boolean animations = true;
        /** Accent color in ARGB format (default deep winter sapphire blue). */
        public int accentColor = 0xFF5B7FFF;
        public boolean menuSnowflakes = true;
        public boolean useModernFont = true;
        public UiLanguage language = UiLanguage.AUTO;
    }

    public enum GlobalPreset {
        FULL_IMMERSION,
        BALANCED,
        MAX_FPS,
        VANILLA,
        CUSTOM
    }

    public void applyOnboardingProfile(OnboardingProfile profile) {
        this.modEnabled = true;
        switch (profile) {
            case LIGHT -> {
                // Light: basic 3D falling snow + Cozy Warmth
                this.globalPreset = GlobalPreset.MAX_FPS;
                this.snow.enabled = true;
                this.snow.applyPreset(SnowPreset.COZY);
                this.snow.dynamicSnow = false;
                this.snow.worldSnowCover = false;
                this.music.ambientSounds = false;
                this.music.snowCrunchFootsteps = false;
                this.events.cozyWarmthEffect = true;
                this.events.breathVapor = false;
                this.events.snowFootprints = false;
                this.events.auroraBorealis = false;
                this.events.screenFreezeInBlizzard = false;
                this.events.spruceGarlands = false;
                this.events.santaHats = false;
                this.events.shootingStars = false;
                this.events.festiveFireworks = false;
                this.events.newYearCountdown = false;
                this.ui.hudStyle = HudStyle.VANILLA;
                this.ui.inventoryStyle = HudStyle.VANILLA;
            }
            case BALANCED -> {
                // Balanced: + wind/crunch sounds, breath vapor, snow footprints, aurora borealis
                this.globalPreset = GlobalPreset.BALANCED;
                this.snow.enabled = true;
                this.snow.applyPreset(SnowPreset.COZY);
                this.snow.dynamicSnow = true;
                this.snow.worldSnowCover = false;
                this.music.ambientSounds = true;
                this.music.snowCrunchFootsteps = true;
                this.events.cozyWarmthEffect = true;
                this.events.breathVapor = true;
                this.events.snowFootprints = true;
                this.events.auroraBorealis = true;
                this.events.screenFreezeInBlizzard = false;
                this.events.spruceGarlands = false;
                this.events.santaHats = false;
                this.events.shootingStars = false;
                this.events.festiveFireworks = false;
                this.events.newYearCountdown = false;
                this.ui.hudStyle = (this.menu.theme == MenuTheme.NEW_YEAR_SANTA) ? HudStyle.NEW_YEAR : HudStyle.FROST_GLASS;
                this.ui.inventoryStyle = this.ui.hudStyle;
            }
            case FULL_IMMERSION -> {
                // Full Immersion: + worldSnowCover, HUD over resource packs, screen freeze, festive events
                this.globalPreset = GlobalPreset.FULL_IMMERSION;
                this.snow.enabled = true;
                this.snow.applyPreset(SnowPreset.HEAVY);
                this.snow.dynamicSnow = true;
                this.snow.worldSnowCover = true;
                this.snow.snowCoverRelief = true;
                this.snow.snowCoverShoreIce = true;
                this.snow.snowCoverTintFoliage = true;
                this.music.ambientSounds = true;
                this.music.snowCrunchFootsteps = true;
                this.music.showPlayerWidget = true;
                this.events.cozyWarmthEffect = true;
                this.events.breathVapor = true;
                this.events.snowFootprints = true;
                this.events.auroraBorealis = true;
                this.events.screenFreezeInBlizzard = true;
                this.events.spruceGarlands = true;
                this.events.santaHats = true;
                this.events.shootingStars = true;
                this.events.festiveFireworks = true;
                this.events.newYearCountdown = true;
                this.ui.customTitleScreen = true;
                this.ui.hudStyle = (this.menu.theme == MenuTheme.NEW_YEAR_SANTA) ? HudStyle.NEW_YEAR : HudStyle.FROST_GLASS;
                this.ui.inventoryStyle = this.ui.hudStyle;
            }
        }
    }

    public void applyGlobalPreset(GlobalPreset preset) {
        this.globalPreset = preset;
        switch (preset) {
            case FULL_IMMERSION -> {
                this.modEnabled = true;
                this.snow.enabled = true;
                this.snow.applyPreset(SnowPreset.HEAVY);
                this.snow.dynamicSnow = true;
                this.snow.worldSnowCover = true;
                this.music.enabled = true;
                this.music.ambientSounds = true;
                this.music.snowCrunchFootsteps = true;
                this.music.showPlayerWidget = true;
                this.tone.applyPreset(TonePreset.WINTER_TALE);
                this.ui.customTitleScreen = true;
                this.ui.hudStyle = HudStyle.FROST_GLASS;
                this.ui.inventoryStyle = HudStyle.FROST_GLASS;
                this.events.breathVapor = true;
                this.events.auroraBorealis = true;
                this.events.snowFootprints = true;
                this.events.screenFreezeInBlizzard = true;
                this.events.cozyWarmthEffect = true;
                this.events.spruceGarlands = true;
                this.events.shootingStars = true;
            }
            case BALANCED -> {
                this.modEnabled = true;
                this.snow.enabled = true;
                this.snow.applyPreset(SnowPreset.COZY);
                this.snow.dynamicSnow = true;
                this.snow.worldSnowCover = false;
                this.music.enabled = true;
                this.music.ambientSounds = false;
                this.music.snowCrunchFootsteps = false;
                this.music.showPlayerWidget = false;
                this.tone.applyPreset(TonePreset.FROSTY_MORNING);
                this.ui.customTitleScreen = true;
                this.ui.hudStyle = HudStyle.FROST_GLASS;
                this.ui.inventoryStyle = HudStyle.FROST_GLASS;
                this.events.breathVapor = true;
                this.events.auroraBorealis = true;
                this.events.snowFootprints = true;
                this.events.screenFreezeInBlizzard = true;
                this.events.cozyWarmthEffect = true;
                this.events.spruceGarlands = false;
                this.events.santaHats = false;
                this.events.festiveFireworks = false;
                this.events.shootingStars = false;
                this.events.newYearCountdown = false;
            }
            case MAX_FPS -> {
                this.modEnabled = true;
                this.snow.enabled = true;
                this.snow.applyPreset(SnowPreset.LIGHT);
                this.snow.dynamicSnow = false;
                this.snow.worldSnowCover = false;
                this.music.enabled = true;
                this.music.ambientSounds = false;
                this.music.snowCrunchFootsteps = false;
                this.music.showPlayerWidget = false;
                this.tone.applyPreset(TonePreset.OFF);
                this.ui.customTitleScreen = false;
                this.ui.hudStyle = HudStyle.VANILLA;
                this.ui.inventoryStyle = HudStyle.VANILLA;
                this.events.breathVapor = false;
                this.events.auroraBorealis = false;
                this.events.snowFootprints = false;
                this.events.screenFreezeInBlizzard = false;
                this.events.cozyWarmthEffect = true;
                this.events.spruceGarlands = false;
                this.events.santaHats = false;
                this.events.festiveFireworks = false;
                this.events.shootingStars = false;
                this.events.newYearCountdown = false;
                this.menu.glassBlur = false;
            }
            case VANILLA -> {
                this.modEnabled = false;
                this.ui.customTitleScreen = false;
                this.ui.hudStyle = HudStyle.VANILLA;
                this.ui.inventoryStyle = HudStyle.VANILLA;
            }
            case CUSTOM -> {
                // Keep user values
            }
        }
    }
}
