package de.advancedtab;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Sortierung der TAB-Liste: Spieler werden ihrem Gefolge zugeordnet, Gefolge den eigenen Bündnissen aus den
 * Einstellungen. Bündnisse (und Gefolge ohne Bündnis) mit den meisten Spielern online stehen oben, bei Gleichstand
 * alphabetisch. Mit eigener Reihenfolge stehen die Bündnisse stattdessen in der Reihenfolge der Einstellungen oben,
 * danach die Gefolge ohne Bündnis nach Anzahl online. Nach Stand steht das Bündnis bzw. Gefolge mit dem höchsten Stand
 * oben (ein Bündnis zählt mit seinem höchsten Gefolge online), im Bündnis ebenfalls das höchste Gefolge zuerst. Innerhalb eines Bündnisses stehen die Gefolge zusammen (das größte zuerst), innerhalb eines Gefolges
 * bleibt die Reihenfolge des Servers. Spieler ohne erkanntes Gefolge stehen am Ende.
 */
public final class TabSort {
	private TabSort() {
	}

	/** Eine Zeile der Übersicht: Bündnis oder einzelnes Gefolge mit Anzahl online. */
	public record Count(String label, int online, boolean alliance) {
	}

	/** Bündnis- bzw. Anzeigename für ein Gefolge (null = ohne Gefolge). */
	static String unit(String faction) {
		if (faction == null) return null;
		Config.Group g = Config.get().groupOf(faction);
		return g != null ? g.name : faction;
	}

	public static List<PlayerInfo> sort(List<PlayerInfo> infos) {
		if (!Config.activeHere() || infos.size() < 2) return infos;
		return sort(infos, Factions::of);
	}

	/** Sortiert stabil; {@code factionOf} liefert das Gefolge eines Eintrags oder null. */
	public static <T> List<T> sort(List<T> items, Function<T, String> factionOf) {
		Map<T, String> faction = new HashMap<>();
		Map<String, Integer> perUnit = new HashMap<>(), perFaction = new HashMap<>(), unitStand = new HashMap<>();
		for (T item : items) {
			String f = factionOf.apply(item);
			faction.put(item, f);
			if (f == null) continue;
			perFaction.merge(f, 1, Integer::sum);
			perUnit.merge(unit(f), 1, Integer::sum);
			unitStand.merge(unit(f), Factions.rank(f), Math::max);
		}
		boolean byStand = Config.get().sortMode == Config.SortMode.RANK;
		Comparator<T> order = Comparator.comparing((T i) -> faction.get(i) == null);
		order = order.thenComparing(i -> faction.get(i) == null ? 0 : rank(unit(faction.get(i))))
				.thenComparing(i -> faction.get(i) == null || !byStand ? 0 : -unitStand.get(unit(faction.get(i))))
				.thenComparing(i -> faction.get(i) == null ? 0 : -perUnit.get(unit(faction.get(i))))
				.thenComparing(i -> faction.get(i) == null ? "" : unit(faction.get(i)), Factions.COLLATOR)
				.thenComparing(i -> faction.get(i) == null || !byStand ? 0 : -Factions.rank(faction.get(i)))
				.thenComparing(i -> faction.get(i) == null ? 0 : -perFaction.get(faction.get(i)))
				.thenComparing(i -> faction.get(i) == null ? "" : faction.get(i), Factions.COLLATOR);
		List<T> sorted = new ArrayList<>(items);
		sorted.sort(order);
		return sorted;
	}

	/** Anzahl online je Bündnis bzw. Gefolge, in der Reihenfolge der Liste; „ohne Gefolge“ zuletzt. */
	public static <T> List<Count> counts(Collection<T> items, Function<T, String> factionOf) {
		Map<String, Integer> perUnit = new LinkedHashMap<>(), unitStand = new HashMap<>();
		int none = 0;
		for (T item : items) {
			String f = factionOf.apply(item);
			if (f == null) none++;
			else {
				perUnit.merge(unit(f), 1, Integer::sum);
				unitStand.merge(unit(f), Factions.rank(f), Math::max);
			}
		}
		boolean byStand = Config.get().sortMode == Config.SortMode.RANK;
		List<Count> out = new ArrayList<>();
		for (var e : perUnit.entrySet()) out.add(new Count(e.getKey(), e.getValue(), isAlliance(e.getKey())));
		out.sort(Comparator.comparingInt((Count c) -> rank(c.label()))
				.thenComparingInt(c -> byStand ? -unitStand.get(c.label()) : 0)
				.thenComparingInt(c -> -c.online())
				.thenComparing(Count::label, Factions.COLLATOR));
		if (none > 0) out.add(new Count("ohne Gefolge", none, false));
		return out;
	}

	/**
	 * Platz bei eigener Reihenfolge: Bündnisse nach ihrer Position in den Einstellungen, Gefolge ohne Bündnis danach.
	 * Ohne eigene Reihenfolge immer 0, dann entscheidet die Anzahl online.
	 */
	static int rank(String unit) {
		Config c = Config.get();
		if (c.sortMode != Config.SortMode.CUSTOM) return 0;
		for (int i = 0; i < c.groups.size(); i++) if (c.groups.get(i).name.equals(unit)) return i;
		return Integer.MAX_VALUE;
	}

	private static Config.Group groupNamed(String label) {
		for (Config.Group g : Config.get().groups) if (g.name.equals(label)) return g;
		return null;
	}

	private static boolean isAlliance(String label) {
		for (Config.Group g : Config.get().groups) if (g.name.equals(label)) return true;
		return false;
	}

	/**
	 * Übersicht für unter die Liste: Bündnisse in ihrer Rahmenfarbe, einzelne Gefolge grau. Die Einträge werden auf
	 * mehrere Zeilen verteilt, keine breiter als {@code maxWidth}, damit die Liste nicht in die Breite gezogen wird.
	 * Ein Eintrag wird nie geteilt.
	 */
	public static Component summary(Collection<PlayerInfo> infos, Font font, int maxWidth) {
		Component sep = Component.literal("  ·  ").withStyle(ChatFormatting.DARK_GRAY);
		int sepWidth = font.width(sep);
		MutableComponent all = Component.empty(), line = null;
		int lineWidth = 0;
		for (Count c : counts(infos, Factions::of)) {
			Config.Group group = c.alliance() ? groupNamed(c.label()) : null;
			MutableComponent entry = Component.empty()
					.append(group != null ? Component.literal(c.label() + " ").withColor(Config.get().colorOf(group))
							: Component.literal(c.label() + " ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(String.valueOf(c.online())).withStyle(ChatFormatting.WHITE));
			int w = font.width(entry);
			if (line != null && lineWidth + sepWidth + w <= maxWidth) {
				line.append(sep).append(entry);
				lineWidth += sepWidth + w;
				continue;
			}
			if (line != null) all.append(line).append(Component.literal("\n"));
			line = entry;
			lineWidth = w;
		}
		if (line != null) all.append(line);
		return all;
	}
}
