# Elements 4 Tool

Client-seitige Quality-of-Life-Mod für den **Elements-4-Server**. Sie zeigt Cooldowns
an, die der Server nur versteckt mitzählt – damit du nicht mitzählen musst.

## Funktionen

| Funktion | Löst aus | Cooldown |
|---|---|---|
| **Autominer** | Abbauen mit einem Werkzeug, dessen Lore „Autominer" enthält | 10 s |
| **Waldgeist** | Rechtsklick mit dem Bernstein-Beutel | 60 s |

Ist der Cooldown durch, meldet sich die Mod mit einer Titel-Meldung in der
Bildschirmmitte und einem Ton. Solange er läuft, zählt ihn eine kleine Anzeige im HUD
herunter – wahlweise als Ring, der sich wie eine Ladeanzeige leert, oder als schmales
Textkästchen. Beim Autominer bekommt jedes Werkzeug seinen eigenen Timer, Axt und
Spitzhacke laufen also unabhängig.

**Jede Funktion ist einzeln einstellbar** und hat ihren eigenen Ton und ihre eigene
Farbe – Standard ist Gelb für den Autominer und Grün für den Waldgeist. So weißt du
schon beim Blick aufs HUD, was da gerade läuft.

## Einstellungen

**ESC → Mods → Elements 4 Tool → Zahnrad** (mit [Mod Menu](https://modrinth.com/mod/modmenu)).
Das Menü ist in Reiter gegliedert: einer je Funktion, dazu „Allgemein" für die
Darstellung der Anzeige und eigene Sounds.

Ohne Mod Menu läuft die Mod unverändert weiter; eingestellt wird dann in
`config/elements-4-tool.properties`. Dort stehen auch die Feinheiten: Dauer der
Cooldowns, die Stichwörter, mit denen die Items erkannt werden, und die Tonhöhe.

### Eigene Sounds

Beliebige Audiodatei in `config/elements-4-tool/sounds/` legen und im Menü auf
„Sounds neu laden" klicken – MP3, WAV, OGG, FLAC, M4A und weitere werden automatisch
umgewandelt (dafür muss **ffmpeg** installiert sein; `.ogg` geht immer). Die Dateien
stehen danach bei jeder Funktion zur Auswahl.

## Erkennung über die Lore

Die Items heißen auf dem Server je nach Seltenheit unterschiedlich, deshalb sucht die
Mod nach einem **Stichwort in Name oder Beschreibungstext** statt nach einer festen
Item-ID. Heißt bei dir etwas anders, änderst du einfach das Stichwort in der
Konfiguration.

## Zum Waldgeist

Ob die Beschwörung wirklich geklappt hat, kann der Client nicht wissen – man kann den
Beutel ja auch an der falschen Stelle benutzen. Deshalb gibt es zwei Auswege:

* Ein **geduckter Rechtsklick** (Shift) mit dem Beutel bricht einen laufenden Timer
  wieder ab.
* Schreibt der Server beim Beschwören etwas in den Chat, ist `waldgeist.trigger=CHAT`
  oder `BEIDES` genauer – dann startet erst eine passende Server-Meldung den Timer.

## Fair Play

Die Mod **greift nicht ins Spiel ein**: sie sendet keine Pakete, klickt nichts
automatisch und automatisiert nichts. Sie beobachtet ausschließlich deine eigenen
Klicks und zeigt dir an, was ohnehin passiert. Alles läuft rein auf dem Client, auf
dem Server muss nichts installiert sein.

## Voraussetzungen

Minecraft 26.1 · Fabric Loader ≥ 0.19.3 · [Fabric API](https://modrinth.com/mod/fabric-api) ·
Java 25 · [Mod Menu](https://modrinth.com/mod/modmenu) empfohlen (für das Einstellungsmenü)
