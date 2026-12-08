package com.daver.scp.client.entity;

import com.daver.scp.acting.Performer;
import com.daver.scp.acting.Pose;
import com.daver.scp.client.MissionClient;
import com.daver.scp.client.Stage;
import com.daver.scp.entity.CabinEntity;
import com.daver.scp.entity.SoldierEntity;
import com.daver.scp.film.CabinLayout;
import com.daver.scp.mission.Voices;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationProcessor;

import java.util.Set;
import java.util.WeakHashMap;

/**
 * Gathers what each soldier can see and hear (who is talking, how loud, how the line is directed) and lets the acting engine
 * (acting/Performer) pose the face and body over the animation.
 */
final class SoldierActing {
	private SoldierActing() {}

	/** What carries over between frames for one soldier: eased gaze, loudness and expression, and what they idle about. */
	private static final class State {
		float yaw, pitch, weight, loud, moodWeight; String mood = "neutral"; long last = 0; Vec3d idle = null; double idleUntil = 0;
		final java.util.Random random = new java.util.Random();
	}
	private static final WeakHashMap<SoldierEntity, State> states = new WeakHashMap<>();
	private static final double[] REACTS = {0.15, 0.45, 0.25, 0.35, 0.3};   // seconds each of them takes to look round
	/** Bones the body animation moves: acting is added to their angles. Every other bone is set outright. */
	private static final Set<String> ANIMATED = Set.of("head", "chest", "upperarm_l", "upperarm_r", "forearm_l");
	private static final float DEG = MathHelper.DEGREES_PER_RADIAN, RAD = MathHelper.RADIANS_PER_DEGREE;

