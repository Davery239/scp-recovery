package com.daver.scp.client;

import com.daver.scp.ScpMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Shared look for every piece of mission interface: the Oswald font in five sizes, soft shadows instead of
 * Minecraft's hard 1-pixel drop shadow, letter-spaced labels, drawn redaction bars and key caps.
 * Text is positioned by the top of its capital letters, so layouts do not depend on font padding.
 */
public final class Ui {
	private Ui() {}

	/** A font: its id plus the glyph box size from its json, used to place the cap line. */
	public record Font(Identifier id, float size) {
		/** Distance from the draw y to the top of capital letters (Oswald: baseline at 0.805 of the box, caps 0.547 tall). */
		public float capOffset() { return size * (0.805f - 0.547f); }
		public float capHeight() { return size * 0.547f; }
	}

	public static final Font BODY = new Font(new Identifier(ScpMod.MOD_ID, "body"), 12);
	public static final Font LABEL = new Font(new Identifier(ScpMod.MOD_ID, "label"), 10);
	public static final Font HEAD = new Font(new Identifier(ScpMod.MOD_ID, "head"), 14);
	/** Subtitle body, speaker names and card titles. */
	public static final Font SUB = new Font(new Identifier(ScpMod.MOD_ID, "sub"), 15);
	public static final Font NAME = new Font(new Identifier(ScpMod.MOD_ID, "name"), 11);
	public static final Font CARD = new Font(new Identifier(ScpMod.MOD_ID, "card"), 20);
	public static final Font NUM = new Font(new Identifier(ScpMod.MOD_ID, "num"), 30);
	public static final Font TITLE = new Font(new Identifier(ScpMod.MOD_ID, "title"), 40);

	// palette: cold paper white, dim grey, one warning red, radio teal
	public static final int WHITE = 0xECE9E1, DIM = 0xB9B6AE, FAINT = 0x8F8D86, RED = 0xD8412C, TEAL = 0x6FD8BA, AMBER = 0xE2A743;

	public static final int LEFT = 0, CENTER = 1, RIGHT = 2;

	public static Text t(String s, Font f) { return Text.literal(s).setStyle(Style.EMPTY.withFont(f.id())); }

