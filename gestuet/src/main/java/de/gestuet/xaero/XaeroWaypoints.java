package de.gestuet.xaero;

import de.gestuet.GestuetClient;
import de.gestuet.data.HorseEntry;
import de.gestuet.data.Stable;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Wegpunkte für Pferde, bei denen „Auf der Karte“ an ist. Sie sind vorübergehend: Xaero speichert sie nicht, die Mod
 * setzt sie nach jedem Start neu und schiebt sie mit, wenn das Pferd sich bewegt. Nur laden, wenn Xaero's Minimap da ist.
 */
public final class XaeroWaypoints {
	private record Placed(Waypoint point, WaypointSet set, int x, int y, int z, String name) {
	}

	private static final Map<UUID, Placed> placed = new HashMap<>();

	private XaeroWaypoints() {
	}

	/** Einmal pro Sekunde: gewünschte Wegpunkte setzen, verschobene neu setzen, abgewählte entfernen. */
	public static void sync() {
		try {
			MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
			MinimapWorld world = session == null ? null : session.getWorldManager().getCurrentWorld();
			WaypointSet set = world == null ? null : world.getCurrentWaypointSet();
			String dim = Stable.currentDim();
			for (Iterator<Map.Entry<UUID, Placed>> it = placed.entrySet().iterator(); it.hasNext(); ) {
				Map.Entry<UUID, Placed> en = it.next();
				HorseEntry e = Stable.get(en.getKey());
				Placed p = en.getValue();
				boolean keep = e != null && e.waypoint && e.hasPosition() && e.dim.equals(dim) && p.set() == set
						&& p.x() == (int) Math.floor(e.x) && p.y() == (int) Math.floor(e.y) && p.z() == (int) Math.floor(e.z)
						&& p.name().equals(label(e));
				if (!keep) {
					p.set().remove(p.point());
					it.remove();
				}
			}
			if (set == null) return;
			for (Map.Entry<UUID, HorseEntry> en : Stable.all().entrySet()) {
				HorseEntry e = en.getValue();
				if (!e.waypoint || !e.hasPosition() || !e.dim.equals(dim) || placed.containsKey(en.getKey())) continue;
				int x = (int) Math.floor(e.x), y = (int) Math.floor(e.y), z = (int) Math.floor(e.z);
				String name = label(e);
				Waypoint w = new Waypoint(x, y, z, name, initials(e.name), WaypointColor.GOLD, WaypointPurpose.NORMAL, true);
				set.add(w);
				placed.put(en.getKey(), new Placed(w, set, x, y, z, name));
			}
		} catch (Throwable t) {
			GestuetClient.LOGGER.warn("Wegpunkt in Xaero's Minimap ging nicht", t);
		}
	}

	/** Alle Wegpunkte der Mod entfernen (beim Verlassen der Welt). */
	public static void clear() {
		try {
			for (Placed p : placed.values()) p.set().remove(p.point());
		} catch (Throwable ignored) {
		}
		placed.clear();
	}

	public static boolean has(UUID id) {
		return placed.containsKey(id);
	}

	private static String label(HorseEntry e) {
		return e.name + " (" + Stable.kind(e) + ")";
	}

	private static String initials(String name) {
		String s = name.strip();
		if (s.isEmpty()) return "P";
		int end = s.offsetByCodePoints(0, Math.min(2, s.codePointCount(0, s.length())));
		return s.substring(0, end);
	}
}