	static void apply(SoldierEntity e, AnimationProcessor<SoldierEntity> bones) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.world == null) return;
		boolean paused = mc.isPaused();
		State s = states.computeIfAbsent(e, k -> new State());
		long nano = System.nanoTime();
		float dt = paused ? 0f : s.last == 0 ? 0.016f : Math.min(0.1f, (nano - s.last) / 1e9f);
		s.last = nano;

		Performer.Input in = new Performer.Input();
		int me = MathHelper.clamp(e.getVariant(), 0, 4);
		boolean seated = e.hasVehicle() || e.clientSeated;
		in.who = me; in.seated = seated;
		in.time = (Stage.now() % 3_600_000L) / 1000.0;
		in.mask = seated ? Stage.masked() : true;          // faces bare in the cabin, covered out in the cold
		in.turb = seated ? MissionClient.turb() : 0;

		Voices.Voice voice = Stage.voice();
		in.speaking = Stage.speaking(me);
		s.loud += (Stage.loudness(me) - s.loud) * ease(dt, 18);
		in.loud = s.loud;

		// ---- where to look
		Vec3d head = headOf(e), look = null;
		String told = seated ? Stage.look(me) : null;
		if (told != null) look = target(mc, e, told);
		if (look == null && voice != null && Stage.live(1.6)) {
			int who = Stage.speaker();
			if (who == me) look = Stage.addressee() == Stage.GROUP ? group(mc, e) : person(mc, Stage.addressee(), e);
			else if (Stage.time() > REACTS[me]) look = person(mc, who, e);
		}
		if (look == null && seated) look = idle(mc, e, s, in.time);
		float yaw = 0, pitch = 0;
		if (look != null) {
			Vec3d d = look.subtract(head);
			float to = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
			yaw = MathHelper.clamp(MathHelper.wrapDegrees(to - bodyYaw(e)), -95, 95);
			pitch = MathHelper.clamp((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))), -25, 35);
		}
		float k = ease(dt, 7);
		s.weight += ((look != null ? 1 : 0) - s.weight) * k;
		if (look != null) { s.yaw += (yaw - s.yaw) * k; s.pitch += (pitch - s.pitch) * k; }
		in.gazeYaw = s.yaw; in.gazePitch = s.pitch; in.gazeWeight = s.weight;

		// ---- face and gestures
		String mood = seated ? Stage.mood(me) : "neutral";
		boolean change = !mood.equals("neutral") && !mood.equals(s.mood);
		if (change) { s.mood = mood; s.moodWeight *= 0.4f; }
		s.moodWeight += ((mood.equals("neutral") ? 0 : 1) - s.moodWeight) * ease(dt, 6);
		in.mood = s.mood; in.moodWeight = s.moodWeight;
		if (seated) in.clips.addAll(Stage.gestures(me));

		// ---- pose: start from the animation's angles (in animation-file numbers), act, and write back
		Pose pose = new Pose();
		for (String n : ANIMATED) {
			CoreGeoBone b = bones.getBone(n);
			if (b == null) continue;
			float[] r = pose.get(n).rot; r[0] = -b.getRotX() * DEG; r[1] = -b.getRotY() * DEG; r[2] = b.getRotZ() * DEG;
		}
		Performer.perform(in, pose);
		for (String n : pose.names()) {
			CoreGeoBone b = bones.getBone(n);
			boolean animated = ANIMATED.contains(n);
			if (b == null) continue;
			Pose.Bone p = pose.get(n);
			b.setRotX(-p.rot[0] * RAD); b.setRotY(-p.rot[1] * RAD); b.setRotZ(p.rot[2] * RAD);
			b.setPosX(p.pos[0]); b.setPosY(p.pos[1]); b.setPosZ(p.pos[2]);
			if (!animated) { b.setScaleX(p.scale[0]); b.setScaleY(p.scale[1]); b.setScaleZ(p.scale[2]); b.setHidden(p.hidden); }
		}
	}

	private static float ease(float dt, float rate) { return 1 - (float) Math.exp(-dt * rate); }

	/** The way a seated soldier is drawn facing: their seat's way. */
	private static float bodyYaw(SoldierEntity e) { return e.getVehicle() instanceof LivingEntity seat ? seat.bodyYaw : e.bodyYaw; }

	private static Vec3d headOf(Entity e) {
		boolean seated = e instanceof SoldierEntity s && (s.hasVehicle() || s.clientSeated);
		return e instanceof SoldierEntity ? e.getPos().add(0, seated ? CabinLayout.HEAD_ABOVE : 1.62, 0) : e.getEyePos();
	}

	private static Vec3d person(MinecraftClient mc, int number, SoldierEntity me) {
		if (number < 0 || number > 4) return null;
		Entity who = Stage.soldier(mc, number);
		if (who == null && number == Stage.PLAYER) who = mc.player;
		return who == null || who == me ? null : headOf(who);
	}

	/** A direction's eye target: a name, their own hand, the floor, or the cockpit. */
	private static Vec3d target(MinecraftClient mc, SoldierEntity me, String told) {
		int who = com.daver.scp.acting.Direction.number(told);
		if (who >= 0) return person(mc, who, me);
		float yaw = bodyYaw(me);
		return switch (told) {
			case "DOWN" -> headOf(me).add(Vec3d.fromPolar(20, yaw));
			case "HAND" -> headOf(me).add(Vec3d.fromPolar(15, yaw - 14));
			case "COCKPIT" -> { CabinEntity c = cabin(mc, me); yield c == null ? null : c.getPos().add(-6.0, 2.2, 0); }
			default -> null;
		};
	}

	/** Nobody is talking to them: a look at a mate, the window across the aisle, or the floor, for a few seconds at a time. */
	private static Vec3d idle(MinecraftClient mc, SoldierEntity me, State s, double now) {
		if (now > s.idleUntil || now < s.idleUntil - 8) {
			s.idleUntil = now + 1.6 + s.random.nextDouble() * 2.8;
			int roll = s.random.nextInt(10);
			if (roll < 4) s.idle = person(mc, s.random.nextInt(5), me);
			else if (roll < 8) s.idle = headOf(me).add(Vec3d.fromPolar(-8 + s.random.nextFloat() * 14, bodyYaw(me) - 45 + s.random.nextFloat() * 90).multiply(3));
			else s.idle = headOf(me).add(Vec3d.fromPolar(30, bodyYaw(me) - 15 + s.random.nextFloat() * 30));
		}
		return s.idle;
	}

	private static CabinEntity cabin(MinecraftClient mc, Entity near) {
		for (CabinEntity c : mc.world.getEntitiesByClass(CabinEntity.class, near.getBoundingBox().expand(16), x -> true)) return c;
		return null;
	}

	/** The middle of everyone else, the player included: where you look when you speak to them all. */
	private static Vec3d group(MinecraftClient mc, SoldierEntity me) {
		Vec3d sum = mc.player.getEyePos(); int n = 1;
		for (int v = 0; v < 4; v++) {
			SoldierEntity other = Stage.soldier(mc, v);
			if (other != null && other != me) { sum = sum.add(headOf(other)); n++; }
		}
		return sum.multiply(1.0 / n);
	}
}