	public static int argb(float a, int rgb) { return ((int) (MathHelper.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF); }

	/** Width of a string, counting redaction blocks and extra letter spacing. */
	public static float width(String s, Font f, float tracking) {
		var tr = MinecraftClient.getInstance().textRenderer;
		float w = 0;
		for (Piece p : pieces(s)) {
			if (p.redact) { w += redactW(f) * p.text.length(); continue; }
			if (tracking == 0) { w += tr.getWidth(t(p.text, f)); continue; }
			// letter-spaced text is drawn one character at a time, so measure it the same way (exact, unrounded advances)
			for (int i = 0; i < p.text.length(); ) {
				int cp = p.text.codePointAt(i); i += Character.charCount(cp);
				w += tr.getTextHandler().getWidth(t(new String(Character.toChars(cp)), f)) + tracking;
			}
		}
		return Math.max(0, w - (s.isEmpty() ? 0 : tracking));
	}
	public static float width(String s, Font f) { return width(s, f, 0); }

	/** Draws text with its cap line at capTop. Alignment is LEFT/CENTER/RIGHT around x. Returns the drawn width. */
	public static float text(DrawContext ctx, String s, Font f, float x, float capTop, int rgb, float alpha, int align, float tracking) {
		if (alpha <= 0.01f || s.isEmpty()) return 0;
		float w = width(s, f, tracking);
		float x0 = align == CENTER ? x - w / 2 : align == RIGHT ? x - w : x;
		float y = capTop - f.capOffset();
		draw(ctx, s, f, x0 + 0.6f, y + 0.6f, argb(alpha * 0.8f, 0x000000), tracking);   // shadow, strong enough to read over bright snow
		draw(ctx, s, f, x0, y, argb(alpha, rgb), tracking);
		return w;
	}
	public static float text(DrawContext ctx, String s, Font f, float x, float capTop, int rgb, float alpha, int align) {
		return text(ctx, s, f, x, capTop, rgb, alpha, align, 0);
	}

	/** Snaps a position to the screen's real pixel grid, so every letter lands on a whole pixel and the baseline stays straight. */
	private static float snap(float v) {
		float sf = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
		return Math.round(v * sf) / sf;
	}

	private static void draw(DrawContext ctx, String s, Font f, float x, float y, int color, float tracking) {
		if ((color >>> 24) < 5) return;   // Minecraft draws near-zero alpha text as fully opaque, so skip it
		var tr = MinecraftClient.getInstance().textRenderer;
		float cx = x;
		y = snap(y);
		for (Piece p : pieces(s)) {
			if (p.redact) {
				// black-bar redaction, sized to the cap height
				float bw = redactW(f) * p.text.length();
				int top = Math.round(y + f.capOffset() - 1), bot = Math.round(y + f.capOffset() + f.capHeight() + 1);
				ctx.fill(Math.round(cx), top, Math.round(cx + bw - 1), bot, color);
				cx += bw;
				continue;
			}
			if (tracking == 0) {
				ctx.getMatrices().push(); ctx.getMatrices().translate(snap(cx), y, 0);
				ctx.drawText(tr, t(p.text, f), 0, 0, color, false);
				ctx.getMatrices().pop();
				cx += tr.getWidth(t(p.text, f));
			} else {
				for (int i = 0; i < p.text.length(); ) {
					int cp = p.text.codePointAt(i); String ch = new String(Character.toChars(cp)); i += Character.charCount(cp);
					ctx.getMatrices().push(); ctx.getMatrices().translate(snap(cx), y, 0);
					ctx.drawText(tr, t(ch, f), 0, 0, color, false);
					ctx.getMatrices().pop();
					cx += tr.getTextHandler().getWidth(t(ch, f)) + tracking;
				}
			}
		}
	}

	private static float redactW(Font f) { return f.size() * 0.42f; }

	private record Piece(String text, boolean redact) {}
	private static java.util.List<Piece> pieces(String s) {
		java.util.List<Piece> out = new java.util.ArrayList<>();
		StringBuilder b = new StringBuilder(); boolean red = false;
		for (char c : s.toCharArray()) {
			boolean r = c == '█';
			if (r != red && b.length() > 0) { out.add(new Piece(b.toString(), red)); b.setLength(0); }
			red = r; b.append(c);
		}
		if (b.length() > 0) out.add(new Piece(b.toString(), red));
		return out;
	}

	/**
	 * A real angled line through the points (not stair-stepped pixel blocks). Drawn as thin quads at the screen's physical pixel
	 * size, with a soft wider pass underneath so the edge looks smooth. alphas[i] fades the line along its length.
	 */
	public static void polyline(DrawContext ctx, float[] xs, float[] ys, float[] alphas, int rgb, float corePx, float glowPx) {
		if (xs.length < 2) return;
		float sf = (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
		var m = ctx.getMatrices().peek().getPositionMatrix();
		com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.render.GameRenderer::getPositionColorProgram);
		com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
		// the segments are wound the opposite way to the game's own GUI quads, so with back-face culling on they were never drawn
		com.mojang.blaze3d.systems.RenderSystem.disableCull();
		int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
		for (int pass = 0; pass < 2; pass++) {
			float half = (pass == 0 ? glowPx : corePx) / sf / 2f, pa = pass == 0 ? 0.22f : 1f;
			var bb = net.minecraft.client.render.Tessellator.getInstance().getBuffer();
			bb.begin(net.minecraft.client.render.VertexFormat.DrawMode.QUADS, net.minecraft.client.render.VertexFormats.POSITION_COLOR);
			for (int i = 0; i + 1 < xs.length; i++) {
				float dx = xs[i + 1] - xs[i], dy = ys[i + 1] - ys[i], len = (float) Math.hypot(dx, dy);
				if (len < 1e-4f) continue;
				float nx = -dy / len * half, ny = dx / len * half;
				int a0 = Math.round(255 * pa * MathHelper.clamp(alphas[i], 0, 1)), a1 = Math.round(255 * pa * MathHelper.clamp(alphas[i + 1], 0, 1));
				bb.vertex(m, xs[i] + nx, ys[i] + ny, 0).color(r, g, b, a0).next();
				bb.vertex(m, xs[i] - nx, ys[i] - ny, 0).color(r, g, b, a0).next();
				bb.vertex(m, xs[i + 1] - nx, ys[i + 1] - ny, 0).color(r, g, b, a1).next();
				bb.vertex(m, xs[i + 1] + nx, ys[i + 1] + ny, 0).color(r, g, b, a1).next();
			}
			net.minecraft.client.render.Tessellator.getInstance().draw();
		}
		com.mojang.blaze3d.systems.RenderSystem.enableCull();
	}

	// ---------------------------------------------------------------- captions and sentence case

	/** The colour of each speaker, the same as their squad patch and helmet band. */
	public static int speakerColor(String who, boolean radio) {
		if (radio && (who.equals("OFFICER") || who.equals("RADIO"))) return TEAL;
		return switch (who) {
			case "CAPTAIN" -> 0xE0705F; case "WALKER" -> 0xE2B25A; case "TOMMO" -> 0x86C98E; case "DANA" -> 0x7FA8E0; case "FOUR" -> WHITE; case "PILOT" -> TEAL;
			default -> DIM;
		};
	}

	/** "WALKER" becomes "Walker". Names with a dot or a redaction block are left alone. */
	public static String prettyName(String who) { return who.equals("FOUR") ? "You" : sentence(who); }

	/** The role shown after a name, if the speaker has one. */
	public static String rank(String who) {
		return switch (who) { case "WALKER" -> "Sergeant"; case "TOMMO" -> "Corporal"; case "DANA" -> "Private"; case "OFFICER" -> "Control"; default -> ""; };
	}

	/** Turns SHOUTING CAPS into sentence case. Text that already has lower case, or contains digits or redaction blocks per word, is kept. */
	public static String sentence(String s) {
		boolean hasLower = false;
		for (int i = 0; i < s.length(); i++) if (Character.isLowerCase(s.charAt(i))) { hasLower = true; break; }
		if (hasLower || s.isEmpty()) return s;
		StringBuilder out = new StringBuilder(); boolean start = true;
		for (String word : s.split(" ", -1)) {
			boolean keep = word.contains("█") || word.chars().anyMatch(Character::isDigit) || word.equals("SCP");
			String w2 = keep ? word : word.toLowerCase(java.util.Locale.ROOT);
			String bare = word.replaceAll("[^\\p{L}]", "");
			if (bare.equals("TOMMO") || bare.equals("DANA") || bare.equals("WALKER") || bare.equals("CAPTAIN")) w2 = w2.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + w2.substring(1);
			if (start && !keep && !w2.isEmpty()) w2 = Character.toUpperCase(w2.charAt(0)) + w2.substring(1);
			if (out.length() > 0) out.append(' ');
			out.append(w2);
			start = word.endsWith(".") || word.endsWith("?") || word.endsWith("!");
		}
		return out.toString();
	}

	/** Splits text into lines no wider than maxW in the given font. */
	public static java.util.List<String> wrap(String s, Font f, float maxW) {
		java.util.List<String> out = new java.util.ArrayList<>(); StringBuilder line = new StringBuilder();
		for (String word : s.split(" ")) {
			String test = line.length() == 0 ? word : line + " " + word;
			if (width(test, f) > maxW && line.length() > 0) { out.add(line.toString()); line.setLength(0); line.append(word); }
			else { line.setLength(0); line.append(test); }
		}
		if (line.length() > 0) out.add(line.toString());
		return out;
	}

	/** Subtitle size follows the screen: the text is about 4% of the screen height tall (about 43 px at 1080p), times the player's size setting. */
	private static float captionScale(int screenH) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float sf = (float) mc.getWindow().getScaleFactor();
		float physH = screenH * sf;
		return MathHelper.clamp(0.040f * physH / (SUB.size() * sf) * UiOptions.subSize, 0.8f, 2.6f);
	}

