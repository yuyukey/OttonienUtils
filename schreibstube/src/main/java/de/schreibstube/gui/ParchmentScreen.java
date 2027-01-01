package de.schreibstube.gui;

import de.schreibstube.Archive;
import de.schreibstube.Config;
import de.schreibstube.SchreibstubeClient;
import de.schreibstube.hand.Hand;
import de.schreibstube.hand.Letters;
import de.schreibstube.hand.Seal;
import de.schreibstube.hand.Sheet;
import de.schreibstube.hand.Wax;
import de.schreibstube.send.HeldLetter;
import de.schreibstube.text.RichText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Ein Brief auf Pergament: erst gefaltet und versiegelt, dann in gotischer Schrift. */
public class ParchmentScreen extends Screen {
	/** Ablauf ab dem Klick: erster Riss, zweiter Riss, Springen, Klappe hebt sich, Brief offen. */
	private static final int SECOND_MS = 130, SNAP_MS = 240, FLAP_MS = 350, OPEN_MS = 730, UNFOLD_MS = 320;
	/** Uhr der Bewegung, im Test von Hand gestellt. */
	public static LongSupplier clock = Util::getMillis;
	private static final float ENVELOPE_RATIO = 480f / 312f;

	/** Der Brief in der Hand, null beim Nachlesen aus dem Archiv. */
	private final ItemStack letter;
	private final HeldLetter.Letter content;
	private final Screen parent;
	private final String sender, recipient, id;
	private final List<RichText> pages = new ArrayList<>();
	private final Sheet sheet = new Sheet();
	private Seal seal;
	private boolean sealed;
	private long brokenAt, unfoldAt;
	private boolean rustled;
	private int page;
	private int sheetX, sheetY, sheetH;
	private PageButton back, forward;
	private SizeSlider slider;

	public ParchmentScreen(ItemStack letter) {
		super(Component.literal("Brief von " + HeldLetter.sender(letter)));
		this.letter = letter;
		HeldLetter.Letter l = content = HeldLetter.read(letter);
		this.parent = null;
		this.sender = l.sender();
		this.recipient = l.recipient();
		this.id = l.id();
		pages.addAll(l.pages());
		// Eigene Briefe hat man selbst geschrieben, die sind nicht versiegelt
		sealed = Config.get().seals && !sender.equalsIgnoreCase(Minecraft.getInstance().getUser().getName()) && !Letters.isOpened(id);
		if (sealed) {
			try {
				seal = new Seal(sender, Letters.bannerOf(sender));
			} catch (IOException | RuntimeException e) {
				SchreibstubeClient.LOGGER.warn("Siegel nicht gezeichnet", e);
				sealed = false;
			}
		}
	}

	/** Brief aus dem Archiv nachlesen. */
	public ParchmentScreen(Screen parent, Archive.Entry e) {
		super(Component.literal("Brief von " + e.sender()));
		this.parent = parent;
		letter = null;
		content = null;
		sender = e.sender();
		recipient = e.recipient();
		id = e.id();
		pages.addAll(e.pages());
	}

	public boolean sealed() {
		return sealed;
	}

	public Seal seal() {
		return seal;
	}

	public Sheet sheet() {
		return sheet;
	}

