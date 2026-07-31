#!/usr/bin/env bash
#
# Legt das Modrinth-Projekt EINMALIG an (als Entwurf) und laedt das Symbol hoch.
# Danach werden neue Versionen nur noch mit `./gradlew modrinth` hochgeladen.
#
#   MODRINTH_TOKEN=mrp_... ./scripts/modrinth-projekt-anlegen.sh
#
# Token anlegen: https://modrinth.com/settings/pats  (Rechte: "Create projects",
# "Write projects", "Create versions")
#
set -euo pipefail

cd "$(dirname "$0")/.."

if [[ -z "${MODRINTH_TOKEN:-}" ]]; then
	echo "Fehler: MODRINTH_TOKEN ist nicht gesetzt." >&2
	echo "  Token holen: https://modrinth.com/settings/pats" >&2
	echo "  Aufruf:      MODRINTH_TOKEN=mrp_... $0" >&2
	exit 1
fi

SLUG=$(grep '^modrinth_id=' gradle.properties | cut -d= -f2)
TITLE="Elements 4 Tool"
SUMMARY="Zeigt die versteckten Cooldowns des Elements-4-Servers an: Autominer-Werkzeuge und den Bernstein-Beutel fuer den Waldgeist."
ICON="src/main/resources/assets/elements_4_tool/icon.png"
API="https://api.modrinth.com/v2"
AGENT="grandlinelab/elements-4-tool (github.com/GolDM3lo/elements-4-tool)"

echo "Lege Projekt '$SLUG' an ..."

# Beschreibungstext (MODRINTH.md) sauber als JSON-String einbetten.
# Die Daten gehen als DATEI an curl: bei "-F name=wert" zerlegt curl den Wert am
# ersten Semikolon (dort stehen sonst Angaben wie type=...) - ein Semikolon im
# Beschreibungstext wuerde das JSON also mittendrin abschneiden.
DATA_FILE=$(mktemp -t modrinth-projekt-XXXXXX.json)
trap 'rm -f "$DATA_FILE"' EXIT

python3 - "$SLUG" "$TITLE" "$SUMMARY" > "$DATA_FILE" <<'PY'
import json, sys
slug, title, summary = sys.argv[1], sys.argv[2], sys.argv[3]
body = open("MODRINTH.md", encoding="utf-8").read()
print(json.dumps({
    "slug": slug,
    "title": title,
    "description": summary,
    "body": body,
    "categories": ["utility"],
    "client_side": "required",
    "server_side": "unsupported",
    "project_type": "mod",
    "license_id": "CC0-1.0",
    "is_draft": True,
    "initial_versions": [],
}, ensure_ascii=False))
PY

RESPONSE=$(curl -sS -X POST "$API/project" \
	-H "Authorization: $MODRINTH_TOKEN" \
	-H "User-Agent: $AGENT" \
	-F "data=@$DATA_FILE;type=application/json")

PROJECT_ID=$(printf '%s' "$RESPONSE" | python3 -c 'import json,sys; print(json.load(sys.stdin).get("id",""))' 2>/dev/null || true)

if [[ -z "$PROJECT_ID" ]]; then
	echo "Anlegen fehlgeschlagen. Antwort des Servers:" >&2
	printf '%s\n' "$RESPONSE" >&2
	exit 1
fi

echo "Projekt angelegt: $PROJECT_ID"

if [[ -f "$ICON" ]]; then
	echo "Lade Symbol hoch ..."
	curl -sS -X PATCH "$API/project/$PROJECT_ID/icon?ext=png" \
		-H "Authorization: $MODRINTH_TOKEN" \
		-H "User-Agent: $AGENT" \
		-H "Content-Type: image/png" \
		--data-binary "@$ICON" >/dev/null
fi

cat <<EOF

Fertig. Weiter geht es so:

  1. Erste Version hochladen:
       MODRINTH_TOKEN=... ./gradlew modrinth
  2. Auf https://modrinth.com/mod/$SLUG/settings die Seite kurz ansehen und
     "Submit for review" druecken (neue Projekte werden einmal gesichtet).
  3. Danach reicht fuer jede weitere Fassung:
       Version in gradle.properties erhoehen -> CHANGELOG.md ergaenzen ->
       MODRINTH_TOKEN=... ./gradlew modrinth

Beschreibung spaeter aendern: MODRINTH.md bearbeiten und
  MODRINTH_TOKEN=... ./gradlew modrinthSyncBody
EOF
