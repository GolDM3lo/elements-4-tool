package de.grandlinelab.elements4;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Elements 4 Tool – rein client-seitige Quality-of-Life-Mod für den
 * Elements-4-Server. Sie sammelt die Reminder für Sachen, die der Server nur
 * versteckt mitzählt.
 *
 * Enthaltene Funktionen (jede mit eigener Kategorie in den Einstellungen und
 * eigenem Ton, eigener Farbe und eigenem Schalter):
 *
 * <ul>
 *   <li>{@link AutominerReminder} – Cooldown der Autominer-Werkzeuge (Standard 10 s)</li>
 *   <li>{@link WaldgeistReminder} – Cooldown des Bernstein-Beutels, mit dem der
 *       Waldgeist beschworen wird (60 s)</li>
 * </ul>
 *
 * Gemeinsam ist beiden nur die Darstellung: dieselbe Countdown-Anzeige
 * ({@link Elements4Hud}) an derselben, frei wählbaren Stelle.
 *
 * Die Mod greift NICHT ins Gameplay ein (sendet keine Pakete, klickt nichts
 * automatisch) – sie beobachtet nur deine eigenen Klicks und zeigt einen Reminder.
 *
 * Eingestellt wird alles über ESC → Mods → Elements 4 Tool (siehe
 * {@link Elements4ConfigScreen}) oder direkt in config/elements-4-tool.properties.
 */
public class Elements4ToolClient implements ClientModInitializer {

	public static final String MOD_ID = Elements4ToolCommon.MOD_ID;
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitializeClient() {
		Elements4Config config = Elements4Config.INSTANCE;
		config.load();

		// Sound-Ordner einlesen und das Ressourcenpaket schreiben. Aktiviert wird es
		// hier bewusst nicht – das würde einen Ressourcen-Neuladen mitten im Hochfahren
		// auslösen. Ist es aus einer früheren Sitzung aktiv, greift es sofort; sonst
		// genügt einmal "Sounds neu laden" im Config-Screen.
		Elements4CustomSounds.refresh();

		// Die Funktionen selbst hängen sich in die passenden Ereignisse ein
		AutominerReminder.register();
		WaldgeistReminder.register();

		// Jeden Client-Tick prüfen, ob ein Cooldown abgelaufen ist
		ClientTickEvents.END_CLIENT_TICK.register(Elements4ToolClient::onClientTick);

		// Countdown-Anzeige vor den Chat hängen, damit Chatzeilen darüber liegen
		HudElementRegistry.attachElementBefore(
				VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(MOD_ID, "cooldown"),
				new Elements4Hud());

		for (Elements4Config.FeatureConfig feature : config.features) {
			LOGGER.info("[Elements 4 Tool] {}: aktiv={}, Stichwort='{}', Cooldown={}s, "
							+ "sound={} ({}, vol={}), titel={}, hud={}",
					feature.title, feature.enabled, feature.keyword, feature.cooldownSeconds,
					feature.useSound, feature.soundName, feature.soundVolume,
					feature.useTitle, feature.showHud);
		}
	}

	private static void onClientTick(Minecraft client) {
		if (Cooldowns.isEmpty()) {
			return;
		}
		for (Cooldowns.Running finished : Cooldowns.collectFinished(System.currentTimeMillis())) {
			notifyReady(client, finished);
		}
	}

	private static void notifyReady(Minecraft client, Cooldowns.Running finished) {
		if (client.player == null) {
			return;
		}
		Elements4Config.FeatureConfig feature = finished.feature();

		if (feature.useTitle) {
			// fadeIn, stay, fadeOut (in Ticks; 20 Ticks = 1 Sekunde)
			client.gui.setTimes(2, 40, 8);
			client.gui.setSubtitle(Component.literal("§7" + finished.label()));
			client.gui.setTitle(Component.literal("§a§l" + feature.readyMessage));
		}

		if (feature.useSound) {
			playReminderSound(feature);
		}
	}

	/** Mehr als das bringt kaum noch etwas und klingt nur noch matschig. */
	private static final int MAX_SOUND_LAYERS = 4;

	/**
	 * Spielt den für diese Funktion eingestellten Ton ab. Wird auch vom
	 * "Ton testen"-Knopf im Config-Screen benutzt – dort bewusst unabhängig davon,
	 * ob der Ton gerade eingeschaltet ist.
	 *
	 * Wichtig: die 2-Argument-Variante von {@code SimpleSoundInstance.forUI}
	 * setzt intern fest Lautstärke 0.25 – deshalb immer die 3-Argument-Variante
	 * mit eigener Lautstärke.
	 */
	public static void playReminderSound(Elements4Config.FeatureConfig feature) {
		Minecraft client = Minecraft.getInstance();
		SoundEvent sound = feature.resolveSound();
		if (sound == null) {
			return; // eigener Clip noch nicht registriert
		}

		float volume = Math.min(1.0f, feature.soundVolume);
		int layers = soundLayers(feature.soundVolume);
		for (int i = 0; i < layers; i++) {
			client.getSoundManager().play(
					SimpleSoundInstance.forUI(sound, feature.soundPitch, volume));
		}
	}

	/**
	 * Wie oft der Ton gleichzeitig gestartet wird, um über 100 % hinauszukommen.
	 *
	 * Minecraft kappt die Lautstärke einer einzelnen Sound-Instanz hart bei 1.0
	 * (`SoundEngine.calculateVolume`: {@code Mth.clamp(volume, 0, 1) * ...}), ein
	 * Wert von 2.0 klingt deshalb exakt wie 1.0. Zwei gleichzeitig gestartete
	 * Instanzen desselben Tons summieren sich dagegen im Mixer und sind rund 6 dB
	 * lauter – das ist der einzige Weg ohne Eingriff in die Sound-Engine.
	 */
	private static int soundLayers(float volume) {
		if (volume <= 1.0f) {
			return 1;
		}
		// aufrunden, damit schon der erste Schritt über 100 % hörbar lauter ist
		// und nicht erst ab ~120 % etwas passiert
		return Math.min(MAX_SOUND_LAYERS, 1 + (int) Math.ceil((volume - 1.0f) * 3.0f));
	}
}
