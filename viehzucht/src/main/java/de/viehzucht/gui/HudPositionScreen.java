package de.viehzucht.gui;

import de.viehzucht.Config;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Tafel mit der Maus verschieben und mit dem Mausrad oder − / + größer und kleiner machen, im Stil der Lehenskarte.
 * Die Tafel hängt am Fadenkreuz; verschoben wird ihr Abstand dazu.
 */
public class HudPositionScreen extends Screen {
	private static final float STEP = 0.1f;
	private final Screen parent;
	private final InfoHud.Anim anim = new InfoHud.Anim();
	private int[] box = {0, 0, 0, 0};
	private boolean dragging;
	private double lastX, lastY, restX, restY;
	/** Eckwinkel um die Tafel: blenden beim Überfahren weich ein. */
	private float hover;

	public HudPositionScreen() {
		this(null);
	}

	public HudPositionScreen(Screen parent) {
		super(Component.literal("Viehzucht-Tafel anpassen"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int gap = 4, small = 20, bw = 86, y = height - 30;
		int total = small * 2 + bw * 2 + gap * 3, x = width / 2 - total / 2;
		addRenderableWidget(new Widgets.Action(x, y, small, 20, "−", () -> resize(-STEP)));
		x += small + gap;
		addRenderableWidget(new Widgets.Action(x, y, small, 20, "+", () -> resize(STEP)));
		x += small + gap;
		addRenderableWidget(new Widgets.Action(x, y, bw, 20, "Zurücksetzen", () -> {
			Config.get().offsetX = 0;
			Config.get().offsetY = 0;
			Config.get().hudScale = 1.0f;
		}));
		x += bw + gap;
		addRenderableWidget(new Widgets.Action(x, y, bw, 20, "Fertig", this::onClose));
	}

	private void resize(float delta) {
		Config.get().hudScale = Math.max(0.5f, Math.min(2f, Math.round((InfoHud.scale() + delta) * 100) / 100f));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		// Kein Abdunkeln, damit man sieht, wo die Tafel im Spiel landet
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		box = InfoHud.drawPreview(g, anim);
		float target = dragging || inside(mouseX, mouseY) ? 1 : 0;
		hover += (target - hover) * 0.35f;
		Theme.brackets(g, box[0] - 4, box[1] - 4, box[2] + 8, box[3] + 8, 6, Theme.argb(Theme.GOLD, 0.35f + 0.65f * hover));
		// Fadenkreuz als Bezugspunkt
		int cx = width / 2, cy = height / 2;
		g.fill(cx - 4, cy, cx + 5, cy + 1, Theme.argb(Theme.INK, 0.6f));
		g.fill(cx, cy - 4, cx + 1, cy + 5, Theme.argb(Theme.INK, 0.6f));

		String hint = "Tafel mit der Maus an die gewünschte Stelle ziehen";
		String size = "Größe " + Math.round(InfoHud.scale() * 100) + " % · Mausrad oder − / +";
		int hw = Math.max(font.width(hint), font.width(size)) + 16, hx = width / 2 - hw / 2, hy = height - 30 - 6 - 32;
		Theme.panel(g, hx, hy, hw, 32, 1);
		Theme.centered(g, font, hint, width / 2, hy + 6, Theme.INK, 1, false, 1);
		Theme.centered(g, font, size, width / 2, hy + 18, Theme.SUB, 1, false, 1);
		super.render(g, mouseX, mouseY, partial);
	}

	private boolean inside(double mx, double my) {
		return mx >= box[0] && mx < box[0] + box[2] && my >= box[1] && my < box[1] + box[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (super.mouseClicked(e, doubleClick)) return true;
		if (e.button() == 0 && inside(e.x(), e.y())) {
			dragging = true;
			lastX = e.x();
			lastY = e.y();
			restX = restY = 0;
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging) return super.mouseDragged(e, dx, dy);
		Config c = Config.get();
		// Am Rand bleibt die Tafel stehen; dann nicht weiter in die Verschiebung zählen
		int[] before = InfoHud.position(width, height, box[2], box[3]);
		restX += e.x() - lastX;
		restY += e.y() - lastY;
		lastX = e.x();
		lastY = e.y();
		int mx = (int) restX, my = (int) restY;
		restX -= mx;
		restY -= my;
		c.offsetX += mx;
		c.offsetY += my;
		int[] after = InfoHud.position(width, height, box[2], box[3]);
		c.offsetX -= mx - (after[0] - before[0]);
		c.offsetY -= my - (after[1] - before[1]);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (dragging && e.button() == 0) {
			dragging = false;
			return true;
		}
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (sy == 0) return false;
		resize((float) Math.signum(sy) * 0.05f);
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Config.get().save();
		minecraft.setScreen(parent);
	}
}
