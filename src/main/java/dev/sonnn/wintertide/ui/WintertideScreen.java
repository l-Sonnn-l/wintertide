package dev.sonnn.wintertide.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sonnn.wintertide.WintertideClient;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.events.FireworkShowcaseController;
import dev.sonnn.wintertide.music.MusicPlaylistManager;
import dev.sonnn.wintertide.music.WintertideMusicEngine;
import dev.sonnn.wintertide.snow.DynamicWeatherController;
import dev.sonnn.wintertide.snow.WorldSnowCoverRenderer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Website-Grade 1:1 High-DPI Configuration Screen for Wintertide.
 * - True Window-Only Apple Liquid Glass (blurs strictly behind the rounded window, world stays sharp!)
 * - Sub-pixel anti-aliased vector typography & icons via WebUiCanvas (zero GUI-grid wobble)
 * - Festive New Year Santa color preset, live in-menu multi-language switcher, and smooth spring motion
 * - Zero version, author, or keybind strings displayed in UI
 */
public class WintertideScreen extends Screen {

    public enum Tab {
        OVERVIEW("wintertide.tab.overview", "wintertide.section.overview.title", "wintertide.section.overview.desc", WebUiCanvas.Icon.OVERVIEW),
        SNOW("wintertide.tab.snow", "wintertide.section.snow.title", "wintertide.section.snow.desc", WebUiCanvas.Icon.WEATHER),
        MUSIC("wintertide.tab.music", "wintertide.section.music.title", "wintertide.section.music.desc", WebUiCanvas.Icon.MUSIC),
        TONE("wintertide.tab.tone", "wintertide.section.tone.title", "wintertide.section.tone.desc", WebUiCanvas.Icon.PALETTE),
        INTERFACE("wintertide.tab.interface", "wintertide.section.interface.title", "wintertide.section.interface.desc", WebUiCanvas.Icon.HUD),
        EVENTS("wintertide.tab.events", "wintertide.section.events.title", "wintertide.section.events.desc", WebUiCanvas.Icon.SPARKLES),
        APPEARANCE("wintertide.tab.appearance", "wintertide.section.appearance.title", "wintertide.section.appearance.desc", WebUiCanvas.Icon.APPEARANCE);

        final String labelKey;
        final String titleKey;
        final String descKey;
        final WebUiCanvas.Icon icon;

        Tab(String labelKey, String titleKey, String descKey, WebUiCanvas.Icon icon) {
            this.labelKey = labelKey;
            this.titleKey = titleKey;
            this.descKey = descKey;
            this.icon = icon;
        }
    }

    private enum TextFocus { NONE, SEARCH, MUSIC_URL }

    private static final int WINDOW_RADIUS = 16;
    private static final int SHADOW_PAD = 18;

    private static final WebUiCanvas MENU_CANVAS = new WebUiCanvas("ui/web_canvas");

    private final Screen parent;
    private Tab activeTab;
    private final float restoredScrollOnOpen;
    private boolean firstInit = true;
    private int currentLiftY = 0;

    private final WebUiCanvas canvas = MENU_CANVAS;
    private final List<ControlRow> rows = new ArrayList<>();

    public static void releaseStaticResources() {
        MENU_CANVAS.release();
    }

    // Responsive layout geometry (in Minecraft GUI coordinates for 1:1 mouse hit-testing)
    private int winX, winY, winW, winH;
    private int headerH;
    private int sidebarX, sidebarY, sidebarW, sidebarH;
    private int contentX, contentY, contentW, contentH;
    private int closeBtnX, closeBtnY, closeBtnW, closeBtnH;
    private int langBtnX, langBtnY, langBtnW, langBtnH;
    private int resetBtnX, resetBtnY, resetBtnW, resetBtnH;
    private int searchX, searchY, searchW, searchH;

    // Frame-rate-independent exponential motion
    private final UiMotion openMotion = new UiMotion(0f, 0.065f);
    private final UiMotion tabFadeMotion = new UiMotion(1f, 0.06f);
    private final UiMotion tabIndicatorY = new UiMotion(-1f, 0.055f);
    private final UiMotion scrollMotion = new UiMotion(0f, 0.055f);
    private final UiMotion toastMotion = new UiMotion(0f, 0.07f);
    private final UiMotion trackChangeMotion = new UiMotion(1f, 0.085f);
    private final UiMotion.Bank animBank = new UiMotion.Bank();

    private float targetScrollY = 0f;
    private float maxScrollY = 0f;
    private long lastFrameNanos = System.nanoTime();
    private String lastMenuTrackId = "";
    private String prevMenuTrackTitle = "";

    // Dirty-flag caching state (eliminates per-frame Java2D rasterization & GPU texture upload!)
    private boolean canvasDirty = true;
    private int lastHoverX = Integer.MIN_VALUE;
    private int lastHoverY = Integer.MIN_VALUE;
    private String lastHoverKey = "";
    private String lastStateSignature = "";
    private int eqAnchorX = -1, eqAnchorY = -1;
    private boolean eqVisible = false;
    private int statusDotX = -1, statusDotY = -1;
    private boolean statusDotActive = false;
    private float lastToastMotionVal = 0f;
    private float lastTabFadeVal = 1f;
    private float lastTabIndVal = -1f;
    private float lastScrollVal = 0f;
    private float lastTrackChangeVal = 1f;
    private boolean caretDirtyTick = false;

    private void markDirty() {
        this.canvasDirty = true;
    }

    // Drag & text input state
    private DraggableRow activeDrag = null;
    private TextFocus textFocus = TextFocus.NONE;
    private String searchQuery = "";
    private String musicUrlInput = "";
    private boolean urlDownloading = false;

    // Toast notification
    private String toastText = null;
    private float toastHoldTimer = 0f;

    // Delicate background snowflakes & holiday sparkles inside menu
    private static final int FLAKE_COUNT = 22;
    private final float[] flakeX = new float[FLAKE_COUNT];
    private final float[] flakeY = new float[FLAKE_COUNT];
    private final float[] flakeSpeed = new float[FLAKE_COUNT];
    private final float[] flakeDrift = new float[FLAKE_COUNT];
    private final float[] flakeSize = new float[FLAKE_COUNT];
    private boolean flakesInitialized = false;

    private static final int[] ACCENT_SWATCHES = {
            0xFF5B7FFF, // Winter Sapphire
            0xFFD93848, // Santa Crimson
            0xFF2EAE6D, // Pine Emerald
            0xFFE5A93C, // Holiday Gold
            0xFF2EC4A6, // Aurora Teal
            0xFF7B61FF  // Frost Violet
    };

    public WintertideScreen(Screen parent) {
        this(parent, Tab.OVERVIEW, 0f);
    }

    public WintertideScreen(Screen parent, Tab initialTab, float initialScrollY) {
        super(Component.translatable("wintertide.name"));
        this.parent = parent;
        this.activeTab = initialTab != null ? initialTab : Tab.OVERVIEW;
        this.restoredScrollOnOpen = Math.max(0f, initialScrollY);
    }

    @Override
    protected void init() {
        super.init();
        UiTextures.ensureInitialized();
        computeLayout();
        openMotion.snap(0f);
        tabIndicatorY.snap(-1f);
        if (!flakesInitialized) {
            for (int i = 0; i < FLAKE_COUNT; i++) {
                flakeX[i] = (float) Math.random();
                flakeY[i] = (float) Math.random();
                flakeSpeed[i] = 0.015f + (float) Math.random() * 0.026f;
                flakeDrift[i] = (float) (Math.random() * Math.PI * 2.0);
                flakeSize[i] = 1.0f + (float) Math.random() * 1.4f;
            }
            flakesInitialized = true;
        }
        rebuildRows();
        if (firstInit && restoredScrollOnOpen > 0f) {
            firstInit = false;
            targetScrollY = restoredScrollOnOpen;
            scrollMotion.snap(restoredScrollOnOpen);
        }
        markDirty();
    }

    private void computeLayout() {
        winW = Math.min(610, Math.max(368, Math.round(this.width * 0.80f)));
        winH = Math.min(372, Math.max(232, Math.round(this.height * 0.82f)));
        winW = Math.min(winW, Math.max(324, this.width - 18));
        winH = Math.min(winH, Math.max(204, this.height - 18));
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;

        headerH = 42;
        int pad = 11;

        sidebarX = winX + pad;
        sidebarY = winY + headerH;
        sidebarW = Math.min(154, Math.max(112, Math.round(winW * 0.255f)));
        sidebarH = winH - headerH - pad;

        contentX = sidebarX + sidebarW + 10;
        contentY = winY + headerH;
        contentW = winX + winW - pad - contentX;
        contentH = winH - headerH - pad;

        closeBtnW = 66;
        closeBtnH = 22;
        closeBtnX = winX + winW - pad - closeBtnW;
        closeBtnY = winY + (headerH - closeBtnH) / 2;

        langBtnW = 48;
        langBtnH = 22;
        langBtnX = closeBtnX - langBtnW - 6;
        langBtnY = closeBtnY;

        searchW = Math.min(168, Math.max(88, contentW / 2 - 8));
        searchH = 22;
        searchX = langBtnX - searchW - 6;
        searchY = closeBtnY;

        resetBtnW = 84;
        resetBtnH = 20;
        resetBtnX = contentX + contentW - resetBtnW - 12;
        resetBtnY = contentY + contentH - resetBtnH - 7;
    }

    private void rebuildRows() {
        rows.clear();
        WintertideConfig cfg = ConfigManager.get();

        if (!searchQuery.isBlank()) {
            List<ControlRow> all = new ArrayList<>();
            for (Tab t : Tab.values()) {
                if (t == Tab.OVERVIEW) continue;
                collectTabRows(t, cfg, all);
            }
            String q = searchQuery.toLowerCase(Locale.ROOT).trim();
            for (ControlRow r : all) {
                if (r.matches(q)) rows.add(r);
            }
        } else {
            collectTabRows(activeTab, cfg, rows);
        }

        targetScrollY = 0f;
        scrollMotion.snap(0f);
        tabFadeMotion.snap(0f);
        activeDrag = null;
    }

