package de.aktivitaeten.gui;

import de.aktivitaeten.AktivitaetenClient;
import de.aktivitaeten.Config;
import de.aktivitaeten.data.ActivityData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Liste der Lehen mit Aktivität im Stil der Lehenskarte: dunkle Tafel, Kopf eine Tonstufe heller, Pergament-Schrift.
 * Sehr hohe Aktivität ist rot und steht oben, kleine orange. Neue Einträge blenden gestaffelt ein, die Tafel wächst
 * und schrumpft weich mit, rechts pulsiert eine Raute wie die Kreise auf karte.ottonien.com.
 */
public final class ActivityHud {
	/** Kleine Aktivität: warmes Orange, hebt sich vom Gold des Kopfs ab. */
	public static final int LOW = 0xFFEFA45A;
	/** Sehr hohe Aktivität: Ziegelrot, auf der dunklen Tafel gut lesbar. */
	public static final int HIGH = 0xFFF0715C;
	/** Fläche hinter einer Zeile mit sehr hoher Aktivität: dunkles Rot als Tonstufe statt Linie. */
	private static final int HIGH_BAND = 0x46201A;

	/** Einblenden eines Eintrags, Abstand zwischen Einträgen, Nachführen der Tafelgröße. */
	private static final long ENTER_MS = 220, STAGGER_MS = 45, SIZE_MS = 70;

	private static final int PAD = 6, ICON = 16, ROW_H = 18, HEAD_H = 17, DIAMOND = 7;

	/** Zustand der Animation; das HUD und jede Vorschau haben einen eigenen. */
	public static final class Anim {
		private final Map<String, Long> appearedAt = new HashMap<>();
		private float w = -1, h = -1;
		private long lastFrame;
		private boolean first = true;

		/** Alles neu einblenden (z. B. nach dem Öffnen einer Vorschau). */
		public void replay() {
			appearedAt.clear();
			w = h = -1;
			first = true;
		}

		/** Merkt neue Einträge; beim ersten Bild gestaffelt von oben nach unten. */
		private void track(List<Row> rows, long now) {
			Set<String> ids = new HashSet<>();
			int i = 0;
			for (Row r : rows) {
				ids.add(r.activity().id());
				if (!appearedAt.containsKey(r.activity().id())) appearedAt.put(r.activity().id(), now + (first ? i * STAGGER_MS : 0));
				i++;
			}
			appearedAt.keySet().retainAll(ids);
			first = false;
		}

		/** Fortschritt des Einblendens eines Eintrags (0..1). */
		private float enter(String id, long now) {
			Long t = appearedAt.get(id);
			return t == null ? 1 : Theme.clamp01((now - t) / (float) ENTER_MS);
		}

		/** Größe der Tafel weich nachführen (zeitbasiert, unabhängig von der Bildrate). */
		private void size(int tw, int th, long now) {
			if (w < 0 || !Config.get().animations) {
				w = tw;
				h = th;
			} else {
				float k = 1 - (float) Math.exp(-(now - lastFrame) / (double) SIZE_MS);
				w += (tw - w) * k;
				h += (th - h) * k;
				if (Math.abs(tw - w) < 0.5f) w = tw;
				if (Math.abs(th - h) < 0.5f) h = th;
			}
			lastFrame = now;
		}
	}

	private static final Anim HUD = new Anim();

	private ActivityHud() {
	}

	/** Eine Zeile der Liste, fertig zum Zeichnen. */
	public record Row(ActivityData.Activity activity, boolean high, String since) {
	}

	/** Lage der Liste auf dem Bildschirm in GUI-Koordinaten (schon skaliert). */
	public record Box(int x, int y, int w, int h) {
		public boolean contains(double px, double py) {
			return px >= x && px < x + w && py >= y && py < y + h;
		}
	}

	/** Sehr hohe Aktivität zuerst, sonst nach Stufe und dann nach Namen. */
	public static List<Row> rows() {
		List<Row> rows = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (ActivityData.Activity a : ActivityData.get().activities()) {
			Long start = ActivityData.startedAt(a.id());
			String since = start == null ? "" : now - start < 60_000 ? "neu" : (now - start) / 60_000 + " min";
			rows.add(new Row(a, a.level() >= 2, since));
		}
		rows.sort(Comparator.comparingInt((Row r) -> -r.activity().level()).thenComparing(r -> label(r.activity())));
		return rows;
	}

