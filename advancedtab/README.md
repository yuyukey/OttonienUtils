# Advanced TAB

Ordnet die Spielerliste (TAB) auf Ottonien nach **Gefolgen** und nach **eigenen Bündnissen**. So siehst du auf einen Blick, wer zusammengehört und wie viele eines Bündnisses gerade online sind.

- Spieler desselben Gefolges stehen zusammen. Das Gefolge erkennt die Mod am Wappen vor dem Namen.
- **Eigene Bündnisse:** Fasse in den Einstellungen mehrere Gefolge zusammen, zum Beispiel weil du weißt, dass sie gemeinsam handeln.
- **Sortierung nach Anzahl online:** Bündnisse und Gefolge ohne Bündnis mit den meisten Spielern online stehen oben, bei Gleichstand alphabetisch. Innerhalb eines Bündnisses steht das größte Gefolge zuerst. Spieler ohne Gefolge stehen am Ende.
- **Eigene Reihenfolge (optional):** Stellst du in den Einstellungen **Sortierung** auf **Eigene**, stehen deine Bündnisse in der Reihenfolge, die du festlegst, oben. Danach kommen die Gefolge ohne Bündnis, nach Anzahl online. Standardmäßig ist das aus.
- **Nach Stand (optional):** Bei **Sortierung: Nach Stand** steht das Gefolge mit dem höchsten Stand oben, also zuerst ein Herzogtum, dann die Grafschaften, Freiherrschaften, Vogteien, Rittergüter, Dörfer, Klöster und zuletzt die Ungelandeten. Die Spieler eines Gefolges bleiben zusammen. Ein Bündnis zählt mit seinem höchsten Gefolge, das gerade online ist, und darin steht das höchste Gefolge zuerst. Bei gleichem Stand entscheidet die Anzahl online.
- **Farbige Rahmen:** Alle Spieler eines Bündnisses stehen in einer Box mit dünnem Rand in der Farbe des Bündnisses, leicht eingefärbt. Die Farbe wählst du pro Bündnis.
- **Anzahl online:** Unter der Liste steht, wie viele je Bündnis und Gefolge online sind, z. B. „Nordbund 12 · Dragun 5 · ohne Gefolge 3“.
- Einstellungen im Spiel über Mod Menu oder `/advancedtab einstellungen`

## Bündnisse einrichten

1. `/advancedtab einstellungen` öffnen
2. Links **+ Neues Bündnis** anklicken und im Feld darunter einen Namen eintragen
3. Rechts die Gefolge anklicken, die dazugehören. Ein ✔ zeigt, dass ein Gefolge im gewählten Bündnis ist, ein zweiter Klick nimmt es wieder heraus. Gefolge mit Spielern online stehen oben, über das Suchfeld findest du die anderen.
4. Mit **Farbe** die Rahmenfarbe wechseln
5. Optional: **Sortierung** auf **Eigene** stellen und die Bündnisse links mit der Maus in die gewünschte Reihenfolge ziehen

Ein Gefolge kann nur in einem Bündnis sein. Klickst du ein Gefolge an, das schon in einem anderen Bündnis ist, wird es verschoben.

## Befehle

| Befehl | Wirkung |
|---|---|
| `/advancedtab` | Zeigt, ob die Mod an ist und wie viele Bündnisse es gibt |
| `/advancedtab einstellungen` | Einstellungen öffnen |
| `/advancedtab an` / `aus` | Sortierung, Rahmen und Anzahl ein- oder ausschalten |
| `/advancedtab info` | Schreibt die ersten Einträge der Liste ins Log, mit erkanntem Wappen und Gefolge (zur Fehlersuche) |

## Einstellungen

`config/advancedtab.json`:

| Schlüssel | Standard | Bedeutung |
|---|---|---|
| `enabled` | `true` | Liste sortieren |
| `boxes` | `true` | Bündnisse farbig umrahmen |
| `showCounts` | `true` | Anzahl online unter der Liste zeigen |
| `onlyOnOttonien` | `true` | Nur auf Servern mit „ottonien“ in der Adresse |
| `sortMode` | `ONLINE` | Reihenfolge: `ONLINE` (nach Anzahl online), `CUSTOM` (Bündnisse in der Reihenfolge von `groups`) oder `RANK` (nach Stand des Gefolges) |
| `groups` | leer | Deine Bündnisse: `name`, `factions` (Namen der Gefolge) und `color` (0 = automatisch) |

## Grenzen

- Führen zwei Gefolge dasselbe Wappen, kann die Mod sie nicht unterscheiden. Ihre Spieler zählen dann gemeinsam, z. B. als „Greifenwald / GreifenwaldSüd“.
- Läuft ein Bündnis in der Liste über zwei Spalten, bekommt jede Spalte ihre eigene Box.

## Quellen

- **Gefolge und ihre Wappen:** die öffentliche Ottonien-API hinter [karte.ottonien.com](https://karte.ottonien.com/), alle 10 Minuten neu
