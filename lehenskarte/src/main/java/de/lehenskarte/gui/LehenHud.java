package de.lehenskarte.gui;

import de.lehenskarte.Config;
import de.lehenskarte.data.Banners;
import de.lehenskarte.data.LehenGeometry;
import de.lehenskarte.data.LehenState;
import de.lehenskarte.data.OttonienData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;

import java.util.Objects;

/**
 * Anzeige, in welchem Lehen man gerade steht: standardmäßig oben in der Mitte, verschiebbar, in fünf Stilen.
 * Beim Betreten eines Lehens blendet sie gestaffelt ein (Band, dann Name, dann Wappen und Zeile darunter),
 * beim Verlassen schnell aus. Wechselt das Lehen, geht die alte Anzeige kurz vor der neuen.
 */
public final class LehenHud {
	/** Was angezeigt wird. key unterscheidet Lehen und Besitzer, damit ein Besitzerwechsel neu einblendet. */
	public record Content(String key, String title, String sub, String banner, int realmRgb) {
	}

	/** Dauer des Einblendens (gestaffelt), des Ausblendens und der Anzeigezeit bei „nur beim Betreten“. */
	static final long ENTER_MS = 340, EXIT_MS = 160, CHANGE_GAP_MS = 90, HOLD_MS = 5000;

	private static Content cur, out;
	private static long curStart, outStart;
	private static boolean curDismissed;

	private LehenHud() {
	}

