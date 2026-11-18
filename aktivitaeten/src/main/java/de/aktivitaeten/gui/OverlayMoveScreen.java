package de.aktivitaeten.gui;

import de.aktivitaeten.Config;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Liste mit der Maus verschieben und mit dem Mausrad oder − / + größer und kleiner machen, im Stil der Lehenskarte.
 * Nahe am Rand oder an der senkrechten Mitte rastet die Liste ein.
 */
public class OverlayMoveScreen extends Screen {
	private static final int STEP = 10, SNAP = 6;
	private final Screen parent;
	private final Config cfg = Config.get();
	private final ActivityHud.Anim anim = new ActivityHud.Anim();
	private ActivityHud.Box box;
	private boolean dragging;
	private double grabX, grabY;
	/** Eckwinkel um die Liste: blenden beim Überfahren weich ein. */
	private float hover;

	public OverlayMoveScreen(Screen parent) {
		super(Component.literal("Aktivitäten verschieben"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int y = height / 2 + 14, gap = 4, small = 20, bw = 86;
		int total = small * 2 + bw * 2 + gap * 3, x = width / 2 - total / 2;
		addRenderableWidget(new Widgets.Action(x, y, small, 20, "−", () -> resize(-STEP)));
		x += small + gap;
		addRenderableWidget(new Widgets.Action(x, y, small, 20, "+", () -> resize(STEP)));
		x += small + gap;
		addRenderableWidget(new Widgets.Action(x, y, bw, 20, "Zurücksetzen", () -> {
			cfg.position = Config.Position.MIDDLE_RIGHT;
			cfg.overlayX = 1f;
			cfg.overlayY = 0.5f;
			cfg.scale = 100;
		}));
		x += bw + gap;
		addRenderableWidget(new Widgets.Action(x, y, bw, 20, "Fertig", this::onClose));
	}

	/** Größe ändern, die Mitte der Liste bleibt dabei ungefähr an ihrer Stelle. */
	private void resize(int delta) {
		int next = Mth.clamp(cfg.scale + delta, Config.MIN_SCALE, Config.MAX_SCALE);
		if (next == cfg.scale) return;
		if (box != null) {
			// in freie Lage wechseln, damit die Liste beim Vergrößern nicht an einen Rand springt
			double cx = box.x() + box.w() / 2.0, cy = box.y() + box.h() / 2.0;
			double f = next / (double) cfg.scale;
			double w = box.w() * f, h = box.h() * f;
			place(cx - w / 2, cy - h / 2, w, h);
		}
		cfg.scale = next;
	}

	/** Freie Lage aus der linken oberen Ecke in GUI-Koordinaten setzen; an Rändern und Mitte einrasten. */
	private void place(double left, double top, double w, double h) {
		double spaceX = width - w, spaceY = height - h;
		cfg.position = Config.Position.CUSTOM;
		float fx = spaceX > 0 ? (float) Mth.clamp(left / spaceX, 0, 1) : 0f;
		float fy = spaceY > 0 ? (float) Mth.clamp(top / spaceY, 0, 1) : 0f;
		if (fx * spaceX < SNAP) fx = 0;
		if ((1 - fx) * spaceX < SNAP) fx = 1;
		if (Math.abs(fy - 0.5) * spaceY < SNAP) fy = 0.5f;
		cfg.overlayX = fx;
		cfg.overlayY = fy;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// Kein Abdunkeln, damit man sieht, wo die Liste im Spiel landet
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		box = ActivityHud.drawPreview(g, anim);
		float target = dragging || box.contains(mouseX, mouseY) ? 1 : 0;
		hover += (target - hover) * 0.35f;
		Theme.brackets(g, box.x() - 4, box.y() - 4, box.w() + 8, box.h() + 8, 6, Theme.argb(Theme.GOLD, 0.35f + 0.65f * hover));

		String hint = "Liste mit der Maus an die gewünschte Stelle ziehen";
		String size = "Größe " + cfg.scale + " % · Mausrad oder − / +";
		int hw = Math.max(font.width(hint), font.width(size)) + 16, hx = width / 2 - hw / 2, hy = height / 2 - 24;
		Theme.panel(g, hx, hy, hw, 32, 1);
		Theme.centered(g, font, hint, width / 2, hy + 6, Theme.INK, 1, false, 1);
		Theme.centered(g, font, size, width / 2, hy + 18, Theme.SUB, 1, false, 1);
		super.render(g, mouseX, mouseY, delta);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.button() == 0 && box != null && box.contains(event.x(), event.y())) {
			dragging = true;
			grabX = event.x() - box.x();
			grabY = event.y() - box.y();
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (!dragging || box == null) return super.mouseDragged(event, dx, dy);
		place(event.x() - grabX, event.y() - grabY, box.w(), box.h());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (scrollY != 0) {
			resize(scrollY > 0 ? STEP : -STEP);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void onClose() {
		cfg.save();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
