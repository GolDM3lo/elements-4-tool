# Elements 4 Tool

Client-seitige Fabric-Mod für den **Elements-4-Server** (MC 26.1). Sie sammelt
Reminder für Cooldowns, die der Server nur versteckt mitzählt.

Bis Version 1.x hieß die Mod *Autominer Reminder*; sie kann seitdem mehr als
eine Sache, deshalb der neue Name. Vorhandene Einstellungen und eigene Sounds
übernimmt sie beim ersten Start automatisch.

## Funktionen

| Funktion | Löst aus | Cooldown |
|---|---|---|
| **Autominer** | Abbauen mit einem Werkzeug, dessen Lore „Autominer“ enthält | 10 s (Standard) |
| **Waldgeist** | Rechtsklick mit dem Bernstein-Beutel | 60 s |

Beide melden sich per Titel in der Bildschirmmitte, per Ton und per
Countdown-Anzeige im HUD (Ring oder Text, frei positionierbar). Jede Funktion
hat ihren **eigenen Schalter, Ton und Farbton** – Standard ist Gelb für den
Autominer und Grün für den Waldgeist, damit man beim Blick aufs HUD sofort weiß,
was da gerade läuft.

Die Mod greift nicht ins Spiel ein: sie sendet keine Pakete und klickt nichts
automatisch, sondern beobachtet nur die eigenen Klicks.

### Zum Waldgeist

Ob die Beschwörung wirklich geklappt hat, kann der Client nicht wissen – man
kann den Beutel ja auch an der falschen Stelle benutzen. Deshalb:

* Ein **geduckter Rechtsklick** (Shift) mit dem Beutel bricht einen laufenden
  Timer wieder ab.
* Schreibt der Server beim Beschwören etwas in den Chat, ist
  `waldgeist.trigger=CHAT` oder `BEIDES` genauer – dann startet erst eine
  Server-Meldung mit `waldgeist.chatKeyword` den Timer.

## Einstellungen

**ESC → Mods → Elements 4 Tool → Zahnrad.** Der Screen ist nach Funktionen
gegliedert; darunter stehen die gemeinsamen Kategorien (Darstellung der Anzeige,
eigene Sounds).

Alles Weitere in `config/elements-4-tool.properties` – dort trägt jeder Wert das
Präfix seiner Funktion (`autominer.` bzw. `waldgeist.`). Nur dort einstellbar:
`cooldownSeconds`, `keyword`, `soundPitch` sowie `waldgeist.trigger` und
`waldgeist.chatKeyword`.

Eigene Sounds (MP3, WAV, OGG, FLAC, M4A …) einfach in
`config/elements-4-tool/sounds/` ablegen und im Menü auf „Sounds neu laden“
klicken; umgewandelt wird per ffmpeg, ohne ffmpeg funktionieren `.ogg`-Dateien.

## Bauen

```sh
./gradlew build
```

Das Ergebnis liegt in `build/libs/elements_4_tool-<version>.jar` und gehört in
den `mods/`-Ordner der Instanz.

## Veröffentlichen (Modrinth)

Damit die Mod im Launcher einen Update-Knopf bekommt, muss sie von Modrinth kommen:
PrismLauncher legt zu jeder dort installierten Mod eine `mods/.index/<slug>.pw.toml`
mit `[update.modrinth]` an und vergleicht darüber die Versionen. Eine von Hand
hineinkopierte `.jar` hat das nicht.

Einmalig das Projekt anlegen (Token: <https://modrinth.com/settings/pats>):

```sh
MODRINTH_TOKEN=mrp_... ./scripts/modrinth-projekt-anlegen.sh
```

Danach ist jede neue Fassung: Version in `gradle.properties` erhöhen,
`CHANGELOG.md` ergänzen, und

```sh
MODRINTH_TOKEN=mrp_... ./gradlew modrinth
```

Der Task hängt an `build`, lädt die Jar samt Quelltext-Jar hoch, setzt Spielversionen,
Loader und Abhängigkeiten und nimmt den passenden Abschnitt aus `CHANGELOG.md` als
Änderungsprotokoll. Die Projektbeschreibung steht in `MODRINTH.md` und wird mit
`./gradlew modrinthSyncBody` aktualisiert.

## Lizenz

CC0-1.0.