	/** Lehen an der Position des Spielers oder null. */
	public static LehenGeometry.Shape current(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD) return null;
		return LehenState.geometry().at(mc.player.getX(), mc.player.getZ());
	}

	/** Inhalt für ein Lehen: oben das Gefolge (wichtiger als das Land), darunter Rang und Lehen. */
	public static Content contentFor(LehenGeometry.Shape s) {
		if (s == null) return null;
		OttonienData.Snapshot data = LehenState.style().data();
		OttonienData.Region r = data.region(s.id());
		OttonienData.Faction f = data.owner(s.id());
		String lehen = r != null ? r.name() : s.id();
		String title = f != null ? f.name() : lehen;
		String sub = f != null ? f.rank() + " · " + lehen : (r != null && !r.enabled() ? "Gesperrtes Lehen" : "Freies Lehen");
		String banner = Banners.forLehen(f != null ? f.banner() : "", r != null ? r.name() : "");
		return new Content(s.id() + "|" + title, title, sub, banner, LehenState.style().baseRgb()[s.index()]);
	}

	/** Beispiel für die Einstellungen, wenn man gerade in keinem Lehen steht: ein besetztes Lehen aus den Daten. */
	public static Content sample(Minecraft mc) {
		Content here = contentFor(current(mc));
		if (here != null) return here;
		LehenGeometry geo = LehenState.geometry();
		OttonienData.Snapshot data = LehenState.style().data();
		for (LehenGeometry.Shape s : geo.shapes()) {
			if (data.owner(s.id()) != null) return contentFor(s);
		}
		return new Content("beispiel", "Gefolge", "Rang · Lehen", "", Theme.GOLD);
	}

	public static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (!Config.get().hudEnabled || !LehenState.isActive() || mc.options.hideGui) return;
		// nur beim richtigen F3-Bildschirm ausblenden, nicht schon bei Hitboxen (F3+B) oder anderen Debug-Anzeigen
		if (mc.debugEntries.isOverlayVisible() || mc.screen != null) return;
		// solange die Spielerliste (TAB) offen ist, ausblenden
		if (mc.options.keyPlayerList.isDown()) return;

		long now = Theme.now();
		update(contentFor(current(mc)), now);
		HudStyle style = HudStyle.of(Config.get().hudStyle);
		Font font = mc.font;
		if (out != null) {
			float t = (now - outStart) / (float) EXIT_MS;
			if (t >= 1) out = null;
			else drawPlaced(g, font, style, out, 1, 1 - Theme.easeOut(t));
		}
		if (cur != null && !curDismissed && now >= curStart) {
			float t = Config.get().animations ? (now - curStart) / (float) ENTER_MS : 1;
			drawPlaced(g, font, style, cur, Theme.clamp01(t), 1);
		}
	}

	/** Zustand nachführen: neues Lehen einblenden, altes ausblenden, bei „nur beim Betreten“ nach einer Weile gehen. */
	private static void update(Content c, long now) {
		boolean anim = Config.get().animations;
		String key = c != null ? c.key() : null, curKey = cur != null ? cur.key() : null;
		if (!Objects.equals(key, curKey)) {
			boolean wasVisible = cur != null && !curDismissed && now >= curStart;
			out = wasVisible && anim ? cur : null;
			outStart = now;
			cur = c;
			curDismissed = false;
			curStart = now + (out != null ? CHANGE_GAP_MS : 0);
		} else if (c != null) {
			cur = c;
		}
		if (cur != null && !curDismissed && Config.get().hudOnlyOnEnter && now - curStart > HOLD_MS) {
			curDismissed = true;
			out = anim ? cur : null;
			outStart = now;
		}
	}

	/** Nach einem Stilwechsel in den Einstellungen die Anzeige neu einblenden. */
	static void replay() {
		curStart = Theme.now();
		curDismissed = false;
		out = null;
	}

	// ------------------------------------------------------------------ Größe und Lage

	private static final int TAIL_W = 12, BODY_H = 26, TAIL_DROP = 4, TITLE_LINE = 34;

	public static int[] size(HudStyle style, Font font, Content c) {
		int tw2 = Theme.width(font, c.title(), 2), tw1 = font.width(c.title()), sw = font.width(c.sub());
		return switch (style) {
			case BANDEROLE -> {
				int body = Math.max(Math.max(tw2 + 32, sw + 20), 96);
				yield new int[]{body + 2 * TAIL_W, 18 + BODY_H + TAIL_DROP + 4 + 10};
			}
			case TITEL -> new int[]{Math.max(tw2 + 2 * (TITLE_LINE + 10), sw + 24), 16 + 3 + 18 + 3 + 9 + 4};
			case TAFEL -> new int[]{6 + 32 + 8 + Math.max(tw2, sw) + 10, 44};
			case SCHLICHT -> new int[]{Math.max(tw2 + 24, 21 + sw + 16), 52};
			case KOMPAKT -> new int[]{27 + Math.max(tw1, sw) + 9, 27};
		};
	}

	/** Linke Kante: Config.hudX ist die Mitte der Anzeige als Anteil der Bildschirmbreite, am Rand begrenzt. */
	public static int left(int screenW, int w) {
		int x = (int) Math.round(Config.get().hudX * screenW - w / 2.0);
		return Math.max(2, Math.min(screenW - w - 2, x));
	}

	/** Obere Kante: Config.hudY ist der Anteil des freien Platzes über der Anzeige (0 = ganz oben). */
	public static int top(int screenH, int h) {
		double f = Math.max(0, Math.min(1, Config.get().hudY));
		return 3 + (int) Math.round(f * Math.max(0, screenH - h - 6));
	}

	/** An der eingestellten Stelle zeichnen; gibt {x, y, w, h} zurück. */
	static int[] drawPlaced(GuiGraphics g, Font font, HudStyle style, Content c, float t, float alpha) {
		int[] wh = size(style, font, c);
		int x = left(g.guiWidth(), wh[0]), y = top(g.guiHeight(), wh[1]);
		draw(g, font, style, c, x, y, t, alpha);
		return new int[]{x, y, wh[0], wh[1]};
	}

	// ------------------------------------------------------------------ Stile

	/**
	 * Zeichnet einen Stil. t ist der lineare Fortschritt des Einblendens (0..1), alpha die Deckkraft beim Ausblenden.
	 * Das Ganze sinkt beim Einblenden ein paar Pixel von oben herein.
	 */
	static void draw(GuiGraphics g, Font font, HudStyle style, Content c, int x, int y, float t, float alpha) {
		float drop = (1 - Theme.easeOut(t)) * -5;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0, drop);
		switch (style) {
			case BANDEROLE -> banderole(g, font, c, x, y, t, alpha);
			case TITEL -> titel(g, font, c, x, y, t, alpha);
			case TAFEL -> tafel(g, font, c, x, y, t, alpha);
			case SCHLICHT -> schlicht(g, font, c, x, y, t, alpha);
			case KOMPAKT -> kompakt(g, font, c, x, y, t, alpha);
		}
		pose.popMatrix();
	}

	/**
	 * Band mit Goldlinien und gekerbten Enden, die hinter dem Band nach unten wegknicken. Tonstufen statt
	 * Schatten: oben eine Kante Licht, unten eine Kante Dunkel, die Enden eine Stufe dunkler als das Band und
	 * im Knick am dunkelsten. Das Band entrollt sich aus der Mitte; Wappen darüber, Zeile auf einem Schleier.
	 */
	private static void banderole(GuiGraphics g, Font font, Content c, int x, int y, float t, float alpha) {
		int[] wh = size(HudStyle.BANDEROLE, font, c);
		int w = wh[0], bodyW = w - 2 * TAIL_W;
		int bx = x + TAIL_W, by = y + 18, cx = x + w / 2;
		float unfurl = Theme.stage(t, 0f, 0.7f), title = Theme.stage(t, 0.25f, 1f), extra = Theme.stage(t, 0.35f, 1f);
		float tails = Theme.stage(t, 0.45f, 1f);

		// Enden: eine Stufe dunkler als das Band, Oberkante als Lichtkante, außen gekerbt
		int ty0 = by + TAIL_DROP, ty1 = by + BODY_H + TAIL_DROP;
		float mid = (ty0 + ty1) / 2f, half = (ty1 - ty0) / 2f;
		int tailColor = Theme.argb(0x1D1914, 0xF4, alpha * tails), tailLight = Theme.argb(0x2B251E, 0xF4, alpha * tails);
		for (int yy = ty0; yy < ty1; yy++) {
			int notch = Math.round(7 * (1 - Math.abs(yy + 0.5f - mid) / half));
			int col = yy == ty0 ? tailLight : tailColor;
			g.fill(x + notch, yy, bx, yy + 1, col);
			g.fill(bx + bodyW, yy, x + w - notch, yy + 1, col);
		}
		// Knick: kleines Dreieck unter der Bandecke, am dunkelsten
		int fold = Theme.argb(0x0A0806, 0xF4, alpha * tails);
		for (int k = 0; k < TAIL_DROP; k++) {
			int yy = by + BODY_H + k, len = k + 1;
			g.fill(bx, yy, bx + len, yy + 1, fold);
			g.fill(bx + bodyW - len, yy, bx + bodyW, yy + 1, fold);
		}

		// Band, aus der Mitte aufgerollt
		int vis = Math.round(bodyW / 2f * (0.12f + 0.88f * unfurl));
		g.enableScissor(cx - vis, y, cx + vis, y + wh[1]);
		g.fill(bx, by, bx + bodyW, by + BODY_H, Theme.argb(Theme.RAISED, 0xF4, alpha));
		g.fill(bx, by, bx + bodyW, by + 1, Theme.argb(0x3B3329, 0xF4, alpha));
		g.fill(bx, by + BODY_H - 1, bx + bodyW, by + BODY_H, Theme.argb(0x16120E, 0xF4, alpha));
		Theme.rule(g, bx + 5, bx + bodyW - 5, by + 3, alpha * 0.95f, false, false);
		Theme.rule(g, bx + 5, bx + bodyW - 5, by + BODY_H - 4, alpha * 0.95f, false, false);
		g.disableScissor();
		Theme.centered(g, font, c.title(), cx, by + 6, Theme.INK, alpha * title, true, 2);

		Theme.banner(g, c.banner(), cx - 8, y, 16, alpha * extra);
		int sw = font.width(c.sub()), sy = ty1 + 4;
		Theme.veil(g, cx - sw / 2 - 18, sy - 3, sw + 36, 15, 0x78, alpha * extra);
		Theme.centered(g, font, c.sub(), cx, sy, Theme.SUB, alpha * extra, true, 1);
	}

	/**
	 * Freistehender Titel: Goldene Haarlinien zu beiden Seiten wachsen vom Namen nach außen und enden in einer
	 * Raute; zum Namen hin laufen sie aus. Der Schleier liegt hinter allem, auch hinter dem Wappen.
	 */
	private static void titel(GuiGraphics g, Font font, Content c, int x, int y, float t, float alpha) {
		int[] wh = size(HudStyle.TITEL, font, c);
		int w = wh[0], cx = x + w / 2;
		float band = Theme.stage(t, 0f, 0.6f), title = Theme.stage(t, 0f, 0.7f), lines = Theme.stage(t, 0.2f, 1f), extra = Theme.stage(t, 0.35f, 1f);
		Theme.veil(g, x - 24, y - 4, w + 48, wh[1] + 8, 0x80, alpha * band);
		Theme.banner(g, c.banner(), cx - 8, y, 16, alpha * extra);
		int tw = Theme.width(font, c.title(), 2), ty = y + 19;
		Theme.centered(g, font, c.title(), cx, ty, Theme.INK, alpha * title, true, 2);
		int len = Math.round(TITLE_LINE * lines), ly = ty + 7;
		int l0 = cx - tw / 2 - 10, r0 = cx + tw / 2 + 9;
		Theme.rule(g, l0 - len, l0, ly, alpha * lines, false, true);
		Theme.rule(g, r0, r0 + len, ly, alpha * lines, true, false);
		if (len > 3) {
			Theme.diamond(g, l0 - len, ly, Theme.argb(Theme.GOLD, alpha * lines));
			Theme.diamond(g, r0 + len, ly, Theme.argb(Theme.GOLD, alpha * lines));
		}
		Theme.centered(g, font, c.sub(), cx, ty + 21, Theme.SUB, alpha * extra, true, 1);
	}

	/** Tafel mit Eckwinkeln: Wappen links, Name groß, Goldlinie, Rang und Lehen. */
	private static void tafel(GuiGraphics g, Font font, Content c, int x, int y, float t, float alpha) {
		int[] wh = size(HudStyle.TAFEL, font, c);
		int w = wh[0], h = wh[1];
		float base = Theme.stage(t, 0f, 0.6f), title = Theme.stage(t, 0.15f, 0.8f), rule = Theme.stage(t, 0.3f, 1f), extra = Theme.stage(t, 0.4f, 1f);
		Theme.panel(g, x, y, w, h, alpha * base);
		Theme.brackets(g, x + 2, y + 2, w - 4, h - 4, 5, Theme.argb(Theme.GOLD, alpha * base));
		Theme.banner(g, c.banner(), x + 6, y + 6, 32, alpha * base);
		int tx = x + 6 + 32 + 8;
		Theme.text(g, font, c.title(), tx, y + 5, Theme.INK, alpha * title, true, 2);
		int rx1 = x + w - 8;
		Theme.rule(g, tx, tx + Math.round((rx1 - tx) * rule), y + 23, alpha * rule, false, true);
		Theme.text(g, font, c.sub(), tx, y + 28, Theme.SUB, alpha * extra, false, 1);
	}

	/**
	 * Nur Schrift: großer Name, darunter eine goldene Haarlinie, die zu den Enden ausläuft und in der Mitte eine
	 * kleine Raute trägt, darunter Wappen mit Rang und Lehen. Dahinter ein weicher Schleier ohne Kanten, nur so
	 * kräftig, dass die Schrift auf hellem Grund lesbar bleibt.
	 */
	private static void schlicht(GuiGraphics g, Font font, Content c, int x, int y, float t, float alpha) {
		int[] wh = size(HudStyle.SCHLICHT, font, c);
		int w = wh[0], cx = x + w / 2;
		float veil = Theme.stage(t, 0f, 0.6f), title = Theme.stage(t, 0f, 0.65f), rule = Theme.stage(t, 0.15f, 1f), extra = Theme.stage(t, 0.35f, 1f);
		Theme.veil(g, x - 28, y - 4, w + 56, wh[1] + 8, 0x80, alpha * veil);
		Theme.centered(g, font, c.title(), cx, y + 4, Theme.INK, alpha * title, true, 2);
		int ry = y + 25, half = Math.round((w - 8) / 2f * rule);
		Theme.fadeRule(g, cx - half, cx + half + 1, ry, cx, 4, alpha * rule);
		if (rule > 0.05f) Theme.diamond(g, cx, ry, Theme.argb(Theme.GOLD, alpha * rule));
		int rowW = 21 + font.width(c.sub()), rx = cx - rowW / 2, rowY = ry + 6;
		Theme.banner(g, c.banner(), rx, rowY, 16, alpha * extra);
		Theme.text(g, font, c.sub(), rx + 21, rowY + 5, Theme.SUB, alpha * extra, true, 1);
	}

	/** Kleine Leiste wie früher, im neuen Aussehen; links die Farbe des Machtbereichs. */
	private static void kompakt(GuiGraphics g, Font font, Content c, int x, int y, float t, float alpha) {
		int[] wh = size(HudStyle.KOMPAKT, font, c);
		int w = wh[0], h = wh[1];
		float base = Theme.stage(t, 0f, 0.7f), extra = Theme.stage(t, 0.2f, 1f);
		Theme.panel(g, x, y, w, h, alpha * base);
		Theme.banner(g, c.banner(), x + 7, y + 5, 16, alpha * base);
		Theme.text(g, font, c.title(), x + 27, y + 4, Theme.INK, alpha * extra, true, 1);
		Theme.text(g, font, c.sub(), x + 27, y + 15, Theme.SUB, alpha * extra, false, 1);
	}
}
