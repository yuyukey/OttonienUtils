package de.aktivitaeten.gui;

import de.aktivitaeten.data.Banners;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Gemeinsames Aussehen aller Oberflächen (wie in der Lehenskarte): ein dunkler Grund, Pergament als Schrift, Gold als
 * einzige Akzentfarbe. Flächen setzen sich durch Tonstufen voneinander ab, nicht durch Schatten.
 */
final class Theme {
	/** Grund, eine Stufe heller für Erhöhtes, Kante als feine Tonstufe. */
	static final int GROUND = 0x1C1814;
	static final int RAISED = 0x2A241D;
	static final int EDGE = 0x3E352A;
	static final int TAIL = 0x120F0C;
	/** Akzent. */
	static final int GOLD = 0xCDA65E;
	static final int GOLD_DEEP = 0x7E6436;
	/** Schrift: Pergament, Untertitel in hellem Gold, Nebensächliches gedämpft. */
	static final int INK = 0xF3EBDB;
	static final int SUB = 0xDEC690;
	static final int MUTED = 0x9C927F;

	private Theme() {
	}

	static int argb(int rgb, float alpha) {
		int a = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	static int argb(int rgb, int baseAlpha, float alpha) {
		return argb(rgb, baseAlpha / 255f * alpha);
	}

	/** Kräftiges Ease-out (wie cubic-bezier(0.23, 1, 0.32, 1)): sofort Bewegung, sanftes Ankommen. */
	static float easeOut(float t) {
		t = clamp01(t);
		return 1 - (float) Math.pow(1 - t, 4);
	}

	/** Für Bewegung auf dem Bildschirm (Reiter-Unterstrich). */
	static float easeInOut(float t) {
		t = clamp01(t);
		return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
	}

	/** Abschnitt einer gestaffelten Animation: Fortschritt von from bis to, ausgeglichen. */
	static float stage(float t, float from, float to) {
		return easeOut((t - from) / (to - from));
	}

	static float clamp01(float t) {
		return Math.max(0, Math.min(1, t));
	}

	static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	static int width(Font font, String s, int scale) {
		return font.width(s) * scale;
	}

	/** Weicher, warmer Schatten statt Minecrafts hartem Grau. */
	static final int SHADOW = 0x0B0907;

	/**
	 * Text in ganzzahliger Vergrößerung, damit die Pixelschrift scharf bleibt. Der Schatten liegt immer nur einen
	 * GUI-Pixel versetzt und halb durchsichtig, auch bei großer Schrift; Minecrafts eigener Schatten würde mit
	 * der Schrift wachsen und wirkt dann klobig.
	 */
	static void text(GuiGraphics g, Font font, String s, int x, int y, int rgb, float alpha, boolean shadow, int scale) {
		if (alpha <= 0.02f) return;
		if (shadow) raw(g, font, s, x + 1, y + 1, argb(SHADOW, alpha * 0.55f), scale);
		raw(g, font, s, x, y, argb(rgb, alpha), scale);
	}

	private static void raw(GuiGraphics g, Font font, String s, int x, int y, int color, int scale) {
		if (scale == 1) {
			g.drawString(font, s, x, y, color, false);
			return;
		}
		Matrix3x2fStack pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		g.drawString(font, s, 0, 0, color, false);
		pose.popMatrix();
	}

	static void centered(GuiGraphics g, Font font, String s, int cx, int y, int rgb, float alpha, boolean shadow, int scale) {
		text(g, font, s, cx - width(font, s, scale) / 2, y, rgb, alpha, shadow, scale);
	}

	/** Wappen des Lehens; ein leerer Name ergibt das leere Wappen. Größe am besten 16 oder 32 (scharf). */
	static void banner(GuiGraphics g, String banner, int x, int y, int size, float alpha) {
		if (alpha <= 0.02f) return;
		Identifier tex = Banners.texture(banner);
		if (tex != null) g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, size, size, 16, 16, 16, 16, argb(0xFFFFFF, alpha));
	}

	/** Goldene Eckwinkel einer Tafel. */
	static void brackets(GuiGraphics g, int x, int y, int w, int h, int len, int color) {
		int x1 = x + w - 1, y1 = y + h - 1;
		g.fill(x, y, x + len, y + 1, color);
		g.fill(x, y, x + 1, y + len, color);
		g.fill(x1 - len + 1, y, x1 + 1, y + 1, color);
		g.fill(x1, y, x1 + 1, y + len, color);
		g.fill(x, y1, x + len, y1 + 1, color);
		g.fill(x, y1 - len + 1, x + 1, y1 + 1, color);
		g.fill(x1 - len + 1, y1, x1 + 1, y1 + 1, color);
		g.fill(x1, y1 - len + 1, x1 + 1, y1 + 1, color);
	}

