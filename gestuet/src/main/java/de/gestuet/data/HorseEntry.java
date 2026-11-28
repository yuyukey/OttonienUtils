package de.gestuet.data;

import java.util.LinkedHashMap;
import java.util.Map;

/** Ein Pferd im Gestüt: der eigene Name, der Pferdepass und das, was die Mod zuletzt gesehen hat. */
public final class HorseEntry {
	public String name = "";
	public String notes = "";
	/** Art als Entity-ID, z. B. „minecraft:horse“. */
	public String type = "minecraft:horse";
	/** Fell und Abzeichen (Pferd) bzw. Farbe (Lama), -1 = unbekannt. */
	public int variant = -1;
	/** Name, den der Server dem Tier gibt, z. B. „Reitpferd“. */
	public String breed;
	public boolean baby;
	/** Werte aus der Info des Servers (über Viehzucht): „Leben“ → „25“, „Geschwindigkeit“ → „14.97 Blöcke/s“ … */
	public Map<String, String> values = new LinkedHashMap<>();
	/** Wann der Server die Werte geschickt hat, 0 = nie. */
	public long valuesAt;
	/** Zuletzt gesehen hier. */
	public double x, y, z;
	public String dim;
	public long seenAt;
	/** Ins Gestüt aufgenommen (benannt). */
	public long addedAt;
	public boolean favorite;
	/** Wegweiser im HUD aktiv. */
	public boolean guide;
	/** Wegpunkt in Xaero's Minimap. */
	public boolean waypoint;

	public boolean hasPosition() {
		return dim != null && seenAt > 0;
	}
}
