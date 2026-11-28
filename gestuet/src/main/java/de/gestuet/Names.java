package de.gestuet;

import de.gestuet.data.HorseEntry;
import de.gestuet.data.Stable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;

/** Name über dem Pferd: dein Name in Gold, in einer eigenen Zeile über dem Namen vom Server. */
public final class Names {
	public static final int NAME_COLOR = 0xE8C77A;
	/** Während der Vorschau im Menü keine Namen über dem Tier. */
	public static boolean previewing;

	private Names() {
	}

	private static HorseEntry entry(Entity e) {
		if (!(e instanceof AbstractHorse) || !GestuetClient.isActive() || !Config.get().nameTags) return null;
		HorseEntry h = Stable.get(e.getUUID());
		return h == null || h.name.isBlank() ? null : h;
	}

	/** Namen auch ohne Namensschild zeigen, solange das Pferd nah genug ist und man nicht selbst draufsitzt. */
	public static boolean forceShow(Entity e) {
		if (entry(e) == null) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || e.hasIndirectPassenger(mc.player) || e.isInvisible()) return false;
		double r = Config.get().nameRange;
		return mc.player.distanceToSqr(e) <= r * r;
	}

	/** Eigene Zeile mit dem Namen, die über dem Namen vom Server steht, oder null. */
	public static Component label(Entity e) {
		if (previewing || !forceShow(e)) return null;
		return Component.literal(entry(e).name).withColor(NAME_COLOR);
	}
}
