package com.daver.scp.mixin;

import com.daver.scp.client.test.TestTour;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the developer test tour save the finished frame (world, HUD and screens all drawn). Does nothing unless the tour is running. */
@Mixin(GameRenderer.class)
public abstract class FrameCaptureMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void scp$captureFrame(float tickDelta, long startTime, boolean tick, CallbackInfo ci) {
		if (TestTour.active) TestTour.onFrame();
	}
}
