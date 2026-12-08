package com.daver.scp.mixin;

import com.daver.scp.client.Atmosphere;
import com.daver.scp.client.MissionClient;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.CameraSubmersionType;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cold haze. In the SCP Mountains world the fog is height-aware (thick mist in the valley, clearer high up, swelling a little
 * in the gusts) and tinted cold blue-grey. In the old mission worlds it keeps the earlier short haze.
 */
@Mixin(BackgroundRenderer.class)
public abstract class FogMixin {
	@Shadow private static float red;
	@Shadow private static float green;
	@Shadow private static float blue;

	@Inject(method = "render", at = @At("TAIL"))
	private static void scp$tint(Camera camera, float tickDelta, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfo ci) {
		if (!Atmosphere.active(world)) return;
		double y = camera.getPos().y, mist = Atmosphere.mist(y), alt = Atmosphere.altitude(y);
		// the horizon colour: pale cold grey-blue in the valley, deeper blue high up
		float tr = (float) (0.70 - 0.26 * alt - 0.10 * mist), tg = (float) (0.78 - 0.20 * alt - 0.10 * mist), tb = (float) (0.88 - 0.06 * alt - 0.06 * mist);
		float k = 0.72f;
		float st = Atmosphere.storm * 0.8f;   // a storm washes the horizon towards white
		tr += (0.86f - tr) * st; tg += (0.88f - tg) * st; tb += (0.92f - tb) * st;
		red += (tr - red) * k; green += (tg - green) * k; blue += (tb - blue) * k;
		RenderSystem.clearColor(red, green, blue, 0f);
	}

	@Inject(method = "applyFog", at = @At("TAIL"))
	private static void scp$haze(Camera camera, BackgroundRenderer.FogType type, float viewDistance, boolean thick, float tickDelta, CallbackInfo ci) {
		if (type != BackgroundRenderer.FogType.FOG_TERRAIN) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (camera.getSubmersionType() != CameraSubmersionType.NONE) return;
		if (Atmosphere.active(mc.world)) {
			double y = camera.getPos().y, mist = Atmosphere.mist(y), g = Atmosphere.gust();
			float st = Atmosphere.storm;
			float end = (float) (viewDistance * (0.96 - 0.42 * mist - 0.08 * g));
			float start = end * (float) (0.30 - 0.22 * mist);
			// a full storm is a whiteout: the fog closes to about 20 blocks and starts right in front of you
			end += (20f - end) * st;
			start *= 1f - st;
			RenderSystem.setShaderFogStart(start);
			RenderSystem.setShaderFogEnd(end);
			RenderSystem.setShaderFogColor(red, green, blue);
			return;
		}
		if (!MissionClient.skinOverride) return;
		RenderSystem.setShaderFogStart(Math.min(viewDistance * 0.12f, 24f));
		RenderSystem.setShaderFogEnd(Math.min(viewDistance * 0.62f, 110f));
	}
}
