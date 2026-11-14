package de.advancedtab;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Farbige Boxen um die Spieler eines Bündnisses in der TAB-Liste. Beim Zeichnen der Liste merkt sich die Mod die
 * Position jedes Eintrags (Hintergrund-Feld), tönt die Felder eines Bündnisses leicht ein und zieht am Ende einen
 * Rahmen um jeden zusammenhängenden Block (pro Spalte einer, falls ein Bündnis über zwei Spalten läuft).
 */
public final class AllianceBoxes {
	private static final int TINT_ALPHA = 0x30;

	private record Slot(int x0, int y0, int x1, int y1, Config.Group group) {
	}

	private static List<PlayerInfo> infos = List.of();
	private static Config.Group[] groups = new Config.Group[0];
	private static final List<Slot> slots = new ArrayList<>();

	private AllianceBoxes() {
	}

	private static boolean active() {
		return Config.activeHere() && Config.get().boxes && !Config.get().groups.isEmpty();
	}

	/** Liste, wie sie gleich gezeichnet wird (Reihenfolge = Reihenfolge der Felder). */
	public static void begin(List<PlayerInfo> shown) {
		slots.clear();
		infos = shown;
		groups = new Config.Group[shown.size()];
		if (!active()) return;
		for (int i = 0; i < shown.size(); i++) groups[i] = Config.get().groupOf(Factions.of(shown.get(i)));
	}

	/** Hintergrund-Feld eines Eintrags wurde gezeichnet: merken und bei Bündnis eintönen. */
	public static void slot(GuiGraphics g, int x0, int y0, int x1, int y1) {
		int index = slots.size();
		Config.Group group = index < groups.length ? groups[index] : null;
		slots.add(new Slot(x0, y0, x1, y1, group));
		if (group != null && active()) g.fill(x0, y0, x1, y1, TINT_ALPHA << 24 | Config.get().colorOf(group) & 0xFFFFFF);
	}

	/** Rahmen um zusammenhängende Felder desselben Bündnisses (gleiche Spalte, direkt untereinander). */
	public static void finish(GuiGraphics g) {
		if (!active()) {
			slots.clear();
			return;
		}
		int i = 0;
		while (i < slots.size()) {
			Slot first = slots.get(i);
			if (first.group() == null) {
				i++;
				continue;
			}
			int j = i;
			while (j + 1 < slots.size()) {
				Slot next = slots.get(j + 1), cur = slots.get(j);
				if (next.group() != first.group() || next.x0() != first.x0() || next.y0() - cur.y1() > 2) break;
				j++;
			}
			Slot last = slots.get(j);
			outline(g, first.x0() - 1, first.y0() - 1, Math.max(first.x1(), last.x1()) + 1, last.y1() + 1,
					0xFF000000 | Config.get().colorOf(first.group()));
			i = j + 1;
		}
		slots.clear();
	}

	private static void outline(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
		g.fill(x0, y0, x1, y0 + 1, color);
		g.fill(x0, y1 - 1, x1, y1, color);
		g.fill(x0, y0 + 1, x0 + 1, y1 - 1, color);
		g.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
	}
}