	/** Echte Aktivitäten, sonst Beispiele für Vorschau und Verschieben. */
	public static List<Row> rowsOrSample() {
		List<Row> all = rows();
		if (!all.isEmpty()) return all;
		return List.of(
				new Row(new ActivityData.Activity("beispiel_1", "Beispiel", 0, 0, 2, "Sehr hohe Aktivität", "", ""), true, "neu"),
				new Row(new ActivityData.Activity("beispiel_2", "Beispiel", 0, 0, 1, "Kleine Aktivität", "", ""), false, ""),
				new Row(new ActivityData.Activity("beispiel_3", "Beispiel", 0, 0, 1, "Noch ein Gefolge", "", ""), false, "12 min"));
	}

	public static int color(ActivityData.Activity a) {
		return a.level() >= 2 ? HIGH : LOW;
	}

	/** Name des Gefolges; bei einem freien Lehen ohne Gefolge der Name des Lehens. */
	public static String label(ActivityData.Activity a) {
		return a.owner().isEmpty() ? a.name() : a.owner();
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Config.get();
		if (!cfg.hudEnabled || !AktivitaetenClient.isActive() || mc.options.hideGui) return;
		// beim offenen Chat sichtbar bleiben, bei anderen Menüs ausblenden
		// nur beim richtigen F3-Bildschirm ausblenden, nicht schon bei Hitboxen (F3+B) oder anderen Debug-Anzeigen
		if (mc.debugEntries.isOverlayVisible() || (mc.screen != null && !(mc.screen instanceof ChatScreen))) return;
		// solange die Spielerliste (TAB) offen ist, ausblenden
		if (mc.options.keyPlayerList.isDown()) return;
		if (!ActivityData.get().loaded()) return;

		List<Row> all = rows();
		if (all.isEmpty() && !cfg.showWhenEmpty) return;
		drawPlaced(g, all, HUD);
	}

	/** Vorschau für den Verschiebe-Bildschirm an der eingestellten Stelle. */
	public static Box drawPreview(GuiGraphics g, Anim anim) {
		return drawPlaced(g, rowsOrSample(), anim);
	}

	// ------------------------------------------------------------------ Größe und Lage

	private static String empty() {
		return "Gerade nirgends etwas los";
	}

	/** Zielgröße {w, h} der Tafel für diese Einträge. */
	public static int[] size(Font font, List<Row> all) {
		List<Row> rows = visible(all);
		int contentW = font.width("Aktivitäten") + (all.isEmpty() ? 0 : 10 + font.width(String.valueOf(all.size())));
		if (rows.isEmpty()) contentW = Math.max(contentW, font.width(empty()));
		for (Row r : rows) {
			int sw = r.since().isEmpty() ? 0 : 8 + font.width(r.since());
			contentW = Math.max(contentW, ICON + 6 + font.width(label(r.activity())) + sw + 9 + DIAMOND);
		}
		String more = more(all, rows);
		if (!more.isEmpty()) contentW = Math.max(contentW, font.width(more));
		int body = rows.isEmpty() ? 16 : rows.size() * ROW_H;
		if (!more.isEmpty()) body += 12;
		return new int[]{contentW + 2 * PAD, HEAD_H + 3 + body + 3};
	}

	private static List<Row> visible(List<Row> all) {
		return all.subList(0, Math.min(all.size(), Config.get().maxEntries));
	}

	private static String more(List<Row> all, List<Row> rows) {
		return all.size() > rows.size() ? "und " + (all.size() - rows.size()) + " weitere" : "";
	}

	/** An der eingestellten Stelle und Größe zeichnen. */
	private static Box drawPlaced(GuiGraphics g, List<Row> all, Anim anim) {
		Minecraft mc = Minecraft.getInstance();
		Config cfg = Config.get();
		Font font = mc.font;
		long now = Theme.now();
		int[] target = size(font, all);
		anim.size(target[0], target[1], now);
		int w = Math.round(anim.w), h = Math.round(anim.h);

		float scale = cfg.scale / 100f;
		int screenW = Math.round(g.guiWidth() / scale), screenH = Math.round(g.guiHeight() / scale);
		int margin = 4;
		int x = switch (cfg.position) {
			case TOP_LEFT, MIDDLE_LEFT -> margin;
			case TOP_RIGHT, MIDDLE_RIGHT -> screenW - w - margin;
			// Anteil des freien Platzes, so bleibt die Liste auch bei anderer Fenstergröße auf dem Bildschirm
			case CUSTOM -> Math.round(cfg.overlayX * Math.max(0, screenW - w));
		};
		int y = switch (cfg.position) {
			case TOP_LEFT -> margin;
			// oben rechts unter den Statuseffekten bleiben
			case TOP_RIGHT -> 52;
			case MIDDLE_LEFT, MIDDLE_RIGHT -> (screenH - h) / 2;
			case CUSTOM -> Math.round(cfg.overlayY * Math.max(0, screenH - h));
		};

		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		draw(g, font, all, x, y, w, h, anim, now);
		g.pose().popMatrix();
		return new Box(Math.round(x * scale), Math.round(y * scale), Math.round(w * scale), Math.round(h * scale));
	}

