package de.grandlinelab.elements4;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/**
 * Einstellungs-Screen der Mod, erreichbar über ESC → Mods → Elements 4 Tool
 * → Einstellungen (Zahnrad). Die Werte gelten sofort; gespeichert wird beim
 * Schließen des Screens.
 *
 * Aufbau: **ein Reiter je Funktion** (Autominer, Waldgeist) plus ein Reiter
 * „Allgemein" für alles, was sich beide teilen. So steht auf einer Seite immer
 * nur das, was zu einer Sache gehört – man muss nicht scrollen, um zu sehen,
 * wo eine Kategorie aufhört.
 *
 * Gebaut mit Vanillas Reiter-Leiste ({@link TabNavigationBar}) und pro Reiter
 * einem {@link ScrollableLayout}: der reserviert die Breite seiner Bildlaufleiste
 * selbst, deshalb kann sie – anders als bei der früheren {@code OptionsList} –
 * keine Knöpfe oder Texte mehr überdecken. Beschreibungstexte laufen über
 * {@link MultiLineTextWidget}, werden also umgebrochen statt abgeschnitten.
 *
 * Weiterhin bewusst ohne Fremdbibliothek (kein Cloth Config / YACL): läuft auch,
 * wenn Mod Menu fehlt – dann bleibt die .properties-Datei der Weg dorthin.
 */
public class Elements4ConfigScreen extends Screen {

	private static final int COLUMN_WIDTH = 150;
	private static final int WIDGET_HEIGHT = 20;
	private static final int COLUMN_GAP = 8;
	private static final int ROW_GAP = 6;
	/** Breite des Inhalts: zwei Spalten nebeneinander. */
	private static final int CONTENT_WIDTH = COLUMN_WIDTH * 2 + COLUMN_GAP;
	/** Breite der drei Farbregler nebeneinander (3 x 100 + 2 x 4 = 308). */
	private static final int COLOR_SLIDER_WIDTH = (CONTENT_WIDTH - 2 * 4) / 3;

	private static final int FOOTER_HEIGHT = 36;
	private static final int SEPARATOR_COLOR = 0x50000000;

	/** Welcher Reiter zuletzt offen war – überlebt Neuaufbau und erneutes Öffnen. */
	private static int lastTab = 0;

