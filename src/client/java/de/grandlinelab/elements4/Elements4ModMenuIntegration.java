package de.grandlinelab.elements4;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/**
 * Hängt den Einstellungs-Screen in Mod Menu ein: ESC → Mods → Elements 4 Tool
 * → Zahnrad.
 *
 * Der Einstiegspunkt "modmenu" wird von Fabric nur geladen, wenn Mod Menu
 * installiert ist – ohne Mod Menu wird diese Klasse also nie angefasst und die
 * Mod läuft unverändert weiter (Konfiguration dann per .properties-Datei).
 */
public class Elements4ModMenuIntegration implements ModMenuApi {

	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return Elements4ConfigScreen::new;
	}
}
