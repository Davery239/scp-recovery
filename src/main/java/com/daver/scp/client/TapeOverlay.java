package com.daver.scp.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

/**
 * Mission 1 is played back as recovered helmet-cam footage. This draws what the playback machine adds on top of the
 * picture: the PLAY / FF / STOP readout, the evidence label, the tape counter, scanlines, a slow tracking band,
 * head-switching noise along the bottom edge and tearing lines when something violent happens on the tape.
 */
public final class TapeOverlay {
	private TapeOverlay() {}

	private static long tapeStart = -1;
	private static long ffUntil = 0, ffStart = 0, ffSkip = 0;   // fast-forward: until when, and how much tape it skips
	private static long playShownAt = -1;
	public static float glitch = 0f;                             // 0 calm .. 1 badly damaged tape
	private static float spike = 0f;
	private static final java.util.Random R = new java.util.Random();

	public static void reset() { tapeStart = -1; ffUntil = 0; ffSkip = 0; playShownAt = -1; glitch = 0; spike = 0; }

	/** Called when the mission footage starts playing. */
	public static void start() { if (tapeStart < 0) { tapeStart = System.currentTimeMillis(); playShownAt = tapeStart; } }

	/** The viewer fast-forwards over a stretch of tape (time skips in the story). */
	public static void fastForward(int ms, int skippedSeconds) {
		long now = System.currentTimeMillis(); ffStart = now; ffUntil = now + ms; ffSkip += skippedSeconds * 1000L;
	}

	/** Sudden damage on the tape (a scream, a kill). */
	public static void hit(float amount) { spike = Math.max(spike, amount); }

	public static boolean active() { return tapeStart >= 0; }

	private static long counterMs(long now) {
		long base = now - tapeStart + ffSkip;
		if (now < ffUntil) base -= (long) ((ffUntil - now) / (double) (ffUntil - ffStart) * ffSkip * 0.999);   // counter races forward during FF
		return Math.max(0, base);
	}

	/** Draws the playback layer. calm = the baseline damage wanted right now (0..1). */
	public static void draw(DrawContext ctx, int w, int h, float calm, boolean stopped) { draw(ctx, w, h, calm, stopped, true); }