	/** An fester Stelle in Originalgröße zeichnen (Vorschau in den Einstellungen). */
	public static void drawAt(GuiGraphics g, List<Row> all, int x, int y, Anim anim) {
		Font font = Minecraft.getInstance().font;
		long now = Theme.now();
		int[] target = size(font, all);
		anim.size(target[0], target[1], now);
		draw(g, font, all, x, y, Math.round(anim.w), Math.round(anim.h), anim, now);
	}

	// ------------------------------------------------------------------ Zeichnen

	private static void draw(GuiGraphics g, Font font, List<Row> all, int x, int y, int w, int h, Anim anim, long now) {
		boolean animate = Config.get().animations;
		List<Row> rows = visible(all);
		if (animate) anim.track(rows, now);

		// Tafel: durchsichtig, damit die Welt durchscheint; Kante und Kopf als Tonstufe statt Linie
		float op = Config.get().backgroundOpacity / 100f;
		g.fill(x, y, x + w, y + h, Theme.argb(Theme.EDGE, Math.min(1, op * 1.1f)));
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, Theme.argb(Theme.GROUND, op));
		g.fill(x + 1, y + 1, x + w - 1, y + HEAD_H, Theme.argb(Theme.RAISED, Math.min(1, op * 1.1f)));
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);

		Theme.text(g, font, "Aktivitäten", x + PAD, y + 5, Theme.INK, 1, true, 1);
		if (!all.isEmpty()) {
			String count = String.valueOf(all.size());
			Theme.text(g, font, count, x + w - PAD - font.width(count), y + 5, Theme.GOLD, 1, false, 1);
		}

		int ly = y + HEAD_H + 3;
		if (rows.isEmpty()) Theme.text(g, font, empty(), x + PAD, ly + 4, Theme.MUTED, 1, false, 1);
		for (Row r : rows) {
			ActivityData.Activity a = r.activity();
			int c = color(a) & 0xFFFFFF;
			// neuer Eintrag: blendet ein und gleitet 6 px von rechts herein (ease-out)
			float e = animate ? Theme.easeOut(anim.enter(a.id(), now)) : 1;
			int dx = Math.round((1 - e) * 6);
			// rote Fläche bleibt auch bei durchsichtigem Hintergrund sichtbar
			if (r.high()) g.fill(x + 1, ly, x + w - 1, ly + ROW_H - 1, Theme.argb(HIGH_BAND, e * Math.max(0.55f, Math.min(1, op * 1.15f))));
			Theme.banner(g, a.banner(), x + PAD + dx, ly + 1, ICON, e);
			int ty = ly + (ROW_H - 8) / 2;
			Theme.text(g, font, label(a), x + PAD + ICON + 6 + dx, ty, c, e, true, 1);

			// Raute rechts: pulsiert wie die Kreise auf der Karte, bei sehr hoher Aktivität schneller
			int mx = x + w - PAD - 3, my = ly + ROW_H / 2 - 1;
			float pulse = animate ? 0.5f + 0.5f * (float) Math.sin(now / (r.high() ? 190.0 : 380.0) + (a.id().hashCode() & 0xFF)) : 1;
			marker(g, mx + dx, my, Theme.argb(c, e * (0.45f + 0.55f * pulse)));
			if (!r.since().isEmpty()) {
				int sx = mx - 3 - 7 - font.width(r.since());
				Theme.text(g, font, r.since(), sx + dx, ty, Theme.MUTED, e, false, 1);
			}
			ly += ROW_H;
		}
		String more = more(all, rows);
		if (!more.isEmpty()) Theme.text(g, font, more, x + PAD, ly + 3, Theme.MUTED, 1, false, 1);
		g.disableScissor();
	}

	/** Gefüllte Raute, 7 px breit, Mitte bei (cx, cy). */
	private static void marker(GuiGraphics g, int cx, int cy, int color) {
		for (int d = -3; d <= 3; d++) {
			int half = 3 - Math.abs(d);
			g.fill(cx - half, cy + d, cx + half + 1, cy + d + 1, color);
		}
	}
}
