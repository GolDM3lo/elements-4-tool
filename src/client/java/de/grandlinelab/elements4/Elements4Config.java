package de.grandlinelab.elements4;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Einstellungen der Mod – gehalten in einer Instanz, damit der Config-Screen
 * (ESC → Mods → Elements 4 Tool) die Werte direkt ändern kann und die Mod sie
 * sofort benutzt. Gespeichert wird beim Schließen des Screens.
 *
 * Aufgeteilt nach Funktion: jede Funktion der Mod hat ihren eigenen
 * {@link FeatureConfig} mit eigenem Ton, eigener Farbe und eigenem Schalter.
 * In der Datei erkennt man das am Präfix ({@code autominer.} bzw.
 * {@code waldgeist.}), im Menü an der Überschrift der Kategorie. Nur was beide
 * teilen (Darstellung und Position der Countdown-Anzeige) steht ohne Präfix.
 *
 * Datei: config/elements-4-tool.properties (ISO-8859-1, wie bei .properties üblich).
 * Eine vorhandene config/autominer-reminder.properties aus der Vorgängerversion
 * wird beim ersten Start einmalig übernommen.
 */
public final class Elements4Config {

	public static final Elements4Config INSTANCE = new Elements4Config();

	/** Mitgelieferte Töne; "hello" ist der eigene Clip aus der Mod. */
	public static final List<String> BUILTIN_SOUND_NAMES =
			List.of("hello", "bell", "anvil", "levelup", "amethyst", "xp");

	public static final double DEFAULT_HUD_X = 0.01;
	public static final double DEFAULT_HUD_Y = 0.02;

	private static final String FILE_NAME = "elements-4-tool.properties";
	private static final String LEGACY_FILE_NAME = "autominer-reminder.properties";

	/** Darstellung des Countdowns – gilt für alle Funktionen gemeinsam. */
	public enum HudStyle {
		RING("Kreis"),
		TEXT("Text");

		public final String label;

		HudStyle(String label) {
			this.label = label;
		}
	}

	/** Woran der Waldgeist-Reminder erkennt, dass beschworen wurde. */
	public enum Trigger {
		KLICK("Rechtsklick"),
		CHAT("Server-Meldung"),
		BEIDES("Beides");

		public final String label;

		Trigger(String label) {
			this.label = label;
		}
	}

	/**
	 * Alles, was zu <b>einer</b> Funktion gehört. Dass jede Funktion ihren
	 * eigenen Satz bekommt, ist der ganze Sinn der Kategorien: Ton, Farbe und
	 * Schalter des Autominers hängen nicht am Waldgeist und umgekehrt.
	 */
	public static final class FeatureConfig {

		/** Präfix in der .properties-Datei, z.B. "autominer". */
		public final String id;
		/** Überschrift der Kategorie im Menü, z.B. "Autominer". */
		public final String title;
		/** Kurzbeschreibung im Reiter: was die Funktion tut. */
		public final String description;
		/** Zweite Zeile im Reiter: Auslöser und das Wichtigste zur Bedienung. */
		public final String hint;
		/** Text der Titel-Meldung, wenn der Cooldown durch ist. */
		public final String readyMessage;

		private final String defaultKeyword;
		private final String defaultSoundName;
		public final int defaultAccentColor;

		public boolean enabled = true;
		/** Stichwort in Name oder Lore des Items, an dem die Funktion greift. */
		public String keyword;
		public double cooldownSeconds;
		public boolean useSound = true;
		public String soundName;
		public float soundPitch = 1.0f;          // 0.5 – 2.0
		public float soundVolume = 1.0f;         // 0.0 – 2.0 (1.0 = 100 %; darüber wird geschichtet)
		public boolean useTitle = true;          // Titel in Bildschirmmitte
		public boolean showHud = true;           // Countdown-Anzeige im HUD
		/** Farbe des Rings bzw. der Restzeit, als 0xRRGGBB (ohne Alpha). */
		public int accentColor;