	/** labels = false in gameplay: only the picture effects and the PLAY/FF/STOP readout, no evidence label or tape counter (the HUD has its own). */
	public static void draw(DrawContext ctx, int w, int h, float calm, boolean stopped, boolean labels) {
		if (tapeStart < 0) return;
		long now = System.currentTimeMillis();
		spike *= 0.93f;
		glitch = MathHelper.lerp(0.05f, glitch, calm);
		float g = Math.min(1f, glitch + spike);
		boolean ff = now < ffUntil;
		int M = 16;

		// scanlines, always faint
		for (int y = 0; y < h; y += 2) ctx.fill(0, y, w, y + 1, 0x06000000);
		// slow rolling tracking band
		int band = (int) ((now / 28) % (h + 60)) - 30;
		ctx.fill(0, band, w, band + 6, Ui.argb(0.02f + 0.05f * g, 0xFFFFFF));
		ctx.fill(0, band + 6, w, band + 8, Ui.argb(0.03f + 0.06f * g, 0x000000));
		// tearing: short bright/dark streaks, more of them when the tape is damaged or racing
		int streaks = (int) (g * 12) + (ff ? 40 : 0) + (R.nextFloat() < 0.02f ? 1 : 0);
		for (int i = 0; i < streaks; i++) {
			int y = R.nextInt(Math.max(1, h)), x = ff ? 0 : R.nextInt(w), len = ff ? w : 20 + R.nextInt(Math.max(21, (int) (w * (0.2f + 0.6f * g))));
			boolean light = R.nextBoolean();
			ctx.fill(x, y, Math.min(w, x + len), y + (R.nextFloat() < 0.2f ? 2 : 1), Ui.argb((light ? 0.06f : 0.12f) + 0.15f * g, light ? 0xE8F0FF : 0x000000));
		}
		// head-switching noise along the bottom edge: a thin, sparse flicker, only noticeable when the tape is damaged
		for (int x = 0; x < w; x += 6) {
			if (R.nextFloat() > 0.35f + g) continue;
			ctx.fill(x, h - 1 - R.nextInt(2), x + 2 + R.nextInt(3), h, Ui.argb(0.08f + 0.16f * R.nextFloat() + 0.2f * g, R.nextBoolean() ? 0xD8DCE6 : 0x101014));
		}
		if (stopped) {
			ctx.fill(0, 0, w, h, 0xFF000000);
			for (int i = 0; i < 400; i++) { int x = R.nextInt(w), y = R.nextInt(h); ctx.fill(x, y, x + 1 + R.nextInt(3), y + 1, Ui.argb(0.2f + 0.5f * R.nextFloat(), 0xD0D0D0)); }
		}

		// ---- playback readout, top left
		float a = 0.92f;
		if (stopped) {
			ctx.fill(M, 12, M + 7, 19, Ui.argb(a, Ui.WHITE));
			Ui.text(ctx, "STOP", Ui.HEAD, M + 12, 12, Ui.WHITE, a, Ui.LEFT, 1.5f);
			Ui.text(ctx, "END OF RECORDING", Ui.LABEL, w / 2f, h / 2f - 3, Ui.DIM, 0.85f, Ui.CENTER, 2.5f);
		} else if (ff) {
			tri(ctx, M, 12, 7, Ui.argb(a, Ui.WHITE)); tri(ctx, M + 6, 12, 7, Ui.argb(a, Ui.WHITE));
			Ui.text(ctx, "FF", Ui.HEAD, M + 18, 12, Ui.WHITE, a, Ui.LEFT, 1.5f);
			if ((now / 250) % 2 == 0) { tri(ctx, w / 2 - 14, h / 2 - 8, 16, Ui.argb(0.8f, Ui.WHITE)); tri(ctx, w / 2, h / 2 - 8, 16, Ui.argb(0.8f, Ui.WHITE)); }
		} else {
			if (now - playShownAt < 4000 || (now - tapeStart) % 60000 < 4000) {   // PLAY shows at the start and briefly every minute
				tri(ctx, M, 12, 7, Ui.argb(a, Ui.WHITE));
				Ui.text(ctx, "PLAY", Ui.HEAD, M + 12, 12, Ui.WHITE, a, Ui.LEFT, 1.5f);
			}
		}
		if (!labels) return;
		// evidence label along the bottom edge (the top row is taken by the compass on narrow screens)
		float ew = Ui.text(ctx, "EVIDENCE 096-1-A", Ui.LABEL, M, h - 16, Ui.DIM, 0.85f, Ui.LEFT, 1.5f);
		if (w > 560) Ui.text(ctx, "HELMET CAM 04", Ui.LABEL, M + ew + 10, h - 16, Ui.FAINT, 0.85f, Ui.LEFT, 1.5f);

		// ---- tape counter, bottom centre
		long c = counterMs(now) / 1000;
		String ctr = String.format("%d:%02d:%02d", c / 3600, (c / 60) % 60, c % 60);
		float cw = Ui.text(ctx, ctr, Ui.LABEL, w / 2f + 6, h - 16, Ui.WHITE, 0.75f, Ui.CENTER, 1.5f);
		Ui.text(ctx, "SP", Ui.LABEL, w / 2f + 6 - cw / 2 - 8, h - 16, Ui.DIM, 0.7f, Ui.RIGHT, 1f);
	}

	/** Right-pointing solid triangle (play symbol), drawn in 1-pixel rows. */
	private static void tri(DrawContext ctx, int x, int y, int size, int color) {
		for (int r = 0; r < size; r++) {
			int half = size / 2, len = Math.max(1, (int) Math.round((half - Math.abs(r - half)) * 1.4) + 1);
			ctx.fill(x, y + r, x + len, y + r + 1, color);
		}
	}
}