	@Override
	protected void init() {
		place();
		if (sealed) return;

		int y = 6;
		if (letter == null) {
			button("← Zum Archiv", y, "Zurück zur Liste", this::onClose);
			button("✒ Im Editor öffnen", y += 24, "Text samt Farben in die Schreibstube übernehmen, zum Bearbeiten, Speichern oder Kopieren.",
					() -> minecraft.setScreen(new LetterScreen(null).opening(HeldLetter.join(pages).readable())));
			controls(y + 24);
			return;
		}
		boolean started = HeldLetter.isStarted(letter);
		if (!started) Archive.add(content);
		if (started) {
			button("✒ Weiterschreiben", y, "Den angefangenen Brief in der Schreibstube fortsetzen", () -> minecraft.setScreen(new LetterScreen(null)));
			button("✉ Verschicken …", y += 24, "Empfänger auswählen", () -> minecraft.setScreen(new RecipientScreen(null, null)));
		} else {
			button("✒ Im Editor öffnen", y, "Text samt Farben in die Schreibstube übernehmen, zum Bearbeiten, Speichern oder Kopieren.",
					() -> HeldLetter.importable(letter).ifPresent(t -> minecraft.setScreen(new LetterScreen(null).opening(t))));
		}
		button("Normale Schrift", y += 24, "Diesen Brief als gewöhnliches Buch zeigen", () -> {
			var access = BookViewScreen.BookAccess.fromItem(letter);
			if (access != null) minecraft.setScreen(new BookViewScreen(access));
		});
		if (!started) button("Briefarchiv", y += 24, "Alle gelesenen Briefe durchsuchen und nachlesen", () -> minecraft.setScreen(new ArchiveScreen(this)));
		controls(y + 24);
	}

	/** Größenregler und Blätterpfeile. */
	private void controls(int y) {
		slider = addRenderableWidget(new SizeSlider(6, y, 112, this::place));
		back = addRenderableWidget(new PageButton(0, 0, false, b -> turn(-1), true));
		forward = addRenderableWidget(new PageButton(0, 0, true, b -> turn(1), true));
		place();
		turn(0);
	}

	/** Blatt nach der eingestellten Größe in die Mitte legen. */
	private void place() {
		sheetH = sized(height - 16, 420);
		// Volle Seiten brauchen mehr Platz: so weit vergrößern, dass alle Seiten lesbar draufpassen
		while (sheetH < height - 16 && !fits(sheetH, 2)) sheetH = Math.min(height - 16, sheetH + 8);
		// Reicht ein Viertel mehr für die nächstgrößere Schrift, lohnt sich das
		for (int h = sheetH; h <= Math.min(height - 16, sheetH * 1.25f); h += 8) {
			if (!fits(h, 3)) continue;
			sheetH = h;
			break;
		}
		sheetY = (height - sheetH) / 2;
		int w = Math.round(sheetH * Sheet.RATIO);
		// Platz links für die Knöpfe lassen, wenn es eng ist
		sheetX = Math.max((width - w) / 2, Math.min(124, width - w - 4));
		if (back == null) return;
		back.setPosition(sheetX + Math.round(w * .1f), sheetY + Math.round(sheetH * .945f) - 11);
		forward.setPosition(sheetX + Math.round(w * .9f) - 23, back.getY());
	}

	private boolean fits(int h, int size) {
		for (int i = 0; i < pages.size(); i++) if (!Sheet.fits(pages.get(i), i == 0, h, size)) return false;
		return true;
	}

	/** Eingestellte Größe, aber nie so klein, dass man nichts mehr lesen kann (min in Bildpunkten). */
	private int sized(int full, int min) {
		return Math.max(Math.round(full * Config.get().letterSize / 100f), Math.min(full, min / minecraft.getWindow().getGuiScale()));
	}