		FeatureConfig(String id, String title, String description, String hint, String readyMessage,
				String keyword, double cooldownSeconds, String soundName, int accentColor) {
			this.id = id;
			this.title = title;
			this.description = description;
			this.hint = hint;
			this.readyMessage = readyMessage;
			this.keyword = this.defaultKeyword = keyword;
			this.cooldownSeconds = cooldownSeconds;
			this.soundName = this.defaultSoundName = soundName;
			this.accentColor = this.defaultAccentColor = accentColor;
		}

		public long cooldownMs() {
			return (long) (cooldownSeconds * 1000.0);
		}

		/**
		 * Löst {@link #soundName} in ein SoundEvent auf. Gibt {@code null} zurück, wenn
		 * der eigene Clip gewählt, aber (noch) nicht registriert ist – dann lieber
		 * gar nichts abspielen als den falschen Ton.
		 */
		public SoundEvent resolveSound() {
			String s = soundName.toLowerCase(Locale.ROOT);
			if (s.equals("hello") || s.equals("hellothere") || s.equals("obiwan")) {
				return Elements4ToolCommon.helloThere;
			}
			SoundEvent builtin = switch (s) {
				case "anvil", "amboss" -> SoundEvents.ANVIL_LAND;
				case "levelup", "level" -> SoundEvents.PLAYER_LEVELUP;
				case "amethyst", "chime" -> SoundEvents.AMETHYST_BLOCK_CHIME;
				case "xp", "ping", "experience" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
				case "bell", "glocke" -> SoundEvents.BELL_BLOCK;
				default -> null;
			};
			if (builtin != null) {
				return builtin;
			}

			// Kein eingebauter Name -> eigene Datei (exakte Schreibweise wie im Ordner)
			SoundEvent custom = Elements4CustomSounds.byName(soundName);
			if (custom != null) {
				return custom;
			}

			// Datei inzwischen gelöscht o.ä. – lieber die Glocke als gar nichts
			return SoundEvents.BELL_BLOCK;
		}
	}

	// ---- Die Funktionen der Mod ----

	/** Meldet, wenn der Autominer-Cooldown eines Werkzeugs abgelaufen ist. */
	public final FeatureConfig autominer = new FeatureConfig(
			"autominer", "Autominer",
			"Meldet, wenn der Cooldown deines Autominer-Werkzeugs abgelaufen ist.",
			"Auslöser: Abbauen mit einem Werkzeug, dessen Lore „Autominer“ enthält · je Werkzeug ein eigener Timer",
			"Autominer bereit!", "Autominer", 10.0, "hello", 0xFFFF55);

	/** Meldet, wann der Waldgeist wieder beschworen werden kann. */
	public final FeatureConfig waldgeist = new FeatureConfig(
			"waldgeist", "Waldgeist",
			"Zeigt den unsichtbaren Cooldown, bis du den Waldgeist wieder beschwören kannst.",
			"Auslöser: Rechtsklick mit dem Bernstein-Beutel · Shift-Rechtsklick bricht einen Fehlstart ab",
			"Waldgeist bereit!", "Bernstein", 60.0, "amethyst", 0x55FF99);

	/** Alle Funktionen in Menü-Reihenfolge. */
	public final List<FeatureConfig> features = List.of(autominer, waldgeist);

	// ---- Nur für den Waldgeist ----

	/**
	 * Stichwort in der Server-Meldung, das die Beschwörung bestätigt. Wird nur
	 * ausgewertet, wenn {@link #waldgeistTrigger} CHAT oder BEIDES ist.
	 */
	public String waldgeistChatKeyword = "Waldgeist";

	/**
	 * Woran der Timer startet. Standard ist der Rechtsklick, weil der Server
	 * nicht zwingend etwas in den Chat schreibt; schreibt er doch etwas, ist
	 * CHAT bzw. BEIDES genauer (dann zählt nur ein tatsächlicher Spawn).
	 */
	public Trigger waldgeistTrigger = Trigger.KLICK;

