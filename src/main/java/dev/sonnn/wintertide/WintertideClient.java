package dev.sonnn.wintertide;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.events.CozyWarmthController;
import dev.sonnn.wintertide.events.FireworkShowcaseController;
import dev.sonnn.wintertide.events.SeasonalEventsController;
import dev.sonnn.wintertide.music.WintertideMusicEngine;
import dev.sonnn.wintertide.snow.DynamicWeatherController;
import dev.sonnn.wintertide.snow.SnowfallRenderer;
import dev.sonnn.wintertide.snow.WorldSnowCoverRenderer;
import dev.sonnn.wintertide.ui.LiquidGlassBackdrop;
import dev.sonnn.wintertide.ui.WintertideOnboardingScreen;
import dev.sonnn.wintertide.ui.WintertideScreen;
import dev.sonnn.wintertide.visual.SantaHatRenderLayer;
import dev.sonnn.wintertide.visual.WinterHudRenderer;
import dev.sonnn.wintertide.visual.WinterScreenDecorator;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class WintertideClient implements ClientModInitializer {
    public static final String MOD_ID = "wintertide";
    public static final Logger LOGGER = LoggerFactory.getLogger("Wintertide");

    private static KeyMapping openMenuKey;
    private static KeyMapping toggleModKey;

    public static KeyMapping getOpenMenuKey() {
        return openMenuKey;
    }

    @Override
    public void onInitializeClient() {
        ConfigManager.load();
        WintertideMusicEngine.start();
        WinterHudRenderer.register();
        FireworkShowcaseController.registerHud();
        WinterScreenDecorator.register();
        SantaHatRenderLayer.register();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main")
        );

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "wintertide.key.open_menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_F8,
                category
        ));

        toggleModKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "wintertide.key.toggle_mod",
                InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(),
                category
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WintertideMusicEngine.tickClient();

            if (client.level != null) {
                // Always tick showcase even if Singleplayer PauseScreen paused the game on ESC,
                // so ESC cleanly exits the firework showcase and reopens WintertideScreen!
                FireworkShowcaseController.tick(client);
                if (!client.isPaused()) {
                    DynamicWeatherController.tick();
                    CozyWarmthController.tick(client);
                    SeasonalEventsController.tick(client);
                }
            } else {
                SnowfallRenderer.reset();
                WorldSnowCoverRenderer.invalidate();
                CozyWarmthController.reset();
                SeasonalEventsController.reset();
                FireworkShowcaseController.cancelAndReset();
            }

            while (openMenuKey.consumeClick()) {
                if (FireworkShowcaseController.isActive()) {
                    FireworkShowcaseController.cancelAndReset();
                    client.gui.setScreen(new WintertideScreen(null, WintertideScreen.Tab.EVENTS, 0f));
                } else if (client.gui.screen() instanceof WintertideScreen) {
                    client.gui.setScreen(null);
                } else {
                    client.gui.setScreen(new WintertideScreen(client.gui.screen()));
                }
            }
            while (toggleModKey.consumeClick()) {
                var cfg = ConfigManager.get();
                cfg.modEnabled = !cfg.modEnabled;
                ConfigManager.save();
                WorldSnowCoverRenderer.onSnowCoverSettingChanged();
            }
        });

        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            WorldSnowCoverRenderer.collectSubmits(context);
            SnowfallRenderer.collectSubmits(context);
            SeasonalEventsController.collectSubmits(context);
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            WintertideMusicEngine.stop();
            LiquidGlassBackdrop.releaseAll();
            WintertideScreen.releaseStaticResources();
            WintertideOnboardingScreen.releaseStaticResources();
            ConfigManager.save();
        });

        LOGGER.info("Wintertide 1.0.0 initialized (author: Son_n_n, Minecraft 26.3)");
    }
}
