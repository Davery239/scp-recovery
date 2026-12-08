package com.daver.scp.mixin;

import com.daver.scp.client.cinematic.CinematicState;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets cutscenes zoom in and out by changing the field of view. */
@Mixin(GameRenderer.class)
public class GameRendererFovMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void scp$cinematicFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Double> cir) {
		if (CinematicState.fovDelta != 0.0) cir.setReturnValue(Math.max(10.0, cir.getReturnValueD() + CinematicState.fovDelta));
		// aiming down the rifle's sight zooms the world a little (the gun itself is drawn with its own fixed view)
		if (changingFov && com.daver.scp.client.gun.GunClient.aim > 0.001f) cir.setReturnValue(cir.getReturnValueD() * (1.0 - 0.14 * com.daver.scp.client.gun.GunClient.aim));
	}
}
