package de.grandlinelab.elements4;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Eigene Sounds: Der Nutzer legt eine beliebige Audiodatei (MP3, WAV, OGG, FLAC,
 * M4A …) in {@code config/elements-4-tool/sounds/} ab, die Mod wandelt sie bei
 * Bedarf nach OGG um, macht daraus ein Ressourcenpaket und meldet sie als
 * abspielbaren Sound an. Die Dateien stehen danach bei <b>jeder</b> Funktion in
 * der Auswahl.
 *
 * Warum der Umweg über ein Ressourcenpaket: Minecraft lädt Klänge ausschließlich
 * aus Ressourcenpaketen – es gibt keine unterstützte Möglichkeit, dem Sound-System
 * zur Laufzeit einfach eine Datei von der Platte unterzuschieben. Der Umweg hat
 * aber einen echten Vorteil: Die Töne laufen ganz normal durch Minecrafts Audio,
 * also wirken Master-Regler, Stummschaltung und die Lautstärke-Einstellung der Mod
 * genau wie bei den eingebauten Tönen.
 *
 * Damit neue Dateien ohne Neustart nutzbar sind, registriert
 * {@link Elements4ToolCommon} feste Plätze (custom_1 … custom_N); dieses
 * Paket ordnet ihnen die gefundenen Dateien zu und lädt die Ressourcen neu.
 */
public final class Elements4CustomSounds {

	private static final String PACK_FOLDER_NAME = "elements-4-tool-sounds";
	private static final String LEGACY_PACK_FOLDER_NAME = "autominer-reminder-sounds";

	private static final String DATA_FOLDER_NAME = "elements-4-tool";
	private static final String LEGACY_DATA_FOLDER_NAME = "autominer-reminder";

	/** Anzeigename (= Dateiname ohne Endung) → Sound-Platz. */
	private static final Map<String, SoundEvent> byName = new LinkedHashMap<>();

	private static String status = "§7Noch keine eigenen Sounds im Ordner";

	private Elements4CustomSounds() {
	}

	private static Path dataFolder() {
		return FabricLoader.getInstance().getConfigDir().resolve(DATA_FOLDER_NAME);
	}

	/** Ordner, in den der Nutzer seine Audiodateien legt – Format egal. */
	public static Path soundsFolder() {
		return dataFolder().resolve("sounds");
	}

	private static Path packFolder() {
		return FabricLoader.getInstance().getGameDir().resolve("resourcepacks").resolve(PACK_FOLDER_NAME);
	}

	private static Path cacheFolder() {
		return dataFolder().resolve(".umgewandelt");
	}

	/** Namen der gefundenen eigenen Sounds, in Dateireihenfolge. */
	public static List<String> names() {
		return List.copyOf(byName.keySet());
	}

	public static SoundEvent byName(String name) {
		return byName.get(name);
	}

	public static void openFolder() {
		try {
			Files.createDirectories(soundsFolder());
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn("[Elements 4 Tool] Sound-Ordner nicht anlegbar.", e);
			return;
		}
		Util.getPlatform().openPath(soundsFolder());
	}

	/** Kurze Rückmeldung fürs Menü, z.B. "3 eigene Sounds geladen". */
	public static String status() {
		return status;
	}

	/**
	 * Liest den Sound-Ordner und schreibt daraus das Ressourcenpaket neu.
	 * Dateien, die kein OGG sind, werden dabei umgewandelt (siehe
	 * {@link Elements4SoundConverter}).
	 *
	 * @return Anzahl der übernommenen Dateien
	 */
	public static int refresh() {
		byName.clear();
		migrateLegacyFolders();

		List<Path> files;
		try {
			Files.createDirectories(soundsFolder());
			try (Stream<Path> stream = Files.list(soundsFolder())) {
				files = stream
						.filter(Files::isRegularFile)
						.filter(Elements4SoundConverter::isSupported)
						.sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
						.limit(Elements4ToolCommon.MAX_CUSTOM_SOUNDS)
						.toList();
			}
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn("[Elements 4 Tool] Sound-Ordner nicht lesbar.", e);
			status = "§cSound-Ordner nicht lesbar";
			return 0;
		}

		// Umwandeln (bzw. .ogg direkt nehmen), bevor irgendetwas geschrieben wird
		List<Prepared> prepared = new ArrayList<>();
		int failed = 0;
		boolean converterMissing = false;

		for (Path file : files) {
			Path ogg = Elements4SoundConverter.prepare(file, cacheFolder());
			if (ogg == null) {
				failed++;
				if (!Elements4SoundConverter.isAlreadyOgg(file) && !Elements4SoundConverter.isAvailable()) {
					converterMissing = true;
				}
				continue;
			}
			prepared.add(new Prepared(displayName(file), ogg));
		}

		try {
			writePack(prepared);
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn("[Elements 4 Tool] Sound-Paket nicht schreibbar.", e);
			status = "§cSound-Paket nicht schreibbar";
			return 0;
		}

		status = buildStatus(prepared.size(), failed, converterMissing);
		Elements4ToolClient.LOGGER.info(
				"[Elements 4 Tool] {} eigene Sound-Datei(en) übernommen, {} übersprungen.",
				prepared.size(), failed);
		return prepared.size();
	}

