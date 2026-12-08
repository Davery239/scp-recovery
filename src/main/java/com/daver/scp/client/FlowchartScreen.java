package com.daver.scp.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/** S10: thin grey lines and square nodes showing the story so far, then back to the main menu. */
public class FlowchartScreen extends Screen {
	private final boolean bet;
	private long start = -1;
	private boolean done = false;

	public FlowchartScreen(boolean bet) { super(Text.literal("flow")); this.bet = bet; }

	@Override public boolean shouldCloseOnEsc() { return false; }

	@Override
	public boolean keyPressed(int k, int s, int m) { if (elapsed() > 6) leave(); return true; }

	private double elapsed() { if (start < 0) start = Util.getMeasuringTimeNano(); return (Util.getMeasuringTimeNano() - start) / 1.0e9; }

	private void leave() {
		if (done) return;
		done = true;
		MinecraftClient mc = MinecraftClient.getInstance();
		MissionClient.skinOverride = false;
		boolean single = mc.isInSingleplayer();
		if (mc.world != null) mc.world.disconnect();
		if (single) mc.disconnect(new MessageScreen(Text.translatable("menu.savingLevel"))); else mc.disconnect();
		mc.setScreen(new TitleScreen());
	}

	@Override
	public void render(DrawContext ctx, int mx, int my, float d) {
		double t = elapsed();
		ctx.fill(0, 0, width, height, 0xFF000000);
		String[] names = {"BRIEFING", "THE WALK", bet ? "THE BET" : null, "THE RIFLE", "THE RULE", "THE INCIDENT", "██████"};
		int n = 0; for (String s : names) if (s != null) n++;
		int bw = 92, bh = 22, gap = 26, total = n * bw + (n - 1) * gap;
		int x = (width - total) / 2, y = height / 2 - bh / 2, i = 0;
		for (String s : names) {
			if (s == null) continue;
			double a = Math.min(1, Math.max(0, (t - 1.0 - i * 0.7) / 0.6));
			boolean locked = s.startsWith("█");
			int rgb = locked ? 0x44423E : 0xB0AA98; int col = Ui.argb((float) a, rgb);
			if (i > 0) ctx.fill(x - gap, y + bh / 2, x, y + bh / 2 + 1, col);
			ctx.fill(x, y, x + bw, y + 1, col); ctx.fill(x, y + bh - 1, x + bw, y + bh, col);
			ctx.fill(x, y, x + 1, y + bh, col); ctx.fill(x + bw - 1, y, x + bw, y + bh, col);
			Ui.text(ctx, s, Ui.LABEL, x + bw / 2f, y + 9, locked ? 0x5E5C57 : Ui.WHITE, (float) a, Ui.CENTER, 1.5f);
			x += bw + gap; i++;
		}
		if (t > 7) Ui.text(ctx, "ZULU 9-A   5 / 5 LOST", Ui.HEAD, width / 2f, y + 58, Ui.RED, (float) Math.min(1, (t - 7) / 0.8), Ui.CENTER, 1.5f);
		if (t > 10) Ui.text(ctx, "NEXT   ████████", Ui.LABEL, width / 2f, y + 78, Ui.DIM, (float) Math.min(1, (t - 10) / 0.8), Ui.CENTER, 2f);
		if (t > 13) Ui.text(ctx, "PRESS ANY KEY", Ui.LABEL, width / 2f, height - 30, Ui.FAINT, (float) Math.min(1, (t - 13) / 0.8), Ui.CENTER, 2f);
		if (t > 40) leave();
	}
}