	/** Scale for centre-screen panels (decisions): their heading text is about 3.4% of the screen height, like the subtitles' 4%. */
	public static float panelScale(int screenH) {
		MinecraftClient mc = MinecraftClient.getInstance();
		float sf = (float) mc.getWindow().getScaleFactor();
		return MathHelper.clamp(0.034f * screenH * sf / (HEAD.size() * sf) * UiOptions.subSize, 0.8f, 2.6f);
	}

	/** About 40 characters to a line, as subtitle guidelines recommend: the width of 40 average letters in the subtitle font. */
	private static float captionLineWidth() {
		String sample = "The quick brown fox jumps over the lazy dog";
		return width(sample, SUB) / sample.length() * 40f;
	}

	private record Layout(java.util.List<String> lines, float k, int pw, int ph, boolean hasName) {}

	private static Layout layout(int screenW, int screenH, String who, String text, boolean radio) {
		float k = captionScale(screenH);
		float maxW = Math.min(captionLineWidth(), (screenW - 60f) / k - 30f);
		java.util.List<String> lines = wrap(text, SUB, maxW);
		boolean hasName = !who.isEmpty() && UiOptions.speakerNames;
		String name = prettyName(who), rank = rank(who);
		float textW = 0; for (String l : lines) textW = Math.max(textW, width(l, SUB));
		float headW = hasName ? width(name, NAME) + (rank.isEmpty() ? 0 : 8 + width(rank, LABEL, 1f)) + (radio ? 8 + width("RADIO", LABEL, 1f) + 8 : 0) + 26 : 0;
		int pw = Math.round(Math.max(textW, headW) + 30), ph = 8 + (hasName ? 14 : 0) + lines.size() * 17 + 6;
		return new Layout(lines, k, pw, ph, hasName);
	}

