package de.schreibstube.hand;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import de.schreibstube.SchreibstubeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.util.Locale;
import java.util.Random;

/** Wachssiegel mit Wappen oder Anfangsbuchstaben: Risse, Bruchstücke und Krümel zum Zeichnen. */
public final class Seal {
	private static final int N = Wax.SIZE, GRAINS = 30;
	private static final Identifier WHOLE = id("ganz"), SHADOW = id("schatten"), CRUMBS = id("kruemel");

	private final Wax wax;
	private final boolean banner;
	private final Smooth whole;
	private final float[][] grains = new float[GRAINS][7];
	private float originX = N / 2f, originY = N / 2f, cracked;

	/** @param texture Textur des Wappens oder null für den Anfangsbuchstaben */
	public Seal(String sender, Identifier texture) throws IOException {
		float[] relief = null;
		if (texture != null) {
			try (NativeImage img = read(texture)) {
				int side = Math.min(img.getWidth(), img.getHeight());
				int[] px = new int[side * side];
				for (int i = 0; i < px.length; i++) px[i] = img.getPixel(i % side, i / side);
				relief = Wax.emblem(px, side, side);
			} catch (IOException e) {
				SchreibstubeClient.LOGGER.debug("Wappen {} nicht lesbar: {}", texture, e.toString());
			}
		}
		banner = relief != null;
		if (relief == null) relief = letter(sender);
		// gleicher Absender, gleiche Klecksform
		wax = new Wax(relief, sender.toLowerCase(Locale.ROOT).hashCode());
		whole = register(WHOLE, N, N, wax.whole);
		register(SHADOW, N, N, Wax.shadow(wax.whole));
		for (int k = 0; k < Wax.PIECES; k++) {
			register(id("stueck" + k), N, N, wax.pieces[k]);
			register(id("schatten" + k), N, N, Wax.shadow(wax.pieces[k]));
		}
		register(CRUMBS, Wax.CRUMB * Wax.CRUMBS, Wax.CRUMB, wax.crumbs);
	}

	public boolean hasBanner() {
		return banner;
	}

	/** Stelle, von der die Risse ausgehen, als Anteil der Größe von der Mitte aus. */
	public void strike(float fx, float fy) {
		float far = Math.max(1, (float) Math.hypot(fx, fy) / .34f);
		originX = (.5f + fx / far) * N;
		originY = (.5f + fy / far) * N;
		Random rnd = new Random();
		for (float[] c : grains) {
			// Start auf einer Bruchkante, Flug vom Schlagpunkt weg
			int x = N / 2, y = N / 2;
			for (int tries = 0; tries < 400; tries++) {
				x = rnd.nextInt(20, N - 20);
				y = rnd.nextInt(20, N - 20);
				int p = wax.piece[y * N + x];
				if (p >= 0 && (wax.piece[y * N + x + 6] != p || wax.piece[(y + 6) * N + x] != p)) break;
			}
			float dx = (x - originX) / N, dy = (y - originY) / N, speed = rnd.nextFloat(.5f, 1.5f);
			c[0] = x / (float) N - .5f;
			c[1] = y / (float) N - .5f;
			c[2] = dx * 1.5f * speed + rnd.nextFloat(-.3f, .3f);
			c[3] = dy * .8f * speed - rnd.nextFloat(.25f, 1.05f);
			c[4] = rnd.nextFloat(-9, 9);
			c[5] = rnd.nextFloat(.018f, .055f);
			c[6] = rnd.nextInt(Wax.CRUMBS);
		}
	}

