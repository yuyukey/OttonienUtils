package de.gestuet.data;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Leben, Sprunghöhe und Tempo, wie Ottonien sie bei Shift + Rechtsklick schickt. Die Werte im Client (Attribute)
 * stimmen auf Ottonien nicht, deshalb nimmt das Gestüt nur die Zahlen des Servers, die Viehzucht mitliest.
 */
public final class ServerValues {
	private static final Pattern NUMBER = Pattern.compile("(\\d+(?:[.,]\\d+)?)");

	private ServerValues() {
	}

	public static String health(HorseEntry e) {
		return find(e.values, "Leben");
	}

	public static String jump(HorseEntry e) {
		return find(e.values, "Sprunghöhe", "Sprung");
	}

	public static String speed(HorseEntry e) {
		return find(e.values, "Geschwindigkeit", "Tempo");
	}

	/** Tempo als Zahl zum Sortieren, -1 wenn unbekannt. */
	public static double speedNumber(HorseEntry e) {
		String s = speed(e);
		if (s == null) return -1;
		Matcher m = NUMBER.matcher(s);
		return m.find() ? Double.parseDouble(m.group(1).replace(',', '.')) : -1;
	}

	/** Kurz und deutsch: „14,97 Bl./s“, „1,47 Bl.“. */
	public static String pretty(String v) {
		if (v == null) return "–";
		return v.strip().replace(" Blöcke/s", " Bl./s").replace(" Blöcke", " Bl.").replaceAll("(\\d)\\.(\\d)", "$1,$2");
	}

	private static String find(Map<String, String> values, String... keys) {
		if (values == null) return null;
		for (Map.Entry<String, String> en : values.entrySet())
			for (String k : keys)
				if (en.getKey().toLowerCase(Locale.ROOT).strip().equals(k.toLowerCase(Locale.ROOT))) return en.getValue();
		return null;
	}
}
