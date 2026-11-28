package de.gestuet.mixin;

import net.minecraft.world.entity.animal.equine.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Fell und Abzeichen als eine Zahl lesen und für die Vorschau setzen. */
@Mixin(Horse.class)
public interface HorseAccessor {
	@Invoker("getTypeVariant")
	int gestuet$getTypeVariant();

	@Invoker("setTypeVariant")
	void gestuet$setTypeVariant(int variant);
}
