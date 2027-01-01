package de.schreibstube.hand;

import java.util.Arrays;
import java.util.Random;

/**
 * Rechnet ein Wachssiegel: Höhenfeld aus Klecks, Stempel und Wappen, darauf Licht, Glanz und Schatten.
 * Ohne Minecraft-Klassen, damit es sich auch außerhalb des Spiels ansehen lässt.
 */
public final class Wax {
	public static final int SIZE = 352;
	/** Bruchstücke: 0–1 hängen an der Klappe, 2–3 bleiben auf dem Umschlag, 4–6 sind Splitter. */
	public static final int PIECES = 7;
	public static final int CRUMB = 20, CRUMBS = 6;
	private static final float MID = SIZE / 2f, STAMP = 101;
	// Mitte, Gewicht der Bruchstücke (Anteil am Radius)
	private static final float[][] SEEDS = {{-.46f, -.5f, 0}, {.44f, -.52f, 0}, {-.46f, .5f, 0}, {.42f, .54f, 0}, {.04f, .03f, -.13f}, {.9f, .06f, -.1f}, {-.86f, -.04f, -.16f}};

	/** Ganzes Siegel, ARGB. */
	public final int[] whole = new int[SIZE * SIZE];
	/** Dasselbe mit allen Rissen. */
	public final int[] cracked = new int[SIZE * SIZE];
	/** Bruchstück je Bildpunkt, -1 = kein Wachs. */
	public final byte[] piece = new byte[SIZE * SIZE];
	public final int[][] pieces = new int[PIECES][];
	/** Schwerpunkte der Bruchstücke. */
	public final float[][] centre = new float[PIECES][2];
	public final int[] crumbs = new int[CRUMB * CRUMB * CRUMBS];