	// ---- Gemeinsame Anzeige ----

	public HudStyle hudStyle = HudStyle.RING;

	/**
	 * Position des Countdowns als Anteil der Bildschirmgröße (0.0 – 1.0), gemessen
	 * an der linken oberen Ecke des Kästchens. Als Anteil gespeichert, damit die
	 * Anzeige beim Ändern der Fenstergröße oder der GUI-Skalierung dort bleibt,
	 * wo man sie hingezogen hat. Verschoben wird sie im Positions-Screen.
	 */
	public double hudX = DEFAULT_HUD_X;
	public double hudY = DEFAULT_HUD_Y;

	private Elements4Config() {
	}

	/** Lesbarer Name für den Sound-Knopf im Config-Screen. */
	public static String soundLabel(String name) {
		return switch (name.toLowerCase(Locale.ROOT)) {
			case "hello" -> "Hello there";
			case "bell" -> "Glocke";
			case "anvil" -> "Amboss";
			case "levelup" -> "Level-Up";
			case "amethyst" -> "Amethyst";
			case "xp" -> "XP-Ping";
			default -> name + " (eigen)";
		};
	}

	private static Path configFile() {
		return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
	}

	private static Path legacyConfigFile() {
		return FabricLoader.getInstance().getConfigDir().resolve(LEGACY_FILE_NAME);
	}

	// ---- Laden / Speichern ----

	public void load() {
		Path file = configFile();
		Properties props = new Properties();
		boolean exists = Files.exists(file);
		boolean migrated = false;

		if (!exists && Files.exists(legacyConfigFile())) {
			// Einstellungen der Vorgängerversion (Autominer Reminder) übernehmen,
			// damit nach dem Umbenennen nichts von Hand nachgetragen werden muss.
			if (read(legacyConfigFile(), props)) {
				translateLegacyKeys(props);
				migrated = true;
				Elements4ToolClient.LOGGER.info(
						"[Elements 4 Tool] Einstellungen aus {} uebernommen.", LEGACY_FILE_NAME);
			}
		} else if (exists && !read(file, props)) {
			return; // nicht lesbar -> Standardwerte behalten, Datei nicht ueberschreiben
		}

		// Fehlt ein Schlüssel (z.B. nach einem Mod-Update), wird die Datei ergänzt.
		boolean incomplete = !exists || props.getProperty("waldgeist.enabled") == null;

		for (FeatureConfig feature : features) {
			loadFeature(props, feature);
		}

		waldgeistChatKeyword = props.getProperty("waldgeist.chatKeyword", waldgeistChatKeyword).trim();
		waldgeistTrigger = parseTrigger(props.getProperty("waldgeist.trigger"), waldgeistTrigger);

		hudX = clamp(parseDouble(props.getProperty("hudX"), hudX), 0.0, 1.0);
		hudY = clamp(parseDouble(props.getProperty("hudY"), hudY), 0.0, 1.0);
		hudStyle = parseStyle(props.getProperty("hudStyle"), hudStyle);

		if (incomplete || migrated) {
			save();
		}
	}

	private static boolean read(Path file, Properties props) {
		try (InputStream in = Files.newInputStream(file)) {
			props.load(in);
			return true;
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn(
					"[Elements 4 Tool] Konfiguration konnte nicht gelesen werden, nutze Standardwerte.", e);
			return false;
		}
	}

