package de.advancedtab;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.Collator;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Gefolge eines Spielers: In der TAB-Liste steht nur das Wappen (als Bild im Namen). Welches Gefolge welches Wappen
 * führt, kommt aus der öffentlichen Ottonien-API (alle 10 Minuten neu).
 */
public final class Factions {
	private static final String API = "https://mcp-api.ottonien.com/api/public/factions";
	private static final long REFRESH_MS = 10 * 60_000, RETRY_MS = 60_000;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	public static final Collator COLLATOR = Collator.getInstance(Locale.GERMAN);

	/** Wappen (normalisiert) → Gefolgename; teilen sich mehrere Gefolge ein Wappen, alle Namen mit „ / “. */
	private static volatile Map<String, String> byBanner = Map.of();
	/** Stand je Gefolge (Name klein geschrieben → rank_priority, z. B. Grafschaft 90, Dorf 50). */
	private static volatile Map<String, Integer> ranks = Map.of();
	/** Alle Gefolgenamen aus der API, alphabetisch. */
	private static volatile List<String> all = List.of();
	private static volatile long lastFetch;
	private static volatile boolean loading;

	static {
		COLLATOR.setStrength(Collator.SECONDARY);
	}

	private Factions() {
	}

	/** Gefolgename des Spielers, oder null, wenn kein Wappen erkannt wurde. */
	public static String of(PlayerInfo info) {
		refreshIfNeeded();
		String banner = banner(info.getTabListDisplayName());
		if (banner == null || banner.equals("kein_wappen")) return null;
		String name = byBanner.get(banner);
		// Wappen ohne bekanntes Gefolge (noch nicht geladen, NPC-Dorf …): nach dem Wappennamen einsortieren
		return name != null ? name : banner.replace('_', ' ');
	}

	/** Alle bekannten Gefolge (für die Einstellungen). */
	public static List<String> all() {
		refreshIfNeeded();
		return all;
	}

	/**
	 * Wappen im Namen: bevorzugt ein Bild „…wappen_xyz“, sonst das erste Bild aus einem Atlas (kein Spielerkopf),
	 * sonst ein Zeichen aus einer Sonderschrift des Ressourcenpakets. Null, wenn nichts davon da ist.
	 */
	public static String banner(Component name) {
		if (name == null) return null;
		String[] found = {null}, fallback = {null};
		walk(name, found, fallback, Style.EMPTY);
		return found[0] != null ? found[0] : fallback[0];
	}

	private static void walk(Component c, String[] found, String[] fallback, Style parent) {
		if (found[0] != null) return;
		Style style = c.getStyle().applyTo(parent);
		if (c.getContents() instanceof ObjectContents obj && obj.contents() instanceof AtlasSprite sprite) {
			String path = sprite.sprite().getPath();
			int at = path.lastIndexOf("wappen_");
			if (at >= 0) {
				found[0] = normalize(path.substring(at + "wappen_".length()));
				return;
			}
			if (fallback[0] == null) fallback[0] = normalize(path.substring(path.lastIndexOf('/') + 1));
		} else if (fallback[0] == null && !style.getFont().equals(FontDescription.DEFAULT)) {
			String text = c.getContents() instanceof PlainTextContents plain ? plain.text().strip() : "";
			if (!text.isEmpty()) fallback[0] = "zeichen_" + Integer.toHexString(text.codePointAt(0));
		}
		for (Component sib : c.getSiblings()) walk(sib, found, fallback, style);
	}

	/** Wie die Dateinamen im Ressourcenpaket: klein, Umlaute ausgeschrieben. */
	public static String normalize(String banner) {
		String s = banner.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
		return s.replaceAll("[^a-z0-9_.-]", "_");
	}

	public static void refreshIfNeeded() {
		long now = System.currentTimeMillis();
		long wait = byBanner.isEmpty() ? RETRY_MS : REFRESH_MS;
		if (loading || now - lastFetch < wait) return;
		loading = true;
		lastFetch = now;
		HttpRequest req = HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(20))
				.header("User-Agent", "AdvancedTab-Mod (Minecraft)").GET().build();
		HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((r, err) -> {
			try {
				if (err == null && r.statusCode() == 200) set(r.body());
				else AdvancedTabClient.LOGGER.debug("Gefolge nicht geladen: {}", err != null ? err.toString() : "HTTP " + r.statusCode());
			} catch (Exception e) {
				AdvancedTabClient.LOGGER.debug("Gefolge nicht lesbar: {}", e.toString());
			} finally {
				loading = false;
			}
		});
	}

	/** API-Antwort übernehmen (auch für Tests). */
	public static void set(String json) {
		Map<String, TreeSet<String>> names = new HashMap<>();
		TreeSet<String> every = new TreeSet<>(COLLATOR);
		Map<String, Integer> rank = new HashMap<>();
		for (JsonElement el : JsonParser.parseString(json).getAsJsonArray()) {
			JsonObject o = el.getAsJsonObject();
			String banner = o.has("banner") && !o.get("banner").isJsonNull() ? o.get("banner").getAsString() : "";
			String name = o.has("name") && !o.get("name").isJsonNull() ? o.get("name").getAsString() : "";
			if (name.isBlank()) continue;
			every.add(name);
			if (o.has("rank_priority") && o.get("rank_priority").isJsonPrimitive())
				rank.put(name.toLowerCase(Locale.ROOT), o.get("rank_priority").getAsInt());
			if (!banner.isBlank()) names.computeIfAbsent(normalize(banner), k -> new TreeSet<>(COLLATOR)).add(name);
		}
		Map<String, String> out = new HashMap<>();
		names.forEach((banner, set) -> out.put(banner, String.join(" / ", set)));
		byBanner = out;
		ranks = rank;
		all = new ArrayList<>(every);
		lastFetch = System.currentTimeMillis();
	}

	/**
	 * Stand eines Gefolges (höher = bedeutender), -1 wenn unbekannt. Teilen sich mehrere Gefolge ein Wappen („A / B“),
	 * zählt der höchste.
	 */
	public static int rank(String faction) {
		if (faction == null) return -1;
		int best = -1;
		for (String part : faction.split(" / "))
			best = Math.max(best, ranks.getOrDefault(part.strip().toLowerCase(Locale.ROOT), -1));
		return best;
	}

	public static Map<String, String> byBanner() {
		return byBanner;
	}

	/** Für die Fehlersuche: Aufbau der ersten Einträge ins Log schreiben. */
	public static void dump(java.util.Collection<PlayerInfo> infos) {
		int n = 0;
		for (PlayerInfo info : infos) {
			if (n++ >= 5) break;
			AdvancedTabClient.LOGGER.info("TAB {} → Wappen {} → Gefolge {} : {}", info.getProfile().name(),
					banner(info.getTabListDisplayName()), of(info), info.getTabListDisplayName());
		}
	}
}