    private void collectTabRows(Tab tab, WintertideConfig cfg, List<ControlRow> out) {
        switch (tab) {
            case OVERVIEW -> {
                out.add(new OverviewHeroRow());
                out.add(new ProfileGridRow());
                out.add(new QuickTogglesGridRow());
            }
            case SNOW -> {
                out.add(toggle("snow_enabled", "wintertide.opt.snow_enabled", "wintertide.opt.snow_enabled.desc",
                        () -> cfg.snow.enabled, v -> { cfg.snow.enabled = v; saveWithToast(); }));
                out.add(chips("snow_preset", "wintertide.opt.snow_preset", "wintertide.opt.snow_preset.desc",
                        List.of(
                                new ChipOption<>(WintertideConfig.SnowPreset.LIGHT, "wintertide.preset.snow.light"),
                                new ChipOption<>(WintertideConfig.SnowPreset.COZY, "wintertide.preset.snow.cozy"),
                                new ChipOption<>(WintertideConfig.SnowPreset.HEAVY, "wintertide.preset.snow.heavy"),
                                new ChipOption<>(WintertideConfig.SnowPreset.BLIZZARD, "wintertide.preset.snow.blizzard")
                        ),
                        () -> cfg.snow.preset,
                        p -> {
                            cfg.snow.applyPreset(p);
                            ConfigManager.save();
                            showToast(tr("wintertide.ui.preset_applied"));
                        }));
                out.add(slider("snow_amount", "wintertide.opt.snow_amount", "wintertide.opt.snow_amount.desc",
                        0.05, 2.0, () -> cfg.snow.amount, v -> {
                            cfg.snow.amount = (float) v;
                            cfg.snow.preset = WintertideConfig.SnowPreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(slider("snow_density", "wintertide.opt.snow_density", "wintertide.opt.snow_density.desc",
                        0.1, 2.0, () -> cfg.snow.density, v -> {
                            cfg.snow.density = (float) v;
                            cfg.snow.preset = WintertideConfig.SnowPreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(slider("snow_distance", "wintertide.opt.snow_distance", "wintertide.opt.snow_distance.desc",
                        10, 64, () -> cfg.snow.renderDistance, v -> {
                            cfg.snow.renderDistance = (int) Math.round(v);
                            cfg.snow.preset = WintertideConfig.SnowPreset.CUSTOM;
                        }, v -> (int) Math.round(v) + " blk"));
                out.add(slider("snow_speed", "wintertide.opt.snow_speed", "wintertide.opt.snow_speed.desc",
                        0.2, 2.0, () -> cfg.snow.fallSpeed, v -> {
                            cfg.snow.fallSpeed = (float) v;
                            cfg.snow.preset = WintertideConfig.SnowPreset.CUSTOM;
                        }, v -> String.format(Locale.ROOT, "%.2fx", v)));
                out.add(slider("snow_wind", "wintertide.opt.snow_wind", "wintertide.opt.snow_wind.desc",
                        0.0, 1.5, () -> cfg.snow.windStrength, v -> {
                            cfg.snow.windStrength = (float) v;
                            cfg.snow.preset = WintertideConfig.SnowPreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(slider("snow_size", "wintertide.opt.snow_size", "wintertide.opt.snow_size.desc",
                        0.5, 2.0, () -> cfg.snow.flakeSize, v -> {
                            cfg.snow.flakeSize = (float) v;
                            cfg.snow.preset = WintertideConfig.SnowPreset.CUSTOM;
                        }, v -> String.format(Locale.ROOT, "%.2fx", v)));
                out.add(toggle("dynamic_snow", "wintertide.opt.dynamic_snow", "wintertide.opt.dynamic_snow.desc",
                        () -> cfg.snow.dynamicSnow, v -> { cfg.snow.dynamicSnow = v; saveWithToast(); }));
                out.add(slider("dynamic_cycle", "wintertide.opt.dynamic_cycle", "wintertide.opt.dynamic_cycle.desc",
                        1, 30, () -> cfg.snow.dynamicCycleMinutes, v -> cfg.snow.dynamicCycleMinutes = (int) Math.round(v),
                        v -> (int) Math.round(v) + " m"));

                // Full-World Client Snow Cover (ZERO radius!) + 3D Wall Drifts + Shoreline Frost Ice + Foliage Frost
                out.add(toggle("world_snow_cover", "wintertide.opt.world_snow_cover", "wintertide.opt.world_snow_cover.desc",
                        () -> cfg.snow.worldSnowCover, v -> {
                            cfg.snow.worldSnowCover = v;
                            saveWithToast();
                            WorldSnowCoverRenderer.onSnowCoverSettingChanged();
                        }));
                out.add(toggle("snow_cover_relief", "wintertide.opt.snow_cover_relief", "wintertide.opt.snow_cover_relief.desc",
                        () -> cfg.snow.snowCoverRelief, v -> {
                            cfg.snow.snowCoverRelief = v;
                            saveWithToast();
                            WorldSnowCoverRenderer.invalidate();
                        }));
                out.add(toggle("snow_cover_shore_ice", "wintertide.opt.snow_cover_shore_ice", "wintertide.opt.snow_cover_shore_ice.desc",
                        () -> cfg.snow.snowCoverShoreIce, v -> {
                            cfg.snow.snowCoverShoreIce = v;
                            saveWithToast();
                            WorldSnowCoverRenderer.invalidate();
                        }));
                out.add(toggle("snow_tint_foliage", "wintertide.opt.snow_tint_foliage", "wintertide.opt.snow_tint_foliage.desc",
                        () -> cfg.snow.snowCoverTintFoliage, v -> {
                            cfg.snow.snowCoverTintFoliage = v;
                            saveWithToast();
                            WorldSnowCoverRenderer.onSnowCoverSettingChanged();
                        }));
            }
            case MUSIC -> {
                out.add(new MusicPlayerRow());
                out.add(new MusicUrlImportRow());
                out.add(new MusicPlaylistTracksRow());
                out.add(toggle("music_enabled", "wintertide.opt.music_enabled", "wintertide.opt.music_enabled.desc",
                        () -> cfg.music.enabled, v -> { cfg.music.enabled = v; saveWithToast(); }));
                out.add(toggle("replace_vanilla_music", "wintertide.opt.replace_vanilla_music", "wintertide.opt.replace_vanilla_music.desc",
                        () -> cfg.music.replaceVanillaMusic, v -> { cfg.music.replaceVanillaMusic = v; saveWithToast(); }));
                out.add(slider("music_volume", "wintertide.opt.music_volume", "wintertide.opt.music_volume.desc",
                        0.0, 1.0, () -> cfg.music.volume, v -> cfg.music.volume = (float) v,
                        v -> Math.round(v * 100) + "%"));
                out.add(toggle("music_shuffle", "wintertide.opt.music_shuffle", "wintertide.opt.music_shuffle.desc",
                        () -> cfg.music.shuffle, v -> { cfg.music.shuffle = v; saveWithToast(); }));
                out.add(toggle("music_loop", "wintertide.opt.music_loop", "wintertide.opt.music_loop.desc",
                        () -> cfg.music.loopPlaylist, v -> { cfg.music.loopPlaylist = v; saveWithToast(); }));
                out.add(slider("music_delay", "wintertide.opt.music_delay", "wintertide.opt.music_delay.desc",
                        0, 120, () -> cfg.music.silenceDelaySeconds, v -> cfg.music.silenceDelaySeconds = (int) Math.round(v),
                        v -> (int) Math.round(v) + " s"));
                out.add(toggle("player_widget", "wintertide.opt.player_widget", "wintertide.opt.player_widget.desc",
                        () -> cfg.music.showPlayerWidget, v -> { cfg.music.showPlayerWidget = v; saveWithToast(); }));
                out.add(toggle("ambient_sounds", "wintertide.opt.ambient_sounds", "wintertide.opt.ambient_sounds.desc",
                        () -> cfg.music.ambientSounds, v -> { cfg.music.ambientSounds = v; saveWithToast(); }));
                out.add(toggle("snow_crunch", "wintertide.opt.snow_crunch", "wintertide.opt.snow_crunch.desc",
                        () -> cfg.music.snowCrunchFootsteps, v -> { cfg.music.snowCrunchFootsteps = v; saveWithToast(); }));
                out.add(toggle("external_downloader", "wintertide.opt.external_downloader", "wintertide.opt.external_downloader.desc",
                        () -> cfg.music.allowExternalDownloader, v -> { cfg.music.allowExternalDownloader = v; saveWithToast(); }));
            }
            case TONE -> {
                out.add(toggle("tone_enabled", "wintertide.opt.tone_enabled", "wintertide.opt.tone_enabled.desc",
                        () -> cfg.tone.enabled, v -> { cfg.tone.enabled = v; saveWithToast(); }));
                out.add(chips("tone_preset", "wintertide.opt.tone_preset", "wintertide.opt.tone_preset.desc",
                        List.of(
                                new ChipOption<>(WintertideConfig.TonePreset.FROSTY_MORNING, "wintertide.preset.tone.frosty_morning"),
                                new ChipOption<>(WintertideConfig.TonePreset.COZY_EVENING, "wintertide.preset.tone.cozy_evening"),
                                new ChipOption<>(WintertideConfig.TonePreset.WINTER_TALE, "wintertide.preset.tone.winter_tale"),
                                new ChipOption<>(WintertideConfig.TonePreset.ARCTIC, "wintertide.preset.tone.arctic"),
                                new ChipOption<>(WintertideConfig.TonePreset.OFF, "wintertide.preset.tone.off")
                        ),
                        () -> cfg.tone.preset,
                        p -> {
                            cfg.tone.applyPreset(p);
                            ConfigManager.save();
                            showToast(tr("wintertide.ui.preset_applied"));
                        }));
                out.add(slider("tone_intensity", "wintertide.opt.tone_intensity", "wintertide.opt.tone_intensity.desc",
                        0.0, 1.0, () -> cfg.tone.intensity, v -> {
                            cfg.tone.intensity = (float) v;
                            cfg.tone.preset = WintertideConfig.TonePreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(gradientSlider("tone_temperature", "wintertide.opt.tone_temperature", "wintertide.opt.tone_temperature.desc",
                        -1.0, 1.0, () -> cfg.tone.temperature, v -> {
                            cfg.tone.temperature = (float) v;
                            cfg.tone.preset = WintertideConfig.TonePreset.CUSTOM;
                        }, v -> String.format(Locale.ROOT, "%+.0f%%", v * 100), 0xFF4CAEFF, 0xFFFFB04F));
                out.add(slider("tone_saturation", "wintertide.opt.tone_saturation", "wintertide.opt.tone_saturation.desc",
                        0.5, 1.4, () -> cfg.tone.saturation, v -> {
                            cfg.tone.saturation = (float) v;
                            cfg.tone.preset = WintertideConfig.TonePreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(slider("tone_contrast", "wintertide.opt.tone_contrast", "wintertide.opt.tone_contrast.desc",
                        0.8, 1.3, () -> cfg.tone.contrast, v -> {
                            cfg.tone.contrast = (float) v;
                            cfg.tone.preset = WintertideConfig.TonePreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(slider("tone_fog", "wintertide.opt.tone_fog", "wintertide.opt.tone_fog.desc",
                        0.0, 1.0, () -> cfg.tone.winterFogStrength, v -> {
                            cfg.tone.winterFogStrength = (float) v;
                            cfg.tone.preset = WintertideConfig.TonePreset.CUSTOM;
                        }, v -> Math.round(v * 100) + "%"));
                out.add(toggle("respect_iris", "wintertide.opt.respect_iris", "wintertide.opt.respect_iris.desc",
                        () -> cfg.tone.respectIrisShaders, v -> { cfg.tone.respectIrisShaders = v; saveWithToast(); }));
            }
            case INTERFACE -> {
                out.add(toggle("custom_title", "wintertide.opt.custom_title", "wintertide.opt.custom_title.desc",
                        () -> cfg.ui.customTitleScreen, v -> { cfg.ui.customTitleScreen = v; saveWithToast(); }));
                out.add(toggle("title_snow", "wintertide.opt.title_snow", "wintertide.opt.title_snow.desc",
                        () -> cfg.ui.titleScreenSnow, v -> { cfg.ui.titleScreenSnow = v; saveWithToast(); }));
                out.add(chips("hud_style", "wintertide.opt.hud_style", "wintertide.opt.hud_style.desc",
                        List.of(
                                new ChipOption<>(WintertideConfig.HudStyle.FROST_GLASS, "wintertide.style.frost_glass"),
                                new ChipOption<>(WintertideConfig.HudStyle.NEW_YEAR, "wintertide.style.new_year"),
                                new ChipOption<>(WintertideConfig.HudStyle.PIXEL_ART, "wintertide.style.pixel_art"),
                                new ChipOption<>(WintertideConfig.HudStyle.VANILLA, "wintertide.style.vanilla")
                        ),
                        () -> cfg.ui.hudStyle,
                        s -> { cfg.ui.hudStyle = s; saveWithToast(); }));
                out.add(chips("inventory_style", "wintertide.opt.inventory_style", "wintertide.opt.inventory_style.desc",
                        List.of(
                                new ChipOption<>(WintertideConfig.HudStyle.FROST_GLASS, "wintertide.style.frost_glass"),
                                new ChipOption<>(WintertideConfig.HudStyle.NEW_YEAR, "wintertide.style.new_year"),
                                new ChipOption<>(WintertideConfig.HudStyle.PIXEL_ART, "wintertide.style.pixel_art"),
                                new ChipOption<>(WintertideConfig.HudStyle.VANILLA, "wintertide.style.vanilla")
                        ),
                        () -> cfg.ui.inventoryStyle,
                        s -> { cfg.ui.inventoryStyle = s; saveWithToast(); }));
            }
            case EVENTS -> {
                out.add(toggle("cozy_warmth", "wintertide.opt.cozy_warmth", "wintertide.opt.cozy_warmth.desc",
                        () -> cfg.events.cozyWarmthEffect, v -> { cfg.events.cozyWarmthEffect = v; saveWithToast(); }));
                out.add(toggle("breath_vapor", "wintertide.opt.breath_vapor", "wintertide.opt.breath_vapor.desc",
                        () -> cfg.events.breathVapor, v -> { cfg.events.breathVapor = v; saveWithToast(); }));
                out.add(toggle("breath_others", "wintertide.opt.breath_others", "wintertide.opt.breath_others.desc",
                        () -> cfg.events.breathVaporOtherEntities, v -> { cfg.events.breathVaporOtherEntities = v; saveWithToast(); }));
                out.add(toggle("aurora", "wintertide.opt.aurora", "wintertide.opt.aurora.desc",
                        () -> cfg.events.auroraBorealis, v -> { cfg.events.auroraBorealis = v; saveWithToast(); }));
                out.add(slider("aurora_intensity", "wintertide.opt.aurora_intensity", "wintertide.opt.aurora_intensity.desc",
                        0.1, 1.5, () -> cfg.events.auroraIntensity, v -> cfg.events.auroraIntensity = (float) v,
                        v -> Math.round(v * 100) + "%"));
                out.add(toggle("footprints", "wintertide.opt.footprints", "wintertide.opt.footprints.desc",
                        () -> cfg.events.snowFootprints, v -> { cfg.events.snowFootprints = v; saveWithToast(); }));
                out.add(toggle("screen_freeze", "wintertide.opt.screen_freeze", "wintertide.opt.screen_freeze.desc",
                        () -> cfg.events.screenFreezeInBlizzard, v -> { cfg.events.screenFreezeInBlizzard = v; saveWithToast(); }));
                out.add(toggle("spruce_garlands", "wintertide.opt.spruce_garlands", "wintertide.opt.spruce_garlands.desc",
                        () -> cfg.events.spruceGarlands, v -> { cfg.events.spruceGarlands = v; saveWithToast(); }));
                out.add(toggle("santa_hats", "wintertide.opt.santa_hats", "wintertide.opt.santa_hats.desc",
                        () -> cfg.events.santaHats, v -> { cfg.events.santaHats = v; saveWithToast(); }));
                out.add(toggle("fireworks", "wintertide.opt.fireworks", "wintertide.opt.fireworks.desc",
                        () -> cfg.events.festiveFireworks, v -> { cfg.events.festiveFireworks = v; saveWithToast(); }));
                out.add(new ActionButtonRow("test_firework", "wintertide.events.test_firework",
                        "wintertide.events.test_firework.desc", "wintertide.events.launch", () -> {
                    if (this.minecraft == null || this.minecraft.level == null || this.minecraft.player == null) {
                        showToast(tr("wintertide.events.need_world"));
                    } else {
                        ConfigManager.save();
                        FireworkShowcaseController.startShowcase(this.parent, this.activeTab, this.targetScrollY);
                    }
                }));
                out.add(toggle("shooting_stars", "wintertide.opt.shooting_stars", "wintertide.opt.shooting_stars.desc",
                        () -> cfg.events.shootingStars, v -> { cfg.events.shootingStars = v; saveWithToast(); }));
                out.add(toggle("countdown", "wintertide.opt.countdown", "wintertide.opt.countdown.desc",
                        () -> cfg.events.newYearCountdown, v -> { cfg.events.newYearCountdown = v; saveWithToast(); }));
            }
            case APPEARANCE -> {
                out.add(chips("menu_theme", "wintertide.opt.menu_theme", "wintertide.opt.menu_theme.desc",
                        List.of(
                                new ChipOption<>(WintertideConfig.MenuTheme.MIDNIGHT_FROST, "wintertide.theme.midnight_frost"),
                                new ChipOption<>(WintertideConfig.MenuTheme.NEW_YEAR_SANTA, "wintertide.theme.new_year_santa"),
                                new ChipOption<>(WintertideConfig.MenuTheme.AURORA_NIGHT, "wintertide.theme.aurora_night"),
                                new ChipOption<>(WintertideConfig.MenuTheme.OBSIDIAN_ICE, "wintertide.theme.obsidian_ice"),
                                new ChipOption<>(WintertideConfig.MenuTheme.LIGHT_FROST, "wintertide.theme.light_frost")
                        ),
                        () -> cfg.menu.theme,
                        t -> {
                            cfg.menu.theme = t;
                            if (t == WintertideConfig.MenuTheme.NEW_YEAR_SANTA) {
                                cfg.menu.accentColor = 0xFFD93848; // Festive Santa Red
                                if (cfg.ui.hudStyle != WintertideConfig.HudStyle.VANILLA) {
                                    cfg.ui.hudStyle = WintertideConfig.HudStyle.NEW_YEAR;
                                }
                            } else if (t == WintertideConfig.MenuTheme.AURORA_NIGHT) {
                                cfg.menu.accentColor = 0xFF2EC4A6;
                            } else if (t == WintertideConfig.MenuTheme.MIDNIGHT_FROST || t == WintertideConfig.MenuTheme.LIGHT_FROST) {
                                cfg.menu.accentColor = 0xFF5B7FFF;
                                if (cfg.ui.hudStyle == WintertideConfig.HudStyle.NEW_YEAR) {
                                    cfg.ui.hudStyle = WintertideConfig.HudStyle.FROST_GLASS;
                                }
                            }
                            ConfigManager.save();
                            showToast(tr("wintertide.ui.preset_applied"));
                        }));
                out.add(chips("menu_lang", "wintertide.opt.menu_lang", "wintertide.opt.menu_lang.desc",
                        List.of(
                                new ChipOption<>(WintertideConfig.UiLanguage.AUTO, "wintertide.lang.auto"),
                                new ChipOption<>(WintertideConfig.UiLanguage.RU, "wintertide.lang.ru"),
                                new ChipOption<>(WintertideConfig.UiLanguage.EN, "wintertide.lang.en"),
                                new ChipOption<>(WintertideConfig.UiLanguage.UK, "wintertide.lang.uk"),
                                new ChipOption<>(WintertideConfig.UiLanguage.DE, "wintertide.lang.de")
                        ),
                        () -> cfg.menu.language,
                        lang -> {
                            cfg.menu.language = lang;
                            saveWithToast();
                        }));
                out.add(new AccentColorRow("menu_accent", "wintertide.opt.menu_accent", "wintertide.opt.menu_accent.desc"));
                out.add(toggle("menu_glass", "wintertide.opt.menu_glass", "wintertide.opt.menu_glass.desc",
                        () -> cfg.menu.glassBlur, v -> { cfg.menu.glassBlur = v; saveWithToast(); }));
                out.add(toggle("menu_animations", "wintertide.opt.menu_animations", "wintertide.opt.menu_animations.desc",
                        () -> cfg.menu.animations, v -> { cfg.menu.animations = v; saveWithToast(); }));
                out.add(toggle("menu_snow", "wintertide.opt.menu_snow", "wintertide.opt.menu_snow.desc",
                        () -> cfg.menu.menuSnowflakes, v -> { cfg.menu.menuSnowflakes = v; saveWithToast(); }));
                out.add(toggle("menu_font", "wintertide.opt.menu_font", "wintertide.opt.menu_font.desc",
                        () -> cfg.menu.useModernFont, v -> { cfg.menu.useModernFont = v; saveWithToast(); }));
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        WintertideConfig cfg = ConfigManager.get();
        WinterTheme theme = WinterTheme.of(cfg.menu);
        if (this.minecraft != null && this.minecraft.level == null) {
            this.extractPanorama(g, delta);
        }
        // IMPORTANT: Do NOT call extractBlurredBackground(g)!
        // The 3D world outside the menu stays 100% sharp; LiquidGlassBackdrop blurs ONLY behind our window!
        g.fill(0, 0, this.width, this.height, theme.backdropScrim);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        WintertideConfig cfg = ConfigManager.get();
        WinterTheme theme = WinterTheme.of(cfg.menu);
        boolean animate = cfg.menu.animations;

        // Window open spring animation runs 100% on GPU (matrix translate + scale + vertex alpha tint!)
        // — NEVER triggers Java2D rasterization or DynamicTexture.upload()!
        float openP = openMotion.advance(1f, dt, animate);
        float openScale = animate ? (0.965f + 0.035f * openP) : 1.0f;
        int liftY = Math.round((1f - openP) * 10f);
        this.currentLiftY = liftY;
        int adjMouseY = mouseY - liftY;
        float openAlpha = animate ? Math.max(0.18f, Math.min(1f, openP)) : 1.0f;

        // Check toast timer & caret blink
        float prevToastHold = toastHoldTimer;
        if (toastHoldTimer > 0f) {
            toastHoldTimer = Math.max(0f, toastHoldTimer - dt);
        }
        boolean toastTargetActive = toastHoldTimer > 0f;
        if ((prevToastHold > 0f) != toastTargetActive) {
            markDirty();
        }
        float toastVal = toastMotion.advance(toastTargetActive ? 1f : 0f, dt, animate);
        float tabFade = tabFadeMotion.advance(1f, dt, animate);
        float scrollY = scrollMotion.advance(targetScrollY, dt, animate);

        boolean caretNow = (textFocus != TextFocus.NONE) && ((System.currentTimeMillis() / 500) % 2 == 0);
        if (textFocus != TextFocus.NONE && caretNow != caretDirtyTick) {
            caretDirtyTick = caretNow;
            markDirty();
        }

        float guiScale = this.minecraft != null ? (float) this.minecraft.getWindow().getGuiScale() : 2.0f;
        if (canvas.needsSurfaceResize(winW, winH, SHADOW_PAD, guiScale)) {
            markDirty();
        }

        // Detect hover element changes (only mark dirty when mouse enters/leaves an interactive control or drags!)
        String hoverKey = computeHoverKey(mouseX, adjMouseY);
        if (!hoverKey.equals(lastHoverKey) || (activeDrag != null && (mouseX != lastHoverX || adjMouseY != lastHoverY))) {
            lastHoverKey = hoverKey;
            lastHoverX = mouseX;
            lastHoverY = adjMouseY;
            markDirty();
        }

        // Detect external/config/track/weather changes
        MusicPlaylistManager.TrackEntry curTrack = WintertideMusicEngine.getCurrentTrack();
        String curTrackId = curTrack != null ? curTrack.id() : "";
        String stateSig = buildStateSignature(cfg, curTrackId, WintertideMusicEngine.isPaused());
        if (!stateSig.equals(lastStateSignature)) {
            lastStateSignature = stateSig;
            markDirty();
        }

        // Detect any actively easing Java2D-backed animation (gate trackChangeMotion to Music tab to avoid sticky dirty!)
        boolean trackAnimActive = (activeTab == Tab.MUSIC && searchQuery.isBlank()
                && Math.abs(1f - trackChangeMotion.value()) > 0.002f);
        boolean anyMotionMoving = Math.abs(toastVal - lastToastMotionVal) > 0.0005f
                || Math.abs(tabFade - lastTabFadeVal) > 0.0005f
                || Math.abs(scrollY - lastScrollVal) > 0.0005f
                || (searchQuery.isBlank() && lastTabIndVal >= 0f && Math.abs(tabIndicatorY.value() - (sidebarY + 25 + activeTab.ordinal() * (Math.min(24, Math.max(19, (sidebarH - 96) / Tab.values().length - 2)) + 2))) > 0.01f)
                || animBank.didAnyMove()
                || trackAnimActive;
        if (anyMotionMoving) {
            markDirty();
        }

        // 1. True Window-Only Apple Liquid Glass GPU Blur (cached FBOs, 4-pass pyramid)
        if (theme.isGlass) {
            LiquidGlassBackdrop.captureAndDrawWindow(g, winX, winY, winW, winH, WINDOW_RADIUS, liftY, openScale);
        }

        // 2. Re-rasterize Java2D -> DynamicTexture ONLY when dirty!
        if (canvasDirty || !canvas.hasSurface()) {
            canvasDirty = false;
            eqVisible = false;
            animBank.beginFrame();

            canvas.begin(winX, winY, winW, winH, SHADOW_PAD, guiScale, cfg.menu.useModernFont);
            canvas.drawWindowShell(winX, winY, winW, winH, WINDOW_RADIUS, theme);

            renderHeader(mouseX, adjMouseY, dt, animate, theme, cfg);
            renderSidebar(mouseX, adjMouseY, dt, animate, theme, cfg);
            renderContent(mouseX, adjMouseY, dt, animate, theme, scrollY, tabFade);
            renderToast(theme);

            canvas.upload();

            lastToastMotionVal = toastVal;
            lastTabFadeVal = tabFade;
            lastTabIndVal = tabIndicatorY.value();
            lastScrollVal = scrollY;
            lastTrackChangeVal = trackChangeMotion.value();
        }

        // 3. Blit cached High-DPI texture with zero-cost GPU scale/lift/opacity transform
        canvas.blitCached(g, liftY, openScale, openAlpha);

        // 4. Lightweight GPU-only live animated overlays (snowflakes, pulsing status dot, music equalizer)
        //    -> silky 60-240 FPS with ZERO Java2D redraws or DynamicTexture uploads!
        g.pose().pushMatrix();
        if (Math.abs(openScale - 1.0f) > 0.001f || liftY != 0) {
            float cx = winX + winW * 0.5f;
            float cy = winY + liftY + winH * 0.5f;
            g.pose().translate(cx, cy);
            g.pose().scale(openScale, openScale);
            g.pose().translate(-cx, -cy);
        }
        if (liftY != 0) {
            g.pose().translate(0f, liftY);
        }

        if (cfg.menu.menuSnowflakes) {
            g.enableScissor(winX + 4, winY + 4, winX + winW - 4, winY + winH - 4);
            renderMenuSnowflakesGpu(g, dt, theme, openAlpha);
            g.disableScissor();
        }

        if (statusDotX >= 0 && statusDotY >= 0) {
            int dotColor = statusDotActive ? theme.statusActive : theme.statusInactive;
            if (statusDotActive) {
                float pulse = 0.55f + 0.45f * (float) Math.sin(System.currentTimeMillis() * 0.005);
                UiDraw.drawSoftGlow(g, statusDotX - 6, statusDotY - 6, 12, 12,
                        WinterTheme.withAlpha(dotColor, Math.round(78 * pulse * openAlpha)));
            }
            UiDraw.fillCircle(g, statusDotX - 3, statusDotY - 3, 6,
                    WinterTheme.withAlpha(dotColor, Math.round(255 * openAlpha)));
        }

        if (eqVisible && eqAnchorX >= 0 && eqAnchorY >= 0) {
            boolean playing = curTrack != null && !WintertideMusicEngine.isPaused() && cfg.music.enabled;
            int eqCol = WinterTheme.withAlpha(theme.isNewYear ? theme.goldHighlight : theme.accent,
                    Math.round(255 * openAlpha));
            double t = System.currentTimeMillis() * 0.0085;
            int listTop = contentY + 40;
            int listBottom = contentY + contentH - 34;
            if (eqAnchorY >= listTop && eqAnchorY <= listBottom + 8) {
                g.enableScissor(contentX + 2, listTop, contentX + contentW - 2, listBottom);
                for (int i = 0; i < 4; i++) {
                    float wave = playing ? (0.28f + 0.72f * (float) Math.abs(Math.sin(t + i * 1.15))) : 0.22f;
                    int bh = Math.max(2, Math.round(wave * 11.5f));
                    int bx = eqAnchorX + Math.round(i * 3.4f);
                    UiDraw.fillRoundedRect(g, bx, eqAnchorY - bh, 2, bh, 1, eqCol);
                }
                g.disableScissor();
            }
        }

        g.pose().popMatrix();
    }

    private String buildStateSignature(WintertideConfig cfg, String curTrackId, boolean paused) {
        return cfg.modEnabled + "|" + cfg.globalPreset + "|" + cfg.menu.theme + "|" + cfg.menu.accentColor
                + "|" + cfg.menu.glassBlur + "|" + cfg.menu.animations + "|" + cfg.menu.useModernFont
                + "|" + cfg.menu.language + "|" + cfg.menu.menuSnowflakes + "|" + activeTab + "|" + textFocus
                + "|" + searchQuery + "|" + musicUrlInput + "|" + urlDownloading
                + "|" + curTrackId + "|" + paused + "|" + DynamicWeatherController.getCurrentPhase()
                + "|" + Math.round(cfg.snow.amount * 100) + "|" + winW + "x" + winH;
    }

    private String computeHoverKey(int mx, int my) {
        if (isInside(mx, my, closeBtnX, closeBtnY, closeBtnW, closeBtnH)) return "hdr_close";
        if (isInside(mx, my, langBtnX, langBtnY, langBtnW, langBtnH)) return "hdr_lang";
        if (isInside(mx, my, searchX, searchY, searchW, searchH)) return "hdr_search";
        if (isInside(mx, my, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) return "ftr_reset";

        int padX = 8;
        int curY = sidebarY + 25;
        int tabH = Math.min(24, Math.max(19, (sidebarH - 96) / Tab.values().length - 2));
        for (Tab tab : Tab.values()) {
            if (isInside(mx, my, sidebarX + padX, curY, sidebarW - padX * 2, tabH)) return "tab_" + tab.name();
            curY += tabH + 2;
        }
        int statusH = 22;
        int statusY = sidebarY + sidebarH - padX - statusH;
        int quickRowH = 18;
        int animY = statusY - 6 - quickRowH;
        int glassY = animY - 4 - quickRowH;
        if (glassY > curY + 4) {
            if (isInside(mx, my, sidebarX + padX, glassY, sidebarW - padX * 2, quickRowH)) return "quick_glass";
            if (isInside(mx, my, sidebarX + padX, animY, sidebarW - padX * 2, quickRowH)) return "quick_anim";
        }
        int listTop = contentY + 40;
        int listBottom = contentY + contentH - 34;
        if (mx >= contentX && mx <= contentX + contentW && my >= listTop && my <= listBottom) {
            for (ControlRow row : rows) {
                if (isInside(mx, my, row.lastX, row.lastY, row.lastW, row.lastH)) {
                    // Only re-rasterize sub-grid inside multi-control rows (chips/swatches/music buttons)
                    if (row instanceof ToggleRow || row instanceof ActionButtonRow || row instanceof SliderRow || row instanceof OverviewHeroRow) {
                        return "row_" + row.id;
                    }
                    return "row_" + row.id + "_" + ((mx - row.lastX) / 20) + "_" + ((my - row.lastY) / 16);
                }
            }
        }
        return "none";
    }

    private void renderMenuSnowflakesGpu(GuiGraphicsExtractor g, float dt, WinterTheme theme, float openAlpha) {
        int snowAlpha = Math.round((theme.isLight ? 0x36 : 0x2A) * openAlpha);
        int goldAlpha = Math.round(0x38 * openAlpha);
        int snowCol = (snowAlpha << 24) | (theme.isLight ? 0x006D9AC8 : 0x00E2F2FF);
        int goldCol = (goldAlpha << 24) | 0x00FFD97D;
        for (int i = 0; i < FLAKE_COUNT; i++) {
            flakeY[i] += flakeSpeed[i] * dt;
            flakeDrift[i] += dt * 1.15f;
            flakeX[i] += (float) Math.sin(flakeDrift[i]) * 0.0055f * dt;
            if (flakeY[i] > 1.03f) {
                flakeY[i] = -0.03f;
                flakeX[i] = (float) Math.random();
            }
            if (flakeX[i] < 0f) flakeX[i] += 1f;
            if (flakeX[i] > 1f) flakeX[i] -= 1f;

            int fx = winX + Math.round(flakeX[i] * winW);
            int fy = winY + Math.round(flakeY[i] * winH);
            int sz = flakeSize[i] > 1.7f ? 4 : 3;
            int col = (theme.isNewYear && (i % 3 == 0)) ? goldCol : snowCol;
            UiDraw.fillCircle(g, fx, fy, sz, col);
        }
    }

    private void renderHeader(int mouseX, int mouseY, float dt, boolean animate, WinterTheme theme, WintertideConfig cfg) {
        float centerY = winY + headerH * 0.5f;

        // Subtle glowing emblem badge
        int badgeBg = theme.isNewYear ? WinterTheme.withAlpha(theme.accent, 0x32) : theme.accentSoft;
        int badgeBorder = theme.isNewYear ? theme.goldHighlight : theme.accentBorder;
        canvas.drawPanel(winX + 13, centerY - 11, 22, 22, 7f, badgeBg, badgeBorder, 0x30FFFFFF);
        canvas.drawIcon(theme.isNewYear ? WebUiCanvas.Icon.SPARKLES : WebUiCanvas.Icon.SNOWFLAKE,
                winX + 24, centerY, 12f, theme.isNewYear ? theme.goldHighlight : theme.accent);

        // Clean website brand title ONLY (zero version, zero author, zero keybind!)
        canvas.drawText(tr("wintertide.name"), winX + 41, centerY - 7.5f, 2, 13.0f, theme.textPrimary);
        if (theme.isNewYear) {
            // Subtle pine-green & gold holiday pill dot next to title
            float titleW = canvas.textWidth(tr("wintertide.name"), 2, 13.0f);
            canvas.fillCircle(winX + 47 + titleW, centerY, 2.5f, theme.secondaryAccent);
        }

        // Search box with crisp magnifier icon
        float searchHov = animBank.step("hdr_search",
                (textFocus == TextFocus.SEARCH || isInside(mouseX, mouseY, searchX, searchY, searchW, searchH)) ? 1f : 0f,
                0.055f, dt, animate);
        int sBorder = textFocus == TextFocus.SEARCH
                ? theme.accentBorder
                : WinterTheme.lerpColor(theme.cardBorder, theme.windowBorder, searchHov);
        canvas.drawPanel(searchX, searchY, searchW, searchH, 7.5f, theme.controlBg, sBorder, 0);
        canvas.drawIcon(WebUiCanvas.Icon.SEARCH, searchX + 11, searchY + searchH * 0.5f, 9.5f,
                textFocus == TextFocus.SEARCH ? theme.accent : theme.textMuted);

        String displaySearch = searchQuery.isEmpty() ? tr("wintertide.ui.search") : searchQuery;
        if (textFocus == TextFocus.SEARCH && (System.currentTimeMillis() / 500) % 2 == 0) {
            displaySearch = searchQuery + "|";
        }
        int searchTextColor = searchQuery.isEmpty() && textFocus != TextFocus.SEARCH ? theme.textMuted : theme.textPrimary;
        canvas.pushClip(searchX + 20, searchY + 2, searchW - 26, searchH - 4);
        canvas.drawText(displaySearch, searchX + 21, searchY + 5.5f, 0, 8.6f, searchTextColor);
        canvas.popClip();

        // Instant Language Switcher Pill (🌐 AUTO / RU / EN / UA / DE)
        float langHov = animBank.step("hdr_lang",
                isInside(mouseX, mouseY, langBtnX, langBtnY, langBtnW, langBtnH) ? 1f : 0f,
                0.05f, dt, animate);
        canvas.drawPanel(langBtnX, langBtnY, langBtnW, langBtnH, 7.5f,
                WinterTheme.lerpColor(theme.controlBg, theme.controlHoverBg, langHov),
                WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, langHov), 0);
        canvas.drawIcon(WebUiCanvas.Icon.GLOBE, langBtnX + 11, langBtnY + langBtnH * 0.5f, 9.5f,
                theme.isNewYear ? theme.goldHighlight : theme.accent);
        String langCode = WintertideI18n.shortBadge(cfg.menu.language != null ? cfg.menu.language : WintertideConfig.UiLanguage.AUTO);
        canvas.drawCenteredText(langCode, langBtnX + 31, langBtnY + langBtnH * 0.5f, 1, 8.2f, theme.textPrimary);

        // Close button
        float closeHov = animBank.step("hdr_close",
                isInside(mouseX, mouseY, closeBtnX, closeBtnY, closeBtnW, closeBtnH) ? 1f : 0f,
                0.05f, dt, animate);
        canvas.drawPanel(closeBtnX, closeBtnY, closeBtnW, closeBtnH, 7.5f,
                WinterTheme.lerpColor(theme.controlBg, theme.controlHoverBg, closeHov),
                WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, closeHov), 0);
        canvas.drawCenteredText(tr("wintertide.ui.back"),
                closeBtnX + closeBtnW * 0.5f, closeBtnY + closeBtnH * 0.5f, 1, 8.6f, theme.textPrimary);
    }

    private void renderSidebar(int mouseX, int mouseY, float dt, boolean animate,
                               WinterTheme theme, WintertideConfig cfg) {
        canvas.drawPanel(sidebarX, sidebarY, sidebarW, sidebarH, 11f,
                theme.sidebarBg, theme.cardBorder, theme.windowTopHighlight);

        int padX = 8;
        int curY = sidebarY + 10;
        String sectionHeader = canvas.ellipsize(tr("wintertide.subtitle").toUpperCase(Locale.ROOT),
                sidebarW - padX * 2 - 8, 2, 7.2f);
        canvas.drawText(sectionHeader, sidebarX + padX + 5, curY, 2, 7.2f,
                theme.isNewYear ? theme.goldHighlight : theme.textMuted);
        curY += 15;

        int tabH = Math.min(24, Math.max(19, (sidebarH - 96) / Tab.values().length - 2));
        int listStartY = curY;

        // Smoothly gliding active tab pill
        if (searchQuery.isBlank()) {
            float targetY = listStartY + activeTab.ordinal() * (tabH + 2);
            if (tabIndicatorY.value() < 0f) tabIndicatorY.snap(targetY);
            float indY = tabIndicatorY.advance(targetY, dt, animate);
            if (theme.isNewYear) {
                canvas.drawGradientPill(sidebarX + padX, indY, sidebarW - padX * 2, tabH, 8f,
                        theme.accentPill, 0xFFB02232, theme.goldHighlight);
                canvas.fillRounded(sidebarX + padX + 3.5f, indY + 5f, 2.2f, tabH - 10f, 1.1f, theme.goldHighlight);
            } else {
                canvas.drawPanel(sidebarX + padX, indY, sidebarW - padX * 2, tabH, 8f,
                        theme.accentPill, theme.accentBorder, 0x26FFFFFF);
                canvas.fillRounded(sidebarX + padX + 3.5f, indY + 5f, 2.2f, tabH - 10f, 1.1f, 0xEEFFFFFF);
            }
        }

        for (Tab tab : Tab.values()) {
            boolean selected = (tab == activeTab && searchQuery.isBlank());
            boolean hovered = isInside(mouseX, mouseY, sidebarX + padX, curY, sidebarW - padX * 2, tabH);
            float hov = animBank.step("tab_" + tab.name(), hovered ? 1f : 0f, 0.05f, dt, animate);
            if (!selected && hov > 0.01f) {
                canvas.fillRounded(sidebarX + padX, curY, sidebarW - padX * 2, tabH, 8f,
                        WinterTheme.withAlpha(theme.cardHoverBg, Math.round(0xB8 * hov)));
            }
            int txtColor = selected
                    ? theme.accentText
                    : WinterTheme.lerpColor(theme.textSecondary, theme.textPrimary, hov);
            int iconColor = selected
                    ? (theme.isNewYear ? theme.goldHighlight : theme.accentText)
                    : WinterTheme.lerpColor(theme.textMuted, theme.accent, hov);

            canvas.drawIcon(tab.icon, sidebarX + padX + 13.5f, curY + tabH * 0.5f, 10.5f, iconColor);
            String label = canvas.ellipsize(tr(tab.labelKey), sidebarW - padX * 2 - 28, selected ? 2 : 1, 8.8f);
            canvas.drawText(label, sidebarX + padX + 24, curY + (tabH - 10.5f) * 0.5f, selected ? 2 : 1, 8.8f, txtColor);
            curY += tabH + 2;
        }

        // Clean bottom status card (Active / Paused only — pulsing dot drawn on GPU for zero redraws!)
        int statusH = 22;
        int statusY = sidebarY + sidebarH - padX - statusH;
        canvas.drawPanel(sidebarX + padX, statusY, sidebarW - padX * 2, statusH, 7.5f,
                theme.controlBg, theme.cardBorder, 0);
        statusDotX = sidebarX + padX + 11;
        statusDotY = statusY + statusH / 2;
        statusDotActive = cfg.modEnabled;
        String statusLabel = canvas.ellipsize(
                tr(cfg.modEnabled ? "wintertide.ui.status_active" : "wintertide.ui.status_paused"),
                sidebarW - padX * 2 - 24, 1, 8.4f);
        canvas.drawText(statusLabel, sidebarX + padX + 19, statusY + 6f, 1, 8.4f, theme.textSecondary);

        int quickRowH = 18;
        int animY = statusY - 6 - quickRowH;
        int glassY = animY - 4 - quickRowH;
        if (glassY > curY + 4) {
            renderQuickSidebarToggle(sidebarX + padX, glassY, sidebarW - padX * 2,
                    tr("wintertide.ui.glass"), "quick_glass", cfg.menu.glassBlur, dt, animate, theme);
            renderQuickSidebarToggle(sidebarX + padX, animY, sidebarW - padX * 2,
                    tr("wintertide.ui.animations"), "quick_anim", cfg.menu.animations, dt, animate, theme);
        }
    }

    private void renderQuickSidebarToggle(int x, int y, int w,
                                          String label, String key, boolean value, float dt, boolean animate, WinterTheme theme) {
        String trimmed = canvas.ellipsize(label, w - 34, 0, 8.2f);
        canvas.drawText(trimmed, x + 3, y + 4.5f, 0, 8.2f, theme.textSecondary);
        float p = animBank.step("tog_" + key, value ? 1f : 0f, 0.055f, dt, animate);
        int onCol = theme.isNewYear ? theme.secondaryAccent : theme.accentPill;
        canvas.drawToggle(x + w - 28, y + 2, 28, 14, p, theme.controlBg, onCol, theme.cardBorder);
    }

    private void renderContent(int mouseX, int mouseY, float dt, boolean animate,
                               WinterTheme theme, float scrollY, float tabFade) {
        canvas.drawPanel(contentX, contentY, contentW, contentH, 11f,
                theme.contentBg, theme.cardBorder, theme.windowTopHighlight);

        int pad = 13;
        int headerTop = contentY + 10;
        String sectionTitle = searchQuery.isBlank()
                ? tr(activeTab.titleKey)
                : tr("wintertide.ui.search") + " \"" + searchQuery + "\"";
        String sectionDesc = searchQuery.isBlank()
                ? tr(activeTab.descKey)
                : String.format(tr("wintertide.ui.found_count"), rows.size());

        canvas.drawText(canvas.ellipsize(sectionTitle, contentW - pad * 2, 2, 12.2f),
                contentX + pad, headerTop, 2, 12.2f, theme.textPrimary);
        canvas.drawText(canvas.ellipsize(sectionDesc, contentW - pad * 2, 0, 8.3f),
                contentX + pad, headerTop + 15.5f, 0, 8.3f, theme.textMuted);

        int listTop = headerTop + 30;
        canvas.drawHairline(contentX + pad, listTop - 4, contentX + contentW - pad, listTop - 4, theme.cardBorder);

        int footerH = 34;
        int listBottom = contentY + contentH - footerH;
        int listH = Math.max(36, listBottom - listTop);
        int rowX = contentX + pad;
        int rowW = contentW - pad * 2 - 7;

        int totalH = 0;
        for (ControlRow row : rows) {
            totalH += row.height(rowW) + 7;
        }
        maxScrollY = Math.max(0f, totalH - listH + 4);
        targetScrollY = Math.max(0f, Math.min(maxScrollY, targetScrollY));

        int slideOffset = Math.round((1f - tabFade) * 7f);
        canvas.pushClip(contentX + 2, listTop, contentW - 4, listBottom - listTop);
        int curY = listTop - Math.round(scrollY) + slideOffset;
        for (ControlRow row : rows) {
            int rh = row.height(rowW);
            row.lastX = rowX;
            row.lastY = curY;
            row.lastW = rowW;
            row.lastH = rh;
            if (curY + rh >= listTop - 4 && curY <= listBottom + 4) {
                boolean hovered = mouseY >= listTop && mouseY <= listBottom
                        && isInside(mouseX, mouseY, rowX, curY, rowW, rh);
                row.render(rowX, curY, rowW, rh, mouseX, mouseY, hovered, dt, animate, theme);
            }
            curY += rh + 7;
        }
        canvas.popClip();

        if (maxScrollY > 1f) {
            int sbX = contentX + contentW - 7;
            canvas.fillRounded(sbX, listTop, 3f, listH, 1.5f, theme.scrollbarTrack);
            float thumbH = Math.max(22f, (listH / (float) totalH) * listH);
            float thumbY = listTop + (Math.max(0f, Math.min(maxScrollY, scrollY)) / maxScrollY) * (listH - thumbH);
            canvas.fillRounded(sbX, thumbY, 3f, thumbH, 1.5f, theme.scrollbarThumb);
        }

        // Clean footer (Reset button only — zero version/author clutter)
        canvas.drawHairline(contentX + pad, listBottom + 2, contentX + contentW - pad, listBottom + 2, theme.cardBorder);

        float resetHov = animBank.step("ftr_reset",
                isInside(mouseX, mouseY, resetBtnX, resetBtnY, resetBtnW, resetBtnH) ? 1f : 0f,
                0.05f, dt, animate);
        canvas.drawPanel(resetBtnX, resetBtnY, resetBtnW, resetBtnH, 7f,
                WinterTheme.lerpColor(theme.controlBg, theme.accentPill, resetHov),
                WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, resetHov), 0);
        canvas.drawCenteredText(tr("wintertide.ui.reset"),
                resetBtnX + resetBtnW * 0.5f, resetBtnY + resetBtnH * 0.5f, 1, 8.5f,
                WinterTheme.lerpColor(theme.textPrimary, theme.accentText, resetHov));
    }

    private void renderToast(WinterTheme theme) {
        float t = toastMotion.value();
        if (toastText == null || t <= 0.02f) return;
        float tw = canvas.textWidth(toastText, 1, 8.6f) + 30f;
        float th = 22f;
        float tx = winX + (winW - tw) * 0.5f;
        float ty = winY + winH - th - 9f + (1f - t) * 8f;
        int bg = WinterTheme.withAlpha(theme.controlBg, Math.round(244 * t));
        int border = WinterTheme.withAlpha(theme.accentBorder, Math.round(200 * t));
        canvas.drawPanel(tx, ty, tw, th, 8.5f, bg, border, 0x24FFFFFF);
        canvas.fillCircle(tx + 11f, ty + th * 0.5f, 2.8f, WinterTheme.withAlpha(theme.statusActive, Math.round(255 * t)));
        canvas.drawText(toastText, tx + 19f, ty + 6f, 1, 8.6f,
                WinterTheme.withAlpha(theme.textPrimary, Math.round(255 * t)));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y() - currentLiftY;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }

        WintertideConfig cfg = ConfigManager.get();

        if (isInside(mx, my, closeBtnX, closeBtnY, closeBtnW, closeBtnH)) {
            this.onClose();
            return true;
        }

        if (isInside(mx, my, langBtnX, langBtnY, langBtnW, langBtnH)) {
            cfg.menu.language = WintertideI18n.nextLanguage(cfg.menu.language);
            ConfigManager.save();
            markDirty();
            showToast(tr("wintertide.opt.menu_lang") + ": " + WintertideI18n.shortBadge(cfg.menu.language));
            return true;
        }

        if (isInside(mx, my, searchX, searchY, searchW, searchH)) {
            textFocus = TextFocus.SEARCH;
            markDirty();
            return true;
        }

        if (isInside(mx, my, resetBtnX, resetBtnY, resetBtnW, resetBtnH)) {
            textFocus = TextFocus.NONE;
            ConfigManager.resetToDefaults();
            WorldSnowCoverRenderer.onSnowCoverSettingChanged();
            rebuildRows();
            showToast(tr("wintertide.ui.reset_done"));
            return true;
        }

        int padX = 8;
        int curY = sidebarY + 25;
        int tabH = Math.min(24, Math.max(19, (sidebarH - 96) / Tab.values().length - 2));
        for (Tab tab : Tab.values()) {
            if (isInside(mx, my, sidebarX + padX, curY, sidebarW - padX * 2, tabH)) {
                textFocus = TextFocus.NONE;
                if (activeTab != tab || !searchQuery.isEmpty()) {
                    activeTab = tab;
                    searchQuery = "";
                    rebuildRows();
                }
                return true;
            }
            curY += tabH + 2;
        }

        int statusH = 22;
        int statusY = sidebarY + sidebarH - padX - statusH;
        int quickRowH = 18;
        int animY = statusY - 6 - quickRowH;
        int glassY = animY - 4 - quickRowH;
        if (glassY > curY + 4) {
            if (isInside(mx, my, sidebarX + padX, glassY, sidebarW - padX * 2, quickRowH)) {
                cfg.menu.glassBlur = !cfg.menu.glassBlur;
                saveWithToast();
                return true;
            }
            if (isInside(mx, my, sidebarX + padX, animY, sidebarW - padX * 2, quickRowH)) {
                cfg.menu.animations = !cfg.menu.animations;
                saveWithToast();
                return true;
            }
        }

        textFocus = TextFocus.NONE;
        int listTop = contentY + 40;
        int listBottom = contentY + contentH - 34;
        if (mx >= contentX && mx <= contentX + contentW && my >= listTop && my <= listBottom) {
            for (ControlRow row : rows) {
                if (isInside(mx, my, row.lastX, row.lastY, row.lastW, row.lastH)) {
                    if (row.onClick(mx, my)) return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (activeDrag != null) {
            activeDrag.onDrag(event.x(), event.y() - currentLiftY);
            markDirty();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (activeDrag != null) {
            activeDrag = null;
            markDirty();
            saveWithToast();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollYDelta) {
        if (isInside(mouseX, mouseY, contentX, contentY, contentW, contentH)) {
            targetScrollY = Math.max(0f, Math.min(maxScrollY, targetScrollY - (float) scrollYDelta * 28f));
            markDirty();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollYDelta);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (textFocus != TextFocus.NONE) {
            int key = event.key();
            if (key == InputConstants.KEY_ESCAPE) {
                if (textFocus == TextFocus.SEARCH && !searchQuery.isEmpty()) {
                    searchQuery = "";
                    rebuildRows();
                }
                textFocus = TextFocus.NONE;
                return true;
            }
            if (key == InputConstants.KEY_BACKSPACE) {
                if (textFocus == TextFocus.SEARCH && !searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    rebuildRows();
                } else if (textFocus == TextFocus.MUSIC_URL && !musicUrlInput.isEmpty()) {
                    musicUrlInput = musicUrlInput.substring(0, musicUrlInput.length() - 1);
                }
                return true;
            }
            if (key == InputConstants.KEY_V && (event.modifiers() & 2) != 0 && this.minecraft != null) {
                String clip = this.minecraft.keyboardHandler.getClipboard();
                if (clip != null && !clip.isEmpty()) {
                    clip = clip.replace("\r", "").replace("\n", "").trim();
                    if (textFocus == TextFocus.SEARCH) {
                        searchQuery = (searchQuery + clip).substring(0, Math.min(28, (searchQuery + clip).length()));
                        rebuildRows();
                    } else if (textFocus == TextFocus.MUSIC_URL) {
                        musicUrlInput = (musicUrlInput + clip).substring(0, Math.min(240, (musicUrlInput + clip).length()));
                    }
                }
                return true;
            }
            if (key == InputConstants.KEY_RETURN && textFocus == TextFocus.MUSIC_URL) {
                triggerUrlDownload();
                return true;
            }
            return true;
        }
        if (WintertideClient.getOpenMenuKey() != null
                && KeyMappingHelper.isActiveAndMatches(WintertideClient.getOpenMenuKey(), event)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (textFocus != TextFocus.NONE && event.isAllowedChatCharacter()) {
            String ch = event.codepointAsString();
            if (textFocus == TextFocus.SEARCH && searchQuery.length() < 28) {
                searchQuery += ch;
                rebuildRows();
                return true;
            }
            if (textFocus == TextFocus.MUSIC_URL && musicUrlInput.length() < 240) {
                musicUrlInput += ch;
                return true;
            }
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        ConfigManager.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- Helpers ----

    private void triggerUrlDownload() {
        if (urlDownloading || musicUrlInput.isBlank()) return;
        urlDownloading = true;
        String url = musicUrlInput.trim();
        showToast("Downloading audio...");
        var mc = this.minecraft;
        MusicPlaylistManager.downloadFromUrlAsync(url, result -> {
            Runnable apply = () -> {
                urlDownloading = false;
                if (result.startsWith("Added:") || result.startsWith("Downloaded")) {
                    musicUrlInput = "";
                }
                showToast(result);
            };
            if (mc != null) {
                mc.execute(apply);
            } else {
                apply.run();
            }
        });
    }

    private void openMusicFolder() {
        try {
            Path dir = ConfigManager.getMusicDir();
            Files.createDirectories(dir);
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", dir.toAbsolutePath().toString()).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", dir.toAbsolutePath().toString()).start();
            } else {
                new ProcessBuilder("xdg-open", dir.toAbsolutePath().toString()).start();
            }
            showToast("Opened music folder");
        } catch (Exception e) {
            showToast("config/wintertide/music");
        }
    }

    private void saveWithToast() {
        ConfigManager.save();
        showToast(tr("wintertide.ui.saved"));
    }

    private void showToast(String message) {
        this.toastText = message;
        this.toastHoldTimer = 2.2f;
        markDirty();
    }

    private static String tr(String key) {
        return WintertideI18n.tr(key);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private String weatherPhaseLabel() {
        return switch (DynamicWeatherController.getCurrentPhase()) {
            case CALM -> tr("wintertide.weather.calm");
            case LIGHT -> tr("wintertide.weather.light");
            case SNOWFALL -> tr("wintertide.weather.snowfall");
            case HEAVY -> tr("wintertide.weather.heavy");
            case BLIZZARD -> tr("wintertide.weather.blizzard");
        };
    }

    private void drawWrappedDesc(String desc, float x, float y, float maxW, int color) {
        List<String> lines = canvas.wrapLines(desc, maxW, 0, 7.9f, 2);
        for (int i = 0; i < lines.size(); i++) {
            canvas.drawText(lines.get(i), x, y + i * 9.8f, 0, 7.9f, color);
        }
    }

    // ---- Row Factories ----

    private ToggleRow toggle(String id, String titleKey, String descKey, BooleanSupplier getter, Consumer<Boolean> setter) {
        return new ToggleRow(id, titleKey, descKey, getter, setter);
    }

    private SliderRow slider(String id, String titleKey, String descKey, double min, double max,
                             DoubleSupplier getter, DoubleConsumer setter, java.util.function.DoubleFunction<String> fmt) {
        return new SliderRow(id, titleKey, descKey, min, max, getter, setter, fmt, 0, 0);
    }

    private SliderRow gradientSlider(String id, String titleKey, String descKey, double min, double max,
                                     DoubleSupplier getter, DoubleConsumer setter, java.util.function.DoubleFunction<String> fmt,
                                     int leftColor, int rightColor) {
        return new SliderRow(id, titleKey, descKey, min, max, getter, setter, fmt, leftColor, rightColor);
    }

    private <T> ChipRow<T> chips(String id, String titleKey, String descKey, List<ChipOption<T>> options,
                                 Supplier<T> getter, Consumer<T> setter) {
        return new ChipRow<>(id, titleKey, descKey, options, getter, setter);
    }

    private record ChipOption<T>(T value, String labelKey) {}

    private interface DraggableRow {
        void onDrag(double mx, double my);
    }

    private abstract class ControlRow {
        final String id;
        final String titleKey;
        final String descKey;
        int lastX, lastY, lastW, lastH;

        ControlRow(String id, String titleKey, String descKey) {
            this.id = id;
            this.titleKey = titleKey;
            this.descKey = descKey;
        }

        boolean matches(String query) {
            if (titleKey.isEmpty()) return false;
            return tr(titleKey).toLowerCase(Locale.ROOT).contains(query)
                    || tr(descKey).toLowerCase(Locale.ROOT).contains(query);
        }

        abstract int height(int width);

        abstract void render(int x, int y, int w, int h,
                             int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme);

        abstract boolean onClick(double mx, double my);
    }

    private final class OverviewHeroRow extends ControlRow {
        OverviewHeroRow() { super("hero", "", ""); }

        @Override int height(int width) { return 58; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            WintertideConfig cfg = ConfigManager.get();
            float onP = animBank.step("hero_on", cfg.modEnabled ? 1f : 0f, 0.08f, dt, animate);
            int activeTint = theme.isNewYear
                    ? WinterTheme.lerpColor(theme.cardBg, theme.accentPill, 0.30f)
                    : WinterTheme.lerpColor(theme.cardBg, theme.accentPill, 0.25f);
            int bg = WinterTheme.lerpColor(theme.cardBg, activeTint, onP);
            int border = WinterTheme.lerpColor(theme.cardBorder, theme.isNewYear ? theme.goldHighlight : theme.accentBorder, onP);
            canvas.drawPanel(x, y, w, h, 11f, bg, border, 0x26FFFFFF);

            String heroTitle = cfg.modEnabled ? tr("wintertide.overview.hero_title") : tr("wintertide.overview.hero_title_off");
            canvas.drawText(canvas.ellipsize(heroTitle, w - 74, 2, 11.4f), x + 14, y + 10, 2, 11.4f, theme.textPrimary);

            String weatherBadge = weatherPhaseLabel() + "  •  " + Math.round(cfg.snow.amount * 100) + "%";
            float bw = canvas.textWidth(weatherBadge, 1, 8.0f) + 24f;
            float bx = x + 14f, by = y + 31f;
            canvas.drawPanel(bx, by, bw, 17f, 8.5f, theme.controlBg, theme.cardBorder, 0);
            canvas.fillCircle(bx + 9f, by + 8.5f, 2.5f,
                    cfg.modEnabled && cfg.snow.enabled ? theme.statusActive : theme.statusInactive);
            canvas.drawText(weatherBadge, bx + 16f, by + 3.8f, 1, 8.0f, theme.textSecondary);

            int toggleOnCol = theme.isNewYear ? theme.secondaryAccent : theme.accentPill;
            canvas.drawToggle(x + w - 50, y + (h - 20) * 0.5f, 38, 20, onP, theme.controlBg, toggleOnCol, theme.accentBorder);
        }

        @Override
        boolean onClick(double mx, double my) {
            WintertideConfig cfg = ConfigManager.get();
            cfg.modEnabled = !cfg.modEnabled;
            cfg.globalPreset = WintertideConfig.GlobalPreset.CUSTOM;
            saveWithToast();
            WorldSnowCoverRenderer.onSnowCoverSettingChanged();
            return true;
        }
    }

    private final class ProfileGridRow extends ControlRow {
        private final WintertideConfig.GlobalPreset[] presets = {
                WintertideConfig.GlobalPreset.FULL_IMMERSION,
                WintertideConfig.GlobalPreset.BALANCED,
                WintertideConfig.GlobalPreset.MAX_FPS,
                WintertideConfig.GlobalPreset.VANILLA
        };
        private final String[] titleKeys = {
                "wintertide.preset.global.full_immersion",
                "wintertide.preset.global.balanced",
                "wintertide.preset.global.max_fps",
                "wintertide.preset.global.vanilla"
        };
        private final String[] descKeys = {
                "wintertide.overview.profile.full.desc",
                "wintertide.overview.profile.balanced.desc",
                "wintertide.overview.profile.fps.desc",
                "wintertide.overview.profile.vanilla.desc"
        };
        private final int[][] bounds = new int[4][4];

        ProfileGridRow() { super("profile_grid", "", ""); }

        @Override int height(int width) { return 118; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            canvas.drawText(tr("wintertide.overview.profiles_title"), x + 2, y + 1, 2, 9.2f, theme.textSecondary);

            WintertideConfig cfg = ConfigManager.get();
            int gap = 7;
            int cardW = (w - gap) / 2;
            int cardH = 46;
            int startY = y + 17;

            for (int i = 0; i < 4; i++) {
                int cx = x + (i % 2) * (cardW + gap);
                int cy = startY + (i / 2) * (cardH + gap);
                bounds[i][0] = cx; bounds[i][1] = cy; bounds[i][2] = cardW; bounds[i][3] = cardH;

                boolean active = cfg.globalPreset == presets[i];
                boolean cHover = isInside(mouseX, mouseY, cx, cy, cardW, cardH);
                float hov = animBank.step("prof_hov_" + i, cHover ? 1f : 0f, 0.055f, dt, animate);
                float act = animBank.step("prof_act_" + i, active ? 1f : 0f, 0.065f, dt, animate);

                int baseBg = WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov);
                int bg = WinterTheme.lerpColor(baseBg, theme.accentPill, act);
                int border = WinterTheme.lerpColor(
                        WinterTheme.lerpColor(theme.cardBorder, theme.windowBorder, hov),
                        theme.isNewYear ? theme.goldHighlight : theme.accentBorder, act);
                canvas.drawPanel(cx, cy, cardW, cardH, 9.5f, bg, border, active ? 0x24FFFFFF : 0);

                int titleCol = WinterTheme.lerpColor(theme.textPrimary, theme.accentText, act);
                int descCol = WinterTheme.lerpColor(theme.textMuted, WinterTheme.withAlpha(theme.accentText, 0xD8), act);

                canvas.drawText(canvas.ellipsize(tr(titleKeys[i]), cardW - 20, 2, 9.2f), cx + 10, cy + 7, 2, 9.2f, titleCol);
                drawWrappedDesc(tr(descKeys[i]), cx + 10, cy + 21, cardW - 20, descCol);
            }
        }

        @Override
        boolean onClick(double mx, double my) {
            for (int i = 0; i < 4; i++) {
                int[] b = bounds[i];
                if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                    ConfigManager.get().applyGlobalPreset(presets[i]);
                    ConfigManager.save();
                    WorldSnowCoverRenderer.onSnowCoverSettingChanged();
                    showToast(tr("wintertide.ui.preset_applied"));
                    return true;
                }
            }
            return false;
        }
    }

    private final class QuickTogglesGridRow extends ControlRow {
        private final int[][] bounds = new int[4][4];

        QuickTogglesGridRow() { super("quick_grid", "", ""); }

        @Override int height(int width) { return 90; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            canvas.drawText(tr("wintertide.overview.quick_actions"), x + 2, y + 1, 2, 9.2f, theme.textSecondary);

            WintertideConfig cfg = ConfigManager.get();
            String[] labels = {
                    tr("wintertide.opt.snow_enabled"),
                    tr("wintertide.opt.world_snow_cover"),
                    tr("wintertide.opt.dynamic_snow"),
                    tr("wintertide.opt.music_enabled")
            };
            boolean[] states = { cfg.snow.enabled, cfg.snow.worldSnowCover, cfg.snow.dynamicSnow, cfg.music.enabled };
            String[] keys = {"q_snow", "q_cover", "q_dyn", "q_music"};

            int gap = 7;
            int cardW = (w - gap) / 2;
            int cardH = 33;
            int startY = y + 17;

            for (int i = 0; i < 4; i++) {
                int cx = x + (i % 2) * (cardW + gap);
                int cy = startY + (i / 2) * (cardH + gap);
                bounds[i][0] = cx; bounds[i][1] = cy; bounds[i][2] = cardW; bounds[i][3] = cardH;

                float hov = animBank.step("q_hov_" + i, isInside(mouseX, mouseY, cx, cy, cardW, cardH) ? 1f : 0f,
                        0.055f, dt, animate);
                canvas.drawPanel(cx, cy, cardW, cardH, 9f,
                        WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov),
                        WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, hov), 0);

                canvas.drawText(canvas.ellipsize(labels[i], cardW - 48, 1, 8.8f),
                        cx + 10, cy + 10.5f, 1, 8.8f, theme.textPrimary);

                float p = animBank.step("tog_" + keys[i], states[i] ? 1f : 0f, 0.055f, dt, animate);
                int onCol = theme.isNewYear ? theme.secondaryAccent : theme.accentPill;
                canvas.drawToggle(cx + cardW - 39, cy + (cardH - 16) * 0.5f, 30, 16,
                        p, theme.controlBg, onCol, theme.cardBorder);
            }
        }

        @Override
        boolean onClick(double mx, double my) {
            WintertideConfig cfg = ConfigManager.get();
            for (int i = 0; i < 4; i++) {
                int[] b = bounds[i];
                if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                    switch (i) {
                        case 0 -> cfg.snow.enabled = !cfg.snow.enabled;
                        case 1 -> {
                            cfg.snow.worldSnowCover = !cfg.snow.worldSnowCover;
                            WorldSnowCoverRenderer.onSnowCoverSettingChanged();
                        }
                        case 2 -> cfg.snow.dynamicSnow = !cfg.snow.dynamicSnow;
                        case 3 -> cfg.music.enabled = !cfg.music.enabled;
                    }
                    cfg.globalPreset = WintertideConfig.GlobalPreset.CUSTOM;
                    saveWithToast();
                    return true;
                }
            }
            return false;
        }
    }

    private final class MusicPlayerRow extends ControlRow {
        private final int[][] btnBounds = new int[5][4];

        MusicPlayerRow() { super("music_player", "wintertide.music.now_playing", "wintertide.section.music.desc"); }

        @Override int height(int width) { return 70; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            canvas.drawPanel(x, y, w, h, 10.5f, theme.cardBg,
                    theme.isNewYear ? theme.goldHighlight : theme.accentBorder, 0x24FFFFFF);

            MusicPlaylistManager.TrackEntry track = WintertideMusicEngine.getCurrentTrack();
            String curId = track != null ? track.id() : "";
            String title = track != null ? track.title() : tr("wintertide.music.nothing_playing");
            String sub = track != null
                    ? (WintertideMusicEngine.isPaused() ? tr("wintertide.music.paused") + " • " + track.subtitle() : track.subtitle())
                    : tr("wintertide.music.now_playing");

            if (!curId.equals(lastMenuTrackId)) {
                prevMenuTrackTitle = lastMenuTrackId.isEmpty() ? "" : prevMenuTrackTitle;
                lastMenuTrackId = curId;
                trackChangeMotion.snap(0f);
            }
            float trP = trackChangeMotion.advance(1f, dt, animate);
            float trSlideY = (1f - trP) * 7f;
            int trAlpha = Math.round(0xFF * Math.min(1f, 0.15f + 0.85f * trP));

            // Glowing music album disc / badge
            canvas.drawPanel(x + 11, y + 9, 24, 24, 7.5f, theme.accentSoft, theme.accentBorder, 0);
            canvas.drawIcon(WebUiCanvas.Icon.MUSIC, x + 23, y + 21, 11.5f,
                    theme.isNewYear ? theme.goldHighlight : theme.accent);

            canvas.pushClip(x + 40, y + 6, w - 72, 28);
            if (trP < 0.96f && !prevMenuTrackTitle.isEmpty()) {
                int outAlpha = Math.round(0xFF * (1f - trP));
                canvas.drawText(canvas.ellipsize(prevMenuTrackTitle, w - 78, 2, 9.5f),
                        x + 41, y + 8 - trP * 8f, 2, 9.5f, WinterTheme.withAlpha(theme.textPrimary, outAlpha));
            }
            canvas.drawText(canvas.ellipsize(title, w - 78, 2, 9.5f),
                    x + 41, y + 8 + trSlideY, 2, 9.5f, WinterTheme.withAlpha(theme.textPrimary, trAlpha));
            canvas.drawText(canvas.ellipsize(sub, w - 78, 0, 8.0f),
                    x + 41, y + 21 + trSlideY * 0.6f, 0, 8.0f, WinterTheme.withAlpha(theme.textMuted, trAlpha));
            canvas.popClip();

            if (trP >= 0.98f) {
                prevMenuTrackTitle = title;
            }

            // Record equalizer anchor so live 4-bar visualizer renders on GPU (0 Java2D redraws!)
            eqAnchorX = x + w - 27;
            eqAnchorY = y + 26;
            eqVisible = true;

            String[] labels = {
                    tr("wintertide.music.prev"),
                    WintertideMusicEngine.isPaused() ? tr("wintertide.music.play") : tr("wintertide.music.pause"),
                    tr("wintertide.music.next"),
                    tr("wintertide.music.open_folder"),
                    tr("wintertide.music.rescan")
            };
            int gap = 5;
            int totalW = w - 24;
            int bw = (totalW - gap * (labels.length - 1)) / labels.length;
            int by = y + 41;
            int bh = 21;
            for (int i = 0; i < labels.length; i++) {
                int bx = x + 12 + i * (bw + gap);
                btnBounds[i][0] = bx; btnBounds[i][1] = by; btnBounds[i][2] = bw; btnBounds[i][3] = bh;
                float bHov = animBank.step("mp_btn_" + i, isInside(mouseX, mouseY, bx, by, bw, bh) ? 1f : 0f,
                        0.05f, dt, animate);
                boolean primary = (i == 1);
                int bg = primary
                        ? WinterTheme.lerpColor(theme.accentPill, theme.accent, bHov)
                        : WinterTheme.lerpColor(theme.controlBg, theme.controlHoverBg, bHov);
                int border = primary
                        ? (theme.isNewYear ? theme.goldHighlight : theme.accentBorder)
                        : WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, bHov);
                canvas.drawPanel(bx, by, bw, bh, 6.5f, bg, border, 0);
                canvas.drawCenteredText(canvas.ellipsize(labels[i], bw - 6, primary ? 2 : 1, 8.2f),
                        bx + bw * 0.5f, by + bh * 0.5f, primary ? 2 : 1, 8.2f,
                        primary ? theme.accentText : theme.textPrimary);
            }
        }

        @Override
        boolean onClick(double mx, double my) {
            for (int i = 0; i < 5; i++) {
                int[] b = btnBounds[i];
                if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                    switch (i) {
                        case 0 -> WintertideMusicEngine.prevTrack();
                        case 1 -> WintertideMusicEngine.togglePause();
                        case 2 -> WintertideMusicEngine.nextTrack();
                        case 3 -> openMusicFolder();
                        case 4 -> { MusicPlaylistManager.rescanCustomTracks(); showToast(tr("wintertide.ui.saved")); }
                    }
                    return true;
                }
            }
            return false;
        }
    }

    private final class MusicUrlImportRow extends ControlRow {
        private int inputX, inputY, inputW, inputH;
        private int dlX, dlY, dlW, dlH;

        MusicUrlImportRow() { super("music_url", "wintertide.music.url_title", "wintertide.music.url_desc"); }

        @Override int height(int width) { return 76; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            canvas.drawPanel(x, y, w, h, 10f, theme.cardBg, theme.cardBorder, 0);

            canvas.drawText(canvas.ellipsize(tr(titleKey), w - 24, 2, 9.3f), x + 12, y + 8, 2, 9.3f, theme.textPrimary);
            String status = MusicPlaylistManager.getLastStatusMessage();
            String sub = status.isEmpty() ? tr(descKey) : status;
            drawWrappedDesc(sub, x + 12, y + 21, w - 24, status.isEmpty() ? theme.textMuted : theme.accent);

            dlW = 74; dlH = 21;
            dlX = x + w - dlW - 12;
            dlY = y + 46;

            inputX = x + 12; inputY = dlY;
            inputW = dlX - inputX - 6; inputH = 21;

            boolean focused = textFocus == TextFocus.MUSIC_URL;
            canvas.drawPanel(inputX, inputY, inputW, inputH, 6.5f, theme.controlBg,
                    focused ? theme.accentBorder : theme.cardBorder, 0);
            String shown = musicUrlInput.isEmpty() ? tr("wintertide.music.url_placeholder") : musicUrlInput;
            if (focused && (System.currentTimeMillis() / 500) % 2 == 0) shown = musicUrlInput + "|";
            canvas.pushClip(inputX + 6, inputY + 2, inputW - 12, inputH - 4);
            canvas.drawText(shown, inputX + 8, inputY + 5.5f, 0, 8.3f,
                    musicUrlInput.isEmpty() && !focused ? theme.textMuted : theme.textPrimary);
            canvas.popClip();

            float dlHov = animBank.step("url_dl", isInside(mouseX, mouseY, dlX, dlY, dlW, dlH) ? 1f : 0f, 0.05f, dt, animate);
            canvas.drawPanel(dlX, dlY, dlW, dlH, 6.5f,
                    urlDownloading ? theme.controlBg : WinterTheme.lerpColor(theme.accentPill, theme.accent, dlHov),
                    theme.isNewYear ? theme.goldHighlight : theme.accentBorder, 0);
            canvas.drawCenteredText(urlDownloading ? "..." : tr("wintertide.music.download"),
                    dlX + dlW * 0.5f, dlY + dlH * 0.5f, 1, 8.3f, theme.accentText);
        }

        @Override
        boolean onClick(double mx, double my) {
            if (isInside(mx, my, inputX, inputY, inputW, inputH)) {
                textFocus = TextFocus.MUSIC_URL;
                return true;
            }
            if (isInside(mx, my, dlX, dlY, dlW, dlH)) {
                triggerUrlDownload();
                return true;
            }
            return false;
        }
    }

    private final class MusicPlaylistTracksRow extends ControlRow {
        private final List<int[]> plBounds = new ArrayList<>();
        private final List<String> plKeys = new ArrayList<>();
        private int newPlX, newPlY, newPlW, newPlH;
        private int listX, listY, listW;
        private static final int TRACK_ROW_H = 20;

        MusicPlaylistTracksRow() { super("music_tracks", "wintertide.music.playlist_title", "wintertide.music.playlist_desc"); }

        @Override
        int height(int width) {
            return 68 + MusicPlaylistManager.getAllAvailableTracks().size() * TRACK_ROW_H + 10;
        }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            canvas.drawPanel(x, y, w, h, 10f, theme.cardBg, theme.cardBorder, 0);

            canvas.drawText(canvas.ellipsize(tr(titleKey), w - 24, 2, 9.3f), x + 12, y + 8, 2, 9.3f, theme.textPrimary);
            canvas.drawText(canvas.ellipsize(tr(descKey), w - 24, 0, 8.0f), x + 12, y + 21, 0, 8.0f, theme.textMuted);

            plBounds.clear();
            plKeys.clear();
            int px = x + 12, py = y + 37;
            String activeKey = ConfigManager.get().music.activePlaylist;
            for (var entry : MusicPlaylistManager.getPlaylists().entrySet()) {
                String lbl = entry.getValue().name + " (" + entry.getValue().trackIds.size() + ")";
                int pw = Math.min(132, Math.round(canvas.textWidth(lbl, 1, 8.1f)) + 18);
                if (px + pw > x + w - 80) break;
                boolean active = entry.getKey().equals(activeKey);
                float phov = animBank.step("pl_" + entry.getKey(), isInside(mouseX, mouseY, px, py, pw, 19) ? 1f : 0f, 0.05f, dt, animate);
                int bg = active ? theme.accentPill : WinterTheme.lerpColor(theme.controlBg, theme.controlHoverBg, phov);
                canvas.drawPanel(px, py, pw, 19, 6.5f, bg,
                        active ? theme.accentBorder : WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, phov), 0);
                canvas.drawCenteredText(canvas.ellipsize(lbl, pw - 8, 1, 8.1f),
                        px + pw * 0.5f, py + 9.5f, 1, 8.1f, active ? theme.accentText : theme.textSecondary);
                plBounds.add(new int[]{px, py, pw, 19});
                plKeys.add(entry.getKey());
                px += pw + 5;
            }

            newPlW = 68; newPlH = 19;
            newPlX = x + w - newPlW - 12;
            newPlY = py;
            float npHov = animBank.step("pl_new", isInside(mouseX, mouseY, newPlX, newPlY, newPlW, newPlH) ? 1f : 0f, 0.05f, dt, animate);
            canvas.drawPanel(newPlX, newPlY, newPlW, newPlH, 6.5f,
                    WinterTheme.lerpColor(theme.controlBg, theme.controlHoverBg, npHov), theme.accentBorder, 0);
            canvas.drawCenteredText(tr("wintertide.music.new_playlist"),
                    newPlX + newPlW * 0.5f, newPlY + 9.5f, 1, 8.1f, theme.textPrimary);

            listX = x + 12; listY = y + 62; listW = w - 24;
            List<MusicPlaylistManager.TrackEntry> allTracks = MusicPlaylistManager.getAllAvailableTracks();
            MusicPlaylistManager.TrackEntry playing = WintertideMusicEngine.getCurrentTrack();

            for (int i = 0; i < allTracks.size(); i++) {
                MusicPlaylistManager.TrackEntry te = allTracks.get(i);
                int ty = listY + i * TRACK_ROW_H;
                boolean rowHover = isInside(mouseX, mouseY, listX, ty, listW, TRACK_ROW_H - 1);
                float rHov = animBank.step("trk_" + i, rowHover ? 1f : 0f, 0.05f, dt, animate);
                boolean isPlaying = playing != null && playing.id().equals(te.id());
                boolean included = MusicPlaylistManager.isTrackInActivePlaylist(te.id());

                if (isPlaying) {
                    canvas.fillRounded(listX, ty, listW, TRACK_ROW_H - 2, 5.5f, theme.accentSoft);
                } else if (rHov > 0.02f) {
                    canvas.fillRounded(listX, ty, listW, TRACK_ROW_H - 2, 5.5f,
                            WinterTheme.withAlpha(theme.cardHoverBg, Math.round(0xB4 * rHov)));
                }

                int cbX = listX + listW - 17;
                int cbY = ty + 3;
                int checkCol = theme.isNewYear ? theme.secondaryAccent : theme.accentPill;
                canvas.drawPanel(cbX, cbY, 13, 13, 3.8f, included ? checkCol : theme.controlBg,
                        included ? theme.accentBorder : theme.cardBorder, 0);
                if (included) {
                    canvas.drawIcon(WebUiCanvas.Icon.CHECK, cbX + 6.5f, cbY + 6.5f, 8.0f, 0xFFFFFFFF);
                }

                String text = (i + 1) + ". " + te.title() + " — " + te.subtitle();
                int col = isPlaying ? (theme.isNewYear ? theme.goldHighlight : theme.textPrimary)
                        : WinterTheme.lerpColor(included ? theme.textSecondary : theme.textMuted, theme.textPrimary, rHov);
                canvas.drawText(canvas.ellipsize(text, listW - 28, isPlaying ? 2 : 0, 8.2f),
                        listX + 7, ty + 4.5f, isPlaying ? 2 : 0, 8.2f, col);
            }
        }

        @Override
        boolean onClick(double mx, double my) {
            for (int i = 0; i < plBounds.size(); i++) {
                int[] b = plBounds.get(i);
                if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                    MusicPlaylistManager.setActivePlaylist(plKeys.get(i));
                    showToast(tr("wintertide.ui.saved"));
                    return true;
                }
            }
            if (isInside(mx, my, newPlX, newPlY, newPlW, newPlH)) {
                int idx = MusicPlaylistManager.getPlaylists().size() + 1;
                MusicPlaylistManager.createPlaylist("My Mix " + idx);
                showToast("My Mix " + idx);
                return true;
            }
            List<MusicPlaylistManager.TrackEntry> allTracks = MusicPlaylistManager.getAllAvailableTracks();
            for (int i = 0; i < allTracks.size(); i++) {
                int ty = listY + i * TRACK_ROW_H;
                if (isInside(mx, my, listX, ty, listW, TRACK_ROW_H - 1)) {
                    MusicPlaylistManager.TrackEntry te = allTracks.get(i);
                    if (mx >= listX + listW - 23) {
                        MusicPlaylistManager.toggleTrackInActivePlaylist(te.id());
                    } else {
                        WintertideMusicEngine.playSpecificTrack(te.id());
                    }
                    return true;
                }
            }
            return false;
        }
    }

    private final class ActionButtonRow extends ControlRow {
        private final String buttonKey;
        private final Runnable action;
        private int btnX, btnY, btnW, btnH;

        ActionButtonRow(String id, String titleKey, String descKey, String buttonKey, Runnable action) {
            super(id, titleKey, descKey);
            this.buttonKey = buttonKey;
            this.action = action;
        }

        @Override int height(int width) { return 50; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            float hov = animBank.step("row_" + id, hovered ? 1f : 0f, 0.055f, dt, animate);
            canvas.drawPanel(x, y, w, h, 10f,
                    WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov),
                    WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, hov), 0);

            btnW = 92; btnH = 22;
            btnX = x + w - btnW - 12;
            btnY = y + (h - btnH) / 2;

            canvas.drawText(canvas.ellipsize(tr(titleKey), w - btnW - 32, 2, 9.3f),
                    x + 12, y + 8, 2, 9.3f, theme.textPrimary);
            drawWrappedDesc(tr(descKey), x + 12, y + 21, w - btnW - 32, theme.textMuted);

            float bHov = animBank.step("act_btn_" + id, isInside(mouseX, mouseY, btnX, btnY, btnW, btnH) ? 1f : 0f, 0.05f, dt, animate);
            canvas.drawGradientPill(btnX, btnY, btnW, btnH, 7.5f,
                    WinterTheme.lerpColor(theme.accentPill, theme.accent, bHov),
                    theme.accent,
                    theme.isNewYear ? theme.goldHighlight : theme.accentBorder);
            canvas.drawIcon(WebUiCanvas.Icon.FIREWORK, btnX + 12, btnY + btnH * 0.5f, 9.0f,
                    theme.isNewYear ? theme.goldHighlight : theme.accentText);
            canvas.drawCenteredText(canvas.ellipsize(tr(buttonKey), btnW - 22, 2, 8.3f),
                    btnX + 8 + btnW * 0.5f, btnY + btnH * 0.5f, 2, 8.3f, theme.accentText);
        }

        @Override
        boolean onClick(double mx, double my) {
            action.run();
            return true;
        }
    }

    private final class ToggleRow extends ControlRow {
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;

        ToggleRow(String id, String titleKey, String descKey, BooleanSupplier getter, Consumer<Boolean> setter) {
            super(id, titleKey, descKey);
            this.getter = getter;
            this.setter = setter;
        }

        @Override int height(int width) { return 48; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            float hov = animBank.step("row_" + id, hovered ? 1f : 0f, 0.055f, dt, animate);
            canvas.drawPanel(x, y, w, h, 10f,
                    WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov),
                    WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, hov), 0);

            int textMaxW = w - 62;
            canvas.drawText(canvas.ellipsize(tr(titleKey), textMaxW, 2, 9.3f),
                    x + 12, y + 7.5f, 2, 9.3f, theme.textPrimary);
            drawWrappedDesc(tr(descKey), x + 12, y + 20.5f, textMaxW, theme.textMuted);

            float p = animBank.step("tog_" + id, getter.getAsBoolean() ? 1f : 0f, 0.055f, dt, animate);
            int onCol = theme.isNewYear ? theme.secondaryAccent : theme.accentPill;
            canvas.drawToggle(x + w - 45, y + (h - 17) * 0.5f, 33, 17,
                    p, theme.controlBg, onCol, theme.cardBorder);
        }

        @Override
        boolean onClick(double mx, double my) {
            setter.accept(!getter.getAsBoolean());
            return true;
        }
    }

    private final class SliderRow extends ControlRow implements DraggableRow {
        private final double min, max;
        private final DoubleSupplier getter;
        private final DoubleConsumer setter;
        private final java.util.function.DoubleFunction<String> formatter;
        private final int gradLeft, gradRight;
        private int trackX, trackW;

        SliderRow(String id, String titleKey, String descKey, double min, double max,
                  DoubleSupplier getter, DoubleConsumer setter, java.util.function.DoubleFunction<String> formatter,
                  int gradLeft, int gradRight) {
            super(id, titleKey, descKey);
            this.min = min;
            this.max = max;
            this.getter = getter;
            this.setter = setter;
            this.formatter = formatter;
            this.gradLeft = gradLeft;
            this.gradRight = gradRight;
        }

        @Override int height(int width) { return 58; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            boolean dragging = activeDrag == this;
            float hov = animBank.step("row_" + id, (hovered || dragging) ? 1f : 0f, 0.055f, dt, animate);
            canvas.drawPanel(x, y, w, h, 10f,
                    WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov),
                    WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, hov), 0);

            double val = getter.getAsDouble();
            String valStr = formatter.apply(val);
            int valPillW = Math.round(canvas.textWidth(valStr, 1, 8.1f)) + 14;
            int valPillX = x + w - valPillW - 12;

            canvas.drawText(canvas.ellipsize(tr(titleKey), w - valPillW - 32, 2, 9.3f),
                    x + 12, y + 7, 2, 9.3f, theme.textPrimary);

            canvas.drawPanel(valPillX, y + 6, valPillW, 16, 5.5f, theme.accentSoft, theme.accentBorder, 0);
            canvas.drawCenteredText(valStr, valPillX + valPillW * 0.5f, y + 14f, 1, 8.1f, theme.textPrimary);

            canvas.drawText(canvas.ellipsize(tr(descKey), w - 24, 0, 7.9f),
                    x + 12, y + 21, 0, 7.9f, theme.textMuted);

            trackX = x + 13;
            trackW = w - 26;
            float norm = (float) ((val - min) / (max - min));
            int left = gradLeft != 0 ? gradLeft : theme.accentPill;
            int right = gradRight != 0 ? gradRight : (theme.isNewYear ? theme.goldHighlight : theme.accent);
            canvas.drawSlider(trackX, y + 36, trackW, norm, theme.controlBg, left, right, hovered || dragging);
        }

        @Override
        boolean onClick(double mx, double my) {
            activeDrag = this;
            onDrag(mx, my);
            return true;
        }

        @Override
        public void onDrag(double mx, double my) {
            if (trackW <= 0) return;
            double norm = Math.max(0.0, Math.min(1.0, (mx - trackX) / (double) trackW));
            setter.accept(min + norm * (max - min));
        }
    }

    private final class ChipRow<T> extends ControlRow {
        private final List<ChipOption<T>> options;
        private final Supplier<T> getter;
        private final Consumer<T> setter;
        private final int[][] chipBounds;

        ChipRow(String id, String titleKey, String descKey, List<ChipOption<T>> options,
                Supplier<T> getter, Consumer<T> setter) {
            super(id, titleKey, descKey);
            this.options = options;
            this.getter = getter;
            this.setter = setter;
            this.chipBounds = new int[options.size()][4];
        }

        private int columnsFor(int width) {
            int count = options.size();
            if (count <= 3) return count;
            if (count == 4 && width >= 300) return 4;
            if (count == 5 && width >= 340) return 5;
            return count == 4 ? 2 : 3;
        }

        @Override
        int height(int width) {
            int cols = columnsFor(width);
            int numRows = (options.size() + cols - 1) / cols;
            return 41 + numRows * 24;
        }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            float hov = animBank.step("row_" + id, hovered ? 1f : 0f, 0.055f, dt, animate);
            canvas.drawPanel(x, y, w, h, 10f,
                    WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov),
                    WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, hov), 0);

            canvas.drawText(canvas.ellipsize(tr(titleKey), w - 24, 2, 9.3f),
                    x + 12, y + 7, 2, 9.3f, theme.textPrimary);
            canvas.drawText(canvas.ellipsize(tr(descKey), w - 24, 0, 7.9f),
                    x + 12, y + 20, 0, 7.9f, theme.textMuted);

            T current = getter.get();
            int count = options.size();
            int cols = columnsFor(w);
            int gap = 5;
            int totalW = w - 24;
            int chipH = 20;
            int startY = y + 35;

            for (int i = 0; i < count; i++) {
                int rowIdx = i / cols;
                int colIdx = i % cols;
                int itemsInThisRow = Math.min(cols, count - rowIdx * cols);
                int chipW = (totalW - gap * (itemsInThisRow - 1)) / itemsInThisRow;
                int cx = x + 12 + colIdx * (chipW + gap);
                int cy = startY + rowIdx * (chipH + 4);

                chipBounds[i][0] = cx; chipBounds[i][1] = cy; chipBounds[i][2] = chipW; chipBounds[i][3] = chipH;

                ChipOption<T> opt = options.get(i);
                boolean active = opt.value().equals(current);
                float cHov = animBank.step("chip_h_" + id + "_" + i, isInside(mouseX, mouseY, cx, cy, chipW, chipH) ? 1f : 0f, 0.05f, dt, animate);
                float cAct = animBank.step("chip_a_" + id + "_" + i, active ? 1f : 0f, 0.06f, dt, animate);

                int baseBg = WinterTheme.lerpColor(theme.controlBg, theme.controlHoverBg, cHov);
                int bg = WinterTheme.lerpColor(baseBg, theme.accentPill, cAct);
                int border = WinterTheme.lerpColor(theme.cardBorder,
                        theme.isNewYear && active ? theme.goldHighlight : theme.accentBorder,
                        Math.max(cHov * 0.6f, cAct));
                canvas.drawPanel(cx, cy, chipW, chipH, 6.5f, bg, border, active ? 0x22FFFFFF : 0);

                String lbl = canvas.ellipsize(tr(opt.labelKey()), chipW - 8, active ? 2 : 1, 8.2f);
                int txtCol = WinterTheme.lerpColor(
                        WinterTheme.lerpColor(theme.textSecondary, theme.textPrimary, cHov),
                        theme.accentText, cAct);
                canvas.drawCenteredText(lbl, cx + chipW * 0.5f, cy + chipH * 0.5f, active ? 2 : 1, 8.2f, txtCol);
            }
        }

        @Override
        boolean onClick(double mx, double my) {
            for (int i = 0; i < options.size(); i++) {
                int[] b = chipBounds[i];
                if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                    setter.accept(options.get(i).value());
                    return true;
                }
            }
            return false;
        }
    }

    private final class AccentColorRow extends ControlRow implements DraggableRow {
        private final int[][] swatchBounds = new int[ACCENT_SWATCHES.length][4];
        private int rgbX, rgbW, rY, gY, bY;
        private int draggingChannel = -1;

        AccentColorRow(String id, String titleKey, String descKey) { super(id, titleKey, descKey); }

        @Override int height(int width) { return 112; }

        @Override
        void render(int x, int y, int w, int h,
                    int mouseX, int mouseY, boolean hovered, float dt, boolean animate, WinterTheme theme) {
            float hov = animBank.step("row_" + id, hovered ? 1f : 0f, 0.055f, dt, animate);
            canvas.drawPanel(x, y, w, h, 10f,
                    WinterTheme.lerpColor(theme.cardBg, theme.cardHoverBg, hov),
                    WinterTheme.lerpColor(theme.cardBorder, theme.accentBorder, hov), 0);

            WintertideConfig cfg = ConfigManager.get();
            int color = cfg.menu.accentColor | 0xFF000000;
            int r = (color >>> 16) & 0xFF;
            int gr = (color >>> 8) & 0xFF;
            int b = color & 0xFF;

            canvas.drawText(canvas.ellipsize(tr(titleKey), w - 24, 2, 9.3f), x + 12, y + 7, 2, 9.3f, theme.textPrimary);
            canvas.drawText(canvas.ellipsize(tr(descKey), w - 24, 0, 7.9f), x + 12, y + 20, 0, 7.9f, theme.textMuted);

            int previewW = 96, previewH = 42;
            int previewX = x + w - previewW - 12;
            int previewY = y + 35;
            canvas.drawGradientPill(previewX, previewY, previewW, previewH, 10f,
                    theme.accentPill, theme.accent, theme.accentBorder);
            String hex = String.format("#%02X%02X%02X", r, gr, b);
            canvas.drawCenteredText("Aa", previewX + previewW * 0.5f, previewY + 14f, 2, 13.0f, theme.accentText);
            canvas.drawCenteredText(hex, previewX + previewW * 0.5f, previewY + 30f, 1, 8.0f, theme.accentText);

            int swSize = 13, swGap = 4;
            int swStartX = previewX + (previewW - (ACCENT_SWATCHES.length * swSize + (ACCENT_SWATCHES.length - 1) * swGap)) / 2;
            int swY = previewY + previewH + 9;
            for (int i = 0; i < ACCENT_SWATCHES.length; i++) {
                int sx = swStartX + i * (swSize + swGap);
                swatchBounds[i][0] = sx; swatchBounds[i][1] = swY; swatchBounds[i][2] = swSize; swatchBounds[i][3] = swSize;
                float cx = sx + swSize * 0.5f, cy = swY + swSize * 0.5f;
                canvas.fillCircle(cx, cy, swSize * 0.5f, ACCENT_SWATCHES[i]);
                if ((ACCENT_SWATCHES[i] & 0xFFFFFF) == (color & 0xFFFFFF)) {
                    canvas.drawCircleRing(cx, cy, swSize * 0.5f + 1.8f, 1.3f, 0xFFFFFFFF);
                }
            }

            rgbX = x + 26;
            rgbW = previewX - rgbX - 34;
            rY = y + 37; gY = y + 57; bY = y + 77;

            canvas.drawText("R", x + 12, rY + 2, 2, 8.5f, theme.textSecondary);
            canvas.drawSlider(rgbX, rY, rgbW, r / 255f, theme.controlBg, 0xFF3A0F14, 0xFFFF5252,
                    isInside(mouseX, mouseY, rgbX, rY, rgbW, 14));
            canvas.drawText(String.valueOf(r), rgbX + rgbW + 7, rY + 2, 0, 8.0f, theme.textMuted);

            canvas.drawText("G", x + 12, gY + 2, 2, 8.5f, theme.textSecondary);
            canvas.drawSlider(rgbX, gY, rgbW, gr / 255f, theme.controlBg, 0xFF0E2E18, 0xFF4ADE80,
                    isInside(mouseX, mouseY, rgbX, gY, rgbW, 14));
            canvas.drawText(String.valueOf(gr), rgbX + rgbW + 7, gY + 2, 0, 8.0f, theme.textMuted);

            canvas.drawText("B", x + 12, bY + 2, 2, 8.5f, theme.textSecondary);
            canvas.drawSlider(rgbX, bY, rgbW, b / 255f, theme.controlBg, 0xFF0D1D3B, 0xFF5B7FFF,
                    isInside(mouseX, mouseY, rgbX, bY, rgbW, 14));
            canvas.drawText(String.valueOf(b), rgbX + rgbW + 7, bY + 2, 0, 8.0f, theme.textMuted);
        }

        @Override
        boolean onClick(double mx, double my) {
            WintertideConfig cfg = ConfigManager.get();
            for (int i = 0; i < ACCENT_SWATCHES.length; i++) {
                int[] b = swatchBounds[i];
                if (isInside(mx, my, b[0], b[1], b[2], b[3])) {
                    cfg.menu.accentColor = ACCENT_SWATCHES[i];
                    saveWithToast();
                    return true;
                }
            }
            if (isInside(mx, my, rgbX - 4, rY, rgbW + 8, 15)) {
                draggingChannel = 0; activeDrag = this; onDrag(mx, my); return true;
            }
            if (isInside(mx, my, rgbX - 4, gY, rgbW + 8, 15)) {
                draggingChannel = 1; activeDrag = this; onDrag(mx, my); return true;
            }
            if (isInside(mx, my, rgbX - 4, bY, rgbW + 8, 15)) {
                draggingChannel = 2; activeDrag = this; onDrag(mx, my); return true;
            }
            return false;
        }

        @Override
        public void onDrag(double mx, double my) {
            if (rgbW <= 0 || draggingChannel < 0) return;
            WintertideConfig cfg = ConfigManager.get();
            int c = cfg.menu.accentColor | 0xFF000000;
            int r = (c >>> 16) & 0xFF;
            int gr = (c >>> 8) & 0xFF;
            int bl = c & 0xFF;
            int val = (int) Math.round(Math.max(0.0, Math.min(1.0, (mx - rgbX) / (double) rgbW)) * 255.0);
            switch (draggingChannel) {
                case 0 -> r = val;
                case 1 -> gr = val;
                case 2 -> bl = val;
            }
            cfg.menu.accentColor = 0xFF000000 | (r << 16) | (gr << 8) | bl;
        }
    }
}
