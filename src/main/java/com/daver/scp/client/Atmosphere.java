package com.daver.scp.client;

import com.daver.scp.world.MountainHeight;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

/**
 * The cold-mountain look, done inside the mod (no shader pack, no Iris): height-aware mist, a sky that deepens with altitude,
 * and wind-driven blowing snow. Only active in the "SCP Mountains" world.
 */
public final class Atmosphere {
	private Atmosphere() {}

	private static long t = 0;

	/** 0..1 how hard it is storming (Mission 1 v2: whiteout at the drop, easing as the squad climbs). 0 = the normal look. */
	public static float storm = 0, stormTarget = 0;
	private static float stormRate = 1;

	/** Eases the storm to target (0..1) over the given number of ticks (0 = at once). */
	public static void setStorm(float target, int ticks) {
		stormTarget = Math.max(0, Math.min(1, target));
		stormRate = ticks <= 0 ? 1 : Math.max(1e-4f, Math.abs(stormTarget - storm) / ticks);
	}

	public static boolean active(ClientWorld w) {
		return w != null && w.getDimensionKey().getValue().getPath().equals("mountain") && w.getDimensionKey().getValue().getNamespace().equals("scp_recovery");
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(Atmosphere::tick);
	}

	/** 0..1: how strongly the wind is gusting right now (slow swells with short sharper bursts). */
	public static double gust() {
		double g = Math.sin(t / 61.0) * Math.sin(t / 23.0 + 1.3) + 0.35 * Math.sin(t / 9.0);
		return Math.max(0, Math.min(1, g * 0.9));
	}

	/** 0 high on the mountain, 1 deep in the valley: how thick the mist is at a camera height. */
	public static double mist(double camY) {
		return MountainHeight.smooth((MountainHeight.ST + 60 - camY) / 230.0);
	}

	/** 0 at the stage, 1 at the summits: how thin and deep-blue the sky is. */
	public static double altitude(double camY) {
		return MountainHeight.smooth((camY - (MountainHeight.ST - 20)) / 380.0);
	}

	/** The wind you hear: a steady loop whose loudness follows the gusts and rises with altitude. */
	private static final class WindSound extends net.minecraft.client.sound.MovingSoundInstance {
		WindSound() {
			super(net.minecraft.sound.SoundEvent.of(new net.minecraft.util.Identifier("scp_recovery", "wind_loop")), net.minecraft.sound.SoundCategory.AMBIENT, net.minecraft.util.math.random.Random.create());
			this.repeat = true; this.repeatDelay = 0; this.relative = true;
			this.attenuationType = net.minecraft.client.sound.SoundInstance.AttenuationType.NONE;
			this.volume = 0.05f; this.pitch = 0.9f;
		}
		@Override public void tick() {
			MinecraftClient mc = MinecraftClient.getInstance();
			if (mc.world == null || mc.player == null || !active(mc.world) || (MissionClient.skinOverride && storm < 0.05f)) { setDone(); return; }
			double g = gust(), alt = altitude(mc.player.getEyeY());
			float target = (float) (0.16 + 0.34 * g + 0.22 * alt + 0.5 * storm);
			this.volume += (target - this.volume) * 0.04f;       // eases, so gusts swell instead of jumping
			this.pitch = (float) (0.86 + 0.22 * g + 0.08 * alt);
		}
		@Override public boolean canPlay() { return true; }
	}
	private static WindSound wind = null;

	private static void tick(MinecraftClient mc) {
		if (storm != stormTarget) storm = storm < stormTarget ? Math.min(stormTarget, storm + stormRate) : Math.max(stormTarget, storm - stormRate);
		if (mc.world == null || mc.player == null || mc.isPaused() || !active(mc.world)) return;
		boolean inside = MissionClient.indoors;
		if ((!MissionClient.skinOverride || storm >= 0.05f) && (wind == null || wind.isDone())) { wind = new WindSound(); mc.getSoundManager().play(wind); }
		t++;
		Vec3d c = mc.player.getEyePos();
		double g = gust();
		double dirA = 0.35 + 0.25 * Math.sin(t / 400.0);                 // the wind slowly swings
		double speed = 0.10 + 0.06 * Math.sin(t / 150.0) + 0.42 * g + 0.3 * storm;
		double vx = Math.cos(dirA) * speed, vz = Math.sin(dirA) * speed;
		var rnd = mc.world.random;
		int n = inside || MissionClient.calm ? 0 : 5 + (int) (16 * g);
		// storm snow: spawned close around you so it reaches you before it melts, driven hard by the wind
		int ns = inside ? 0 : (int) (70 * storm);
		for (int i = 0; i < ns; i++) {
			double x = c.x - vx * 12 + (rnd.nextDouble() - 0.5) * 26, z = c.z - vz * 12 + (rnd.nextDouble() - 0.5) * 26, y = c.y + (rnd.nextDouble() - 0.3) * 9;
			mc.world.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, vx * 2.2, -0.04 - rnd.nextDouble() * 0.05, vz * 2.2);
		}
		for (int i = 0; i < n; i++) {
			double x = c.x - vx * 40 + (rnd.nextDouble() - 0.5) * 44, z = c.z - vz * 40 + (rnd.nextDouble() - 0.5) * 44;
			double y = c.y + (rnd.nextDouble() - 0.35) * 16;
			mc.world.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, vx * (0.8 + rnd.nextDouble() * 0.5), -0.015 - rnd.nextDouble() * 0.03, vz * (0.8 + rnd.nextDouble() * 0.5));
		}
	}
}
