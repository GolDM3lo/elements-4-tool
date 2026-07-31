package de.grandlinelab.elements4;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Countdown-Anzeige: zeigt für jeden laufenden Cooldown, wie lange es noch
 * dauert – egal von welcher Funktion. Die Farbe kommt jeweils aus der Funktion,
 * zu der der Cooldown gehört (Standard: Autominer gelb, Waldgeist grün), so
 * sieht man auf einen Blick, was da gerade läuft.
 *
 * Zwei Darstellungen (umschaltbar im Config-Screen, gelten für alle Funktionen):
 * <ul>
 *   <li>{@code RING} – ein Kreis, der zu Beginn voll ist und sich im Uhrzeigersinn
 *       leert, mit dem Item-Symbol in der Mitte und der Restzeit darunter.</li>
 *   <li>{@code TEXT} – das schmale Kästchen mit Name und Restzeit.</li>
 * </ul>
 *
 * Position ist frei verschiebbar ({@link Elements4HudPositionScreen}). Die
 * Zeichen-Helfer sind {@code static}, damit der Positions-Screen exakt dieselbe
 * Anzeige als Vorschau rendern kann.
 */
public final class Elements4Hud implements HudElement {

	// ---- Maße Textdarstellung ----
	private static final int PADDING = 4;
	private static final int LINE_GAP = 2;
	private static final int MAX_NAME_LENGTH = 22;

	// ---- Maße Ringdarstellung ----
	private static final int OUTER_RADIUS = 13;
	private static final int INNER_RADIUS = 10;
	private static final int RING_SIZE = OUTER_RADIUS * 2;
	private static final int ICON_SIZE = 16;
	private static final int LABEL_GAP = 1;
	/** Abstand zwischen mehreren Ringen nebeneinander. */
	private static final int ENTRY_GAP = 6;

	private static final int BACKGROUND_COLOR = 0x66000000;
	private static final int TRACK_COLOR = 0x80000000;
	private static final int TEXT_COLOR = 0xFFFFFFFF;

	/** Ein laufender Cooldown, aufbereitet zum Zeichnen. */
	record Entry(ItemStack icon, String name, double remainingSeconds, double fraction, int accentColor) {

		String timeLabel() {
			return String.format(Locale.GERMANY, "%.1fs", remainingSeconds);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.options.hideGui) {
			return;
		}

		List<Entry> entries = liveEntries(System.currentTimeMillis());
		if (entries.isEmpty()) {
			return;
		}

		Font font = client.font;
		int x = clampX(Elements4Config.INSTANCE.hudX * graphics.guiWidth(), width(font, entries), graphics.guiWidth());
		int y = clampY(Elements4Config.INSTANCE.hudY * graphics.guiHeight(), height(font, entries), graphics.guiHeight());
		draw(graphics, font, entries, x, y);
	}

	/** Nur die Cooldowns, deren Funktion die Anzeige eingeschaltet hat. */
	private static List<Entry> liveEntries(long now) {
		var timers = Cooldowns.active();
		if (timers.isEmpty()) {
			return List.of();
		}
		List<Entry> entries = new ArrayList<>(timers.size());
		for (Cooldowns.Running running : timers.values()) {
			if (!running.feature().showHud) {
				continue;
			}
			entries.add(new Entry(running.icon(), running.label(),
					running.remainingSeconds(now), running.fraction(now), running.feature().accentColor));
		}
		return entries;
	}

	/** Beispieldaten für die Vorschau im Positions-Screen – eine Funktion je Farbe. */
	static List<Entry> previewEntries() {
		Elements4Config config = Elements4Config.INSTANCE;
		return List.of(
				new Entry(new ItemStack(Items.DIAMOND_AXE), "Epische Fichtenholzaxt", 4.2, 0.42,
						config.autominer.accentColor),
				new Entry(new ItemStack(Items.DIAMOND_PICKAXE), "Epische Spitzhacke", 8.7, 0.87,
						config.autominer.accentColor),
				new Entry(new ItemStack(Items.HONEYCOMB), "Bernstein-Beutel", 42.0, 0.7,
						config.waldgeist.accentColor));
	}

	// ---- Größe der gesamten Anzeige ----

	static int width(Font font, List<Entry> entries) {
		if (Elements4Config.INSTANCE.hudStyle == Elements4Config.HudStyle.TEXT) {
			int longest = 0;
			for (Entry entry : entries) {
				longest = Math.max(longest, font.width(textLine(entry)));
			}
			return longest + PADDING * 2;
		}

		int total = 0;
		for (Entry entry : entries) {
			total += ringEntryWidth(font, entry);
		}
		return total + Math.max(0, entries.size() - 1) * ENTRY_GAP;
	}

	static int height(Font font, List<Entry> entries) {
		if (Elements4Config.INSTANCE.hudStyle == Elements4Config.HudStyle.TEXT) {
			int lineHeight = font.lineHeight + LINE_GAP;
			return entries.size() * lineHeight - LINE_GAP + PADDING * 2;
		}
		return RING_SIZE + LABEL_GAP + font.lineHeight;
	}

