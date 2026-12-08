package com.daver.scp.client.fx;

import com.daver.scp.entity.Scp096Entity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import java.nio.ByteBuffer;

/**
 * "SCRAMBLE": a live pixelation drawn over SCP-096's head, like the face-scrambling goggles in the lore.
 * It is applied to whatever the screen shows at that spot (works with shaders and with the GUI hidden).
 */
public final class Scramble {
	/** Turn off for debugging only. */
	public static boolean enabled = true;
	/** Half-width of the scrambled square in blocks. Tune in game with /scp_scramble_r. */
	public static double headRadius = 0.24;
	/** Extra height added to the head position in blocks. Tune in game with /scp_scramble_y. */
	public static double offsetY = 0.0;
	private static long lastLog = 0;
	private static final int CELLS = 6;               // blocks across the face

	private Scramble() {}

	public static void register() {
		WorldRenderEvents.LAST.register(Scramble::draw);
		net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, r) -> {
			d.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("scp_scramble_y")
				.then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("blocks", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(-2, 2))
					.executes(c -> { offsetY = com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "blocks"); return 1; })));
			d.register(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("scp_scramble_r")
				.then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument("blocks", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg(0.05, 1))
					.executes(c -> { headRadius = com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "blocks"); return 1; })));
		});
	}

	private static void draw(WorldRenderContext ctx) {
		if (!enabled) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null || mc.player == null) return;
		Vec3d cam = ctx.camera().getPos();
		Matrix4f view = new Matrix4f(ctx.matrixStack().peek().getPositionMatrix());
		Matrix4f proj = new Matrix4f(ctx.projectionMatrix());
		int fbw = mc.getWindow().getFramebufferWidth(), fbh = mc.getWindow().getFramebufferHeight();

		Matrix4f viewInv = new Matrix4f(view).invert();
		for (Scp096Entity e : mc.world.getEntitiesByClass(Scp096Entity.class, mc.player.getBoundingBox().expand(160), x -> true)) {
			if (e.headView == null || System.nanoTime() - e.headViewNanos > 200_000_000L) continue;
			Vector4f c = new Vector4f(e.headView.x(), e.headView.y() + (float) offsetY, e.headView.z(), 1);
			// hidden behind blocks: no scramble needed
			Vector4f wp = viewInv.transform(new Vector4f(c));
			Vec3d p = new Vec3d(wp.x() + cam.x, wp.y() + cam.y, wp.z() + cam.z);
			var hit = mc.world.raycast(new RaycastContext(cam, p, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mc.player));
			if (hit.getType() != HitResult.Type.MISS) continue;
			if (c.z() > -0.05f) continue;            // behind the camera
			Vector4f edge = new Vector4f(c).add((float) headRadius, 0, 0, 0);
			proj.transform(c); proj.transform(edge);
			float cx = (c.x() / c.w() * 0.5f + 0.5f) * fbw, cy = (c.y() / c.w() * 0.5f + 0.5f) * fbh;
			float ex = (edge.x() / edge.w() * 0.5f + 0.5f) * fbw;
			int r = Math.max(6, Math.round(Math.abs(ex - cx)));
			if (r > 400) r = 400;
			int cell = Math.max(2, (2 * r) / CELLS);
			int x0 = Math.round(cx) - r, y0 = Math.round(cy) - r;
			int w = 2 * r, h = 2 * r;
			// clamp to screen
			int sx0 = Math.max(0, x0), sy0 = Math.max(0, y0), sx1 = Math.min(fbw, x0 + w), sy1 = Math.min(fbh, y0 + h);
			if (sx1 - sx0 < 2 || sy1 - sy0 < 2) continue;
			mosaic(mc, sx0, sy0, sx1 - sx0, sy1 - sy0, cell, fbw, fbh);
		}
	}

	private static void mosaic(MinecraftClient mc, int x, int y, int w, int h, int cell, int fbw, int fbh) {
		mc.getFramebuffer().beginWrite(false);
		ByteBuffer buf = BufferUtils.createByteBuffer(w * h * 4);
		GL11.glReadPixels(x, y, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);

		Matrix4f oldProj = RenderSystem.getProjectionMatrix();
		VertexSorter oldSort = RenderSystem.getVertexSorting();
		RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, fbw, fbh, 0, -10, 10), VertexSorter.BY_Z);
		var mv = RenderSystem.getModelViewStack();
		mv.push(); mv.loadIdentity(); RenderSystem.applyModelViewMatrix();
		RenderSystem.disableDepthTest();
		RenderSystem.disableCull();
		RenderSystem.enableBlend();
		RenderSystem.setShader(GameRenderer::getPositionColorProgram);
		BufferBuilder bb = Tessellator.getInstance().getBuffer();
		bb.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

		for (int by = 0; by < h; by += cell) {
			for (int bx = 0; bx < w; bx += cell) {
				int rs = 0, gs = 0, bs = 0, n = 0;
				for (int j = by; j < Math.min(h, by + cell); j++) {
					for (int i = bx; i < Math.min(w, bx + cell); i++) {
						int o = (j * w + i) * 4;
						rs += buf.get(o) & 255; gs += buf.get(o + 1) & 255; bs += buf.get(o + 2) & 255; n++;
					}
				}
				if (n == 0) continue;
				// slightly grey and dark so the blocks read as censorship, not as a smear of the real colours
				float gr = (rs + gs + bs) / (3f * n);
				int rr = Math.round((rs / (float) n) * 0.5f + gr * 0.5f), gg = Math.round((gs / (float) n) * 0.5f + gr * 0.5f), bb2 = Math.round((bs / (float) n) * 0.5f + gr * 0.5f);
				float l = x + bx, t = fbh - (y + by), rgt = x + Math.min(w, bx + cell), btm = fbh - (y + Math.min(h, by + cell));
				bb.vertex(l, t, 0).color(rr, gg, bb2, 255).next();
				bb.vertex(l, btm, 0).color(rr, gg, bb2, 255).next();
				bb.vertex(rgt, btm, 0).color(rr, gg, bb2, 255).next();
				bb.vertex(rgt, t, 0).color(rr, gg, bb2, 255).next();
			}
		}
		Tessellator.getInstance().draw();

		RenderSystem.enableCull();
		RenderSystem.enableDepthTest();
		mv.pop(); RenderSystem.applyModelViewMatrix();
		RenderSystem.setProjectionMatrix(oldProj, oldSort);
	}
}
