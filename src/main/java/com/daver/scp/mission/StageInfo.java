package com.daver.scp.mission;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import java.nio.file.Files;
import java.nio.file.Path;

/** Where the stage's landing clearing is, remembered per world in a small text file. */
public final class StageInfo {
	public static int ox = 0, oz = 0;
	private StageInfo() {}

	private static Path file(MinecraftServer s) { return s.getSavePath(WorldSavePath.ROOT).resolve("scp_stage.txt"); }

	public static void load(MinecraftServer s) {
		ox = 0; oz = 0;
		try {
			Path f = file(s);
			if (Files.exists(f)) { String[] p = Files.readString(f).trim().split("\s+"); ox = Integer.parseInt(p[0]); oz = Integer.parseInt(p[1]); }
		} catch (Exception ignored) { }
	}

	public static void set(MinecraftServer s, int x, int z) {
		ox = x; oz = z;
		try { Files.writeString(file(s), x + " " + z); } catch (Exception ignored) { }
	}
}