	private static int ringEntryWidth(Font font, Entry entry) {
		return Math.max(RING_SIZE, font.width(entry.timeLabel()));
	}

	// ---- Zeichnen ----

	static void draw(GuiGraphicsExtractor graphics, Font font, List<Entry> entries, int x, int y) {
		if (Elements4Config.INSTANCE.hudStyle == Elements4Config.HudStyle.TEXT) {
			drawTextBox(graphics, font, entries, x, y);
		} else {
			drawRings(graphics, font, entries, x, y);
		}
	}

	private static void drawTextBox(GuiGraphicsExtractor graphics, Font font, List<Entry> entries, int x, int y) {
		graphics.fill(x, y, x + width(font, entries), y + height(font, entries), BACKGROUND_COLOR);

		int lineHeight = font.lineHeight + LINE_GAP;
		for (int i = 0; i < entries.size(); i++) {
			graphics.text(font, textLine(entries.get(i)), x + PADDING, y + PADDING + i * lineHeight, TEXT_COLOR);
		}
	}

	private static Component textLine(Entry entry) {
		return Component.literal(shorten(entry.name()) + "  ")
				.append(Component.literal(entry.timeLabel())
						.withStyle(style -> style.withColor(entry.accentColor())));
	}

	private static void drawRings(GuiGraphicsExtractor graphics, Font font, List<Entry> entries, int x, int y) {
		int cursorX = x;

		for (Entry entry : entries) {
			int accent = 0xFF000000 | entry.accentColor();
			int entryWidth = ringEntryWidth(font, entry);
			int centerX = cursorX + entryWidth / 2;
			int centerY = y + OUTER_RADIUS;

			drawRing(graphics, centerX, centerY, OUTER_RADIUS, INNER_RADIUS, entry.fraction(), accent);

			if (!entry.icon().isEmpty()) {
				graphics.item(entry.icon(), centerX - ICON_SIZE / 2, centerY - ICON_SIZE / 2);
			}

			graphics.centeredText(font, entry.timeLabel(), centerX,
					y + RING_SIZE + LABEL_GAP, accent);

			cursorX += entryWidth + ENTRY_GAP;
		}
	}

	/**
	 * Zeichnet den Ring pixelgenau. Es gibt keine Bogen-Primitive im GUI-Renderer,
	 * deshalb wird zeilenweise geprüft, welcher Bereich gefüllt ist – aufeinander-
	 * folgende Pixel derselben Farbe werden zu einem Rechteck zusammengefasst, damit
	 * pro Ring nur ein paar Dutzend Quads entstehen statt einer pro Pixel.
	 *
	 * @param fraction 1.0 = Ring voll (Cooldown gerade gestartet), 0.0 = leer (bereit)
	 */
	static void drawRing(GuiGraphicsExtractor graphics, int centerX, int centerY,
			int outerRadius, int innerRadius, double fraction, int fillColor) {
		double sweep = Math.max(0.0, Math.min(1.0, fraction)) * (Math.PI * 2.0);
		double outerSq = outerRadius * (double) outerRadius;
		double innerSq = innerRadius * (double) innerRadius;
		int left = centerX - outerRadius;
		int right = centerX + outerRadius;

		for (int py = centerY - outerRadius; py < centerY + outerRadius; py++) {
			int runStart = left;
			int runColor = 0;

			for (int px = left; px <= right; px++) {
				int color = 0;

				if (px < right) {
					double dx = px + 0.5 - centerX;
					double dy = py + 0.5 - centerY;
					double distanceSq = dx * dx + dy * dy;

					if (distanceSq < innerSq) {
						color = BACKGROUND_COLOR; // dunkle Scheibe hinter dem Symbol
					} else if (distanceSq <= outerSq) {
						// 0 = oben, wächst im Uhrzeigersinn – wie eine Ladeanzeige
						double angle = Math.atan2(dx, -dy);
						if (angle < 0.0) {
							angle += Math.PI * 2.0;
						}
						// sweep > 0 abfragen, sonst bliebe bei genau 0 die 12-Uhr-Spalte stehen
						color = sweep > 0.0 && angle <= sweep ? fillColor : TRACK_COLOR;
					}
				}

				if (color != runColor) {
					if (runColor != 0) {
						graphics.fill(runStart, py, px, py + 1, runColor);
					}
					runStart = px;
					runColor = color;
				}
			}
		}
	}

	/** Server-Itemnamen können sehr lang sein – im Kästchen reicht der Anfang. */
	private static String shorten(String name) {
		if (name.length() <= MAX_NAME_LENGTH) {
			return name;
		}
		return name.substring(0, MAX_NAME_LENGTH - 1) + "…";
	}

	static int clampX(double x, int width, int screenWidth) {
		return (int) Math.round(Math.max(0.0, Math.min(screenWidth - width, x)));
	}

	static int clampY(double y, int height, int screenHeight) {
		return (int) Math.round(Math.max(0.0, Math.min(screenHeight - height, y)));
	}
}
