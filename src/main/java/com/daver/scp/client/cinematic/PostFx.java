package com.daver.scp.client.cinematic;

import com.daver.scp.ScpMod;
import com.daver.scp.mixin.GameRendererAccessor;
import com.daver.scp.mixin.PostEffectProcessorAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.PostEffectPass;
import net.minecraft.client.gl.PostEffectProcessor;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.Identifier;

/**
 * Screen effects for "dying vision": colour drains out and red/blue ghosting grows.
 * (The game's built-in blur effect renders black on this setup, so it is not used.)
 */
public final class PostFx {
	private static boolean active = false;
	private static boolean loggedOnce = false;

	private PostFx() {}

	/** True while the dying-vision effect owns the screen (the rifle's lens shader then stays off). */
	public static boolean isActive() { return active; }

	/** amount: 0 = normal vision, 1 = fully dazed. */
	public static void setDazed(MinecraftClient mc, float amount) {
		GameRenderer gr = mc.gameRenderer;
		if (amount < 0.02f) {
			off(mc);
			return;
		}
		GameRendererAccessor acc = (GameRendererAccessor) gr;
		if (!active) {
			acc.scp$loadPostProcessor(new Identifier("scp_recovery", "shaders/post/dying.json"));
			active = true;
		}
		PostEffectProcessor p = acc.scp$getPostProcessor();
		if (p == null) return;

		float saturation = 1.0f - 0.85f * amount; // colour drains
		float k = 0.4f + 3.0f * amount; // ghosting grows
		int n = 0;
		for (PostEffectPass pass : ((PostEffectProcessorAccessor) p).scp$getPasses()) {
			GlUniform sat = pass.getProgram().getUniformByName("Saturation");
			if (sat != null) {
				sat.set(saturation);
				n++;
			}
			GlUniform cx = pass.getProgram().getUniformByName("ConvergeX");
			if (cx != null) {
				cx.set(-4.0f * k, 0.0f, 2.0f * k);
				n++;
			}
			GlUniform cy = pass.getProgram().getUniformByName("ConvergeY");
			if (cy != null) {
				cy.set(0.0f, -4.0f * k, 2.0f * k);
				n++;
			}
		}
		if (!loggedOnce) ScpMod.LOGGER.info("Dying-vision effect loaded, {} uniforms found.", n);
		loggedOnce = true;
	}

	/** Debug: load one of the game's built-in screen effects by name (for example deconverge, desaturate). */
	public static void loadByName(MinecraftClient mc, String name) {
		if (name.equals("off")) {
			off(mc);
			return;
		}
		((GameRendererAccessor) mc.gameRenderer).scp$loadPostProcessor(new Identifier("minecraft", "shaders/post/" + name + ".json"));
		active = true;
	}

	public static void off(MinecraftClient mc) {
		if (active) {
			mc.gameRenderer.disablePostProcessor();
			active = false;
		}
	}
}