	private static void loadFeature(Properties props, FeatureConfig feature) {
		String prefix = feature.id + ".";

		feature.enabled = parseBool(props.getProperty(prefix + "enabled"), feature.enabled);
		feature.keyword = props.getProperty(prefix + "keyword", feature.keyword).trim();
		feature.cooldownSeconds = clamp(
				parseDouble(props.getProperty(prefix + "cooldownSeconds"), feature.cooldownSeconds), 0.5, 600.0);
		feature.useSound = parseBool(props.getProperty(prefix + "sound"), feature.useSound);
		feature.soundName = props.getProperty(prefix + "soundName", feature.soundName).trim();
		feature.soundPitch = (float) clamp(
				parseDouble(props.getProperty(prefix + "soundPitch"), feature.soundPitch), 0.5, 2.0);
		feature.soundVolume = (float) clamp(
				parseDouble(props.getProperty(prefix + "soundVolume"), feature.soundVolume), 0.0, 2.0);
		feature.useTitle = parseBool(props.getProperty(prefix + "title"), feature.useTitle);
		feature.showHud = parseBool(props.getProperty(prefix + "hud"), feature.showHud);
		feature.accentColor = parseColor(props.getProperty(prefix + "accentColor"), feature.accentColor);

		if (feature.keyword.isEmpty()) {
			feature.keyword = feature.defaultKeyword;
		}
		if (feature.soundName.isEmpty()) {
			feature.soundName = feature.defaultSoundName;
		}
	}

	/**
	 * Die alte Datei kannte nur eine Funktion und deshalb keine Präfixe. Ihre
	 * Schlüssel gehören alle zum Autominer; hudX/hudY/hudStyle heißen unverändert.
	 */
	private static void translateLegacyKeys(Properties props) {
		Map<String, String> renamed = Map.of(
				"keyword", "autominer.keyword",
				"cooldownSeconds", "autominer.cooldownSeconds",
				"sound", "autominer.sound",
				"soundName", "autominer.soundName",
				"soundPitch", "autominer.soundPitch",
				"soundVolume", "autominer.soundVolume",
				"title", "autominer.title",
				"hud", "autominer.hud",
				"accentColor", "autominer.accentColor");

		renamed.forEach((oldKey, newKey) -> {
			String value = props.getProperty(oldKey);
			if (value != null) {
				props.setProperty(newKey, value);
				props.remove(oldKey);
			}
		});
	}

	public void save() {
		Path file = configFile();
		Properties props = new Properties();

		for (FeatureConfig feature : features) {
			String prefix = feature.id + ".";
			props.setProperty(prefix + "enabled", String.valueOf(feature.enabled));
			props.setProperty(prefix + "keyword", feature.keyword);
			props.setProperty(prefix + "cooldownSeconds", String.valueOf(feature.cooldownSeconds));
			props.setProperty(prefix + "sound", String.valueOf(feature.useSound));
			props.setProperty(prefix + "soundName", feature.soundName);
			props.setProperty(prefix + "soundPitch", String.valueOf(feature.soundPitch));
			props.setProperty(prefix + "soundVolume", String.valueOf(feature.soundVolume));
			props.setProperty(prefix + "title", String.valueOf(feature.useTitle));
			props.setProperty(prefix + "hud", String.valueOf(feature.showHud));
			props.setProperty(prefix + "accentColor", String.format("#%06X", feature.accentColor));
		}

		props.setProperty("waldgeist.chatKeyword", waldgeistChatKeyword);
		props.setProperty("waldgeist.trigger", waldgeistTrigger.name());

		props.setProperty("hudX", String.valueOf(hudX));
		props.setProperty("hudY", String.valueOf(hudY));
		props.setProperty("hudStyle", hudStyle.name());

		try {
			Files.createDirectories(file.getParent());
			try (OutputStream out = Files.newOutputStream(file)) {
				// Kommentare bewusst ohne Umlaute: .properties-Dateien sind ISO-8859-1,
				// und Editoren im UTF-8-Locale zerschiessen die Sonderzeichen sonst.
				props.store(out, comment());
			}
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn(
					"[Elements 4 Tool] Konfiguration konnte nicht geschrieben werden.", e);
		}
	}