	private void button(String label, int y, String tip, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(6, y, 112, 20)
				.tooltip(Tooltip.create(Component.literal(tip))).build());
	}

	private boolean turn(int d) {
		int old = page;
		page = Math.clamp(page + d, 0, pages.size() - 1);
		back.visible = page > 0;
		forward.visible = page < pages.size() - 1;
		return page != old;
	}

	private void breakSeal(double mx, double my) {
		if (brokenAt != 0) {
			open(); // zweiter Klick: nicht auf die Bewegung warten
			return;
		}
		float h = envelopeW() / ENVELOPE_RATIO;
		seal.strike((float) (mx - width / 2f) / (h * .6f), (float) (my - (height - h) / 2 + 2 - h * .58f) / (h * .6f));
		brokenAt = clock.getAsLong();
		Letters.setOpened(id);
	}

	private void open() {
		sealed = false;
		unfoldAt = clock.getAsLong();
		rustle(); // falls die Bewegung übersprungen wurde
		rebuildWidgets();
	}

	@Override
	public void tick() {
		if (sealed && brokenAt != 0 && clock.getAsLong() - brokenAt >= OPEN_MS) open();
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		if (sealed) {
			if (brokenAt != 0 && clock.getAsLong() - brokenAt >= FLAP_MS) rustle();
			drawSealed(g, 0);
			super.render(g, mouseX, mouseY, delta);
			return;
		}
		float t = Math.clamp((clock.getAsLong() - unfoldAt) / (float) UNFOLD_MS, 0f, 1f);
		if (seal != null) {
			if (t < 1) drawSealed(g, out(t * 1.3f));
			else dropSeal();
		}
		float open = 1 - (1 - t) * (1 - t) * (1 - t);
		var pose = g.pose();
		pose.pushMatrix();
		float mid = sheetY + sheetH / 2f;
		if (open < 1) {
			pose.translate(0, mid);
			pose.scale(1, .34f + .66f * open);
			pose.translate(0, -mid);
		}
		sheet.draw(g, pages.get(page), sender, page == 0, page, pages.size(), sheetX, sheetY, sheetH);
		pose.popMatrix();
		super.render(g, mouseX, mouseY, delta);
	}

	/** Versiegelter Umschlag. {@code away} = wie weit er nach dem Öffnen schon weggelegt ist (0–1). */
	private void drawSealed(GuiGraphics g, float away) {
		float ms = brokenAt == 0 ? -1 : clock.getAsLong() - brokenAt, snap = ms - SNAP_MS;
		boolean calm = minecraft.options.screenEffectScale().get() == 0;
		float flap = inOut((ms - FLAP_MS) / (OPEN_MS - FLAP_MS)), alpha = 1 - away;
		int w = envelopeW(), h = Math.round(w / ENVELOPE_RATIO);
		float x = (width - w) / 2f, y = (height - h) / 2f - 2 + h * (.2f * flap + .45f * away);
		if (!calm && ms >= 0) {
			// jeder Riss ruckt kurz am Brief, das Springen am stärksten
			x += jolt(ms, .6f) + jolt(ms - SECOND_MS, .9f) + jolt(snap, 2.2f);
			y += jolt(snap - 8, 1.3f);
		}
		float sx = x + w / 2f, sy = y + h * .58f, size = h * .6f;
		int paper = Math.round(alpha * 255) << 24 | 0xFFFFFF;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		g.blit(RenderPipelines.GUI_TEXTURED, Sheet.gui("umschlag"), 0, 0, 0, 0, w, h, 480, 312, 480, 312, paper);
		pose.popMatrix();
		if (!recipient.isEmpty() && alpha > .1f) written(g, "An " + recipient, x + w * .93f, y + h * .83f, fade(Hand.ink(sender), alpha), true, w / 190f);

		// Die Klappe dreht sich um die Oberkante; was vom Siegel an ihr klebt, geht mit
		float turn = (float) Math.cos(Math.PI * flap);
		int flapH = Math.round(h * 200 / 312f);
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(1, Math.abs(turn) < .01f ? .01f : Math.abs(turn));
		if (turn > 0) {
			int light = Math.round(255 * (.72f + .28f * turn));
			g.blit(RenderPipelines.GUI_TEXTURED, Sheet.gui("klappe"), 0, 0, 0, 0, w, flapH, 480, 200, 480, 200, paper & 0xFF000000 | light << 16 | light << 8 | light);
			if (snap >= 0) seal.drawPieces(g, 0, 1, sx - x, sy - y, size, snap, alpha);
		} else {
			g.blit(RenderPipelines.GUI_TEXTURED, Sheet.gui("klappe_innen"), 0, -flapH, 0, 0, w, flapH, 480, 200, 480, 200, paper);
		}
		pose.popMatrix();

		if (snap < 0) {
			float press = ms < 0 ? 0 : 1 - (float) Math.pow(1 - Math.clamp(ms / 70f, 0f, 1f), 3);
			// zwei Rucke: erst reißt es an der Klickstelle, dann quer durch
			if (ms >= 0) seal.crack(.34f * out(ms / 90) + .8f * out((ms - SECOND_MS) / 100));
			seal.draw(g, sx, sy, size, press);
		} else {
			seal.drawPieces(g, 2, 3, sx, sy, size, snap, alpha);
			if (!calm) {
				seal.drawPieces(g, 4, Wax.PIECES - 1, sx, sy, size, snap, alpha);
				seal.drawCrumbs(g, sx, sy, size, snap, alpha);
			}
		}
		float title = ms < 0 ? 1 : 1 - Math.clamp(ms / 200f, 0f, 1f);
		if (title > .05f) written(g, "Brief von " + sender, width / 2f, y - 22, fade(0xFFF4E4BE, title), false, 1.5f);
		if (ms < 0) g.drawCenteredString(font, "Klicken, um das Siegel zu brechen", width / 2, Math.round(y) + h + 9, 0xFFCFC2A8);
	}

	private int envelopeW() {
		return sized(Math.min(Math.round(width * .62f), Math.round((height - 76) * ENVELOPE_RATIO)), 480);
	}

	/** Kurzer, schnell abklingender Ruck. */
	private static float jolt(float ms, float strength) {
		return ms < 0 || ms > 300 ? 0 : strength * (float) (Math.sin(ms * .075) * Math.exp(-ms / 55));
	}

	private static float out(float t) {
		float r = 1 - Math.clamp(t, 0f, 1f);
		return 1 - r * r * r;
	}

	private static float inOut(float t) {
		float c = Math.clamp(t, 0f, 1f);
		return c < .5f ? 4 * c * c * c : 1 - (float) Math.pow(2 - 2 * c, 3) / 2;
	}

	private static int fade(int color, float alpha) {
		return Math.round((color >>> 24) * alpha) << 24 | color & 0xFFFFFF;
	}

	/** Einziges Geräusch beim Öffnen: ein Blatt raschelt. */
	private void rustle() {
		if (rustled) return;
		rustled = true;
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, .9f, .5f));
	}

	private void dropSeal() {
		if (seal != null) seal.close();
		seal = null;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void removed() {
		sealed = false;
		dropSeal();
		Config.get().save();
		super.removed();
	}

	/** Eine Zeile in der Handschrift des Absenders, mittig oder rechtsbündig. */
	private void written(GuiGraphics g, String text, float x, float y, int color, boolean right, float size) {
		int scale = minecraft.getWindow().getGuiScale();
		int s = Hand.fit(size * scale);
		Component c = Component.literal(text).withStyle(Hand.style(s));
		float w = font.getSplitter().stringWidth(c) * s / scale;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(Math.round((right ? x - w : x - w / 2) * scale) / (float) scale, Math.round(y * scale) / (float) scale);
		pose.scale(s / (float) scale, s / (float) scale);
		g.drawString(font, c, 0, 0, color, false);
		pose.popMatrix();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (sealed) {
			breakSeal(e.x(), e.y());
			return true;
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (sy != 0 && minecraft.hasControlDown()) {
			Config.get().letterSize = Math.clamp(Config.get().letterSize + (sy > 0 ? 5 : -5), Config.MIN_SIZE, 100);
			place();
			if (slider != null) slider.refresh();
			return true;
		}
		if (!sealed && sy != 0) {
			turnWithSound(sy > 0 ? -1 : 1);
			return true;
		}
		return super.mouseScrolled(mx, my, sx, sy);
	}

	private void turnWithSound(int d) {
		if (turn(d)) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (e.isEscape()) return super.keyPressed(e);
		if (sealed) {
			if (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_SPACE) breakSeal(width / 2f, height / 2f);
			return true;
		}
		if (minecraft.options.keyInventory.matches(e)) {
			onClose();
			return true;
		}
		int d = switch (e.key()) {
			case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> 1;
			case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> -1;
			default -> 0;
		};
		if (d == 0) return super.keyPressed(e);
		turnWithSound(d);
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
