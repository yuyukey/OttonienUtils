package de.schreibstube.gui;

import de.schreibstube.Config;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** Regler für die Größe der Briefe. */
class SizeSlider extends AbstractSliderButton {
	private final Runnable changed;

	SizeSlider(int x, int y, int w, Runnable changed) {
		super(x, y, w, 20, Component.empty(), 0);
		this.changed = changed;
		setTooltip(Tooltip.create(Component.literal("Größe von Brief und Umschlag. Im Brief auch mit Strg + Mausrad.")));
		refresh();
	}

	/** Stellung aus der Config übernehmen. */
	void refresh() {
		value = (Config.get().letterSize - Config.MIN_SIZE) / (double) (100 - Config.MIN_SIZE);
		updateMessage();
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.literal("Größe: " + Config.get().letterSize + " %"));
	}

	@Override
	protected void applyValue() {
		Config.get().letterSize = Config.MIN_SIZE + (int) Math.round(value * (100 - Config.MIN_SIZE) / 5) * 5;
		changed.run();
	}
}
