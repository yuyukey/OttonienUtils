package de.schreibstube.hand;

import de.schreibstube.SchreibstubeClient;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/** Die gotische Schrift der Briefe und was am Absender hängt (Tinte, Blatt). */
public final class Hand {
	/** Fassungen der Schrift: Bildpunkte pro Einheit. Nur in genau dieser Größe gezeichnet ist sie scharf. */
	public static final int[] SIZES = {2, 3, 4, 5, 6, 7, 8, 10, 12, 14, 17, 20};
	/** Wie unruhig geschrieben wird (Wörter tanzen auf der Zeile). */
	static final float WOBBLE = .3f;
	private static final int[] INKS = {0xFF2B1D14, 0xFF1C1B22, 0xFF1E2A44, 0xFF4A2C17};

	private Hand() {
	}

	/** Tinte des Absenders: dunkelbraun, schwarz, blauschwarz oder rotbraun. */
	public static int ink(String sender) {
		return INKS[Integer.remainderUnsigned(hash(sender) >>> 9, INKS.length)];
	}

	public static Style style(int size) {
		return Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(SchreibstubeClient.MOD_ID, "manufacturingconsent/" + size)));
	}

	/** Größte Fassung, die höchstens {@code px} Bildpunkte pro Einheit hat. */
	public static int fit(float px) {
		int best = SIZES[0];
		for (int s : SIZES) if (s <= px) best = s;
		return best;
	}

	/** FNV-1a mit Nachmischen: auf jedem Rechner gleich. */
	static int hash(String s) {
		int h = 0x811C9DC5;
		for (char c : s.strip().toLowerCase(Locale.ROOT).toCharArray()) h = (h ^ c) * 16777619;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		return h ^ h >>> 13;
	}
}
