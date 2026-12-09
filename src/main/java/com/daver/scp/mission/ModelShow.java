package com.daver.scp.mission;

import com.daver.scp.entity.CabinEntity;
import com.daver.scp.entity.HelicopterEntity;
import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.Scp096Entity;
import com.daver.scp.entity.SoldierEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Test only (the "models" test tour): every model of the mission set out in daylight on a flat snow platform built in the open
 * air high above the valley, with a list of camera spots, so stills show each model cleanly at the scale and light a player
 * sees. Nothing here runs in normal play. {@link #end} takes it all away again, the platform included.
 */
public final class ModelShow {
	private ModelShow() {}

	/** A camera spot: where the eye is, which way it looks, and a name for the still. */
	public record View(String name, double x, double y, double z, float yaw, float pitch) {}

	private static final List<Entity> shown = new ArrayList<>();
	private static final List<View> views = new ArrayList<>();
	private static final List<BlockPos> platform = new ArrayList<>();
	private static ServerPlayerEntity viewer;

	public static List<View> views() { return views; }

	public static void begin(ServerPlayerEntity p) {
		MissionController.stageForTest(p);
		ServerWorld w = p.getServerWorld();
		viewer = p;
		end();
		w.setTimeOfDay(6000);
		w.setWeather(24000, 0, false, false);
		p.changeGameMode(GameMode.SPECTATOR);
		views.clear();

		// a flat snow platform 61 x 27 in the open air, 30 blocks above the highest ground under it
		Vec3d o = MissionController.loc(-40, -126);
		int ox = (int) Math.floor(o.x), oz = (int) Math.floor(o.z), top = 0;
		for (int x = -30; x <= 30; x += 3) for (int z = -13; z <= 13; z += 3) top = Math.max(top, w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, ox + x, oz + z));
		int y = Math.min(top + 30, w.getTopY() - 12);
		BlockState snow = Blocks.SNOW_BLOCK.getDefaultState();
		for (int x = -30; x <= 30; x++) for (int z = -13; z <= 13; z++) {
			BlockPos bp = new BlockPos(ox + x, y, oz + z);
			if (!w.getBlockState(bp).isAir()) continue;   // only ever fills air, so end() can simply put the air back
			w.setBlockState(bp, snow, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
			platform.add(bp);
		}
		double fy = y + 1;

		// the cast in a row, a block and a half apart, facing south (towards the camera); 096 at the end
		String[] names = {"captain", "walker", "tommo", "dana", "player"};
		int[] variants = {SoldierEntity.CAPTAIN, SoldierEntity.WALKER, SoldierEntity.TOMMO, SoldierEntity.DANA, 4};
		double step = 1.7, x0 = ox - 22;
		for (int i = 0; i < names.length; i++) {
			SoldierEntity s = ModEntities.SOLDIER.create(w);
			s.setVariant(variants[i]);
			place(w, s, x0 + i * step, fy, oz + 0.5, 0f);
			views.add(new View("close_" + names[i], s.getX(), fy + 1.75, s.getZ() + 2.4, 180f, 8f));
		}
		Scp096Entity scp = ModEntities.SCP_096.create(w);
		scp.setScpState(1);
		double sx = x0 + names.length * step + 1.2;
		place(w, scp, sx, fy, oz + 0.5, 0f);
		double cx = x0 + names.length * step / 2 + 0.3, cz = oz + 0.5;
		views.add(0, new View("row_front", cx, fy + 1.7, cz + 8.5, 180f, 5f));
		views.add(1, new View("row_left", cx - 6.5, fy + 2.3, cz + 6.0, 180f + 47f, 10f));
		views.add(2, new View("row_right", cx + 6.5, fy + 2.3, cz + 6.0, 180f - 47f, 10f));
		views.add(3, new View("row_back", cx, fy + 1.9, cz - 7.5, 0f, 5f));
		views.add(new View("scp096_body", sx, fy + 1.5, cz + 4.4, 180f, 4f));
		views.add(new View("scp096_side", sx + 4.0, fy + 1.5, cz, 90f, 4f));
		views.add(new View("scp096_with_soldier", sx - 1.2, fy + 1.7, cz + 6.5, 180f, 2f));
		// 096 again, sitting (state 0) and running (state 2), a little apart, to judge the model in its two other main poses
		for (int st : new int[] {0, 2}) {
			Scp096Entity e = ModEntities.SCP_096.create(w);
			e.setScpState(st);
			double ex = sx + (st == 0 ? 3.5 : 6.5);
			place(w, e, ex, fy, cz, st == 0 ? 0f : 90f);
			views.add(new View(st == 0 ? "scp096_sitting" : "scp096_running", ex, fy + 1.4, cz + 4.0, 180f, 8f));
		}

		// the hikers' camera on the snow, lit, in front of the row
		var cam = Climax.cameraEntity(true);
		cam.refreshPositionAndAngles(cx, fy + 0.15, cz + 3.0, 0, 0);
		w.spawnEntity(cam); shown.add(cam);
		views.add(new View("camera_prop", cx, fy + 0.95, cz + 4.1, 180f, 40f));

		// the helicopter on the east half, and its cabin (ramp down) behind the row
		HelicopterEntity heli = ModEntities.HELICOPTER.create(w);
		heli.refreshPositionAndAngles(ox + 14, fy, oz + 0.5, 90f, 0);
		w.spawnEntity(heli); shown.add(heli);
		views.add(new View("heli_front", ox + 14 - 17, fy + 4, oz + 0.5 + 7, 248f, 6f));
		views.add(new View("heli_side", ox + 14, fy + 3.5, oz + 0.5 + 18, 180f, 4f));
		views.add(new View("heli_back", ox + 14 + 16, fy + 6, oz + 0.5 - 8, 63f, 12f));
		views.add(new View("heli_close", ox + 14 - 6, fy + 2.0, oz + 0.5 + 5.5, 225f, 2f));
		CabinEntity cabin = ModEntities.CABIN.create(w);
		cabin.setOpen(true);
		cabin.refreshPositionAndAngles(ox - 2, fy, oz - 7, 0f, 0);
		w.spawnEntity(cabin); shown.add(cabin);
		views.add(new View("cabin_outside", ox - 2 + 9, fy + 4, oz - 7 + 9, 135f, 14f));
		views.add(new View("cabin_inside", ox - 2, fy + 1.6, oz - 7 + 1.0, 90f, 8f));
		com.daver.scp.ScpMod.LOGGER.info("[models] staged {} things on a platform at y {}, {} views", shown.size(), y, views.size());
	}

	private static void place(ServerWorld w, Entity e, double x, double y, double z, float yaw) {
		if (e instanceof MobEntity m) { m.setAiDisabled(true); m.setPersistent(); }
		e.setNoGravity(true);
		e.refreshPositionAndAngles(x, y, z, yaw, 0);
		e.setHeadYaw(yaw); e.setBodyYaw(yaw);
		w.spawnEntity(e);
		shown.add(e);
	}

	/** Moves the viewer to a camera spot. */
	public static void view(int i) {
		if (viewer == null || i >= views.size()) return;
		View v = views.get(i);
		viewer.teleport(viewer.getServerWorld(), v.x(), v.y() - viewer.getStandingEyeHeight(), v.z(), v.yaw(), v.pitch());
	}

	/** Takes everything away again, the platform included. */
	public static void end() {
		for (Entity e : shown) if (!e.isRemoved()) e.discard();
		shown.clear();
		if (viewer != null) for (BlockPos bp : platform) viewer.getServerWorld().setBlockState(bp, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
		platform.clear();
	}
}
