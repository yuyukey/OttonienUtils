package de.gestuet.gui;

import de.gestuet.Config;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Einstellungen (über Mod Menu, im Gestüt oder mit /gestuet einstellungen) im Stil der Lehenskarte. */
public class SettingsScreen extends Screen {
	private static final int W = 164, H = 20, GAP = 4, PANEL_TOP = 42;

	private final Screen parent;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Gestüt – Einstellungen"));
		this.parent = parent;
	}

	private int left() {
		return width / 2 - W - GAP / 2;
	}

	private int right() {
		return width / 2 + GAP / 2;
	}

	@Override
	protected void init() {
		Config c = Config.get();
		int y = PANEL_TOP + 10;
		toggle(left(), y, "Namen über Pferden", c.nameTags, v -> c.nameTags = v);
		slider(right(), y, "Namen bis", " Bl.", 4, 64, c.nameRange, v -> c.nameRange = v);
		y += H + GAP;
		toggle(left(), y, "Nur auf Ottonien", c.onlyOnOttonien, v -> c.onlyOnOttonien = v);
		y += H + GAP + 8;
		addRenderableWidget(new Widgets.Action(width / 2 - 60, y, 120, H, "Fertig", this::onClose));
	}

	private void toggle(int x, int y, String label, boolean value, Consumer<Boolean> set) {
		addRenderableWidget(new Widgets.Toggle(x, y, W, H, label, value, v -> {
			set.accept(v);
			Config.get().save();
		}));
	}

	private void slider(int x, int y, String label, String unit, int min, int max, int value, IntConsumer set) {
		addRenderableWidget(new Widgets.Slider(x, y, W, H, label, unit, min, max, value, set));
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.renderBackground(g, mouseX, mouseY, partial);
		int px = left() - 10, pw = W * 2 + GAP + 20, py = PANEL_TOP, ph = 2 * (H + GAP) + 8 + H + 20;
		Theme.panel(g, px, py, pw, ph, 1);
		Theme.brackets(g, px + 2, py + 2, pw - 4, ph - 4, 6, Theme.argb(Theme.GOLD, 0.9f));
		Theme.centered(g, font, "Gestüt", width / 2, 8, Theme.INK, 1, true, 2);
		Theme.centered(g, font, "Einstellungen", width / 2, 26, Theme.SUB, 1, false, 1);
	}

	@Override
	public void onClose() {
		Config.get().save();
		minecraft.setScreen(parent);
	}
}
