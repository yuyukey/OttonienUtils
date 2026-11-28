package de.gestuet.mixin;

import net.minecraft.world.entity.animal.equine.Llama;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Farbe für die Vorschau setzen. */
@Mixin(Llama.class)
public interface LlamaAccessor {
	@Invoker("setVariant")
	void gestuet$setVariant(Llama.Variant variant);
}