	private final Screen parent;
	private final TabManager tabManager = new TabManager(
			this::addRenderableWidget, this::removeWidget, this::rememberTab, tab -> {
			});
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this, 0, FOOTER_HEIGHT);

	private TabNavigationBar tabBar;

	public Elements4ConfigScreen(Screen parent) {
		super(Component.literal("Elements 4 Tool"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		Elements4Config config = Elements4Config.INSTANCE;

		this.tabBar = TabNavigationBar.builder(this.tabManager, this.width)
				.addTabs(new FeatureTab(config.autominer),
						new FeatureTab(config.waldgeist),
						new GeneralTab())
				.build();
		this.addRenderableWidget(this.tabBar);

		LinearLayout footer = this.layout.addToFooter(LinearLayout.horizontal().spacing(COLUMN_GAP));
		footer.addChild(Button.builder(Component.literal("Fertig"), button -> this.onClose())
				.width(200)
				.build());

		this.layout.visitWidgets(this::addRenderableWidget);
		this.tabBar.selectTab(Math.clamp(lastTab, 0, this.tabBar.getTabs().size() - 1), false);
		this.repositionElements();
	}

	@Override
	protected void repositionElements() {
		if (this.tabBar == null) {
			return;
		}
		this.tabBar.updateWidth(this.width);
		this.tabBar.arrangeElements();

		int top = this.tabBar.getRectangle().bottom();
		this.tabManager.setTabArea(
				new ScreenRectangle(0, top, this.width, this.height - FOOTER_HEIGHT - top));
		this.layout.setHeaderHeight(top);
		this.layout.arrangeElements();
	}

	private void rememberTab(Tab tab) {
		if (this.tabBar != null) {
			lastTab = Math.max(0, this.tabBar.getTabs().indexOf(tab));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		// Feine Trennlinie über der Fußzeile – gleiche Optik wie die Linie, die
		// die Reiter-Leiste selbst unter sich zieht.
		int footerTop = this.height - FOOTER_HEIGHT;
		graphics.fill(0, footerTop, this.width, footerTop + 1, SEPARATOR_COLOR);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void removed() {
		Elements4Config.INSTANCE.save();
		super.removed();
	}

	// ---- Ein Reiter je Funktion ----

	/**
	 * Reiter mit allem, was zu genau einer Funktion gehört: Schalter, Ton und
	 * Farbe. Die Reihenfolge ist bei beiden Funktionen dieselbe, damit man sich
	 * beim Wechseln nicht neu orientieren muss.
	 */
	private final class FeatureTab implements Tab {

		private final Elements4Config.FeatureConfig feature;
		private final ScrollableLayout content;

		FeatureTab(Elements4Config.FeatureConfig feature) {
			this.feature = feature;

			GridLayout grid = new GridLayout().rowSpacing(ROW_GAP).columnSpacing(COLUMN_GAP);
			GridLayout.RowHelper rows = grid.createRowHelper(2);

			rows.addChild(description(
							"§7" + feature.description
									+ "\n§8Cooldown " + seconds(feature.cooldownSeconds) + " · " + feature.hint),
					2, rows.newCellSettings().paddingBottom(4).alignHorizontallyCenter());

			rows.addChild(toggle("Funktion aktiv", feature.enabled,
					"Schaltet „" + feature.title + "“ ganz ab, ohne die Mod anzufassen. "
							+ "Die Dauer des Cooldowns (" + seconds(feature.cooldownSeconds) + ") steht in "
							+ "config/elements-4-tool.properties unter " + feature.id + ".cooldownSeconds.",
					value -> feature.enabled = value));

			rows.addChild(toggle("Titel-Meldung", feature.useTitle,
					"Große Meldung „" + feature.readyMessage + "“ in der Bildschirmmitte, sobald der "
							+ "Cooldown durch ist.",
					value -> feature.useTitle = value));

			rows.addChild(toggle("Countdown-Anzeige", feature.showHud,
					"Zeigt den laufenden Cooldown dieser Funktion im HUD – in der unten "
							+ "eingestellten Farbe.",
					value -> feature.showHud = value));

			rows.addChild(toggle("Ton abspielen", feature.useSound,
					"Spielt einen Ton ab, sobald „" + feature.title + "“ wieder bereit ist.",
					value -> feature.useSound = value));

			rows.addChild(CycleButton
					.<String>builder(name -> Component.literal(Elements4Config.soundLabel(name)), feature.soundName)
					.withValues(Elements4CustomSounds.allSoundNames())
					.withTooltip(value -> Tooltip.create(Component.literal(
							"Der Ton dieser Funktion. Jede Funktion darf einen eigenen haben – "
									+ "dann hörst du ohne hinzusehen, was bereit ist. Eigene Dateien "
									+ "kommen über den Reiter „Allgemein“ dazu.")))
					.create(0, 0, COLUMN_WIDTH, WIDGET_HEIGHT, Component.literal("Sound"),
							(button, value) -> feature.soundName = value));

			AbstractWidget volume = new ValueSlider(COLUMN_WIDTH,
					"Lautstärke", 0.0, 200.0, 5.0, feature.soundVolume * 100.0,
					value -> Math.round(value) + " %",
					value -> feature.soundVolume = (float) (value / 100.0));
			volume.setTooltip(Tooltip.create(Component.literal(
					"100 % ist die Standard-Lautstärke und zugleich das Maximum, das Minecraft "
							+ "einem einzelnen Ton erlaubt. Darüber startet die Mod denselben Ton "
							+ "mehrfach gleichzeitig – dadurch wird er tatsächlich lauter. Der "
							+ "Master-Regler von Minecraft wirkt weiterhin zusätzlich.")));
			rows.addChild(volume);

			rows.addChild(Button.builder(Component.literal("Ton testen"),
							button -> Elements4ToolClient.playReminderSound(feature))
					.size(COLUMN_WIDTH, WIDGET_HEIGHT)
					.tooltip(Tooltip.create(Component.literal(
							"Spielt den Ton dieser Funktion ab – auch wenn er oben ausgeschaltet ist.")))
					.build());

			rows.addChild(Button.builder(Component.literal("Farbe zurücksetzen"),
							button -> {
								feature.accentColor = feature.defaultAccentColor;
								// Regler neu aufbauen, damit sie den zurückgesetzten Wert zeigen
								Elements4ConfigScreen.this.rebuildWidgets();
							})
					.size(COLUMN_WIDTH, WIDGET_HEIGHT)
					.tooltip(Tooltip.create(Component.literal(
							"Zurück auf " + String.format("#%06X", feature.defaultAccentColor) + ".")))
					.build());

			rows.addChild(new ColorPreview(Elements4ConfigScreen.this.font, feature), 2);

			LinearLayout colorRow = LinearLayout.horizontal().spacing(4);
			colorRow.addChild(colorSlider(feature, "Rot", 16));
			colorRow.addChild(colorSlider(feature, "Grün", 8));
			colorRow.addChild(colorSlider(feature, "Blau", 0));
			rows.addChild(colorRow, 2);

			this.content = scrollable(grid);
		}

		@Override
		public Component getTabTitle() {
			return Component.literal(this.feature.title);
		}

		@Override
		public Component getTabExtraNarration() {
			return Component.literal(this.feature.description);
		}

		@Override
		public void visitChildren(Consumer<AbstractWidget> consumer) {
			this.content.visitWidgets(consumer);
		}

		@Override
		public void doLayout(ScreenRectangle area) {
			layoutContent(this.content, area);
		}
	}

	// ---- Reiter für alles Gemeinsame ----

	/** Was sich beide Funktionen teilen: Form und Ort der Anzeige, eigene Sounds. */
	private final class GeneralTab implements Tab {

		private final ScrollableLayout content;

		GeneralTab() {
			Elements4Config config = Elements4Config.INSTANCE;
			Font font = Elements4ConfigScreen.this.font;

			GridLayout grid = new GridLayout().rowSpacing(ROW_GAP).columnSpacing(COLUMN_GAP);
			GridLayout.RowHelper rows = grid.createRowHelper(2);

			rows.addChild(heading("Anzeige"), 2, rows.newCellSettings().alignHorizontallyCenter());
			rows.addChild(description(
							"§7Form und Ort der Countdown-Anzeige.\n§8Die Farbe stellst du je Funktion in ihrem eigenen Reiter ein."),
					2, rows.newCellSettings().paddingBottom(4).alignHorizontallyCenter());

			rows.addChild(CycleButton
					.<Elements4Config.HudStyle>builder(style -> Component.literal(style.label), config.hudStyle)
					.withValues(Elements4Config.HudStyle.values())
					.withTooltip(value -> Tooltip.create(Component.literal(
							"Kreis: Ring, der sich wie eine Ladeanzeige leert, mit Item-Symbol in "
									+ "der Mitte. Text: schmales Kästchen mit Name und Restzeit.")))
					.create(0, 0, COLUMN_WIDTH, WIDGET_HEIGHT, Component.literal("Darstellung"),
							(button, value) -> config.hudStyle = value));

			rows.addChild(Button.builder(Component.literal("Positionieren …"),
							button -> Elements4ConfigScreen.this.minecraft
									.setScreen(new Elements4HudPositionScreen(Elements4ConfigScreen.this)))
					.size(COLUMN_WIDTH, WIDGET_HEIGHT)
					.tooltip(Tooltip.create(Component.literal(
							"Die Anzeige frei per Maus platzieren – mit Vorschau, die alle "
									+ "Funktionen in ihren Farben zeigt.")))
					.build());

			rows.addChild(heading("Eigene Sounds"), 2,
					rows.newCellSettings().paddingTop(8).alignHorizontallyCenter());
			rows.addChild(description(
							"§7Beliebige Audiodatei in den Ordner legen – MP3, WAV, OGG, FLAC, M4A und weitere.\n"
									+ "§8Danach „Sounds neu laden“; die Dateien stehen dann bei jeder Funktion zur Auswahl."),
					2, rows.newCellSettings().paddingBottom(4).alignHorizontallyCenter());

			rows.addChild(Button.builder(Component.literal("Sound-Ordner öffnen"),
							button -> Elements4CustomSounds.openFolder())
					.size(COLUMN_WIDTH, WIDGET_HEIGHT)
					.tooltip(Tooltip.create(Component.literal(
							"Öffnet config/elements-4-tool/sounds/. Es werden bis zu "
									+ Elements4ToolCommon.MAX_CUSTOM_SOUNDS
									+ " Dateien übernommen, jeweils bis 30 Sekunden.")))
					.build());

			rows.addChild(Button.builder(Component.literal("Sounds neu laden"),
							button -> {
								Elements4CustomSounds.refresh();
								Elements4CustomSounds.reloadResources(Elements4ConfigScreen.this.minecraft);
								// Auswahlknöpfe neu aufbauen, damit neue Dateien darin auftauchen
								Elements4ConfigScreen.this.rebuildWidgets();
							})
					.size(COLUMN_WIDTH, WIDGET_HEIGHT)
					.tooltip(Tooltip.create(Component.literal(
							"Liest den Ordner neu ein und wandelt neue Dateien um. Beim ersten Mal "
									+ "wird dabei das Ressourcenpaket der Mod aktiviert – das kann "
									+ "einen Moment dauern.")))
					.build());

			rows.addChild(new StringWidget(Component.literal(Elements4CustomSounds.status()), font), 2,
					rows.newCellSettings().alignHorizontallyCenter());

			rows.addChild(description(
							"§8Feineinstellungen (Stichwörter, Dauer der Cooldowns, Tonhöhe, Auslöser des "
									+ "Waldgeists) stehen in config/elements-4-tool.properties."),
					2, rows.newCellSettings().paddingTop(8).alignHorizontallyCenter());

			this.content = scrollable(grid);
		}

		@Override
		public Component getTabTitle() {
			return Component.literal("Allgemein");
		}

		@Override
		public Component getTabExtraNarration() {
			return Component.literal("Anzeige und eigene Sounds, für alle Funktionen gemeinsam");
		}

		@Override
		public void visitChildren(Consumer<AbstractWidget> consumer) {
			this.content.visitWidgets(consumer);
		}

		@Override
		public void doLayout(ScreenRectangle area) {
			layoutContent(this.content, area);
		}
	}

	// ---- Bausteine ----

	/**
	 * Packt den Inhalt in einen Bildlaufbereich. Wichtig: {@code setMinWidth} ist
	 * etwas breiter als der Inhalt – der Bereich hält den Platz für seine
	 * Bildlaufleiste selbst frei, sodass sie nie über einem Knopf liegt.
	 */
	private ScrollableLayout scrollable(GridLayout grid) {
		ScrollableLayout scrollable = new ScrollableLayout(Minecraft.getInstance(), grid, 0);
		scrollable.setMinWidth(CONTENT_WIDTH);
		return scrollable;
	}

	/** Inhalt mittig unter der Reiter-Leiste, mit etwas Luft nach oben. */
	private static void layoutContent(ScrollableLayout content, ScreenRectangle area) {
		int padding = 10;
		ScreenRectangle inner = new ScreenRectangle(
				area.left(), area.top() + padding, area.width(), Math.max(0, area.height() - padding));
		content.setMaxHeight(inner.height());
		content.arrangeElements();
		FrameLayout.alignInRectangle(content, inner, 0.5F, 0.0F);
	}

	private StringWidget heading(String text) {
		return new StringWidget(Component.literal("§6§l" + text), this.font);
	}

	private MultiLineTextWidget description(String text) {
		return new MultiLineTextWidget(Component.literal(text), this.font)
				.setMaxWidth(CONTENT_WIDTH - 10)
				.setCentered(true);
	}

	private static CycleButton<Boolean> toggle(String label, boolean initial, String tooltip,
			Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(initial)
				.withTooltip(value -> Tooltip.create(Component.literal(tooltip)))
				.create(0, 0, COLUMN_WIDTH, WIDGET_HEIGHT, Component.literal(label),
						(button, value) -> setter.accept(value));
	}

	/**
	 * Ein Regler für einen der drei Farbkanäle dieser Funktion. {@code shift} ist
	 * die Bitposition im 0xRRGGBB-Wert (16 = Rot, 8 = Grün, 0 = Blau).
	 */
	private static AbstractWidget colorSlider(Elements4Config.FeatureConfig feature, String label, int shift) {
		int current = (feature.accentColor >> shift) & 0xFF;
		return new ValueSlider(COLOR_SLIDER_WIDTH, label, 0.0, 255.0, 1.0, current,
				value -> String.valueOf(Math.round(value)),
				value -> {
					int channel = (int) Math.round(value) & 0xFF;
					feature.accentColor = (feature.accentColor & ~(0xFF << shift)) | (channel << shift);
				});
	}

	/** "10 s" bzw. "10,5 s" – ohne unnötige Nachkommastelle. */
	private static String seconds(double value) {
		return value == Math.floor(value)
				? (long) value + " s"
				: String.format(Locale.GERMANY, "%.1f s", value);
	}

	/**
	 * Vorschau der Akzentfarbe einer Funktion, über die volle Breite: links ein
	 * kleiner Ring, der laufend leerläuft – also genau das, was das HUD später
	 * macht –, daneben Beschriftung und Hex-Wert. Reine Anzeige, nicht anklickbar.
	 */
	private static final class ColorPreview extends AbstractWidget {

		private static final int RING_OUTER = 9;
		private static final int RING_INNER = 6;
		/** Dauer eines Vorschau-Durchlaufs in Millisekunden. */
		private static final long CYCLE_MS = 2400L;

		private final Font font;
		private final Elements4Config.FeatureConfig feature;

		ColorPreview(Font font, Elements4Config.FeatureConfig feature) {
			super(0, 0, CONTENT_WIDTH, WIDGET_HEIGHT, Component.literal("Farbe"));
			this.font = font;
			this.feature = feature;
			this.active = false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics,
				int mouseX, int mouseY, float partialTick) {
			int rgb = this.feature.accentColor;
			int x = this.getX();
			int y = this.getY();
			int width = this.getWidth();
			int height = this.getHeight();

			graphics.fill(x, y, x + width, y + height, 0xFF000000);
			graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF202024);

			double fraction = 1.0 - (System.currentTimeMillis() % CYCLE_MS) / (double) CYCLE_MS;
			Elements4Hud.drawRing(graphics, x + 4 + RING_OUTER, y + height / 2,
					RING_OUTER, RING_INNER, fraction, 0xFF000000 | rgb);

			int textY = y + (height - this.font.lineHeight) / 2 + 1;
			graphics.text(this.font, Component.literal("§7Farbe der Anzeige"),
					x + 6 + RING_OUTER * 2, textY, 0xFFFFFFFF);
			graphics.text(this.font, Component.literal(String.format("#%06X", rgb)),
					x + width - 6 - this.font.width(String.format("#%06X", rgb)), textY,
					0xFF000000 | rgb);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			// Reine Anzeige – nichts vorzulesen.
		}
	}

	/**
	 * Schieberegler für einen Zahlenwert. Vanillas {@code OptionInstance}-Slider
	 * ist von außerhalb des Minecraft-Pakets nicht baubar (die nötigen
	 * {@code ValueSet}-Typen sind package-private), deshalb dieser kleine Nachbau.
	 */
	private static final class ValueSlider extends AbstractSliderButton {

		private final String label;
		private final double min;
		private final double max;
		private final double step;
		private final DoubleFunction<String> formatter;
		private final DoubleConsumer setter;

		ValueSlider(int width, String label, double min, double max, double step, double initial,
				DoubleFunction<String> formatter, DoubleConsumer setter) {
			super(0, 0, width, WIDGET_HEIGHT, Component.empty(),
					(Math.max(min, Math.min(max, initial)) - min) / (max - min));
			this.label = label;
			this.min = min;
			this.max = max;
			this.step = step;
			this.formatter = formatter;
			this.setter = setter;
			this.updateMessage();
		}

		/** Reglerposition (0–1) zurück in den echten Wert, auf {@link #step} gerundet. */
		private double actualValue() {
			double raw = this.min + this.value * (this.max - this.min);
			double snapped = Math.round(raw / this.step) * this.step;
			return Math.max(this.min, Math.min(this.max, snapped));
		}

		@Override
		protected void updateMessage() {
			if (this.formatter == null) {
				return; // wird aus dem Konstruktor der Basisklasse heraus aufgerufen
			}
			this.setMessage(Component.literal(this.label + ": " + this.formatter.apply(actualValue())));
		}

		@Override
		protected void applyValue() {
			this.setter.accept(actualValue());
		}
	}
}
