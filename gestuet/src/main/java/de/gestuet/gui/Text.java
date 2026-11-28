package de.gestuet.gui;

import net.minecraft.client.gui.Font;

/** Text auf eine Breite kürzen. */
final class Text {
	private Text() {
	}

	static String clip(Font font, String s, int max) {
		if (font.width(s) <= max) return s;
		while (s.length() > 1 && font.width(s + "…") > max) s = s.substring(0, s.length() - 1);
		return s + "…";
	}
}