	/**
	 * A film subtitle: no panel, the speaker's name in their colour in front of the words, centred in the lower black bar (bar is its
	 * height). Where the bar is too thin for it (very wide screens) it sits at the foot of the picture on a soft shade.
	 */
	public static float filmCaption(DrawContext ctx, int screenW, int screenH, float bar, String who, String text, boolean radio, float alpha, float lift) {
		float k = captionScale(screenH);
		boolean hasName = !who.isEmpty() && UiOptions.speakerNames;
		String name = prettyName(who);
		float nameW = hasName ? width(name, SUB) + 9 : 0;
		java.util.List<String> lines = wrap(text, SUB, Math.min(captionLineWidth() * 1.6f, (screenW - 80f) / k - nameW));
		float blockH = lines.size() * 17f, widest = 0;
		for (int i = 0; i < lines.size(); i++) widest = Math.max(widest, width(lines.get(i), SUB) + (i == 0 ? nameW : 0));
		boolean inBar = lift == 0 && bar >= blockH * k + 2;
		float top = inBar ? screenH - (bar + blockH * k) / 2f : lift == 0 ? screenH - 8 - blockH * k : screenH - Math.max(bar, blockH * k + 8) - blockH * k - 6;
		ctx.getMatrices().push();
		ctx.getMatrices().translate(screenW / 2f, top, 0);
		ctx.getMatrices().scale(k, k, 1f);
		if (!inBar) ctx.fill(Math.round(-widest / 2 - 10), -3, Math.round(widest / 2 + 10), Math.round(blockH + 3), argb(0.5f * alpha, 0x05070A));
		float y = 3;
		for (int i = 0; i < lines.size(); i++) {
			float x = -(width(lines.get(i), SUB) + (i == 0 ? nameW : 0)) / 2f;
			if (i == 0 && hasName) { text(ctx, name, SUB, x, y, speakerColor(who, radio), alpha, LEFT); x += nameW; }
			text(ctx, lines.get(i), SUB, x, y, WHITE, alpha, LEFT);
			y += 17;
		}
		ctx.getMatrices().pop();
		return blockH * k + 8;
	}

	/** On-screen height of a caption, used to stack older lines above newer ones. */
	public static float captionBlockHeight(int screenW, int screenH, String who, String text, boolean radio) {
		Layout l = layout(screenW, screenH, who, text, radio);
		return l.ph * l.k;
	}