	private static String comment() {
		return "Elements 4 Tool - Einstellungen.\n"
				+ "Bequemer geht es in-game: ESC -> Mods -> Elements 4 Tool -> Zahnrad.\n"
				+ "\n"
				+ "Jede Funktion hat ihr eigenes Praefix, damit klar ist, was wozu gehoert:\n"
				+ "  autominer.* = Reminder fuer den Autominer-Cooldown der Werkzeuge\n"
				+ "  waldgeist.* = Reminder fuer den Cooldown des Bernstein-Beutels\n"
				+ "Ohne Praefix stehen nur die Werte, die sich beide Funktionen teilen.\n"
				+ "\n"
				+ "Je Funktion:\n"
				+ "enabled=true/false (Funktion ueberhaupt aktiv)\n"
				+ "keyword=Stichwort in Name oder Lore des Items, an dem die Funktion greift\n"
				+ "cooldownSeconds=Dauer des Cooldowns in Sekunden\n"
				+ "  (Autominer ca. 10, Waldgeist 60 - im Menue bewusst ausgeblendet)\n"
				+ "sound/title=true/false (Ton / Titel in Bildschirmmitte)\n"
				+ "hud=true/false (Countdown-Anzeige im HUD)\n"
				+ "soundName=hello | bell | anvil | levelup | amethyst | xp,\n"
				+ "  oder der Dateiname (ohne Endung) aus config/elements-4-tool/sounds/\n"
				+ "soundPitch=0.5 bis 2.0 (Tonhoehe; 1.0 = normal, hoeher = heller.\n"
				+ "  Nur hier einstellbar, im Menue bewusst ausgeblendet.)\n"
				+ "soundVolume=0.0 bis 2.0 (Lautstaerke; 1.0 = 100% = Standard.\n"
				+ "  Minecraft kappt eine einzelne Sound-Instanz bei 1.0, deshalb wird der Ton\n"
				+ "  oberhalb von 1.0 mehrfach gleichzeitig gestartet - das summiert sich im\n"
				+ "  Mixer und wird tatsaechlich lauter.)\n"
				+ "accentColor=#RRGGBB - Farbe des Rings bzw. der Restzeit dieser Funktion\n"
				+ "\n"
				+ "Nur beim Waldgeist:\n"
				+ "waldgeist.trigger=KLICK (Rechtsklick mit dem Beutel startet den Timer)\n"
				+ "  | CHAT (erst eine Server-Meldung mit chatKeyword startet ihn)\n"
				+ "  | BEIDES (Klick startet, eine passende Meldung stellt danach genau)\n"
				+ "waldgeist.chatKeyword=Stichwort in der Server-Meldung (nur bei CHAT/BEIDES)\n"
				+ "\n"
				+ "Gemeinsam:\n"
				+ "hudStyle=RING (Kreis, leert sich wie ein Ladering) | TEXT (Kaestchen mit Restzeit)\n"
				+ "hudX/hudY=0.0 bis 1.0 - Position der Anzeige als Anteil der Bildschirmgroesse\n"
				+ "  (linke obere Ecke der Anzeige). Am einfachsten per Drag and Drop im Screen.";
	}

	// ---- Parser-Helfer ----

	private static double clamp(double value, double min, double max) {
		return Math.max(min, Math.min(max, value));
	}

	private static double parseDouble(String value, double fallback) {
		if (value == null) {
			return fallback;
		}
		try {
			return Double.parseDouble(value.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static boolean parseBool(String value, boolean fallback) {
		if (value == null) {
			return fallback;
		}
		return Boolean.parseBoolean(value.trim());
	}

	private static HudStyle parseStyle(String value, HudStyle fallback) {
		if (value == null) {
			return fallback;
		}
		try {
			return HudStyle.valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}

	private static Trigger parseTrigger(String value, Trigger fallback) {
		if (value == null) {
			return fallback;
		}
		try {
			return Trigger.valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}

	/** Akzeptiert "#RRGGBB", "RRGGBB" und "0xRRGGBB". */
	private static int parseColor(String value, int fallback) {
		if (value == null) {
			return fallback;
		}
		String hex = value.trim();
		if (hex.startsWith("#")) {
			hex = hex.substring(1);
		} else if (hex.startsWith("0x") || hex.startsWith("0X")) {
			hex = hex.substring(2);
		}
		try {
			return Integer.parseInt(hex, 16) & 0xFFFFFF;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