	/**
	 * Übernimmt Ordner der Vorgängerversion (Autominer Reminder), damit eigene
	 * Sounds nach dem Umbenennen der Mod nicht neu abgelegt werden müssen. Das
	 * alte Ressourcenpaket wird dabei entfernt – es zeigt auf einen Namensraum,
	 * den es nicht mehr gibt, und würde sonst nur nutzlos in der Paketliste stehen.
	 */
	private static void migrateLegacyFolders() {
		Path legacyData = FabricLoader.getInstance().getConfigDir().resolve(LEGACY_DATA_FOLDER_NAME);
		try {
			if (Files.isDirectory(legacyData) && !Files.exists(dataFolder())) {
				Files.move(legacyData, dataFolder());
				Elements4ToolClient.LOGGER.info(
						"[Elements 4 Tool] Eigene Sounds aus config/{} übernommen.", LEGACY_DATA_FOLDER_NAME);
			}
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn(
					"[Elements 4 Tool] Alter Sound-Ordner konnte nicht übernommen werden.", e);
		}

		Path legacyPack = FabricLoader.getInstance().getGameDir()
				.resolve("resourcepacks").resolve(LEGACY_PACK_FOLDER_NAME);
		try {
			if (Files.isDirectory(legacyPack)) {
				deleteRecursively(legacyPack);
			}
		} catch (IOException e) {
			// Halb so wild: das alte Paket liegt dann eben noch herum.
			Elements4ToolClient.LOGGER.info(
					"[Elements 4 Tool] Altes Sound-Paket '{}' konnte nicht entfernt werden ({}).",
					LEGACY_PACK_FOLDER_NAME, e.toString());
		}
	}

