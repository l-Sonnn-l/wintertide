package dev.sonnn.wintertide.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.sonnn.wintertide.ui.WintertideScreen;

/**
 * Optional Mod Menu integration so players can open the Wintertide settings screen directly from Mod Menu.
 */
public class WintertideModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return WintertideScreen::new;
    }
}
