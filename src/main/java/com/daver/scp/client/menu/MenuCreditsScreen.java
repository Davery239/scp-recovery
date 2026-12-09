package com.daver.scp.client.menu;

import com.daver.scp.client.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Credits and licence notices, opened from the memorial board in the main menu. Any key or click goes back. */
public class MenuCreditsScreen extends Screen {
	private final Screen parent;
	private final long opened = System.currentTimeMillis();

	private static final String[][] LINES = {
		{"H", "SCP: RECOVERY"},
		{"S", "A DAVER PRODUCTION"},
		{"", ""},
		{"L", "IN MEMORY OF ZULU 9-A"},
		{"B", "Captain ██████   /   Sgt. Jack Walker   /   Cpl. Thomas Reed   /   Pvt. Dana Whitlock   /   Four"},
		{"", ""},
		{"L", "BASED ON THE SCP FOUNDATION"},
		{"B", "SCP-096 by Dr Dan.   SCP-999 by ProfSnider.   The SCP Wiki and its authors."},
		{"B", "SCP Foundation material is licensed CC BY-SA 3.0. This story is shared under the same licence."},
		{"", ""},
		{"L", "TYPE"},
		{"B", "Oswald by The Oswald Project Authors, SIL Open Font License 1.1."},
		{"", ""},
		{"L", "VOICES AND SOUNDS"},
		{"B", "AI voices generated with Kokoro-82M by hexgrad, Apache License 2.0."},
		{"B", "Acted voices generated with Qwen3-TTS by the Qwen team, Alibaba Cloud, Apache License 2.0."},
		{"B", "SCP-096's scream from SCP: Containment Breach by Undertow Games, CC BY-SA 3.0."},
		{"B", "Crying: \"Man Crying and Whimmering\" by qubodup (Freesound), CC BY 4.0."},
		{"B", "Rifle and SCP-096 sounds from SCP: Secret Laboratory by Northwood Studios, CC BY-SA 3.0."},
		{"", ""},
		{"L", "INSPIRATION"},
		{"B", "\"096\" short film by MrKlay (techniques only).   Detroit: Become Human.   F1 2016 menus."},
	};

	public MenuCreditsScreen(Screen parent) { super(Text.literal("Credits")); this.parent = parent; }

	@Override
	public void render(DrawContext ctx, int mx, int my, float delta) {
		ctx.fill(0, 0, width, height, 0xF0060708);
		float a = Math.min(1f, (System.currentTimeMillis() - opened) / 600f);
		float total = 0; for (String[] l : LINES) total += switch (l[0]) { case "H" -> 30; case "S", "L", "B" -> 12; default -> 8; };
		float y = Math.max(16, (height - 30 - total) / 2f);   // centred, never off the top
		for (String[] l : LINES) {
			switch (l[0]) {
				case "H" -> { Ui.text(ctx, l[1], Ui.TITLE, width / 2f, y, Ui.WHITE, a, Ui.CENTER, 2f); y += 30; }
				case "S" -> { Ui.text(ctx, l[1], Ui.LABEL, width / 2f, y, Ui.DIM, a, Ui.CENTER, 2f); y += 12; }
				case "L" -> { Ui.text(ctx, l[1], Ui.LABEL, width / 2f, y, Ui.RED, a, Ui.CENTER, 2f); y += 12; }
				case "B" -> { Ui.text(ctx, l[1], Ui.BODY, width / 2f, y, Ui.WHITE, a, Ui.CENTER); y += 12; }
				default -> y += 8;
			}
		}
		Ui.text(ctx, "CLICK OR PRESS ANY KEY TO GO BACK", Ui.LABEL, width / 2f, height - 24, Ui.FAINT, a, Ui.CENTER, 2f);
	}

	@Override public boolean keyPressed(int k, int s, int m) { client.setScreen(parent); return true; }
	@Override public boolean mouseClicked(double x, double y, int b) { client.setScreen(parent); return true; }
}
