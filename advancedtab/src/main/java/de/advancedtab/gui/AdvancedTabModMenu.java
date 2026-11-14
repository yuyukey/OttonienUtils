package de.advancedtab.gui;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Einstellungs-Knopf in Mod Menu. Wird nur geladen, wenn Mod Menu installiert ist. */
public class AdvancedTabModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return SettingsScreen::new;
	}
}