	/**
	 * One subtitle: about 40 characters a line, two lines at most in practice, a dark panel (strength set by the player) with a
	 * coloured edge in the speaker's colour, their name above the line (and role, and a RADIO tag if it came over the radio), and an
	 * arrow when the speaker is off screen (dirDeg: degrees to the right of where you look, NaN = none). The panel is centred and its
	 * bottom edge sits at bottomY. Returns the panel's top edge.
	 */
	public static float caption(DrawContext ctx, int screenW, int screenH, float bottomY, String who, String text, boolean radio, float alpha, float dirDeg) {
		Layout L = layout(screenW, screenH, who, text, radio);
		float cx = screenW / 2f, k = L.k;
		ctx.getMatrices().push();
		ctx.getMatrices().translate(cx * (1 - k), bottomY * (1 - k), 0);   // grow the panel about its bottom centre
		ctx.getMatrices().scale(k, k, 1f);
		String name = prettyName(who), rank = rank(who);
		int pw = L.pw, ph = L.ph;
		int x0 = Math.round(cx - pw / 2f), y1 = Math.round(bottomY), y0 = y1 - ph;
		int col = speakerColor(who, radio);
		float bgA = switch (UiOptions.subBackground) { case 0 -> 0.0f; case 2 -> 0.85f; default -> 0.66f; };
		if (bgA > 0) ctx.fill(x0, y0, x0 + pw, y1, argb(bgA * alpha, 0x05070A));
		ctx.fill(x0, y0, x0 + 3, y1, argb(alpha, col));
		float tx = x0 + 15, ty = y0 + 9;
		if (L.hasName) {
			float nw = text(ctx, name, NAME, tx, ty, col, alpha, LEFT);
			float hx = tx + nw + 8;
			if (!rank.isEmpty()) hx += text(ctx, rank, LABEL, hx, ty + 1, DIM, alpha, LEFT, 1f) + 8;
			if (radio) {
				float rw = width("RADIO", LABEL, 1f);
				frame(ctx, Math.round(hx - 4), Math.round(ty - 2), Math.round(hx + rw + 4), Math.round(ty + 10), argb(alpha * 0.8f, TEAL));
				text(ctx, "RADIO", LABEL, hx, ty + 1, TEAL, alpha, LEFT, 1f);
			}
			ty += 14;
		}
		for (String l : L.lines) { text(ctx, l, SUB, tx, ty + 4, WHITE, alpha, LEFT); ty += 17; }
		// an arrow on the side the speaker is on, when they are not in front of you
		if (L.hasName && !Float.isNaN(dirDeg) && Math.abs(dirDeg) > 45f) {
			boolean right = dirDeg > 0;
			float ax = right ? x0 + pw + 12 : x0 - 12, ay = (y0 + y1) / 2f, s = 6f, d = right ? 1f : -1f;
			polyline(ctx, new float[] {ax - d * s * 0.6f, ax + d * s * 0.5f, ax - d * s * 0.6f}, new float[] {ay - s, ay, ay + s}, new float[] {alpha, alpha, alpha}, col, 2.2f, 5f);
		}
		ctx.getMatrices().pop();
		return bottomY - ph * k;
	}

	/** Hairline rectangle outline. */
	public static void frame(DrawContext ctx, int x0, int y0, int x1, int y1, int color) {
		ctx.fill(x0, y0, x1, y0 + 1, color); ctx.fill(x0, y1 - 1, x1, y1, color);
		ctx.fill(x0, y0 + 1, x0 + 1, y1 - 1, color); ctx.fill(x1 - 1, y0 + 1, x1, y1 - 1, color);
	}

	/** A keyboard key cap: thin outline with the key name inside. Returns its width. */
	public static int keycap(DrawContext ctx, String key, float x, float midY, float alpha) {
		int kw = Math.max(11, Math.round(width(key, LABEL)) + 7), kh = 11;
		int x0 = Math.round(x), y0 = Math.round(midY - kh / 2f);
		ctx.fill(x0, y0, x0 + kw, y0 + kh, argb(alpha * 0.35f, 0x000000));
		frame(ctx, x0, y0, x0 + kw, y0 + kh, argb(alpha * 0.9f, WHITE));
		text(ctx, key, LABEL, x0 + kw / 2f, midY - LABEL.capHeight() / 2f, WHITE, alpha, CENTER);
		return kw;
	}

	/** Horizontal band that fades out at both ends, used behind text instead of boxes. */
	public static void scrim(DrawContext ctx, int cx, int y0, int y1, int halfWidth, float alpha) {
		int feather = Math.max(8, halfWidth / 3);
		int core = halfWidth - feather;
		ctx.fill(cx - core, y0, cx + core, y1, argb(alpha, 0x000000));
		for (int i = 0; i < feather; i += 2) {
			float a = alpha * (1f - (i + 1f) / feather);
			ctx.fill(cx - core - i - 2, y0, cx - core - i, y1, argb(a, 0x000000));
			ctx.fill(cx + core + i, y0, cx + core + i + 2, y1, argb(a, 0x000000));
		}
	}

	/** Same as scrim, but fading out to the right from x0 (for left-anchored blocks). */
	public static void scrimLeft(DrawContext ctx, int x0, int y0, int y1, int width, float alpha) {
		int solid = width / 2;
		ctx.fill(x0, y0, x0 + solid, y1, argb(alpha, 0x000000));
		for (int i = 0; i < width - solid; i += 2) ctx.fill(x0 + solid + i, y0, x0 + solid + i + 2, y1, argb(alpha * (1f - (i + 1f) / (width - solid)), 0x000000));
	}

	/** Tape layer inside a cinematic (kept here so the cinematic package only needs this class). */
	public static void tapeHook(DrawContext ctx, int w, int h, double t, double stopAt) {
		boolean stopped = stopAt >= 0 && t >= stopAt;
		if (stopped && t - stopAt < 0.1) TapeOverlay.hit(1f);
		TapeOverlay.draw(ctx, w, h, stopped ? 0.6f : 0.3f, stopped);
	}
}
