package de.grandlinelab.elements4;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Alle laufenden Cooldowns – egal von welcher Funktion. Die Funktionen
 * ({@link AutominerReminder}, {@link WaldgeistReminder}) tragen hier nur ein,
 * was sie erkannt haben; Melden und Anzeigen passiert zentral in
 * {@link Elements4ToolClient} bzw. {@link Elements4Hud}.
 *
 * Jeder Eintrag kennt seine Funktion, damit Ton, Farbe und Meldung aus dem
 * richtigen {@link Elements4Config.FeatureConfig} kommen.
 */
public final class Cooldowns {

	/**
	 * Ein laufender Cooldown. Start- UND Endzeit werden gemerkt, damit die
	 * Ring-Anzeige den Füllstand berechnen kann – und zwar bezogen auf die Dauer,
	 * die beim Auslösen galt (eine Änderung im Config-Screen soll einen bereits
	 * laufenden Ring nicht springen lassen). Das Item wird als Kopie festgehalten,
	 * um es als Symbol in der Ringmitte zu zeichnen.
	 */
	public record Running(Elements4Config.FeatureConfig feature, ItemStack icon, String label,
			long startedAt, long endsAt) {

		public double remainingSeconds(long now) {
			return Math.max(0.0, (endsAt - now) / 1000.0);
		}

		/** 1.0 = gerade gestartet, 0.0 = abgelaufen. */
		public double fraction(long now) {
			long total = endsAt - startedAt;
			if (total <= 0L) {
				return 0.0;
			}
			return Math.max(0.0, Math.min(1.0, (endsAt - now) / (double) total));
		}
	}

	// Schlüssel = eindeutiger Name des Cooldowns (beim Autominer je Werkzeug).
	// LinkedHashMap, damit mehrere Anzeigen nicht bei jedem Frame die Reihenfolge tauschen.
	private static final Map<String, Running> ACTIVE = new LinkedHashMap<>();

	private Cooldowns() {
	}

	/** Laufende Cooldowns – nur lesend, für die HUD-Anzeige. */
	public static Map<String, Running> active() {
		return Collections.unmodifiableMap(ACTIVE);
	}

	public static boolean isRunning(String key) {
		return ACTIVE.containsKey(key);
	}

	/** Startet (oder erneuert) einen Cooldown mit der Dauer aus der Funktion. */
	public static void start(String key, Elements4Config.FeatureConfig feature, ItemStack icon, String label) {
		long now = System.currentTimeMillis();
		ACTIVE.put(key, new Running(feature, icon, label, now, now + feature.cooldownMs()));
	}

	/** Bricht einen Cooldown ab, ohne zu melden (Fehlstart korrigieren). */
	public static void cancel(String key) {
		ACTIVE.remove(key);
	}

	public static boolean isEmpty() {
		return ACTIVE.isEmpty();
	}

	/** Entfernt alle abgelaufenen Cooldowns und gibt sie zum Melden zurück. */
	public static List<Running> collectFinished(long now) {
		List<Running> finished = null;
		Iterator<Map.Entry<String, Running>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Running running = it.next().getValue();
			if (now >= running.endsAt()) {
				it.remove();
				if (finished == null) {
					finished = new ArrayList<>(2);
				}
				finished.add(running);
			}
		}
		return finished == null ? List.of() : finished;
	}
}
