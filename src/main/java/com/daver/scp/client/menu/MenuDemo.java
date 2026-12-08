package com.daver.scp.client.menu;

import com.daver.scp.ScpMod;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Self-running menu demo for making a video without touching the real mouse or keyboard.
 * Starts only when the file "scp_menu_demo.txt" exists in the game folder (it is deleted when the demo starts).
 * A drawn cursor glides between the menu objects, hovers and clicks them; every frame is saved to "scp_demo_frames/"
 * with its time in the file name; at the end the game closes itself.
 */
public final class MenuDemo {
	private MenuDemo() {}

	public static boolean active = false;
	public static float mx = -1, my = -1;          // virtual cursor in gui pixels
	private static long start = -1, lastShot = 0;
	private static int step = 0; private static long stepStart;
	private static float fromX, fromY;
	private static float clickFx = 0;              // 1 right after a click, fades out
	private static Path dir;
	private static final ExecutorService WRITER = Executors.newFixedThreadPool(3, r -> { Thread t = new Thread(r, "scp-demo-writer"); t.setDaemon(true); return t; });
	private static final AtomicInteger pending = new AtomicInteger();

	// script: target, seconds to glide there, seconds to hover, then what to do
	private record Step(String target, float glide, float hover, String action) {}
	private static final Step[] SCRIPT = {
		new Step("WAIT", 0, 2.2f, ""),
		new Step("DEPLOY", 1.1f, 2.0f, ""),
		new Step("CREDITS", 1.0f, 1.6f, ""),
		new Step("EDGE:DEPLOY", 1.0f, 3.0f, "edge"),   // parks on the very edge of DEPLOY: the hover must not flicker
		new Step("EDGE:SETTINGS", 1.0f, 3.0f, "edge"),
		new Step("SETTINGS", 1.2f, 1.3f, ""),
		new Step("MINECRAFT MENU", 0.6f, 1.2f, ""),
		new Step("QUIT", 0.6f, 1.3f, ""),
		new Step("SCP-999", 1.3f, 1.0f, "click"),
		new Step("SCP-999", 0, 3.0f, ""),
		new Step("CREDITS", 1.2f, 1.0f, "click"),
		new Step("WAIT", 0, 4.0f, "back"),
		new Step("WAIT", 0, 1.2f, ""),
		new Step("DEPLOY", 1.2f, 1.2f, "click"),
		new Step("WAIT", 0, 2.6f, "end"),
	};

