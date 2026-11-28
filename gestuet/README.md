# Gestüt

Deine Pferde auf Ottonien: eigene Namen, ein Stall-Menü mit Pferdepass und ein Wegweiser zum Pferd. Am besten zusammen mit [Viehzucht](../viehzucht/README.md) ab 0.1.7.

## Pferd benennen

Schau ein Pferd an und drück **H**. Das Gestüt öffnet sich mit dem Pferd. Tipp einen Namen ein und drück **Enter**. Das Pferd gehört damit zu deinem Gestüt.

- Der Name steht in Gold in einer eigenen Zeile über dem Pferd, über dem Namen, den der Server zeigt („Reitpferd“).
- Den Namen siehst **nur du**. Es braucht kein Namensschild, und der Server merkt nichts davon.
- Die Gestüt-Taste fängt die Mod ab, bevor andere Mods sie bekommen. Liegt bei dir auf H zum Beispiel ein CommandKeys-Makro für den Hilfe-Chat, löst es nicht mehr aus. **Strg + H** bleibt frei.
- Es geht auch per Befehl: Pferd anschauen und `/gestuet benennen <Name>` eingeben.
- Das gilt auch für Esel, Maultiere, Lamas und Kamele.

## Das Gestüt

**H** (ohne ein Pferd anzuschauen) oder `/gestuet` öffnet das Gestüt.

- Links stehen alle deine Pferde mit Art, Tempo und Entfernung. Du kannst suchen (nach Name, Art oder Notiz) und nach Name, Nähe, Tempo oder „zuletzt gesehen“ sortieren. Favoriten stehen immer oben.
- Rechts steht der **Pferdepass** des gewählten Pferdes:
  - eine Vorschau des Pferdes mit seinem Fell, auch wenn es gerade weit weg ist
  - Name zum Ändern und die Raute ♦ für Favoriten
  - Art und Fell, z. B. „Fuchs, weiße Abzeichen“
  - Tempo, Sprunghöhe und Leben, so wie der Server sie schickt
  - seit wann es im Gestüt ist, wann und wo du es zuletzt gesehen hast
  - Notizen, z. B. „gekauft von …“ oder „Zuchtstute“
- **Wegweiser**: Oben im Bild erscheint ein Pfeil zum Pferd mit der Entfernung. Er geht von selbst aus, sobald du beim Pferd bist. Per Befehl: `/gestuet weg <Name>`, `/gestuet weg` schaltet ihn aus.
- **Karte**: Setzt einen Wegpunkt am Pferd in Xaero's Minimap und World Map. Er wandert mit, wenn sich das Pferd bewegt, und verschwindet, wenn du ihn ausschaltest. Er erscheint nur, wenn du ihn einschaltest.

Den Ort merkt sich die Mod, solange das Pferd in deiner Nähe geladen ist. Ist es weit weg, zeigt sie den letzten bekannten Ort.

## Zusammen mit Viehzucht

Mit Viehzucht gibt es nur **eine** Tafel neben dem Fadenkreuz, die von Viehzucht:

- Bei deinen Pferden steht dein Name in Gold im Kopf der Tafel, der Name vom Server steht unten.
- Bei fremden Pferden steht unten „[H] benennen“.
- Tempo, Sprunghöhe und Leben im Pferdepass kommen aus der Info, die Viehzucht beim Anschauen vom Server abfragt. Die Werte, die Minecraft selbst kennt, stimmen auf Ottonien nicht. Ohne Viehzucht bleiben diese Felder deshalb leer.
- Hinter den Namen über dem Pferd setzt Viehzucht weiterhin ♂ oder ♀.

## Einstellungen

Über Mod Menu, den Knopf im Gestüt oder `/gestuet einstellungen`:

- Namen über Pferden an oder aus, bis zu welcher Entfernung
- Nur auf Ottonien

Die Taste stellst du unter **Optionen → Steuerung → Tastenbelegung → Gestüt** um.

## Gespeichert

Die Pferde liegen je Server in `config/gestuet/<server>.json`, die Einstellungen in `config/gestuet.json`.