	/** Tafel: Grund mit feiner Kante als Tonstufe. */
	static void panel(GuiGraphics g, int x, int y, int w, int h, float alpha) {
		g.fill(x, y, x + w, y + h, argb(EDGE, 0xF0, alpha));
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, argb(GROUND, 0xEC, alpha));
		// eine Tonstufe heller an der Oberkante: Licht von oben, ohne Schatten
		g.fill(x + 1, y + 1, x + w - 1, y + 2, argb(RAISED, 0xEC, alpha));
	}

	/**
	 * Weicher Schleier hinter frei stehender Schrift: läuft zu allen Seiten aus, ohne sichtbare Kante. Neutral
	 * dunkel statt braun, damit er auf hellem Himmel und Sand nicht schmutzig wirkt.
	 */
	static void veil(GuiGraphics g, int x, int y, int w, int h, int baseAlpha, float alpha) {
		float rampX = Math.max(1, w * 0.32f);
		int fadeY = Math.max(2, Math.round(h * 0.35f));
		for (int xx = 0; xx < w; xx += 2) {
			float k = clamp01(Math.min(xx + 1, w - xx - 1) / rampX);
			float a = alpha * k * k * (3 - 2 * k);
			if (a <= 0.01f) continue;
			int x0 = x + xx, x1 = Math.min(x + w, x0 + 2);
			int solid = argb(SHADOW, baseAlpha, a), clear = argb(SHADOW, 0);
			g.fillGradient(x0, y, x1, y + fadeY, clear, solid);
			g.fill(x0, y + fadeY, x1, y + h - fadeY, solid);
			g.fillGradient(x0, y + h - fadeY, x1, y + h, solid, clear);
		}
	}

	/** Goldene Haarlinie; fadeStart/fadeEnd lassen sie am jeweiligen Ende auslaufen. */
	static void rule(GuiGraphics g, int x0, int x1, int y, float alpha, boolean fadeStart, boolean fadeEnd) {
		int len = x1 - x0;
		if (len <= 1) return;
		float ramp = Math.max(1, len * 0.4f);
		for (int xx = 0; xx < len; xx += 1) {
			float k = 1;
			if (fadeStart) k = Math.min(k, clamp01((xx + 1) / ramp));
			if (fadeEnd) k = Math.min(k, clamp01((len - xx) / ramp));
			g.fill(x0 + xx, y, x0 + xx + 1, y + 1, argb(GOLD, alpha * k * k * (3 - 2 * k)));
		}
	}

	/** Goldene Haarlinie, die zu beiden Enden ausläuft; in der Mitte eine Lücke für ein Zierstück. */
	static void fadeRule(GuiGraphics g, int x0, int x1, int y, int gapCenter, int gapHalf, float alpha) {
		int len = x1 - x0;
		if (len <= 2) return;
		float ramp = Math.max(1, len * 0.28f);
		for (int xx = 0; xx < len; xx++) {
			int px = x0 + xx;
			if (gapHalf > 0 && Math.abs(px - gapCenter) <= gapHalf) continue;
			float k = clamp01(Math.min(xx + 1, len - xx) / ramp);
			float a = alpha * k * k * (3 - 2 * k);
			g.fill(px, y, px + 1, y + 1, argb(GOLD, a));
		}
	}

	/** Weiches Band, das zu den Seiten hin ausläuft (hinter frei stehender Schrift). */
	static void fadeBand(GuiGraphics g, int x, int y, int w, int h, int baseAlpha, float alpha) {
		// in schmalen Streifen, damit keine Stufen sichtbar sind; Mitte voll, die äußeren 30 % laufen weich aus
		float ramp = Math.max(1, w * 0.3f);
		for (int xx = 0; xx < w; xx += 2) {
			float d = Math.min(xx + 1, w - xx - 1) / ramp;
			float k = clamp01(d);
			float fade = k * k * (3 - 2 * k);
			g.fill(x + xx, y, Math.min(x + w, x + xx + 2), y + h, argb(GROUND, baseAlpha, alpha * fade));
		}
	}

	/** Goldene Doppellinie (hell oben, dunkler darunter). */
	static void goldRule(GuiGraphics g, int x0, int x1, int y, float alpha) {
		if (x1 <= x0) return;
		g.fill(x0, y, x1, y + 1, argb(GOLD, alpha));
		g.fill(x0, y + 1, x1, y + 2, argb(GOLD_DEEP, alpha));
	}

	/** Kleine Raute als Linienende. */
	static void diamond(GuiGraphics g, int cx, int cy, int color) {
		g.fill(cx - 1, cy - 1, cx + 2, cy + 2, color);
		g.fill(cx, cy - 2, cx + 1, cy + 3, color);
		g.fill(cx - 2, cy, cx + 3, cy + 1, color);
	}
}
