package de.gestuet.mixin;

import de.gestuet.NameState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public class EntityRenderStateMixin implements NameState {
	@Unique
	private Component gestuet$name;
	@Unique
	private Vec3 gestuet$attachment;

	@Override
	public Component gestuet$name() {
		return gestuet$name;
	}

	@Override
	public Vec3 gestuet$attachment() {
		return gestuet$attachment;
	}

	@Override
	public void gestuet$set(Component name, Vec3 attachment) {
		gestuet$name = name;
		gestuet$attachment = attachment;
	}
}
