package de.schreibstube.hand;

import de.schreibstube.Config;
import de.schreibstube.SchreibstubeClient;
import de.schreibstube.text.RichText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Ein Blatt Pergament mit Handschrift. Gerechnet wird in echten Bildpunkten, damit die Schrift in jeder
 * GUI-Größe scharf bleibt. Passt eine Seite nicht aufs Blatt, wird kleiner geschrieben.
 */
public final class Sheet {
	/** Seitenverhältnis des Pergaments (Breite durch Höhe). */
	public static final float RATIO = 384f / 496f;
	private static final int TEX_W = 384, TEX_H = 496;
	/** Zeilenabstand und Grundlinie in Einheiten der Schrift. */
	private static final float LINE = 11.5f, BASELINE = 7f;
	private static final int CAP_LINES = 3;
	private static final String[] FIELDS = {"initiale_rot", "initiale_blau", "initiale_gruen"};

	/** Ein Wort an seinem Platz (Bildpunkte, links oben im Textfeld). */
	private record Word(Component text, int x, int y, boolean bold) {
	}

	/** Verzierter Anfangsbuchstabe. */
	private record Cap(String letter, int x, int y, int size) {
	}

	private record Layout(List<Word> words, List<Cap> caps, int size, int height) {
	}

	private String key = "";
	private Layout layout;

	public static Identifier gui(String name) {
		return Identifier.fromNamespaceAndPath(SchreibstubeClient.MOD_ID, "textures/gui/" + name + ".png");
	}

	/** Größe der letzten Schrift-Fassung (für Tests). */
	public int size() {
		return layout == null ? 0 : layout.size;
	}

	/** Passt der Text der letzten Seite aufs Blatt? */
	public boolean fits() {
		return layout != null && layout.height >= 0;
	}

	public boolean hasCap() {
		return caps() > 0;
	}

	/** Verzierte Buchstaben auf der letzten Seite (für Tests). */
	public int caps() {
		return layout == null ? 0 : layout.caps.size();
	}

	/** Passt diese Seite mindestens in Schriftgröße {@code size} auf ein Blatt der Höhe h (GUI-Einheiten)? */
	public static boolean fits(RichText page, boolean first, int h, int size) {
		page = page.readable();
		Minecraft mc = Minecraft.getInstance();
		int scale = mc.getWindow().getGuiScale(), pw = Math.round(h * RATIO) * scale;
		Layout l = fitLayout(mc.font, page, capsOf(page, first), pw - 2 * Math.round(pw * .115f), Math.round(h * scale * .815f));
		return l.height >= 0 && l.size >= size;
	}

	/**
	 * @param x,y,h Platz des Blatts in GUI-Einheiten
	 * @param first erste Seite des Briefs (bekommt den verzierten Anfang)
	 */
	public void draw(GuiGraphics g, RichText page, String sender, boolean first, int number, int total, int x, int y, int h) {
		page = page.readable();
		int w = Math.round(h * RATIO);
		g.blit(RenderPipelines.GUI_TEXTURED, gui("pergament_" + Integer.remainderUnsigned(Hand.hash(sender) + number, 3)),
				x, y, 0, 0, w, h, TEX_W, TEX_H, TEX_W, TEX_H);

		Minecraft mc = Minecraft.getInstance();
		int scale = mc.getWindow().getGuiScale();
		int pw = w * scale, ph = h * scale;
		int mx = Math.round(pw * .115f), top = Math.round(ph * .085f), areaW = pw - 2 * mx, areaH = Math.round(ph * .815f);
		String k = first + "|" + Config.get().initials + "|" + areaW + "x" + areaH + "|" + page.toLegacy('§');
		if (!k.equals(key)) {
			key = k;
			layout = fitLayout(mc.font, page, capsOf(page, first), areaW, areaH);
			// Zu viele verzierte Buchstaben für ein Blatt: lieber schlicht als unten abgeschnitten
			if (layout.height < 0) layout = fitLayout(mc.font, page, List.of(), areaW, areaH);
		}

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(1f / scale, 1f / scale);
		pose.translate(mx, top);
		for (Cap cap : layout.caps) drawCap(g, mc.font, cap, sender);
		int ink = Hand.ink(sender);
		// Fett: mit breiterer Feder, also um einzelne Bildpunkte versetzt (Minecraft versetzt um eine ganze Einheit, das wirkt doppelt)
		int nib = Math.max(1, Math.round(layout.size * .3f));
		for (Word word : layout.words) {
			for (int dx = 0; dx <= (word.bold ? nib : 0); dx++) drawScaled(g, mc.font, word.text, word.x + dx, word.y, layout.size, ink);
		}
		if (total > 1) {
			int s = Hand.fit(Math.max(2, layout.size * .8f));
			Component c = Component.literal(number + 1 + " / " + total).withStyle(Hand.style(s));
			int cw = Math.round(mc.font.getSplitter().stringWidth(c) * s);
			drawScaled(g, mc.font, c, (areaW - cw) / 2, Math.round(ph * .925f) - top - Math.round(4 * s), s, ink & 0xFFFFFF | 0xB0000000);
		}
		pose.popMatrix();
	}

