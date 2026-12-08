package com.daver.scp.client;

import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Player settings for on-screen text, saved in the game's config folder. Changed with the /scp_ui command. */
public final class UiOptions {
	private UiOptions() {}

	/** Subtitle size multiplier: small 0.85, medium 1.0, large 1.25. */
	public static float subSize = 1.0f;
	/** Panel behind subtitles: 0 off, 1 normal, 2 dark. */
	public static int subBackground = 1;
	/** Show who is speaking, with an arrow when they are off screen. */
	public static boolean speakerNames = true;

	private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("scp_recovery_ui.properties"); }

	public static void load() {
		try {
			Path f = file();
			if (!Files.exists(f)) return;
			Properties p = new Properties();
			try (var in = Files.newInputStream(f)) { p.load(in); }
			subSize = Float.parseFloat(p.getProperty("subSize", "1.0"));
			subBackground = Integer.parseInt(p.getProperty("subBackground", "1"));
			speakerNames = Boolean.parseBoolean(p.getProperty("speakerNames", "true"));
		} catch (Exception ignored) { }
	}

	public static void save() {
		try {
			Properties p = new Properties();
			p.setProperty("subSize", Float.toString(subSize));
			p.setProperty("subBackground", Integer.toString(subBackground));
			p.setProperty("speakerNames", Boolean.toString(speakerNames));
			try (var out = Files.newOutputStream(file())) { p.store(out, "SCP: Recovery on-screen text settings"); }
		} catch (Exception ignored) { }
	}

	/** Registers /scp_ui: subtitles size small|medium|large, subtitles background off|normal|dark, subtitles names on|off. */
	public static void register() {
		load();
		net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, r) -> {
			var lit = net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("scp_ui");
			var sub = net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("subtitles");
			var size = net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("size");
			for (String[] o : new String[][] {{"small", "0.85"}, {"medium", "1.0"}, {"large", "1.25"}})
				size.then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal(o[0]).executes(c -> { subSize = Float.parseFloat(o[1]); save(); say(c.getSource(), "Subtitle size: " + o[0]); return 1; }));
			var bg = net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("background");
			String[] names = {"off", "normal", "dark"};
			for (int i = 0; i < 3; i++) { final int v = i; bg.then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal(names[i]).executes(c -> { subBackground = v; save(); say(c.getSource(), "Subtitle background: " + names[v]); return 1; })); }
			var nm = net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal("names");
			for (boolean on : new boolean[] {true, false})
				nm.then(net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal(on ? "on" : "off").executes(c -> { speakerNames = on; save(); say(c.getSource(), "Speaker names: " + (on ? "on" : "off")); return 1; }));
			d.register(lit.then(sub.then(size).then(bg).then(nm)));
		});
	}

	private static void say(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource s, String msg) { s.sendFeedback(net.minecraft.text.Text.literal(msg)); }
}
