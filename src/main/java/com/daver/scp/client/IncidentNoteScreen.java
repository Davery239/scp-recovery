package com.daver.scp.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * The fail screen of the escape: a short typed Foundation incident note on paper, then the mission resumes from the last checkpoint.
 * Mild on purpose: words only, no pictures. Lines are separated by '|'. It closes by itself after a few seconds or on any key.
 */
public final class IncidentNoteScreen extends Screen {
	private static final int PAPER = 0xE4DFD2, INK = 0x23211D, RED = 0xA8322A;
	private final String[] lines;
	private final int life;
	private int age = 0;

	public IncidentNoteScreen(String text, int ticks) {
		super(Text.literal("Incident note"));
		this.lines = text.split("[|]");
		this.life = Math.max(40, ticks);
	}

	@Override public boolean shouldPause() { return false; }
	@Override public boolean shouldCloseOnEsc() { return true; }

	@Override public void tick() { if (++age >= life) close(); }

	@Override public boolean keyPressed(int key, int scan, int mods) { if (age > 20) close(); return true; }
	@Override public boolean mouseClicked(double x, double y, int b) { if (age > 20) close(); return true; }

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		int w = width, h = height;
		ctx.fill(0, 0, w, h, 0xF0000000);
		float a = Math.min(1f, (age + delta) / 10f) * Math.min(1f, (life - age) / 10f);
		if (a <= 0.01f) return;
		float pk = Ui.panelScale(h);
		int vw = Math.round(w / pk), vh = Math.round(h / pk);
		ctx.getMatrices().push();
		ctx.getMatrices().scale(pk, pk, 1f);
		int pw = 300, lineH = 15, ph = 64 + lines.length * lineH + 26;
		int x0 = vw / 2 - pw / 2, y0 = vh / 2 - ph / 2;
		ctx.fill(x0 + 3, y0 + 4, x0 + pw + 3, y0 + ph + 4, Ui.argb(0.5f * a, 0x000000));   // its shadow on the desk
		ctx.fill(x0, y0, x0 + pw, y0 + ph, Ui.argb(a, PAPER));
		ctx.fill(x0 + 16, y0 + 34, x0 + pw - 16, y0 + 35, Ui.argb(a * 0.6f, INK));
		Ui.text(ctx, "SCP FOUNDATION", Ui.LABEL, x0 + 16, y0 + 12, INK, a, Ui.LEFT, 2f);
		Ui.text(ctx, "INCIDENT NOTE", Ui.LABEL, x0 + pw - 16, y0 + 12, RED, a, Ui.RIGHT, 2f);
		int y = y0 + 48;
		for (String l : lines) { Ui.text(ctx, l, Ui.BODY, x0 + 16, y, INK, a, Ui.LEFT); y += lineH; }
		Ui.text(ctx, "RESUMING FROM THE LAST RECORD", Ui.LABEL, x0 + 16, y0 + ph - 20, INK, a * (age / 8 % 2 == 0 ? 0.9f : 0.5f), Ui.LEFT, 1.5f);
		ctx.getMatrices().pop();
	}
}
