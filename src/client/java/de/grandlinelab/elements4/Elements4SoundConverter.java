package de.grandlinelab.elements4;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Wandelt beliebige Audiodateien nach OGG Vorbis um – dem einzigen Format, das
 * Minecraft für Klänge liest.
 *
 * Sinn der Sache: Wer einen eigenen Ton einstellen will, soll einfach seine MP3
 * (oder WAV, FLAC, M4A …) in den Ordner legen können, ohne vorher irgendetwas
 * konvertieren zu müssen. Die Umwandlung übernimmt <b>ffmpeg</b>, sofern es auf
 * dem Rechner installiert ist; ohne ffmpeg funktionieren weiterhin .ogg-Dateien
 * direkt, und die Mod sagt im Menü Bescheid, warum die anderen fehlen.
 *
 * Ergebnisse werden zwischengespeichert (Schlüssel: Pfad + Größe + Änderungszeit),
 * damit dieselbe Datei nur einmal umgewandelt wird und der Spielstart schnell bleibt.
 */
final class Elements4SoundConverter {

	/** Was der Nutzer in den Ordner legen darf. */
	static final List<String> SUPPORTED_EXTENSIONS = List.of(
			"ogg", "oga", "mp3", "wav", "flac", "m4a", "aac", "opus", "wma", "aiff", "aif");

	/** Längere Töne werden gekürzt – Minecraft lädt den Klang komplett in den Speicher. */
	private static final int MAX_SECONDS = 30;

	private static final List<String> FFMPEG_CANDIDATES = List.of("ffmpeg", "/usr/bin/ffmpeg");

	/** Einmal ermittelt und gemerkt: Pfad zu ffmpeg, oder null wenn nicht vorhanden. */
	private static String ffmpeg;
	private static boolean ffmpegChecked;

	private Elements4SoundConverter() {
	}

	static String extensionOf(Path file) {
		String name = file.getFileName().toString();
		int dot = name.lastIndexOf('.');
		return dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
	}

	static boolean isSupported(Path file) {
		return SUPPORTED_EXTENSIONS.contains(extensionOf(file));
	}

	static boolean isAlreadyOgg(Path file) {
		String extension = extensionOf(file);
		return extension.equals("ogg") || extension.equals("oga");
	}

	/** Ist ein Konverter verfügbar? Wird nur einmal je Spielstart geprüft. */
	static synchronized boolean isAvailable() {
		if (!ffmpegChecked) {
			ffmpegChecked = true;
			for (String candidate : FFMPEG_CANDIDATES) {
				if (run(List.of(candidate, "-version")) == 0) {
					ffmpeg = candidate;
					break;
				}
			}
			if (ffmpeg == null) {
				Elements4ToolClient.LOGGER.info(
						"[Elements 4 Tool] ffmpeg nicht gefunden – es lassen sich nur .ogg-Dateien nutzen.");
			}
		}
		return ffmpeg != null;
	}

	/**
	 * Liefert eine abspielbare .ogg-Fassung der Datei.
	 *
	 * @return Pfad zur .ogg-Datei, oder {@code null} wenn die Umwandlung nicht möglich war
	 */
	static Path prepare(Path source, Path cacheDir) {
		if (isAlreadyOgg(source)) {
			return source;
		}
		if (!isAvailable()) {
			return null;
		}

		Path cached = cacheDir.resolve(cacheKey(source) + ".ogg");
		if (Files.isRegularFile(cached)) {
			return cached;
		}

		try {
			Files.createDirectories(cacheDir);
		} catch (IOException e) {
			Elements4ToolClient.LOGGER.warn("[Elements 4 Tool] Zwischenspeicher nicht anlegbar.", e);
			return null;
		}

		// Erst der Standard-Encoder, dann der eingebaute als Rückfallebene –
		// je nach ffmpeg-Bau ist nicht immer libvorbis dabei.
		if (convert(source, cached, List.of("-c:a", "libvorbis", "-q:a", "5"))
				|| convert(source, cached, List.of("-c:a", "vorbis", "-strict", "experimental"))) {
			return cached;
		}

		Elements4ToolClient.LOGGER.warn(
				"[Elements 4 Tool] '{}' konnte nicht nach OGG umgewandelt werden.",
				source.getFileName());
		return null;
	}

	private static boolean convert(Path source, Path target, List<String> encoderArgs) {
		java.util.List<String> command = new java.util.ArrayList<>(List.of(
				ffmpeg, "-y", "-loglevel", "error",
				"-i", source.toString(),
				"-vn", "-map_metadata", "-1",
				"-ac", "2", "-ar", "44100",
				"-t", String.valueOf(MAX_SECONDS)));
		command.addAll(encoderArgs);
		command.add(target.toString());

		if (run(command) == 0 && Files.isRegularFile(target)) {
			return true;
		}
		try {
			Files.deleteIfExists(target); // halbfertige Datei nicht liegen lassen
		} catch (IOException ignored) {
			// nicht schlimm, wird beim nächsten Versuch überschrieben
		}
		return false;
	}

	/** Führt den Befehl aus und gibt den Exit-Code zurück (-1 bei Fehler/Timeout). */
	private static int run(List<String> command) {
		try {
			Process process = new ProcessBuilder(command)
					.redirectErrorStream(true)
					.start();
			// Ausgabe wegkonsumieren, sonst kann der Prozess im vollen Puffer hängen
			try (var stream = process.getInputStream()) {
				stream.readAllBytes();
			}
			if (!process.waitFor(60, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				return -1;
			}
			return process.exitValue();
		} catch (IOException e) {
			return -1; // Programm nicht vorhanden
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return -1;
		}
	}

	/** Erkennt geänderte Quelldateien, damit der Zwischenspeicher nicht veraltet. */
	private static String cacheKey(Path source) {
		String raw = source.toAbsolutePath() + "|";
		try {
			raw += Files.size(source) + "|" + Files.getLastModifiedTime(source).toMillis();
		} catch (IOException e) {
			raw += "unbekannt";
		}
		try {
			byte[] digest = MessageDigest.getInstance("SHA-1")
					.digest(raw.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest).substring(0, 16);
		} catch (NoSuchAlgorithmException e) {
			return Integer.toHexString(raw.hashCode());
		}
	}
}
