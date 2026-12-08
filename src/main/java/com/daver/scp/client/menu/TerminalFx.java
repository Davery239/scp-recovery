package com.daver.scp.client.menu;

import com.daver.scp.ScpMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Random;

/**
 * The terminal screen in the main-menu room, drawn by code instead of modelled: a title bar with a looping progress bar,
 * and lines of "text" (green word blocks, now and then amber or white) scrolling up with a blinking cursor at the bottom.
 * It is a small texture that is redrawn as time passes and shown on a flat quad in the 3D scene.
 */
public final class TerminalFx {
	private TerminalFx() {}

	public static final int W = 64, H = 36;
	public static final Identifier ID = new Identifier(ScpMod.MOD_ID, "dynamic/menu_terminal");

	private static NativeImageBackedTexture tex;
	private static final int[] buf = new int[W * H];   // 0xRRGGBB of the scrolling area, rows 6..H-1 used
	private static final int BG = 0x04120D, HEAD = 0x0B2E20, HEAD_HI = 0x78FFBE, LINE = 0x1E7850;
	private static final int[] GREEN = {0x34D68A, 0x28AA6E, 0x34D68A};
	private static final Random rnd = new Random(7);
	private static long last = 0;
	private static int counter = 0;
	private static int[] curLine = new int[W];

	/** Call once per frame before drawing the quad; redraws the texture when the screen has moved on. */
	public static void update() {
		if (tex == null) {
			tex = new NativeImageBackedTexture(W, H, true);
			tex.setFilter(false, false);   // crisp pixels
			MinecraftClient.getInstance().getTextureManager().registerTexture(ID, tex);
			java.util.Arrays.fill(buf, BG);
		}
		long now = System.currentTimeMillis();
		if (last == 0) last = now;
		int steps = 0;
		while (now - last >= 70 && steps < 6) { scroll(); last += 70; steps++; }
		if (now - last >= 70) last = now;
		paint(now);
		tex.upload();
	}

	private static void scroll() {
		System.arraycopy(buf, (6 + 1) * W, buf, 6 * W, (H - 7) * W);   // everything below the title bar moves up one row
		int phase = counter % 3;
		if (phase == 0) newLine();
		int[] row = phase == 2 ? null : curLine;
		for (int x = 0; x < W; x++) buf[(H - 1) * W + x] = row == null ? BG : row[x];
		counter++;
	}

	private static void newLine() {
		java.util.Arrays.fill(curLine, BG);
		if (rnd.nextInt(7) == 0) return;   // paragraph break
		int x = 2 + rnd.nextInt(4) * 2;
		while (x < W - 6) {
			int len = 2 + rnd.nextInt(7);
			if (x + len > W - 3) break;
			int p = rnd.nextInt(100), col = p < 7 ? 0xF0BE46 : p < 12 ? 0xD2FFE1 : GREEN[rnd.nextInt(GREEN.length)];
			for (int i = 0; i < len; i++) curLine[x + i] = col;
			x += len + 2;
		}
	}

	private static void paint(long now) {
		NativeImage img = tex.getImage();
		if (img == null) return;
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				int c = y >= 6 ? buf[y * W + x] : BG;
				if (y < 5) c = HEAD;
				else if (y == 5) c = LINE;
				img.setColor(x, y, abgr(c, (y & 1) == 1 ? 0.86f : 1f));
			}
		}
		// title bar: a bright title block, small status blocks, and a progress bar that fills and restarts
		for (int y = 1; y <= 2; y++) for (int x = 2; x < 17; x++) img.setColor(x, y, abgr(HEAD_HI, 1f));
		for (int i = 0; i < 3; i++) for (int x = 20 + i * 5; x < 23 + i * 5; x++) img.setColor(x, 1, abgr(LINE, 1.3f));
		int fill = (int) ((now % 5000) / 5000.0 * 20);
		for (int x = 40; x < 62; x++) {
			img.setColor(x, 0 + 1, abgr(LINE, 1f)); img.setColor(x, 3, abgr(LINE, 1f));
			img.setColor(x, 2, abgr(x - 41 < fill ? 0x34D68A : 0x0B2E20, 1f));
		}
		// blinking cursor on the last text line
		if ((now / 450) % 2 == 0) for (int y = H - 3; y <= H - 2; y++) for (int x = 2; x < 4; x++) img.setColor(x, y, abgr(HEAD_HI, 1f));
	}

	/** NativeImage wants ABGR. */
	private static int abgr(int rgb, float k) {
		int r = Math.min(255, (int) (((rgb >> 16) & 255) * k)), g = Math.min(255, (int) (((rgb >> 8) & 255) * k)), b = Math.min(255, (int) ((rgb & 255) * k));
		return 0xFF000000 | (b << 16) | (g << 8) | r;
	}
}
