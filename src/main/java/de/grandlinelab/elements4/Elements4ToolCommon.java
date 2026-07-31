package de.grandlinelab.elements4;

import net.fabricmc.api.ModInitializer;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Haupt-Entrypoint: registriert den mitgelieferten, eigenen Sound sowie die
 * Plätze für selbst hinzugefügte Sounds.
 *
 * Sound-Events müssen während der Mod-Initialisierung (vor dem Einfrieren der
 * Registries) angemeldet werden – deshalb passiert das hier im ModInitializer
 * und nicht im Client-Entrypoint.
 *
 * Für eigene Sounds heißt das: Wie viele Dateien im Sound-Ordner liegen, steht
 * zu diesem Zeitpunkt noch nicht fest bzw. kann sich später ändern. Deshalb
 * werden fest {@link #MAX_CUSTOM_SOUNDS} leere "Plätze" registriert, denen das
 * Ressourcenpaket später Dateien zuordnet (siehe {@link Elements4CustomSounds}).
 * So lassen sich neue Sounds ohne Neustart des Spiels nachladen.
 */
public class Elements4ToolCommon implements ModInitializer {

	public static final String MOD_ID = "elements_4_tool";

	/** So viele selbst hinzugefügte Sounds sind gleichzeitig nutzbar. */
	public static final int MAX_CUSTOM_SOUNDS = 8;

	public static final Identifier HELLO_THERE_ID =
			Identifier.fromNamespaceAndPath(MOD_ID, "hello_there");

	/** Wird nach der Registrierung gesetzt; vom Client zum Abspielen genutzt. */
	public static SoundEvent helloThere;

	/** Plätze für eigene Sounds, in der Reihenfolge custom_1 … custom_N. */
	public static final List<SoundEvent> customSlots = new ArrayList<>(MAX_CUSTOM_SOUNDS);

	/** Pfad-/Dateiname des Platzes mit dem angegebenen Index (0-basiert). */
	public static String customSlotName(int index) {
		return "custom_" + (index + 1);
	}

	@Override
	public void onInitialize() {
		helloThere = register(HELLO_THERE_ID);

		for (int i = 0; i < MAX_CUSTOM_SOUNDS; i++) {
			customSlots.add(register(
					Identifier.fromNamespaceAndPath(MOD_ID, customSlotName(i))));
		}
	}

	private static SoundEvent register(Identifier id) {
		return Registry.register(
				BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}
}
