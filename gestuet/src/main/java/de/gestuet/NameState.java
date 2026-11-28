package de.gestuet;

import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Zusätzliche Namenszeile im Render-Zustand eines Tieres. */
public interface NameState {
	Component gestuet$name();

	Vec3 gestuet$attachment();

	void gestuet$set(Component name, Vec3 attachment);
}