	public Wax(float[] relief, long seed) {
		Random rnd = new Random(seed);
		int n = SIZE;
		float[] soft = noise(rnd, 46), fine = noise(rnd, 13), grain = noise(rnd, 3);
		float p2 = angle(rnd), p3 = angle(rnd), p5 = angle(rnd), p8 = angle(rnd), drip = angle(rnd);
		float ox = rnd.nextFloat(-4, 4), oy = rnd.nextFloat(-4, 4);
		float tiltX = rnd.nextFloat(-.018f, .018f), tiltY = rnd.nextFloat(-.018f, .018f);
		float[] h = new float[n * n], alpha = new float[n * n];
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			int i = y * n + x;
			float dx = x + .5f - MID, dy = y + .5f - MID;
			float a = (float) Math.atan2(dy, dx), r = (float) Math.hypot(dx, dy);
			float off = (float) Math.cos(a - drip);
			float rim = 137 + 4.5f * sin(2 * a + p2) + 5f * sin(3 * a + p3) + 1.8f * sin(5 * a + p5) + 1.3f * sin(8 * a + p8)
					+ 11 * (float) Math.exp(-(1 - off) * 16) + soft[i] * 7;
			float d = rim - r;
			alpha[i] = Math.clamp(d + .5f, 0, 1);
			if (d < -1) continue;
			// dicker, runder Rand
			float e = 1 - Math.min(1, Math.max(0, d) / 21f);
			float wax = 19 * (float) Math.sqrt(Math.max(0, 1 - e * e)) + soft[i] * 7 + fine[i] * 1.5f;
			// der Stempel drückt die Mitte flach und quetscht Wachs nach außen
			float sx = dx - ox, sy = dy - oy, s = (float) Math.hypot(sx, sy);
			wax += 5.5f * bell((s - STAMP - 10) / 8);
			float floor = 7 + sx * tiltX + sy * tiltY + soft[i] * 1.2f;
			floor += 2.6f * bell((s - STAMP + 7) / 2.1f);
			// Perlenkranz
			float step = (float) (2 * Math.PI / 52), sa = (float) Math.atan2(sy, sx);
			float along = (sa - Math.round(sa / step) * step) * (STAMP - 16), q = (along * along + (s - STAMP + 16) * (s - STAMP + 16)) / 14f;
			if (q < 1) floor += 3.1f * (float) Math.sqrt(1 - q);
			floor += relief[i];
			float in = smooth((STAMP + 2.5f - s) / 6);
			h[i] = wax * (1 - in) + floor * in;
		}
		h = blur(h, 1);
		float[] wide = blur(blur(h, 7), 7), near = blur(h, 4);
		float[] light = new float[n * n], shine = new float[n * n];
		for (int y = 1; y < n - 1; y++) for (int x = 1; x < n - 1; x++) {
			int i = y * n + x;
			if (alpha[i] == 0) continue;
			float gx = (h[i + 1] - h[i - 1]) * .5f + grain[i] * .05f, gy = (h[i + n] - h[i - n]) * .5f + grain[i] * .05f;
			float len = (float) Math.sqrt(gx * gx + gy * gy + 1), nx = -gx / len, ny = -gy / len, nz = 1 / len;
			float key = Math.max(0, nx * -.50f + ny * -.60f + nz * .62f);
			float fill = Math.max(0, nx * .6f + ny * .5f + nz * .5f);
			// Schlagschatten vom Rand in die Vertiefung
			float shade = 0;
			for (int k = 2; k <= 20; k += 2) {
				int j = Math.max(0, y - Math.round(k * .77f)) * n + Math.max(0, x - Math.round(k * .64f));
				shade = Math.max(shade, h[j] - h[i] - k * .8f);
			}
			float sun = 1 - .55f * smooth(shade / 5);
			float hollow = Math.clamp(1 - (wide[i] - h[i]) * .045f, .55f, 1.12f) * Math.clamp(1 - (near[i] - h[i]) * .11f, .5f, 1.15f);
			light[i] = (.24f + .98f * key * sun + .14f * fill) * hollow;
			float spec = Math.max(0, nx * -.29f + ny * -.35f + nz * .89f), back = Math.max(0, nx * .42f + ny * .46f + nz * .78f);
			shine[i] = (.72f * (float) Math.pow(spec, 60) * smooth((.9995f - nz) / .05f) + .13f * (float) Math.pow(spec, 12)) * sun + .10f * (float) Math.pow(back, 40) * smooth((1 - nz) / .1f);
		}
		for (int i = 0; i < n * n; i++) whole[i] = colour(light[i], shine[i], alpha[i]);
		shatter(rnd, light, shine, alpha, fine, grain);
		crumbs(rnd);
	}

	private void shatter(Random rnd, float[] light, float[] shine, float[] alpha, float[] fine, float[] grain) {
		int n = SIZE;
		float[] warpX = noise(rnd, 30), warpY = noise(rnd, 30), jag = noise(rnd, 9);
		float[] gap = new float[n * n];
		float[][] at = new float[PIECES][3];
		for (int k = 0; k < PIECES; k++) {
			at[k][0] = MID + (SEEDS[k][0] + rnd.nextFloat(-.07f, .07f)) * 140;
			at[k][1] = MID + (SEEDS[k][1] + rnd.nextFloat(-.07f, .07f)) * 140;
			at[k][2] = SEEDS[k][2] * 140 * 2;
		}
		Arrays.fill(piece, (byte) -1);
		float[] weight = new float[PIECES];
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			int i = y * n + x;
			if (alpha[i] == 0) continue;
			float px = x + warpX[i] * 34 + jag[i] * 9, py = y + warpY[i] * 34 - jag[i] * 9 + fine[i] * 5;
			float best = 1e9f, next = 1e9f;
			int id = 0;
			for (int k = 0; k < PIECES; k++) {
				float d = (float) Math.hypot(px - at[k][0], py - at[k][1]) - at[k][2] * .5f;
				if (d < best) {
					next = best;
					best = d;
					id = k;
				} else if (d < next) next = d;
			}
			piece[i] = (byte) id;
			gap[i] = next - best;
			centre[id][0] += x;
			centre[id][1] += y;
			weight[id]++;
		}
		for (int k = 0; k < PIECES; k++) {
			centre[k][0] = weight[k] == 0 ? MID : centre[k][0] / weight[k];
			centre[k][1] = weight[k] == 0 ? MID : centre[k][1] / weight[k];
			pieces[k] = new int[n * n];
		}
		for (int y = 1; y < n - 1; y++) for (int x = 1; x < n - 1; x++) {
			int i = y * n + x, id = piece[i];
			if (id < 0) continue;
			float line = Math.clamp(1.35f - gap[i] / (2.6f + fine[i] * 2), 0, 1);
			// Licht fängt sich an der unteren rechten Risskante
			boolean lip = gap[i] < 7 && piece[Math.max(0, i - 3 * n - 3)] != id;
			cracked[i] = colour(light[i] * (1 - .88f * line) + (lip ? .22f * (1 - line) : 0), shine[i] * (1 - line) + (lip ? .1f * (1 - line) : 0), alpha[i]);
			// Bruchfläche: matt, heller und körnig
			float raw = Math.clamp(1.6f - gap[i] / 7f, 0, 1);
			boolean lit = piece[Math.max(0, i - 4 * n - 3)] != id;
			float rough = (lit ? 1.15f : .5f) + grain[i] * .5f + fine[i] * .35f;
			pieces[id][i] = mix(whole[i], colour(rough, lit ? .12f : .03f, alpha[i]), raw);
		}
	}

	private void crumbs(Random rnd) {
		for (int c = 0; c < CRUMBS; c++) {
			// kantiger Splitter: Schnitt aus fünf Halbebenen, oben eine schräge Fläche
			float turn = angle(rnd), tilt = angle(rnd), m = CRUMB / 2f;
			float[] dist = new float[5], dir = new float[5];
			for (int k = 0; k < 5; k++) {
				dir[k] = turn + (k + rnd.nextFloat(-.3f, .3f)) * 1.2566f;
				dist[k] = rnd.nextFloat(3.2f, 7.5f);
			}
			for (int y = 0; y < CRUMB; y++) for (int x = 0; x < CRUMB; x++) {
				float dx = x + .5f - m, dy = y + .5f - m, d = 99, side = 0;
				for (int k = 0; k < 5; k++) {
					float v = dist[k] - dx * (float) Math.cos(dir[k]) - dy * sin(dir[k]);
					if (v < d) {
						d = v;
						side = dir[k];
					}
				}
				// Rand zeigt zur Seite, Mitte nach oben
				float light = d < 2.2f ? .72f - .5f * (float) Math.cos(side - .87f) : .85f + .2f * sin(tilt);
				crumbs[y * CRUMB * CRUMBS + c * CRUMB + x] = colour(light, d >= 2.2f ? .05f : 0, Math.clamp(d + .5f, 0, 1));
			}
		}
	}

	/** Wachsfarbe: Schatten ins tiefe Weinrot, Licht ins warme Rot, Glanz fast weiß. */
	private static int colour(float light, float shine, float alpha) {
		float l = Math.max(0, light), s = Math.clamp(shine, 0, .8f);
		float r = 30 + 136 * l, g = 2 + 17 * l * l, b = 7 + 16 * l;
		if (l > 1) {
			r += (l - 1) * 60;
			g += (l - 1) * 52;
			b += (l - 1) * 36;
		}
		return byteOf(alpha * 255) << 24 | byteOf(r + (255 - r) * s) << 16 | byteOf(g + (228 - g) * s) << 8 | byteOf(b + (214 - b) * s);
	}

	private static int mix(int a, int b, float t) {
		int out = a & 0xFF000000;
		for (int k = 0; k < 24; k += 8) out |= byteOf((a >> k & 255) * (1 - t) + (b >> k & 255) * t) << k;
		return out;
	}

	/** Weicher Schatten zu einem Bild. */
	public static int[] shadow(int[] image) {
		float[] a = new float[image.length];
		for (int i = 0; i < a.length; i++) a[i] = image[i] >>> 24;
		a = blur(blur(a, 4), 4);
		int[] out = new int[a.length];
		for (int i = 0; i < a.length; i++) out[i] = byteOf(a[i]) << 24 | 0x1E0F05;
		return out;
	}

	/** Pixel-Wappen als geschnitztes Relief: Farben werden Ebenen, Treppen werden zu glatten Schrägen. */
	public static float[] emblem(int[] argb, int w, int h) {
		int x0 = w, y0 = h, x1 = -1, y1 = -1;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (argb[y * w + x] >>> 24 >= 128) {
			x0 = Math.min(x0, x);
			y0 = Math.min(y0, y);
			x1 = Math.max(x1, x);
			y1 = Math.max(y1, y);
		}
		if (x1 < 0) return null;
		int cw = x1 - x0 + 3, ch = y1 - y0 + 3; // ein Bildpunkt Rand
		int[] level = levels(argb, w, x0, y0, cw, ch);
		while (Math.max(cw, ch) < 130) {
			level = scale2x(level, cw, ch);
			cw *= 2;
			ch *= 2;
		}
		float[] out = new float[SIZE * SIZE];
		float cell = 158f / Math.max(cw, ch);
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
			int sx = (int) Math.floor((x - MID) / cell + cw / 2f), sy = (int) Math.floor((y - MID) / cell + ch / 2f);
			if (sx < 0 || sy < 0 || sx >= cw || sy >= ch) continue;
			int v = level[sy * cw + sx];
			if (v > 0) out[y * SIZE + x] = 2f + v * 3.1f;
		}
		return blur(out, 2);
	}

	/** Buchstabe (Deckkraft 0–1, Kantenlänge n) als Relief. */
	public static float[] letter(float[] a, int n) {
		float[] out = new float[SIZE * SIZE];
		float cell = 148f / n;
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
			float fx = (x - MID) / cell + n / 2f - .5f, fy = (y - MID) / cell + n / 2f - .5f;
			int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
			if (ix < 0 || iy < 0 || ix >= n - 1 || iy >= n - 1) continue;
			float tx = fx - ix, ty = fy - iy;
			float v = (a[iy * n + ix] * (1 - tx) + a[iy * n + ix + 1] * tx) * (1 - ty) + (a[iy * n + n + ix] * (1 - tx) + a[iy * n + n + ix + 1] * tx) * ty;
			out[y * SIZE + x] = 9f * smooth((v - .3f) / .4f);
		}
		return blur(out, 2);
	}

	/** Farben in höchstens drei Gruppen teilen, nach Helligkeit geordnet: 1 = tief, 3 = hoch, 0 = frei. */
	private static int[] levels(int[] argb, int w, int x0, int y0, int cw, int ch) {
		int[] px = new int[cw * ch];
		int dark = 0, bright = 0;
		float lo = 1e9f, hi = -1;
		for (int y = 1; y < ch - 1; y++) for (int x = 1; x < cw - 1; x++) {
			int p = argb[(y0 + y - 1) * w + x0 + x - 1];
			if (p >>> 24 < 128) continue;
			px[y * cw + x] = p | 0xFF000000;
			float l = luminance(p);
			if (l < lo) {
				lo = l;
				dark = p;
			}
			if (l > hi) {
				hi = l;
				bright = p;
			}
		}
		// dritte Mitte: die Farbe, die von beiden am weitesten weg ist
		int third = dark;
		float far = -1;
		for (int p : px) if (p != 0 && Math.min(distance(p, dark), distance(p, bright)) > far) {
			far = Math.min(distance(p, dark), distance(p, bright));
			third = p;
		}
		float[][] mid = {rgb(dark), rgb(third), rgb(bright)};
		int[] group = new int[px.length];
		for (int round = 0; round < 8; round++) {
			float[][] sum = new float[3][4];
			for (int i = 0; i < px.length; i++) {
				if (px[i] == 0) continue;
				float[] c = rgb(px[i]);
				int best = 0;
				for (int k = 1; k < 3; k++) if (distance(c, mid[k]) < distance(c, mid[best])) best = k;
				group[i] = best;
				for (int k = 0; k < 3; k++) sum[best][k] += c[k];
				sum[best][3]++;
			}
			for (int k = 0; k < 3; k++) if (sum[k][3] > 0) for (int j = 0; j < 3; j++) mid[k][j] = sum[k][j] / sum[k][3];
		}
		int[] out = new int[px.length];
		for (int i = 0; i < px.length; i++) {
			if (px[i] == 0) continue;
			int rank = 1;
			for (int k = 0; k < 3; k++) if (bright(mid[k]) < bright(mid[group[i]])) rank++;
			out[i] = rank;
		}
		return out;
	}

	private static int[] scale2x(int[] in, int w, int h) {
		int[] out = new int[w * h * 4];
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int p = in[y * w + x], up = y > 0 ? in[(y - 1) * w + x] : p, down = y < h - 1 ? in[(y + 1) * w + x] : p;
			int left = x > 0 ? in[y * w + x - 1] : p, right = x < w - 1 ? in[y * w + x + 1] : p;
			int o = y * 2 * w * 2 + x * 2;
			boolean mixed = up != down && left != right;
			out[o] = mixed && left == up ? left : p;
			out[o + 1] = mixed && up == right ? right : p;
			out[o + w * 2] = mixed && left == down ? left : p;
			out[o + w * 2 + 1] = mixed && down == right ? right : p;
		}
		return out;
	}

	private static float[] noise(Random rnd, int cell) {
		int g = SIZE / cell + 3;
		float[] grid = new float[g * g], out = new float[SIZE * SIZE];
		for (int i = 0; i < grid.length; i++) grid[i] = rnd.nextFloat() - .5f;
		for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
			int gx = x / cell, gy = y / cell;
			float tx = smooth((x % cell) / (float) cell), ty = smooth((y % cell) / (float) cell);
			float a = grid[gy * g + gx] * (1 - tx) + grid[gy * g + gx + 1] * tx, b = grid[gy * g + g + gx] * (1 - tx) + grid[gy * g + g + gx + 1] * tx;
			out[y * SIZE + x] = a * (1 - ty) + b * ty;
		}
		return out;
	}

	private static float[] blur(float[] in, int r) {
		return pass(pass(in, r, 1, SIZE), r, SIZE, 1);
	}

	private static float[] pass(float[] in, int r, int step, int line) {
		float[] out = new float[in.length];
		for (int l = 0; l < SIZE; l++) {
			float sum = 0;
			for (int k = -r; k <= r; k++) sum += in[l * line + Math.clamp(k, 0, SIZE - 1) * step];
			for (int k = 0; k < SIZE; k++) {
				out[l * line + k * step] = sum / (2 * r + 1);
				sum += in[l * line + Math.min(SIZE - 1, k + r + 1) * step] - in[l * line + Math.max(0, k - r) * step];
			}
		}
		return out;
	}

	private static float angle(Random r) {
		return r.nextFloat() * 6.2832f;
	}

	private static float sin(float a) {
		return (float) Math.sin(a);
	}

	private static float bell(float v) {
		return (float) Math.exp(-v * v);
	}

	private static float smooth(float v) {
		float t = Math.clamp(v, 0f, 1f);
		return t * t * (3 - 2 * t);
	}

	private static int byteOf(float v) {
		return Math.clamp(Math.round(v), 0, 255);
	}

	private static float[] rgb(int p) {
		return new float[]{p >> 16 & 255, p >> 8 & 255, p & 255};
	}

	private static float bright(float[] c) {
		return c[0] * .3f + c[1] * .59f + c[2] * .11f;
	}

	private static float luminance(int p) {
		return bright(rgb(p));
	}

	private static float distance(int a, int b) {
		return distance(rgb(a), rgb(b));
	}

	private static float distance(float[] a, float[] b) {
		float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
		return x * x + y * y + z * z;
	}
}