	public static void register() {
		File flag = new File(MinecraftClient.getInstance().runDirectory, "scp_menu_demo.txt");
		if (!flag.exists()) return;
		flag.delete();
		active = true;
		dir = MinecraftClient.getInstance().runDirectory.toPath().resolve("scp_demo_frames");
		try { Files.createDirectories(dir); } catch (Exception e) { ScpMod.LOGGER.error("demo dir", e); }
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> ScreenEvents.afterRender(screen).register((s, ctx, x, y, d) -> frame(s, ctx)));
	}

	private static void frame(Screen screen, DrawContext ctx) {
		if (!active) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		long now = System.currentTimeMillis();
		if (start < 0) {
			if (!(screen instanceof SiteMenuScreen)) return;   // wait for the menu (skips the loading screen)
			start = now; stepStart = now; mx = fromX = screen.width * 0.5f; my = fromY = screen.height * 0.62f;
		}
		run(screen, mc, now);
		drawCursor(ctx);
		ctx.draw();
		if (active && !com.daver.scp.client.test.TestTour.active && !WRITER.isShutdown() && now - lastShot >= 33 && pending.get() < 40) {   // ~30 frames per second
			lastShot = now;
			NativeImage img = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
			String name = String.format("f_%08d.png", now - start);
			pending.incrementAndGet();
			WRITER.submit(() -> { try { img.writeTo(dir.resolve(name)); } catch (Exception e) { ScpMod.LOGGER.error("demo frame", e); } finally { img.close(); pending.decrementAndGet(); } });
		}
	}

	private static void run(Screen screen, MinecraftClient mc, long now) {
		if (step >= SCRIPT.length) return;
		Step s = SCRIPT[step];
		float t = (now - stepStart) / 1000f;
		if (!stepBegun) { stepBegun = true; edgeStart = SiteMenuScreen.hoverChanges; edgeTarget = null; }
		float[] tgt = target(screen, s.target());
		if (tgt != null) {
			float k = s.glide() <= 0 ? 1f : Math.min(1f, t / s.glide());
			k = k * k * (3 - 2 * k);   // ease in and out
			mx = fromX + (tgt[0] - fromX) * k; my = fromY + (tgt[1] - fromY) * k;
			if (t >= s.glide()) { mx = tgt[0]; my = tgt[1]; }
		}
		clickFx = Math.max(0, clickFx - 0.05f);
		if (t < s.glide() + s.hover()) return;
		switch (s.action()) {
			case "click" -> { clickFx = 1f; double x = mx, y = my; mc.execute(() -> { if (mc.currentScreen != null) mc.currentScreen.mouseClicked(x, y, 0); }); }
			case "edge" -> ScpMod.LOGGER.info("[menu-demo] edge test {}: hover changed {} times while parked on the border", s.target(), SiteMenuScreen.hoverChanges - edgeStart);
			case "back" -> mc.execute(() -> { if (mc.currentScreen != null) mc.currentScreen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0); });
			case "end" -> { if (com.daver.scp.client.test.TestTour.active) { active = false; com.daver.scp.client.test.TestTour.menuDone(); break; }
				active = false; WRITER.shutdown(); mc.execute(() -> { try { WRITER.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) {} mc.scheduleStop(); }); }
			default -> {}
		}
		fromX = mx; fromY = my; step++; stepStart = now; stepBegun = false;
	}

	private static boolean stepBegun = false;
	private static int edgeStart = 0;
	private static float[] edgeTarget = null;

	private static float[] target(Screen screen, String name) {
		if (name.equals("WAIT")) return null;
		if (name.startsWith("EDGE:")) {   // fixed once per step: 1.5 px inside the right-hand edge of that item's hit area
			if (edgeTarget == null && screen instanceof SiteMenuScreen m) { float[] r = m.spotRect(name.substring(5)); if (r != null) edgeTarget = new float[] {r[2] - 1.5f, (r[1] + r[3]) / 2}; }
			return edgeTarget;
		}
		if (screen instanceof SiteMenuScreen m) { float[] r = m.spotRect(name); if (r != null) return new float[] {(r[0] + r[2]) / 2, (r[1] + r[3]) / 2}; }
		return null;
	}

	/** A plain white arrow with a dark edge, and a ring that expands when it clicks. */
	private static void drawCursor(DrawContext ctx) {
		int x = Math.round(mx), y = Math.round(my);
		ctx.getMatrices().push(); ctx.getMatrices().translate(0, 0, 400);
		if (clickFx > 0) {
			int r = Math.round(4 + (1 - clickFx) * 14), a = Math.round(clickFx * 200);
			for (int i = 0; i < 24; i++) { double ang = i * Math.PI / 12; ctx.fill(x + (int) Math.round(Math.cos(ang) * r), y + (int) Math.round(Math.sin(ang) * r), x + (int) Math.round(Math.cos(ang) * r) + 1, y + (int) Math.round(Math.sin(ang) * r) + 1, (a << 24) | 0xFFFFFF); }
		}
		for (int row = 0; row < 12; row++) {
			int w = row < 9 ? row + 1 : 12 - row;
			ctx.fill(x - 1, y + row - 1, x + w + 1, y + row + 1, 0xC0101010);
		}
		for (int row = 0; row < 11; row++) {
			int w = row < 8 ? row : 11 - row;
			if (w > 0) ctx.fill(x, y + row, x + w, y + row + 1, 0xFFF4F1EA);
		}
		ctx.getMatrices().pop();
	}
}
