package de.gestuet.gui;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Kleine Texte für Pferdepass und Wegweiser. */
final class Pass {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d.M.yyyy").withZone(ZoneId.systemDefault());

	private Pass() {
	}

	static String ago(long ms) {
		long min = ms / 60_000;
		if (min < 1) return "gerade eben";
		if (min < 60) return "vor " + min + " Min";
		if (min < 48 * 60) return "vor " + (min / 60) + " Std";
		return "vor " + (min / 1440) + " Tagen";
	}

	static String date(long ms) {
		return DATE.format(Instant.ofEpochMilli(ms));
	}
}
