package de.lehenskarte.gui;

import de.lehenskarte.Config;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Anzeige oben mit der Maus an eine andere Stelle ziehen, im gewählten Stil. */
public class HudPositionScreen extends Screen {
	private final Screen parent;
	private LehenHud.Content content;
	private boolean dragging;
	private double grabX, grabY;
	private final long opened = Theme.now();
	/** Rahmen um die Anzeige: blendet beim Überfahren weich ein. */
	private float hover;

	public HudPositionScreen(Screen parent) {
		super(Component.literal("Anzeige verschieben"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		content = LehenHud.sample(minecraft);
		int bw = 98, gap = 4, y = height / 2 + 14;
		addRenderableWidget(new Widgets.Action(width / 2 - bw - gap / 2, y, bw, 20, "Zurücksetzen", () -> {
			Config.get().hudX = 0.5;
			Config.get().hudY = 0;
		}));
		addRenderableWidget(new Widgets.Action(width / 2 + gap / 2, y, bw, 20, "Fertig", this::onClose));
	}

	private HudStyle style() {
		return HudStyle.of(Config.get().hudStyle);
	}

	private int[] box() {
		int[] wh = LehenHud.size(style(), font, content);
		return new int[]{LehenHud.left(width, wh[0]), LehenHud.top(height, wh[1]), wh[0], wh[1]};
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		float t = Config.get().animations ? Theme.clamp01((Theme.now() - opened) / (float) LehenHud.ENTER_MS) : 1;
		int[] b = LehenHud.drawPlaced(g, font, style(), content, t, 1);
		float target = dragging || inside(mouseX, mouseY) ? 1 : 0;
		hover += (target - hover) * 0.35f;
		Theme.brackets(g, b[0] - 4, b[1] - 4, b[2] + 8, b[3] + 8, 6, Theme.argb(Theme.GOLD, 0.35f + 0.65f * hover));

		String hint = "Anzeige mit der Maus an die gewünschte Stelle ziehen";
		int hw = font.width(hint) + 16, hx = width / 2 - hw / 2, hy = height / 2 - 14;
		Theme.panel(g, hx, hy, hw, 20, 1);
		Theme.centered(g, font, hint, width / 2, hy + 6, Theme.INK, 1, false, 1);
	}

	private boolean inside(double mx, double my) {
		int[] b = box();
		return mx >= b[0] - 4 && mx < b[0] + b[2] + 4 && my >= b[1] - 4 && my < b[1] + b[3] + 4;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		if (e.button() == 0 && inside(e.x(), e.y())) {
			int[] b = box();
			dragging = true;
			grabX = e.x() - (b[0] + b[2] / 2.0);
			grabY = e.y() - b[1];
			return true;
		}
		return super.mouseClicked(e, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!dragging) return super.mouseDragged(e, dx, dy);
		Config c = Config.get();
		c.hudX = Math.max(0, Math.min(1, (e.x() - grabX) / width));
		double free = Math.max(1, height - box()[3] - 6);
		c.hudY = Math.max(0, Math.min(1, (e.y() - grabY - 3) / free));
		// in die Mitte einrasten
		if (Math.abs(c.hudX - 0.5) * width < 4) c.hudX = 0.5;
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
	public void onClose() {
		Config.get().save();
		minecraft.setScreen(parent);
	}
}
