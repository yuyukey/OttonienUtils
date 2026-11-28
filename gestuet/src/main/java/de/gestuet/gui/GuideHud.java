package de.gestuet.gui;

import de.gestuet.GestuetClient;
import de.gestuet.Names;
import de.gestuet.data.HorseEntry;
import de.gestuet.data.Stable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.equine.AbstractHorse;

import java.util.Map;
import java.util.UUID;

/**
 * Wegweiser oben in der Mitte: ein Pfeil, der zum Pferd zeigt, mit Name und Entfernung. Erscheint nur, wenn man ihn
 * im Pferdepass oder mit /gestuet weg &lt;Name&gt; einschaltet, und geht von selbst aus, sobald man beim Pferd ist.
 */
public final class GuideHud {
	private static final int Y = 32;

	private GuideHud() {
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!GestuetClient.isActive() || mc.player == null || mc.options.hideGui) return;
		UUID id = null;
		HorseEntry e = null;
		for (Map.Entry<UUID, HorseEntry> en : Stable.all().entrySet())
			if (en.getValue().guide && en.getValue().hasPosition()) {
				id = en.getKey();
				e = en.getValue();
				break;
			}
		if (e == null) return;
		Font font = mc.font;
		AbstractHorse live = Stable.loaded(id);
		double tx = live != null ? live.getX() : e.x, ty = live != null ? live.getY() : e.y, tz = live != null ? live.getZ() : e.z;
		boolean sameDim = e.dim.equals(Stable.currentDim());

		String main, sub = null;
		if (!sameDim) {
			main = e.name + " · in " + ("minecraft:overworld".equals(e.dim) ? "der " : "") + Stable.dimName(e.dim);
		} else {
			double dx = tx - mc.player.getX(), dz = tz - mc.player.getZ();
			int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
			main = e.name + " · " + dist + " Bl.";
			int dy = (int) Math.round(ty - mc.player.getY());
			if (Math.abs(dy) >= 4) sub = Math.abs(dy) + (dy > 0 ? " höher" : " tiefer");
			if (live == null) sub = (sub == null ? "" : sub + " · ") + "zuletzt " + Pass.ago(System.currentTimeMillis() - e.seenAt);
		}

		int arrowW = sameDim ? 16 : 0;
		int w = arrowW + Math.max(font.width(main), sub == null ? 0 : font.width(sub)) + 16;
		int h = sub == null ? 18 : 28;
		int x = g.guiWidth() / 2 - w / 2;
		Theme.veil(g, x - 10, Y - 3, w + 20, h + 6, 0xA8, 1);
		if (sameDim) {
			// Winkel zum Pferd relativ zur Blickrichtung; 0 = geradeaus, positiv = rechts
			double yaw = Math.toDegrees(Math.atan2(-(tx - mc.player.getX()), tz - mc.player.getZ()));
			float rel = Mth.wrapDegrees((float) yaw - mc.player.getYRot(1));
			arrow(g, x + 10, Y + h / 2, (float) Math.toRadians(rel), Theme.argb(Theme.GOLD, 1));
		}
		int textX = x + 8 + arrowW;
		Theme.text(g, font, main, textX, Y + 5, Names.NAME_COLOR, 1, true, 1);
		if (sub != null) Theme.text(g, font, sub, textX, Y + 16, Theme.MUTED, 1, false, 1);
	}

	/** Pfeil mit Spitze nach oben, um den Mittelpunkt gedreht. */
	private static void arrow(GuiGraphics g, int cx, int cy, float angle, int color) {
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(angle);
		for (int r = 0; r < 5; r++) g.fill(-r, -6 + r, r + 1, -5 + r, color);
		g.fill(-1, -1, 2, 6, color);
		g.pose().popMatrix();
	}
}