	/** Lässt die Risse bis {@code t} (0–1) laufen. */
	public void crack(float t) {
		if (t <= cracked) return;
		float from = cracked * N, to = t * N;
		cracked = t;
		NativeImage img = whole.getPixels();
		if (img == null) return;
		for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
			float d = (float) Math.hypot(x - originX, y - originY);
			if (d >= from && d < to && wax.piece[y * N + x] >= 0) img.setPixel(x, y, wax.cracked[y * N + x]);
		}
		whole.upload();
	}

	/** Das Siegel am Stück, {@code press} = wie tief es eingedrückt ist (0–1). */
	public void draw(GuiGraphics g, float cx, float cy, float size, float press) {
		float s = size * (1 - .035f * press);
		sprite(g, SHADOW, cx + size * .012f * (1 - press), cy + size * .02f * (1 - press * .7f), s, 0, .6f);
		sprite(g, WHOLE, cx, cy, s, 0, 1);
	}

	/**
	 * Bruchstücke nach dem Springen. 0–1 gehören zur Klappe, 2–3 zum Umschlag, 4–6 fallen heraus.
	 * @param ms Zeit seit dem Springen
	 */
	public void drawPieces(GuiGraphics g, int first, int last, float cx, float cy, float size, float ms, float alpha) {
		for (int k = first; k <= last; k++) {
			float out = 1 - (float) Math.pow(1 - Math.clamp(ms / 170f, 0f, 1f), 4);
			float ox = wax.centre[k][0] / N - .5f, oy = wax.centre[k][1] / N - .5f;
			float x = ox * .11f * out, y = oy * .13f * out, turn = (k % 2 == 0 ? -1 : 1) * .035f * out, lift = .014f, a = alpha;
			if (k >= 4) {
				float s = ms / 1000f, dir = k == 4 ? .25f : Math.signum(ox);
				x = dir * .75f * s + ox * .1f * out;
				y = -1.15f * s + 4.6f * s * s;
				turn = dir * 5.5f * s;
				lift += Math.min(.05f, s * .3f);
				a *= Math.clamp((620 - ms) / 200f, 0f, 1f);
			}
			if (a <= 0) continue;
			var pose = g.pose();
			pose.pushMatrix();
			// um den eigenen Schwerpunkt drehen
			pose.translate(cx + (ox + x) * size, cy + (oy + y) * size);
			// Schatten fällt immer nach unten rechts, egal wie das Stück gedreht ist
			pose.pushMatrix();
			pose.translate(lift * size, lift * 1.5f * size);
			pose.rotate(turn);
			sprite(g, id("schatten" + k), -ox * size, -oy * size, size, 0, .5f * a);
			pose.popMatrix();
			pose.rotate(turn);
			sprite(g, id("stueck" + k), -ox * size, -oy * size, size, 0, a);
			pose.popMatrix();
		}
	}

	/** Wachskrümel, die beim Springen wegfliegen und herunterfallen. */
	public void drawCrumbs(GuiGraphics g, float cx, float cy, float size, float ms, float alpha) {
		float s = ms / 1000f;
		for (float[] c : grains) {
			float a = alpha * Math.clamp((800 - ms) / 250f, 0f, 1f);
			if (a <= 0) return;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(cx + (c[0] + c[2] * s) * size, cy + (c[1] + c[3] * s + 2.6f * s * s) * size);
			pose.rotate(c[4] * s);
			float k = c[5] * size / Wax.CRUMB * 1.5f;
			pose.scale(k, k);
			g.blit(RenderPipelines.GUI_TEXTURED, CRUMBS, -Wax.CRUMB / 2, -Wax.CRUMB / 2, c[6] * Wax.CRUMB, 0, Wax.CRUMB, Wax.CRUMB, Wax.CRUMB, Wax.CRUMB,
					Wax.CRUMB * Wax.CRUMBS, Wax.CRUMB, Math.round(a * 255) << 24 | 0xFFFFFF);
			pose.popMatrix();
		}
	}

	/** Gibt den Grafikspeicher frei. Danach nicht mehr zeichnen. */
	public void close() {
		var textures = Minecraft.getInstance().getTextureManager();
		textures.release(WHOLE);
		textures.release(SHADOW);
		textures.release(CRUMBS);
		for (int k = 0; k < Wax.PIECES; k++) {
			textures.release(id("stueck" + k));
			textures.release(id("schatten" + k));
		}
	}

	private static void sprite(GuiGraphics g, Identifier tex, float cx, float cy, float size, float turn, float alpha) {
		int a = Math.round(255 * Math.clamp(alpha, 0f, 1f));
		if (a == 0) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate(turn);
		pose.scale(size / N, size / N);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, -N / 2, -N / 2, 0, 0, N, N, N, N, N, N, a << 24 | 0xFFFFFF);
		pose.popMatrix();
	}

	private static float[] letter(String sender) throws IOException {
		int c = sender.toUpperCase(Locale.ROOT).chars().filter(k -> k >= 'A' && k <= 'Z').findFirst().orElse('X') - 'A';
		float[] out = new float[64 * 64];
		try (NativeImage img = read(Sheet.gui("praegung"))) {
			for (int i = 0; i < out.length; i++) out[i] = (img.getPixel(c * 64 + i % 64, i / 64) >>> 24) / 255f;
		}
		return Wax.letter(out, 64);
	}

	private static NativeImage read(Identifier id) throws IOException {
		try (var in = Minecraft.getInstance().getResourceManager().open(id)) {
			return NativeImage.read(in);
		}
	}

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath(SchreibstubeClient.MOD_ID, "siegel/" + name);
	}

	private static Smooth register(Identifier id, int w, int h, int[] argb) {
		NativeImage img = new NativeImage(w, h, true);
		for (int i = 0; i < argb.length; i++) if (argb[i] >>> 24 != 0) img.setPixel(i % w, i / w, argb[i]);
		Smooth texture = new Smooth(id, img);
		Minecraft.getInstance().getTextureManager().register(id, texture);
		return texture;
	}

	/** Weich skalierte Textur. */
	private static class Smooth extends DynamicTexture {
		Smooth(Identifier id, NativeImage img) {
			super(id::toString, img);
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}
	}
}