	private static void deleteRecursively(Path root) throws IOException {
		try (Stream<Path> stream = Files.walk(root)) {
			for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) {
				Files.deleteIfExists(path);
			}
		}
	}

	/** Eine umgewandelte (oder direkt nutzbare) Datei samt Anzeigename. */
	private record Prepared(String name, Path oggFile) {
	}

	private static String buildStatus(int loaded, int failed, boolean converterMissing) {
		if (converterMissing) {
			return "§cffmpeg fehlt – nur .ogg nutzbar (" + failed + " übersprungen)";
		}
		if (failed > 0) {
			return "§e" + loaded + " geladen, " + failed + " nicht lesbar";
		}
		if (loaded == 0) {
			return "§7Noch keine eigenen Sounds im Ordner";
		}
		return "§a" + loaded + (loaded == 1 ? " eigener Sound geladen" : " eigene Sounds geladen");
	}

	private static void writePack(List<Prepared> prepared) throws IOException {
		Path pack = packFolder();
		Path assets = pack.resolve("assets").resolve(Elements4ToolCommon.MOD_ID);
		Path soundsTarget = assets.resolve("sounds");

		// Alte Kopien wegräumen, damit gelöschte Dateien wirklich verschwinden
		if (Files.isDirectory(soundsTarget)) {
			try (Stream<Path> stream = Files.list(soundsTarget)) {
				for (Path old : stream.toList()) {
					Files.deleteIfExists(old);
				}
			}
		}
		Files.createDirectories(soundsTarget);

		JsonObject soundsJson = new JsonObject();
		for (int i = 0; i < prepared.size(); i++) {
			Prepared entry = prepared.get(i);
			String slot = Elements4ToolCommon.customSlotName(i);
			Files.copy(entry.oggFile(), soundsTarget.resolve(slot + ".ogg"));

			JsonObject sound = new JsonObject();
			sound.addProperty("name", Elements4ToolCommon.MOD_ID + ":" + slot);
			sound.addProperty("stream", false);

			JsonArray sounds = new JsonArray();
			sounds.add(sound);

			JsonObject event = new JsonObject();
			event.addProperty("category", "master");
			event.add("sounds", sounds);

			soundsJson.add(slot, event);

			byName.put(uniqueName(entry.name()), Elements4ToolCommon.customSlots.get(i));
		}

		write(assets.resolve("sounds.json"), soundsJson);
		write(pack.resolve("pack.mcmeta"), packMetadata());
	}

	/** Dateiname ohne Endung. */
	private static String displayName(Path file) {
		String name = file.getFileName().toString();
		int dot = name.lastIndexOf('.');
		return dot > 0 ? name.substring(0, dot) : name;
	}

	/** Verhindert, dass ein Dateiname einen eingebauten Ton verdeckt. */
	private static String uniqueName(String candidate) {
		String name = candidate;
		while (Elements4Config.BUILTIN_SOUND_NAMES.contains(name) || byName.containsKey(name)) {
			name = name + "_";
		}
		return name;
	}

	/**
	 * pack.mcmeta über Minecrafts eigenen Codec erzeugen – so stimmt das
	 * Paketformat automatisch zur laufenden Spielversion, statt es zu raten.
	 */
	private static JsonObject packMetadata() {
		MetadataSectionType<PackMetadataSection> type =
				PackMetadataSection.forPackType(PackType.CLIENT_RESOURCES);
		PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
		PackMetadataSection section = new PackMetadataSection(
				Component.literal("Eigene Sounds für das Elements 4 Tool"),
				new InclusiveRange<>(format, format));

		JsonElement encoded = type.codec()
				.encodeStart(JsonOps.INSTANCE, section)
				.result()
				.orElseThrow(() -> new IllegalStateException("pack.mcmeta konnte nicht erzeugt werden"));

		JsonObject root = new JsonObject();
		root.add(type.name(), encoded);
		return root;
	}

	private static void write(Path target, JsonObject json) throws IOException {
		Files.createDirectories(target.getParent());
		Files.writeString(target,
				new GsonBuilder().setPrettyPrinting().create().toJson(json),
				StandardCharsets.UTF_8);
	}

	/**
	 * Paket aktivieren (falls noch nicht geschehen) und die Ressourcen neu laden,
	 * damit neue Dateien sofort abspielbar sind.
	 */
	public static void reloadResources(Minecraft client) {
		PackRepository repository = client.getResourcePackRepository();
		repository.reload();

		String packId = findPackId(repository);
		if (packId == null) {
			Elements4ToolClient.LOGGER.warn(
					"[Elements 4 Tool] Sound-Paket '{}' nicht im resourcepacks-Ordner gefunden.",
					PACK_FOLDER_NAME);
			return;
		}

		if (!repository.getSelectedIds().contains(packId)) {
			if (repository.addPack(packId)) {
				client.options.updateResourcePacks(repository);
			} else {
				Elements4ToolClient.LOGGER.warn(
						"[Elements 4 Tool] Sound-Paket '{}' konnte nicht aktiviert werden.", packId);
				return;
			}
		}

		client.reloadResourcePacks();
	}

	/**
	 * Minecraft vergibt Paket-IDs mit Präfix (aktuell {@code file/<Ordnername>}).
	 * Statt das Präfix fest anzunehmen, wird die passende ID im Repository gesucht –
	 * so bleibt es auch richtig, wenn sich die Konvention ändert.
	 */
	private static String findPackId(PackRepository repository) {
		for (String id : repository.getAvailableIds()) {
			if (id.equals(PACK_FOLDER_NAME) || id.endsWith("/" + PACK_FOLDER_NAME)) {
				return id;
			}
		}
		return null;
	}

	/** Für die Auswahl im Config-Screen: eingebaute Töne plus eigene Dateien. */
	public static List<String> allSoundNames() {
		List<String> all = new ArrayList<>(Elements4Config.BUILTIN_SOUND_NAMES);
		all.addAll(names());
		return all;
	}
}
