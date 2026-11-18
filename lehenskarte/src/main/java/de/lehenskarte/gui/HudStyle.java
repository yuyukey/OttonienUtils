package de.lehenskarte.gui;

/** Aussehen der Anzeige oben, in den Einstellungen umschaltbar. */
public enum HudStyle {
	SCHLICHT("Schlicht"),
	BANDEROLE("Banderole"),
	TITEL("Titel"),
	TAFEL("Tafel"),
	KOMPAKT("Kompakt");

	public final String label;

	HudStyle(String label) {
		this.label = label;
	}

	public static HudStyle of(String name) {
		for (HudStyle s : values()) if (s.name().equalsIgnoreCase(name)) return s;
		return SCHLICHT;
	}
}
