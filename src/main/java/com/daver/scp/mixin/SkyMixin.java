package com.daver.scp.mixin;

import com.daver.scp.client.Atmosphere;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The sky is a pale hazy grey-blue near the valley and goes deeper and darker the higher you climb (thin cold air). */
@Mixin(ClientWorld.class)
public abstract class SkyMixin {
	@Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
	private void scp$sky(Vec3d cam, float tickDelta, CallbackInfoReturnable<Vec3d> cir) {
		ClientWorld self = (ClientWorld) (Object) this;
		if (!Atmosphere.active(self)) return;
		Vec3d v = cir.getReturnValue();
		double alt = Atmosphere.altitude(cam.y), mist = Atmosphere.mist(cam.y);
		double lum = (v.x + v.y + v.z) / 3.0;
		// Minecraft's snowy-biome sky is a saturated lavender, which read as violet in play. Pull it most of the way to a cold overcast
		// steel blue of the same brightness, then push towards a deep cold blue with altitude.
		double r = v.x * 0.35 + lum * 0.90 * 0.65, g = v.y * 0.35 + lum * 0.98 * 0.65, b = v.z * 0.35 + lum * 1.10 * 0.65;
		r = r * (1 - 0.42 * alt) + 0.16 * 0.42 * alt;
		g = g * (1 - 0.35 * alt) + 0.34 * 0.35 * alt;
		b = b * (1 - 0.20 * alt) + 0.70 * 0.20 * alt;
		r += 0.10 * mist; g += 0.10 * mist; b += 0.06 * mist;   // pale haze low down
		cir.setReturnValue(new Vec3d(Math.min(1, r), Math.min(1, g), Math.min(1, b)));
	}
}