	/** Text so groß wie die Fassung der Schrift; x und y in Bildpunkten. */
	static void drawScaled(GuiGraphics g, Font font, Component text, int x, int y, int size, int color) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(size, size);
		g.drawString(font, text, 0, 0, color, false);
		pose.popMatrix();
	}

	private static void drawCap(GuiGraphics g, Font font, Cap cap, String sender) {
		g.blit(RenderPipelines.GUI_TEXTURED, gui(FIELDS[Integer.remainderUnsigned(Hand.hash(sender) >>> 5, FIELDS.length)]),
				cap.x, cap.y, 0, 0, cap.size, cap.size, 96, 96, 96, 96);
		// Großbuchstaben sind rund 7,5 Einheiten hoch
		int s = Hand.fit(cap.size * .74f / 7.5f);
		Component c = Component.literal(cap.letter).withStyle(Hand.style(s));
		int w = Math.round(font.getSplitter().stringWidth(c) * s);
		while (w > cap.size * .84f && s > Hand.SIZES[0]) { // breite Buchstaben wie M und W
			s = Hand.fit(s - 1);
			c = Component.literal(cap.letter).withStyle(Hand.style(s));
			w = Math.round(font.getSplitter().stringWidth(c) * s);
		}
		int tx = cap.x + (cap.size - w) / 2, ty = cap.y + Math.round(cap.size / 2f - (BASELINE - 3.3f) * s);
		int off = Math.max(1, s / 2);
		drawScaled(g, font, c, tx + off, ty + off, s, 0xB0201008);
		drawScaled(g, font, c, tx, ty, s, 0xFFFBEBC0);
	}

	private static Layout fitLayout(Font font, RichText page, List<Integer> caps, int w, int h) {
		page = unmarked(page);
		// Nicht größer als nötig: eine Zeile soll ungefähr so viel fassen wie im Buch
		int max = Hand.fit(w / 100f);
		Layout l = null;
		for (int i = Hand.SIZES.length - 1; i >= 0; i--) {
			int size = Hand.SIZES[i];
			if (size > max) continue;
			l = layout(font, page, caps, w, size);
			if (l.height <= h) return l;
		}
		return new Layout(l.words, l.caps, l.size, -1);
	}

	private static Layout layout(Font font, RichText page, List<Integer> capsAt, int w, int size) {
		int lh = Math.round(LINE * size);
		List<Word> words = new ArrayList<>();
		List<Cap> caps = new ArrayList<>();
		int x = 0, line = 0, capLines = 0, indent = 0;
		int i = 0, n = page.length();
		while (n > 0 && Character.isWhitespace(page.charAt(n - 1))) n--;
		while (i < n) {
			char c = page.charAt(i);
			if (c == '\n' || c == RichText.PAGE_BREAK) {
				i++;
				x = -1;
			}
			if (x < 0) {
				line++;
				if (capLines > 0) capLines--;
				x = capLines > 0 ? indent : 0;
				continue;
			}
			if (capsAt.contains(i)) {
				line += capLines; // unter dem vorigen verzierten Buchstaben anfangen
				int s = Math.round((CAP_LINES - .25f) * lh);
				caps.add(new Cap(String.valueOf(Character.toUpperCase(c)), 0, line * lh, s));
				capLines = CAP_LINES;
				indent = s + 3 * size;
				x = indent;
				i++;
				continue;
			}
			// Ein Wort samt Leerzeichen dahinter
			int end = i;
			while (end < n && !Character.isWhitespace(page.charAt(end))) end++;
			int stop = end;
			while (stop < n && page.charAt(stop) == ' ') stop++;
			if (stop == i) {
				i++; // Tabulator oder Ähnliches
				continue;
			}
			int left = capLines > 0 ? indent : 0;
			if (end > i && x > left && x + width(font, page, i, end, size) > w) {
				x = -1;
				continue;
			}
			if (end - i > 1 && x == left && x + width(font, page, i, end, size) > w) {
				// Zu lang für eine ganze Zeile: mitten im Wort trennen
				do end--; while (end - i > 1 && x + width(font, page, i, end, size) > w);
				addWord(words, font, page, i, end, size, x, line * lh);
				i = end;
				x = -1;
				continue;
			}
			addWord(words, font, page, i, stop, size, x, line * lh);
			x += width(font, page, i, stop, size);
			i = stop;
		}
		int lines = line + 1;
		if (!caps.isEmpty()) lines = Math.max(lines, caps.getLast().y / lh + CAP_LINES);
		return new Layout(words, caps, size, lines * lh);
	}

	/** Stellen der verzierten Buchstaben: die vom Schreiber gewählten, sonst einer am Anfang des Briefs. */
	private static List<Integer> capsOf(RichText page, boolean first) {
		List<Integer> out = new ArrayList<>();
		if (!Config.get().initials) return out;
		for (int i = 0; i < page.length(); i++) if (page.decorated(i)) out.add(i);
		if (out.isEmpty() && first && capIndex(page) >= 0) out.add(capIndex(page));
		return out;
	}

	/** Die Markierung selbst (fett und unterstrichen) soll auf Pergament nie zu sehen sein. */
	private static RichText unmarked(RichText page) {
		RichText out = page.copy();
		for (int i = 0; i < page.length(); i++) if (page.decorated(i)) out.setStyle(i, page.styleAt(i) & ~RichText.DECORATED);
		return out;
	}

	/** Der verzierte Buchstabe steht am ersten längeren Absatz, also nicht an der Anrede. Gibt es keinen, ganz vorn. */
	static int capIndex(RichText page) {
		int first = -1, start = 0;
		String s = page.plain();
		while (start < s.length()) {
			int end = s.indexOf('\n', start);
			if (end < 0) end = s.length();
			int a = start;
			while (a < end && s.charAt(a) == ' ') a++;
			if (a < end && Character.isLetter(s.charAt(a)) && (page.styleAt(a) & RichText.OBFUSCATED) == 0) {
				if (end - a >= 60) return a;
				if (first < 0) first = a;
			}
			start = end + 1;
		}
		return first;
	}

	private static void addWord(List<Word> words, Font font, RichText page, int from, int to, int size, int x, int y) {
		// Kleine Unregelmäßigkeit, immer gleich für dasselbe Wort an derselben Stelle
		int h = Hand.hash(page.plain(from, to) + words.size());
		float r = (h & 1023) / 1023f - .5f;
		int top = y + Math.round(r * Hand.WOBBLE * size) + size;
		int i = from;
		while (i < to) {
			boolean bold = (page.styleAt(i) & RichText.BOLD) != 0;
			int end = i + 1;
			while (end < to && (page.styleAt(end) & RichText.BOLD) != 0 == bold) end++;
			words.add(new Word(text(page, i, end, size), x + width(font, page, from, i, size), top, bold));
			i = end;
		}
	}

	private static int width(Font font, RichText page, int from, int to, int size) {
		return Math.round(font.getSplitter().stringWidth(text(page, from, to, size)) * size);
	}

	private static MutableComponent text(RichText page, int from, int to, int size) {
		RichText part = page.sub(from, to);
		for (int i = 0; i < part.length(); i++) part.setStyle(i, part.styleAt(i) & ~RichText.BOLD); // Fett zeichnet draw()
		return part.toComponent(true).withStyle(Hand.style(size));
	}
}
