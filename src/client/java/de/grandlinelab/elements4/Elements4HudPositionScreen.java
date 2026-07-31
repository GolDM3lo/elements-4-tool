package de.grandlinelab.elements4;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Positions-Screen für den Countdown: das Kästchen wird einfach mit der Maus
 * dorthin gezogen, wo man es haben will. Beim Loslassen in der Nähe von Rand
 * oder Bildschirmmitte rastet es ein (Shift halten = ohne Einrasten).
 *
 * Die Vorschau zeigt beide Funktionen mit ihren eingestellten Farben, damit man
 * die Größe der Anzeige im Vollausbau beurteilen kann.
 *
 * Gespeichert wird als Anteil der Bildschirmgröße, damit die Anzeige nach einem
 * Fenster- oder GUI-Skalierungswechsel an derselben Stelle sitzt.
 */
public class Elements4HudPositionScreen extends Screen {

	/** Abstand zum Bildschirmrand, auf den eingerastet wird. */
	private static final int EDGE_MARGIN = 4;
	/** Wie nah man an einer Fanglinie sein muss, damit eingerastet wird. */
	private static final int SNAP_DISTANCE = 6;
	private static final int GUIDE_COLOR = 0x80FFFF55;

	private final Screen parent;

	private boolean dragging;
	private double grabOffsetX;
	private double grabOffsetY;
	private boolean snappedHorizontally;
	private boolean snappedVertically;

	public Elements4HudPositionScreen(Screen parent) {
		super(Component.literal("Position der Countdown-Anzeige"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.addRenderableWidget(Button.builder(Component.literal("Zurücksetzen"), button -> {
			Elements4Config.INSTANCE.hudX = Elements4Config.DEFAULT_HUD_X;
			Elements4Config.INSTANCE.hudY = Elements4Config.DEFAULT_HUD_Y;
			this.snappedHorizontally = false;
			this.snappedVertically = false;
		}).bounds(this.width / 2 - 154, this.height - 28, 150, 20).build());

		this.addRenderableWidget(Button.builder(Component.literal("Fertig"), button -> this.onClose())
				.bounds(this.width / 2 + 4, this.height - 28, 150, 20).build());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Nur leicht abdunkeln – man soll die Welt dahinter sehen, um die
		// Position im echten Spielbild beurteilen zu können.
		this.extractTransparentBackground(graphics);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);

		if (this.snappedHorizontally) {
			graphics.fill(this.width / 2, 0, this.width / 2 + 1, this.height, GUIDE_COLOR);
		}
		if (this.snappedVertically) {
			graphics.fill(0, this.height / 2, this.width, this.height / 2 + 1, GUIDE_COLOR);
		}

		List<Elements4Hud.Entry> preview = Elements4Hud.previewEntries();
		Elements4Hud.draw(graphics, this.font, preview, boxX(preview), boxY(preview));

		graphics.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);
		graphics.centeredText(this.font,
				Component.literal("§7Anzeige mit der Maus verschieben · Shift = ohne Einrasten"),
				this.width / 2, 28, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() != 0) {
			return false;
		}

		List<Elements4Hud.Entry> preview = Elements4Hud.previewEntries();
		int x = boxX(preview);
		int y = boxY(preview);
		int boxWidth = Elements4Hud.width(this.font, preview);
		int boxHeight = Elements4Hud.height(this.font, preview);

		if (event.x() >= x && event.x() < x + boxWidth && event.y() >= y && event.y() < y + boxHeight) {
			this.dragging = true;
			this.grabOffsetX = event.x() - x;
			this.grabOffsetY = event.y() - y;
			return true;
		}
		// Klick daneben: Kästchen mittig auf den Zeiger setzen, damit man es
		// auch ohne genaues Treffen an die gewünschte Stelle holen kann.
		this.dragging = true;
		this.grabOffsetX = boxWidth / 2.0;
		this.grabOffsetY = boxHeight / 2.0;
		moveTo(event.x(), event.y(), event.hasShiftDown());
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging) {
			moveTo(event.x(), event.y(), event.hasShiftDown());
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		Elements4Config.INSTANCE.save();
		this.minecraft.setScreen(this.parent);
	}

	// ---- Positionsrechnung ----

	private int boxX(List<Elements4Hud.Entry> preview) {
		return Elements4Hud.clampX(Elements4Config.INSTANCE.hudX * this.width,
				Elements4Hud.width(this.font, preview), this.width);
	}

	private int boxY(List<Elements4Hud.Entry> preview) {
		return Elements4Hud.clampY(Elements4Config.INSTANCE.hudY * this.height,
				Elements4Hud.height(this.font, preview), this.height);
	}

	private void moveTo(double mouseX, double mouseY, boolean withoutSnapping) {
		List<Elements4Hud.Entry> preview = Elements4Hud.previewEntries();
		int boxWidth = Elements4Hud.width(this.font, preview);
		int boxHeight = Elements4Hud.height(this.font, preview);

		double x = mouseX - this.grabOffsetX;
		double y = mouseY - this.grabOffsetY;

		this.snappedHorizontally = false;
		this.snappedVertically = false;

		if (!withoutSnapping) {
			double centeredX = (this.width - boxWidth) / 2.0;
			double centeredY = (this.height - boxHeight) / 2.0;
			if (Math.abs(x - centeredX) <= SNAP_DISTANCE) {
				x = centeredX;
				this.snappedHorizontally = true;
			} else if (Math.abs(x - EDGE_MARGIN) <= SNAP_DISTANCE) {
				x = EDGE_MARGIN;
			} else if (Math.abs(x - (this.width - boxWidth - EDGE_MARGIN)) <= SNAP_DISTANCE) {
				x = this.width - boxWidth - EDGE_MARGIN;
			}

			if (Math.abs(y - centeredY) <= SNAP_DISTANCE) {
				y = centeredY;
				this.snappedVertically = true;
			} else if (Math.abs(y - EDGE_MARGIN) <= SNAP_DISTANCE) {
				y = EDGE_MARGIN;
			} else if (Math.abs(y - (this.height - boxHeight - EDGE_MARGIN)) <= SNAP_DISTANCE) {
				y = this.height - boxHeight - EDGE_MARGIN;
			}
		}

		x = Math.max(0.0, Math.min(this.width - boxWidth, x));
		y = Math.max(0.0, Math.min(this.height - boxHeight, y));

		Elements4Config.INSTANCE.hudX = this.width > 0 ? x / this.width : 0.0;
		Elements4Config.INSTANCE.hudY = this.height > 0 ? y / this.height : 0.0;
	}
}
