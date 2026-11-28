package de.gestuet.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import de.gestuet.NameState;
import de.gestuet.Names;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Eigene Namen über den Pferden im Gestüt, nur bei dir zu sehen: eine eigene Zeile über dem Namen, den der Server dem
 * Tier gibt („Reitpferd“). Gestapelt wie bei Spielern die Punktezeile über dem Namen.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
	/** Höhe einer Namenszeile, wie Minecraft sie bei Spielern verwendet. */
	private static final float LINE = 9.0f * 1.15f * 0.025f;

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void gestuet$extract(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
		Component label = Names.label(entity);
		Vec3 at = null;
		if (label != null) {
			at = state.nameTagAttachment != null ? state.nameTagAttachment
					: entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(partial));
			if (at == null) label = null;
		}
		((NameState) state).gestuet$set(label, at);
	}

	@Inject(method = "submitNameTag", at = @At("TAIL"))
	private void gestuet$submit(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		NameState s = (NameState) state;
		if (s.gestuet$name() == null) return;
		pose.pushPose();
		// über den Namen vom Server, falls der gerade zu sehen ist
		if (state.nameTag != null) pose.translate(0, LINE, 0);
		collector.submitNameTag(pose, s.gestuet$attachment(), 0, s.gestuet$name(), !state.isDiscrete, state.lightCoords, state.distanceToCameraSq, camera);
		pose.popPose();
	}
}
