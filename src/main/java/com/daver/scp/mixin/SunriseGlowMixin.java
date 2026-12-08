package com.daver.scp.mixin;

import com.daver.scp.client.Atmosphere;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * On the mountain, Minecraft's dawn and dusk glow (a flat orange-pink fan near the horizon) showed through gaps in the peaks as a
 * hard salmon wedge. Keep only a faint, cooler trace of it.
 */
@Mixin(DimensionEffects.class)
public abstract class SunriseGlowMixin {
	@Inject(method = "getFogColorOverride", at = @At("RETURN"))
	private void scp$softGlow(float skyAngle, float tickDelta, CallbackInfoReturnable<float[]> cir) {
		float[] c = cir.getReturnValue();
		if (c == null || c.length < 4) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || !Atmosphere.active(mc.world)) return;
		float lum = (c[0] + c[1] + c[2]) / 3f;
		c[0] = c[0] * 0.5f + lum * 0.5f; c[1] = c[1] * 0.5f + lum * 0.5f; c[2] = c[2] * 0.5f + lum * 0.5f;
		c[3] *= 0.3f;
	}
}
