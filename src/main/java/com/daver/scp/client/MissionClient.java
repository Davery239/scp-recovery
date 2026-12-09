package com.daver.scp.client;

import com.daver.scp.ScpMod;
import com.daver.scp.client.cinematic.CinematicScreen;
import com.daver.scp.client.cinematic.CinematicState;
import com.daver.scp.client.cinematic.Director;
import com.daver.scp.client.cinematic.MissionScenes;
import com.daver.scp.client.cinematic.Opening;
import com.daver.scp.client.cinematic.PostFx;
import com.daver.scp.item.ModItems;
import com.daver.scp.mission.MissionNet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundEvent;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

/** Client side of the mission: draws subtitles, hints, choices, fades; reads the look-down key and the number keys. */
public final class MissionClient {
	public static boolean skinOverride = false;
	/** Compass, heart rate and ammo: hidden until Walker hands over the rifle (subtitles and the REC clock stay). */
	private static boolean hudOn = true;
	/** Cabin turbulence 0..1: how hard the helicopter is being thrown about as the storm grows. */
	private static float turb = 0, turbTarget = 0;
	/** Inside the helicopter cabin: no snow falls around the player. */
	public static boolean indoors = false;
	/** 0 free, 1 no walking (can look), 2 no walking and the camera is held. */
	public static int freeze = 0;
	public static final Identifier SOLDIER_SKIN = new Identifier(ScpMod.MOD_ID, "textures/entity/soldier_player.png");

	/** One spoken line on screen. Older lines move up and fade out while the new one comes in, so they can still be read. */
	private static final class Cap { String who, text; boolean radio; int ticks, total, age; float slot = 0f; }
	private static final java.util.ArrayList<Cap> caps = new java.util.ArrayList<>();
	private static final int OLD_CAP_TICKS = 70;   // how long a replaced line lingers (3.5 s), fading out
	private static String hintText = ""; private static int hintTicks = 0;
	private static String objective = "";
	private static String[] choiceOpts = null; private static int choiceDefault = 2, choiceTicks = 0, choiceTotal = 0; private static String choicePrompt = "";
	private static float fade = 0f, fadeTarget = 0f, fadeStep = 0.05f;
	private static float white = 0f, whiteTarget = 0f, whiteStep = 0.05f;   // the same, to the white of the storm
	private static int comp = -1;
	private static boolean lift = false; private static int liftTicks = 0;
	private static boolean quiet = false;
	private static boolean nv = false;
	/** Hale's thoughts (the player character never speaks): italic, no name, above the subtitles. */
	private static String thought = ""; private static int thoughtTicks = 0, thoughtTotal = 0;
	/** Hiding (S9, S10): the picture darkens at the edges the further the player looks down. */
	private static boolean hiding = false;
	/** The player is hiding (S9 rocks, S10): the rifle is hugged low, out of the picture, so looking down shows the ground. */
	public static boolean hiding() { return hiding; }
	/** The wind has died (the turn, S7): no wind loop, no drifting snow. */
	public static boolean calm = false;
	private static int bumpTicks = -1;
	private static String[] cardLines = null; private static int cardTicks = 0, cardTotal = 0;
	private static long clockBase = 17 * 3600 + 46 * 60, clockStart = 0;
	private static float autoZoom = 0f; private static int autoZoomTicks = 0;
	private static float kick = 0f;
	// an eased turn of the view (used once, to point the player at the practice targets)
	private static final int FACE_TICKS = 24;
	private static int faceTicks = 0; private static float faceYaw = 0, facePitch = 0;
	private static final java.util.List<String[]> readout = new java.util.ArrayList<>();
	private static java.util.ArrayDeque<String> cineQueue = new java.util.ArrayDeque<>();
	private static boolean cineOpen = false;
	private static boolean sentChoice = false;
	private static net.minecraft.client.sound.PositionedSoundInstance windLoop = null;
	private static float zoom = 0f;
	private static final boolean[] numWas = new boolean[4];

	private MissionClient() {}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(MissionNet.UI, (client, handler, buf, sender) -> {
			String kind = buf.readString(); String text = buf.readString(); int a = buf.readInt(); int b = buf.readInt();
			client.execute(() -> onUi(client, kind, text, a, b));
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			// the project asks for a 60 fps cap
			if (mc.options.getMaxFps().getValue() > 60) { mc.options.getMaxFps().setValue(60); mc.options.write(); }
		});
		ClientTickEvents.END_CLIENT_TICK.register(MissionClient::tick);
		HudRenderCallback.EVENT.register(MissionClient::hud);
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> reset());
	}

	private static void reset() {
		Atmosphere.setStorm(0, 0);
		hudOn = true; turb = turbTarget = 0; indoors = false;
		skinOverride = false; freeze = 0; faceTicks = 0; Director.stop(); Stage.reset(); caps.clear(); hintTicks = 0; objective = ""; choiceOpts = null; fade = 0; fadeTarget = 0; white = 0; whiteTarget = 0;
		if (windLoop != null) { MinecraftClient.getInstance().getSoundManager().stop(windLoop); windLoop = null; }
		TapeOverlay.reset();
		clockBase = 17 * 3600 + 46 * 60; clockStart = 0;
		thought = ""; thoughtTicks = 0; hiding = false;
		comp = -1; nv = false; calm = false; lift = false; cineQueue.clear(); cineOpen = false; CinematicState.fovDelta = 0;
	}

	private static void send(String kind, int v) {
		if (!ClientPlayNetworking.canSend(MissionNet.IN)) return;
		PacketByteBuf buf = PacketByteBufs.create();
		buf.writeString(kind); buf.writeInt(v);
		ClientPlayNetworking.send(MissionNet.IN, buf);
	}

	/** How hard the helicopter is being thrown about, 0..1. */
	public static float turb() { return turb; }

	/** The helicopter drops: a thud and a hard shake that settles back to what the weather was doing. */
	public static void jolt() {
		turb = 1.6f; bumpTicks = 0;
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(new Identifier(ScpMod.MOD_ID, "boom")), 0.55f, 0.7f));
	}

	/** For the test recording: whether a decision is waiting for an answer, and answering it as the number key would. */
	public static boolean choosing() { return choiceOpts != null && choiceTicks > 0 && !sentChoice; }
	public static void autoAnswer(int n) { if (choosing()) { sentChoice = true; send("choice", n); choiceDefault = n; } }

	private static void onUi(MinecraftClient mc, String kind, String text, int a, int b) {
		switch (kind) {
			case "sub" -> {
				Cap c = new Cap(); int i = text.indexOf('|');
				c.who = i < 0 ? "" : text.substring(0, i); c.text = i < 0 ? text : text.substring(i + 1); c.ticks = a; c.total = a;
				c.radio = b == 1 || c.who.equals("OFFICER") || c.who.equals("RADIO") || c.text.startsWith("[static]");
				Stage.speak(c.who, c.text);
				if (c.radio) mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(new Identifier(ScpMod.MOD_ID, "radio_click")), 1.0f, 0.5f));
				// the lines already on screen step up and start fading; keep at most two old ones
				for (Cap o : caps) o.ticks = Math.min(o.ticks, OLD_CAP_TICKS);
				caps.add(c);
				while (caps.size() > 3) caps.remove(0);
			}
			case "hint" -> { hintText = text; hintTicks = a; }
			case "obj" -> objective = text;
			case "choice" -> {
				if (text.isEmpty()) { choiceOpts = null; return; }
				String[] parts = text.split("\\|");
				choicePrompt = parts[0]; choiceOpts = java.util.Arrays.copyOfRange(parts, 1, parts.length);
				choiceDefault = a; choiceTicks = b; choiceTotal = b; sentChoice = false;
				if (Director.active()) faceSpeaker(mc);   // back in your own eyes, turned to whoever is asking
			}
			case "fade" -> { fadeTarget = a / 100f; fadeStep = Math.abs(fadeTarget - fade) / Math.max(1, b); }
			case "white" -> { whiteTarget = a / 100f; whiteStep = Math.abs(whiteTarget - white) / Math.max(1, b); }
			case "ramp" -> Director.openRamp();
			case "freeze" -> freeze = a;
			case "shot" -> Director.call(text);
			case "film" -> {
				String[] at = text.split(",");
				if (at.length == 3) Director.start(new net.minecraft.util.math.BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2])));
				else Director.stop();
			}
			case "skin" -> {
				skinOverride = a == 1;
				if (a == 1) mc.options.getShowSubtitles().setValue(false);
				if (a == 1 && windLoop == null) {
					windLoop = new net.minecraft.client.sound.PositionedSoundInstance(new Identifier(ScpMod.MOD_ID, "wind_loop"), net.minecraft.sound.SoundCategory.MASTER, 0.35f, 1.0f,
						net.minecraft.util.math.random.Random.create(), true, 0, net.minecraft.client.sound.SoundInstance.AttenuationType.NONE, 0, 0, 0, true);
					mc.getSoundManager().play(windLoop);
				}
			}
			case "snd" -> {
				if (text.contains("scream") || text.startsWith("kill")) TapeOverlay.hit(1f); else if (text.contains("gargle") || text.contains("boom")) TapeOverlay.hit(0.5f);
				if (mc.getSoundManager() != null)
					mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(new Identifier(ScpMod.MOD_ID, text)), b / 100f, a / 100f));
			}
			case "quiet" -> quiet = a == 1;
			case "calm" -> {
				calm = a == 1;
				if (calm && windLoop != null) { mc.getSoundManager().stop(windLoop); windLoop = null; }
			}
			case "zoom" -> { autoZoom = a; autoZoomTicks = b; }
			case "card" -> {
				cardLines = text.split("[|]"); cardTicks = a; cardTotal = a;
				try { String[] t = cardLines[0].split(":"); clockBase = Integer.parseInt(t[0]) * 3600L + Integer.parseInt(t[1]) * 60L + Integer.parseInt(t[2]); clockStart = System.currentTimeMillis(); } catch (Exception ignored) { }
			}
			case "storm" -> Atmosphere.setStorm(a / 100f, b);
			case "hud" -> hudOn = a == 1;
			case "indoors" -> indoors = a == 1;
			case "turb" -> turbTarget = a / 100f;
			case "nv" -> { nv = a == 1; mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvent.of(new Identifier(ScpMod.MOD_ID, "radio_click")), a == 1 ? 0.6f : 0.4f, a == 1 ? 1.4f : 0.7f)); }
			case "kick" -> kick = a / 10f;
			case "face" -> {
				faceYaw = net.minecraft.util.math.MathHelper.wrapDegrees(a / 10f - mc.player.getYaw());
				facePitch = b / 10f - mc.player.getPitch();
				faceTicks = FACE_TICKS;
			}
			case "thought" -> { thought = text; thoughtTicks = a; thoughtTotal = a; }
			case "hide" -> hiding = a == 1;
			case "note" -> mc.setScreen(new IncidentNoteScreen(text, a));
			case "comp" -> comp = a;
			case "lift" -> { lift = a == 1; liftTicks = 0; }
			case "cine" -> { cineQueue.add(text); }
			case "flow" -> mc.setScreen(new FlowchartScreen(text.contains("bet=1")));
			case "reset" -> reset();
			case "tape" -> { TapeOverlay.start(); if (text.equals("ff")) TapeOverlay.fastForward(a, b); }
			default -> { }
		}
	}

	/** The mission's live lines inside a filmed cutscene (the incident): the newest two, in the film caption style above the bottom bar. */
	public static void drawLiveCaptions(DrawContext ctx, int w, int h, int bar) {
		float lift = 0;
		for (int k = caps.size() - 1; k >= Math.max(0, caps.size() - 2); k--) {
			Cap c = caps.get(k);
			float a = Math.min(1f, c.ticks / 10f) * Math.min(1f, c.age / 4f) * (k == caps.size() - 1 ? 1f : 0.85f);
			if (a > 0.02f) lift += Ui.filmCaption(ctx, w, h, bar, c.who, c.text, c.radio, a, lift);
		}
	}

	private static float smooth(float x) { return x * x * (3 - 2 * x); }

	/** Turns the player's view, eased, to whoever spoke last, keeping their face left of the middle (the answers go on the right). */
	private static void faceSpeaker(MinecraftClient mc) {
		var who = Stage.speaker() == Stage.PLAYER ? null : Stage.soldier(mc, Stage.speaker());
		if (who == null || mc.player == null) return;
		var d = who.getPos().add(0, com.daver.scp.film.CabinLayout.HEAD_ABOVE, 0).subtract(mc.player.getEyePos());
		faceYaw = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-d.x, d.z)) + 13f - mc.player.getYaw());
		facePitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))) - mc.player.getPitch();
		faceTicks = FACE_TICKS;
	}

	private static void tick(MinecraftClient mc) {
		if (mc.player == null) return;
		// On the mountain during the mission you step up whole blocks without jumping: the gully path climbs in one-block steps,
		// and a walk with the squad should not be 140 jumps. Normal Minecraft step height (0.6) everywhere else.
		// (1.25: a one-block rise plus a couple of loose snow layers on the upper side)
		float step = skinOverride && Atmosphere.active(mc.world) ? 1.25f : 0.6f;
		if (mc.player.getStepHeight() != step) mc.player.setStepHeight(step);
		if (faceTicks > 0 && !cineOpen && mc.currentScreen == null) {
			// added as differences, like the shake below, so mouse movement during the turn still counts
			float f0 = smooth((FACE_TICKS - faceTicks) / (float) FACE_TICKS), f1 = smooth((FACE_TICKS - faceTicks + 1) / (float) FACE_TICKS);
			mc.player.setYaw(mc.player.getYaw() + faceYaw * (f1 - f0));
			mc.player.setPitch(mc.player.getPitch() + facePitch * (f1 - f0));
			faceTicks--;
		}
		// cinematics queued by the mission
		if (cineOpen && !(mc.currentScreen instanceof CinematicScreen)) { cineOpen = false; send("cine_done", 1); }
		if (!cineOpen && !cineQueue.isEmpty() && mc.currentScreen == null) {
			String n = cineQueue.poll();
			cineOpen = true;
			mc.setScreen(new CinematicScreen(switch (n) { case "opening" -> Opening.build(); case "dying" -> MissionScenes.dying(); case "incident" -> MissionScenes.incident(); case "interrupted" -> MissionScenes.interrupted(); default -> MissionScenes.title(); }, false, 0, true));
		}
		if (skinOverride && !cineOpen && mc.currentScreen == null) {
			long tt = mc.world.getTime();
			double amp = (freeze > 0 ? 0.30 : 0.10) * (nv ? 0.6 : 1.0);
			double d = Math.sin(tt * 0.07) - Math.sin((tt - 1) * 0.07);
			double d2 = Math.sin(tt * 0.045 + 1) - Math.sin((tt - 1) * 0.045 + 1);
			mc.player.setPitch(mc.player.getPitch() + (float) (d * amp * 2.2));
			mc.player.setYaw(mc.player.getYaw() + (float) (d2 * amp * 1.6));
			// all of these are written as differences of a smooth function, so the view always returns to where the player is looking
			if (freeze == 1) {
				// inside the helicopter: rotor shudder, slow lurch, and a hard bump every few seconds
				java.util.function.DoubleUnaryOperator shake = x -> 0.075 * Math.sin(x * 2.9) + 0.05 * Math.sin(x * 4.7 + 1) + 0.35 * Math.sin(x * 0.19) + 0.012 * Math.sin(x * 11.0);
				turb += (turbTarget - turb) * 0.02f;
				float rough = 1f + 1.6f * turb;
				mc.player.setPitch(mc.player.getPitch() + rough * (float) (shake.applyAsDouble(tt) - shake.applyAsDouble(tt - 1)));
				mc.player.setYaw(mc.player.getYaw() + rough * (float) (0.5 * (shake.applyAsDouble(tt + 40) - shake.applyAsDouble(tt + 39))));
				if (tt % (115 - (int) (60 * turb)) == 20) bumpTicks = 0;
				if (bumpTicks >= 0 && bumpTicks < 40) {
					java.util.function.IntToDoubleFunction bump = k -> k < 0 ? 0 : 1.6 * Math.sin(Math.PI * k / 9.0) * Math.exp(-k / 9.0);
					mc.player.setPitch(mc.player.getPitch() + (1f + turb) * (float) (bump.applyAsDouble(bumpTicks) - bump.applyAsDouble(bumpTicks - 1)));
					bumpTicks++;
				}
			} else if (freeze == 0 && zoom > -20f) {
				// strong wind on the mountain: gusts that shove the view a little
				java.util.function.DoubleUnaryOperator gust = x -> Math.pow(Math.max(0, Math.sin(x * 0.021 + 0.7)), 6) * (0.8 * Math.sin(x * 0.55) + 0.4 * Math.sin(x * 1.3));
				mc.player.setYaw(mc.player.getYaw() + (float) (0.9 * (gust.applyAsDouble(tt) - gust.applyAsDouble(tt - 1))));
				mc.player.setPitch(mc.player.getPitch() + (float) (0.55 * (gust.applyAsDouble(tt + 90) - gust.applyAsDouble(tt + 89))));
			}
		}
		if (kick > 0.05f) { mc.player.setPitch(mc.player.getPitch() - kick * 0.5f); kick *= 0.5f; } else kick = 0;
		if (cardTicks > 0) cardTicks--;
		for (Cap c : caps) { c.ticks--; c.age++; }
		caps.removeIf(c -> c.ticks <= 0);
		if (hintTicks > 0) hintTicks--;
		if (thoughtTicks > 0) thoughtTicks--;
		if (fade < fadeTarget) fade = Math.min(fadeTarget, fade + fadeStep); else if (fade > fadeTarget) fade = Math.max(fadeTarget, fade - fadeStep);
		if (white < whiteTarget) white = Math.min(whiteTarget, white + whiteStep); else if (white > whiteTarget) white = Math.max(whiteTarget, white - whiteStep);

		// Looking down is done with the mouse (there is no key). During the head-lift the head creeps up by itself after a short
		// grace period, in uneven pulls, and the player holds it down by pulling the mouse back down.
		if (lift && freeze >= 2 && mc.currentScreen == null && !cineOpen) {
			liftTicks++;
			if (liftTicks > 40) {
				double pull = 0.22 + 0.12 * Math.max(0, Math.sin(liftTicks * 0.09)) + Math.min(0.2, (liftTicks - 40) / 1200.0);
				mc.player.setPitch(mc.player.getPitch() - (float) pull);
			}
		}
		if (comp >= 0) PostFx.setDazed(mc, 0.3f + 0.6f * (1f - comp / 100f));
		else if (!cineOpen && mc.currentScreen == null && skinOverride) PostFx.setDazed(mc, 0f);

		// choice keys 1..3
		if (choiceOpts != null) {
			choiceTicks--;
			long w = mc.getWindow().getHandle();
			for (int i = 0; i < 3 && i < choiceOpts.length; i++) {
				boolean down = InputUtil.isKeyPressed(w, GLFW.GLFW_KEY_1 + i);
				if (down && !numWas[i] && !sentChoice) { sentChoice = true; send("choice", i + 1); choiceDefault = i + 1; }
				numWas[i] = down;
			}
			if (choiceTicks < -20) choiceOpts = null;
		}
		// rifle zoom while sneaking with the rifle in hand
		boolean scope = false;   // aiming is done down the rifle's red-dot sight now (client/gun/GunClient)
		if (autoZoomTicks > 0) autoZoomTicks--;
		zoom = MathHelper.lerp(0.1f, zoom, autoZoomTicks > 0 ? -autoZoom : (scope ? -42f : 0f));
		if (!cineOpen && !(mc.currentScreen instanceof CinematicScreen) && !Director.active()) CinematicState.fovDelta = Math.abs(zoom) < 0.2 ? 0 : zoom;
	}

	private static int alpha(float a) { return ((int) (MathHelper.clamp(a, 0f, 1f) * 255)) << 24; }

	// ------------------------------------------------------------------ HUD (shooter style: Oswald font, no boxes, thin rules)
	private static String lastObjective = ""; private static long objectiveAt = 0;
	private static float bpm = 76f;
	private static final int M = 16;   // screen margin

	private static int speakerColor(String who, boolean radio) { return Ui.speakerColor(who, radio); }

	private static java.util.List<String> wrap(String s, Ui.Font f, float maxW) { return Ui.wrap(s, f, maxW); }

	/** A larger key cap for hints: a thin outline round the key name. Returns its width. */
	private static int keycapBig(DrawContext ctx, String key, float x, float midY, float alpha) {
		int kw = Math.max(14, Math.round(Ui.width(key, Ui.LABEL)) + 10), kh = 15;
		int x0 = Math.round(x), y0 = Math.round(midY - kh / 2f);
		ctx.fill(x0, y0, x0 + kw, y0 + kh, Ui.argb(alpha * 0.35f, 0x000000));
		Ui.frame(ctx, x0, y0, x0 + kw, y0 + kh, Ui.argb(alpha * 0.95f, Ui.WHITE));
		Ui.text(ctx, key, Ui.LABEL, x0 + kw / 2f, midY - Ui.LABEL.capHeight() / 2f, Ui.WHITE, alpha, Ui.CENTER);
		return kw;
	}

	/** Degrees to the right of where the player is looking, for the soldier who is speaking; NaN for radio and for unknown speakers. */
	private static float speakerDirection(MinecraftClient mc, String who, boolean radio) {
		if (radio || mc.player == null || mc.world == null) return Float.NaN;
		int variant = switch (who) { case "CAPTAIN" -> 0; case "WALKER" -> 1; case "TOMMO" -> 2; case "DANA" -> 3; default -> -1; };
		if (variant < 0) return Float.NaN;
		for (var e : mc.world.getEntitiesByClass(com.daver.scp.entity.SoldierEntity.class, mc.player.getBoundingBox().expand(80), s -> s.getVariant() == variant)) {
			double dx = e.getX() - mc.player.getX(), dz = e.getZ() - mc.player.getZ();
			double bearing = Math.toDegrees(Math.atan2(-dx, dz));   // minecraft yaw of the direction to the speaker
			return MathHelper.wrapDegrees((float) (MathHelper.wrapDegrees(mc.player.getYaw() - bearing) * -1));
		}
		return Float.NaN;
	}

	private static void hud(DrawContext ctx, float delta) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null || mc.currentScreen instanceof CinematicScreen) return;
		int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
		long ms = System.currentTimeMillis();
		boolean scoped = false;   // the old scope overlay is unused: aiming is down the rifle's own sight, and a story zoom must not look like a scope

		// ---- full-screen layers first, so all text sits on top of them
		if (skinOverride && freeze != 99) {
			com.mojang.blaze3d.systems.RenderSystem.enableBlend();
			ctx.setShaderColor(1f, 1f, 1f, 0.38f);
			ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/vignette.png"), 0, 0, w, h, 0, 0, 256, 256, 256, 256);
			int q = (int) ((mc.world == null ? 0 : mc.world.getTime()) / 2 % 4);
			ctx.setShaderColor(1f, 1f, 1f, 0.03f);
			ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/grain.png"), 0, 0, w, h, (q % 2) * 128, (q / 2) * 128, 128, 128, 256, 256);
			ctx.setShaderColor(1f, 1f, 1f, 1f);
		}
		// the tape picture effects (scanlines, tearing, noise) go on the picture, underneath all text so words stay clean
		if (skinOverride) TapeOverlay.draw(ctx, w, h, comp >= 0 ? 0.35f + 0.5f * (1f - comp / 100f) : quiet ? 0.45f : lift ? 0.3f : 0.04f, false, false);
		if (hiding) {
			// eyes down: the edges close in the further you look at the ground (nothing is hidden: it is a feeling, not a blindfold)
			float down = MathHelper.clamp((mc.player.getPitch() - 35f) / 40f, 0f, 1f);
			if (down > 0.01f) {
				com.mojang.blaze3d.systems.RenderSystem.enableBlend();
				ctx.setShaderColor(1f, 1f, 1f, 0.85f * down);
				ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/vignette.png"), 0, 0, w, h, 0, 0, 256, 256, 256, 256);
				ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/vignette.png"), 0, 0, w, h, 0, 0, 256, 256, 256, 256);
				ctx.setShaderColor(1f, 1f, 1f, 1f);
				ctx.fill(0, 0, w, h, Ui.argb(0.22f * down, 0x000000));
			}
		}
		if (scoped) {
			com.mojang.blaze3d.systems.RenderSystem.enableBlend();
			ctx.setShaderColor(1f, 1f, 1f, 0.9f);
			ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/vignette.png"), 0, 0, w, h, 0, 0, 256, 256, 256, 256);
			ctx.setShaderColor(1f, 1f, 1f, 1f);
			int cx = w / 2, cy = h / 2;
			ctx.fill(cx - 70, cy, cx - 6, cy + 1, 0xCC000000); ctx.fill(cx + 6, cy, cx + 70, cy + 1, 0xCC000000);
			ctx.fill(cx, cy - 70, cx + 1, cy - 6, 0xCC000000); ctx.fill(cx, cy + 6, cx + 1, cy + 70, 0xCC000000);
			for (int i = 1; i <= 4; i++) { ctx.fill(cx - 6 - i * 12, cy - 2, cx - 5 - i * 12, cy + 3, 0xCC000000); ctx.fill(cx + 5 + i * 12, cy - 2, cx + 6 + i * 12, cy + 3, 0xCC000000); }
			ctx.fill(cx, cy, cx + 1, cy + 1, 0xFFD8412C);
		}
		if (nv) {
			ctx.fill(0, 0, w, h, 0x3300E0A0);
			com.mojang.blaze3d.systems.RenderSystem.enableBlend();
			ctx.setShaderColor(1f, 1f, 1f, 0.8f);
			ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/vignette.png"), 0, 0, w, h, 0, 0, 256, 256, 256, 256);
			ctx.drawTexture(new Identifier(ScpMod.MOD_ID, "textures/gui/cine/nv_mask.png"), 0, 0, w, h, 0, 0, 1024, 576, 1024, 576);
			ctx.setShaderColor(1f, 1f, 1f, 1f);
			for (int yy = 0; yy < h; yy += 3) ctx.fill(0, yy, w, yy + 1, 0x14000000);
			long tk = mc.world == null ? 0 : mc.world.getTime();
			Ui.text(ctx, "NVG", Ui.LABEL, M + 2, h - 26, Ui.TEAL, 1f, Ui.LEFT, 1.5f);
			Ui.text(ctx, "GAIN 3.2", Ui.LABEL, M + 24, h - 26, Ui.TEAL, 0.6f, Ui.LEFT, 1f);
			Ui.text(ctx, "BAT " + (91 - (int) ((ms / 20000) % 8)) + "%", Ui.LABEL, w - M - 2, h - 26, Ui.TEAL, 1f, Ui.RIGHT, 1f);
			// steadiness: the bar shrinks when you move
			float steady = MathHelper.clamp(1f - (float) (mc.player.getVelocity().horizontalLength() * 6) - (float) (Math.abs(Math.sin(tk * 0.07)) * 0.08), 0.05f, 1f);
			Ui.text(ctx, "STEADY", Ui.LABEL, M + 2, h / 2f - 50, Ui.TEAL, 0.9f, Ui.LEFT, 1.2f);
			ctx.fill(M + 2, h / 2 - 40, M + 4, h / 2 + 40, Ui.argb(0.25f, Ui.TEAL));
			ctx.fill(M + 2, h / 2 + 40 - (int) (80 * steady), M + 4, h / 2 + 40, Ui.argb(1f, Ui.TEAL));
		}

		if (white > 0.001f) ctx.fill(0, 0, w, h, Ui.argb(white, 0xE9EEF4));   // under the black bars and the words
		Director.drawBars(ctx);

		if (skinOverride && hudOn) {
			// ---- compass tape, top centre: ticks every 15 degrees, letters every 45, heading number under the red notch
			float yaw = MathHelper.wrapDegrees(mc.player.getYaw() + 180f);   // 0 = north
			int cx = w / 2, ty = 14; float span = 75f, ppd = 1.35f;
			String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
			for (int deg = 0; deg < 360; deg += 15) {
				float d = MathHelper.wrapDegrees(deg - yaw);
				if (Math.abs(d) > span) continue;
				float a = 1f - (Math.abs(d) / span) * (Math.abs(d) / span);
				int x = cx + Math.round(d * ppd);
				if (deg % 45 == 0) {
					boolean card = deg % 90 == 0;
					Ui.text(ctx, dirs[deg / 45], card ? Ui.HEAD : Ui.LABEL, x, card ? ty - 1 : ty + 1, card ? Ui.WHITE : Ui.DIM, a * (card ? 1f : 0.9f), Ui.CENTER);
				} else ctx.fill(x, ty + 2, x + 1, ty + 6, Ui.argb(a * 0.55f, Ui.WHITE));
			}
			ctx.fill(cx - 100, ty + 10, cx + 100, ty + 11, Ui.argb(0.18f, Ui.WHITE));
			ctx.fill(cx, ty + 8, cx + 1, ty + 13, Ui.argb(1f, Ui.RED));
			Ui.text(ctx, String.format("%03d", (int) ((yaw + 360f) % 360f)), Ui.LABEL, cx + 0.5f, ty + 16, Ui.WHITE, 0.85f, Ui.CENTER, 1f);

		}
		if (skinOverride) {
			// ---- REC clock, top right
			if (clockStart == 0) clockStart = ms;   // the camera clock starts when the footage starts
			long secs = clockBase + (ms - clockStart) / 1000;
			String clk = String.format("%02d:%02d:%02d", (secs / 3600) % 24, (secs / 60) % 60, secs % 60);
			float cw = Ui.text(ctx, clk, Ui.LABEL, w - M, 14, Ui.WHITE, 0.9f, Ui.RIGHT, 1f);
			float rx = w - M - cw - 10;
			Ui.text(ctx, "REC", Ui.LABEL, rx, 14, Ui.RED, 1f, Ui.RIGHT, 1.5f);
			if ((ms / 600) % 2 == 0) { int dx = Math.round(rx - Ui.width("REC", Ui.LABEL, 1.5f) - 8); ctx.fill(dx, 14, dx + 4, 19, Ui.argb(1f, Ui.RED)); }

		}
		if (skinOverride && hudOn) {
			// ---- vitals, bottom left: callsign and a live heart rate that climbs with the fear
			float want = comp >= 0 ? 150f + (100 - comp) * 0.35f : quiet ? 128f : lift ? 140f : nv ? 92f : freeze == 1 ? 96f : 78f;
			bpm += (want - bpm) * 0.004f;
			Ui.text(ctx, "ZULU 9-A", Ui.LABEL, M, h - 50, Ui.DIM, 0.95f, Ui.LEFT, 1.5f);
			Ui.text(ctx, "FOUR", Ui.LABEL, M + Ui.width("ZULU 9-A", Ui.LABEL, 1.5f) + 8, h - 50, Ui.WHITE, 0.95f, Ui.LEFT, 1.5f);
			int hr = Math.round(bpm);
			float bw2 = Ui.text(ctx, String.valueOf(hr), Ui.HEAD, M, h - 38, hr > 120 ? Ui.RED : Ui.WHITE, 1f, Ui.LEFT);
			Ui.text(ctx, "BPM", Ui.LABEL, M + bw2 + 4, h - 35, Ui.DIM, 0.9f, Ui.LEFT, 1f);
			// heart trace: one continuous angled line, newest beat on the right, fading out to the left
			int ex = M + Math.round(bw2) + 28, ey = h - 34, ew = 54, n = ew * 3;
			float[] lx = new float[n + 1], ly = new float[n + 1], la = new float[n + 1];
			for (int i = 0; i <= n; i++) {
				double s = ms / 1000.0 - (n - i) / 54.0;                                      // the moment this point was recorded
				// real hearts are not metronomes: the rate drifts with breathing, and every beat has its own size
				double ph = s * bpm / 60.0 + 0.09 * Math.sin(s * 0.85) + 0.04 * Math.sin(s * 2.3 + 1.1);
				double beat = Math.floor(ph), p = ph - beat;
				double hs = Math.sin(beat * 12.9898 + 4.1) * 43758.5453; hs -= Math.floor(hs);   // stable random 0..1 per beat
				double amp = (hs < 0.07 ? 0.45 : 0.78 + 0.5 * hs) * (hr > 120 ? 1.1 : 1.0);   // now and then a weak beat
				double v = p < 0.05 ? -Math.sin(p / 0.05 * Math.PI) * 6.5 * amp                       // R spike
					: p < 0.09 ? Math.sin((p - 0.05) / 0.04 * Math.PI) * 2.5 * amp                     // S dip
					: p > 0.30 && p < 0.44 ? -Math.sin((p - 0.30) / 0.14 * Math.PI) * 1.6 * (0.7 + 0.6 * hs)   // T wave
					: p > 0.88 ? -Math.sin((p - 0.88) / 0.12 * Math.PI) * 0.7 * amp : 0;           // small P wave before the next beat
				v += Math.sin(s * 1.5) * 0.9 + Math.sin(s * 19.0) * 0.12;                          // baseline sway and a little tremor
				lx[i] = ex + i / 3f; ly[i] = ey + (float) v; la[i] = 0.15f + 0.85f * i / n;
			}
			Ui.polyline(ctx, lx, ly, la, hr > 120 ? Ui.RED : Ui.WHITE, 1.6f, 4f);

			// ---- weapon, bottom right: big round count, magazine pips, fire mode
			var held = mc.player.getMainHandStack();
			if (held.isOf(ModItems.RIFLE)) {
				int ammo = com.daver.scp.client.gun.GunClient.displayAmmo(held), mag = com.daver.scp.item.RifleItem.MAG;
				int col = ammo <= 5 ? Ui.RED : Ui.WHITE;
				float magW = Ui.text(ctx, "/ " + mag, Ui.LABEL, w - M, h - 45, Ui.DIM, 0.9f, Ui.RIGHT, 1f);
				Ui.text(ctx, String.format("%02d", ammo), Ui.NUM, w - M - magW - 5, h - 52, col, 1f, Ui.RIGHT);
				Ui.text(ctx, "M4 CARBINE", Ui.LABEL, w - M, h - 66, Ui.DIM, 0.9f, Ui.RIGHT, 1.5f);
				Ui.text(ctx, "AUTO", Ui.LABEL, w - M, h - 33, Ui.WHITE, 0.8f, Ui.RIGHT, 1.5f);
				for (int i = 0; i < mag; i++) {
					int px = w - M - 40 - (mag - 1 - i) * 3;
					ctx.fill(px, h - 33, px + 2, h - 26, i < ammo ? Ui.argb(0.95f, col) : Ui.argb(0.18f, Ui.WHITE));
				}
				// own crosshair: four short ticks and a dot (the game's own crosshair is hidden)
				if (!scoped && mc.currentScreen == null) {
					com.daver.scp.client.gun.GunClient.drawCrosshair(ctx, w, h);   // thin, smooth, opens when moving or firing
				}
			}
		}

		// ---- objective, top left: red tick, small label, the order itself; flashes "UPDATED" when it changes
		if (!objective.equals(lastObjective)) { lastObjective = objective; objectiveAt = ms; }
		if (!objective.isEmpty()) {
			float age = (ms - objectiveAt) / 1000f;
			float a = MathHelper.clamp(age / 0.4f, 0f, 1f);
			float slide = (1f - a) * 12f;
			int oy = 20;   // below the tape readout
			Ui.scrimLeft(ctx, 0, 8 + oy, 42 + oy, 150 + (int) Ui.width(objective, Ui.HEAD), 0.35f * a);
			ctx.fill(M, 14 + oy, M + 2, 36 + oy, Ui.argb(a, Ui.RED));
			Ui.text(ctx, age < 3f && ((int) (age * 3)) % 2 == 0 ? "OBJECTIVE UPDATED" : "OBJECTIVE", Ui.LABEL, M + 8 - slide, 15 + oy, Ui.RED, a, Ui.LEFT, 1.5f);
			Ui.text(ctx, objective, Ui.HEAD, M + 8 - slide, 25 + oy, Ui.WHITE, a, Ui.LEFT);
		}

		// ---- event card: a small footage-metadata card under the objective (never over the action): time, title, one line
		if (cardTicks > 0 && cardLines != null && cardLines.length >= 3) {
			float a = Math.min(1f, Math.min(cardTicks / 14f, (cardTotal - cardTicks) / 14f + 0.001f));
			float slide = (1f - Math.min(1f, (cardTotal - cardTicks) / 14f)) * 14f;
			String title = Ui.sentence(cardLines[1]), line = Ui.sentence(cardLines[2]);
			int cx0 = M + Math.round(-slide), cy0 = (objective.isEmpty() ? 44 : 84);
			int cw = Math.round(Math.max(Ui.width(title, Ui.CARD), Ui.width(line, Ui.BODY))) + 28;
			ctx.fill(cx0, cy0, cx0 + cw, cy0 + 56, Ui.argb(0.62f * a, 0x05070A));
			ctx.fill(cx0, cy0, cx0 + 3, cy0 + 56, Ui.argb(a, Ui.TEAL));
			Ui.text(ctx, cardLines[0], Ui.LABEL, cx0 + 14, cy0 + 8, Ui.DIM, a, Ui.LEFT, 1f);
			Ui.text(ctx, title, Ui.CARD, cx0 + 14, cy0 + 19, Ui.WHITE, a, Ui.LEFT);
			Ui.text(ctx, line, Ui.BODY, cx0 + 14, cy0 + 40, 0xD6D3CB, a, Ui.LEFT);
		}

		// ---- captions, lower third: the newest line in its panel, older lines stacked above it and fading
		boolean film = Director.filming();
		float captionTop = h - 66f;
		if (!caps.isEmpty()) {
			boolean deciding = choiceOpts != null && choiceTicks > 0;
			float bottom = h - 66f;
			float lift = 0;   // filming: a second voice still talking sits just above the first
			for (int k = caps.size() - 1; k >= (film ? Math.max(0, caps.size() - 2) : 0); k--) {
				Cap c = caps.get(k);
				boolean newest = k == caps.size() - 1;
				float blockH = Ui.captionBlockHeight(w, h, c.who, c.text, c.radio);
				if (!newest && deciding) { bottom -= blockH + 6; continue; }   // keep the decision readable
				float a = Math.min(1f, c.ticks / 10f) * Math.min(1f, c.age / 4f);
				if (!newest) a *= film ? 0.85f : 0.55f * Math.min(1f, c.ticks / (float) OLD_CAP_TICKS + 0.3f);
				if (film) { if (a > 0.02f) lift += Ui.filmCaption(ctx, w, h, Director.barHeight(w, h), c.who, c.text, c.radio, a, lift); }
				else if (a > 0.02f) captionTop = Ui.caption(ctx, w, h, bottom, c.who, c.text, c.radio, a, speakerDirection(mc, c.who, c.radio));
				bottom -= blockH + 6;
			}
		}

		// ---- hints sit just above the captions (or at a fixed height when nothing is being said). Key names become key caps.
		if (hintTicks > 0 && !hintText.isEmpty()) {
			float a = Math.min(1f, hintTicks / 8f);
			java.util.Set<String> keys = java.util.Set.of("CTRL", "SHIFT", "SPACE", "ALT", "TAB", "ESC", "R", "C", "E", "F", "Q", "W", "A", "S", "D", "1", "2", "3");
			String[] rawWords = hintText.replace("[", "").replace("]", "").split(" ");
			String[] words = Ui.sentence(hintText.replace("[", "").replace("]", "")).split(" ");
			java.util.List<String> parts = new java.util.ArrayList<>();   // a leading NUL marks a key cap, anything else is plain words
			StringBuilder run = new StringBuilder();
			for (int i = 0; i < rawWords.length; i++) {
				if (keys.contains(rawWords[i])) { if (run.length() > 0) { parts.add(run.toString()); run.setLength(0); } parts.add(" " + rawWords[i]); }
				else { if (run.length() > 0) run.append(' '); run.append(words[i]); }
			}
			if (run.length() > 0) parts.add(run.toString());
			float total = 0;
			for (String p : parts) total += p.startsWith(" ") ? Math.max(14, Ui.width(p.substring(1), Ui.LABEL) + 10) + 8 : Ui.width(p, Ui.SUB) + 8;
			total -= 8;
			float hy = (caps.isEmpty() ? h - 90f : captionTop - 22f);
			int px0 = Math.round(w / 2f - total / 2f - 14), px1 = Math.round(w / 2f + total / 2f + 14);
			ctx.fill(px0, Math.round(hy - 15), px1, Math.round(hy + 15), Ui.argb(0.62f * a, 0x05070A));
			float x = w / 2f - total / 2f;
			for (String p : parts) {
				if (p.startsWith(" ")) x += keycapBig(ctx, p.substring(1), x, hy, a) + 8;
				else x += Ui.text(ctx, p, Ui.SUB, x, hy - Ui.SUB.capHeight() / 2f, Ui.WHITE, a, Ui.LEFT) + 8;
			}
		}

		// ---- Hale's thought: italic, no name, no panel, in the middle of the screen above the subtitles. It is inside his head,
		// so it must never look like a line someone says.
		if (thoughtTicks > 0 && !thought.isEmpty()) {
			float a = Math.min(1f, thoughtTicks / 12f) * Math.min(1f, (thoughtTotal - thoughtTicks) / 6f + 0.05f);
			float ty = (caps.isEmpty() ? h - 104f : captionTop - 34f) - (hintTicks > 0 ? 30f : 0f);
			var txt = net.minecraft.text.Text.literal(thought).setStyle(net.minecraft.text.Style.EMPTY.withFont(Ui.SUB.id()).withItalic(true));
			int tw = mc.textRenderer.getWidth(txt);
			Ui.scrim(ctx, w / 2, Math.round(ty - 8), Math.round(ty + 16), tw / 2 + 40, 0.45f * a);
			ctx.drawText(mc.textRenderer, txt, w / 2 - tw / 2, Math.round(ty), Ui.argb(a, 0xE6E2D8), true);
		}

		// ---- decision: red label, the question, a draining line, numbered answers
		if (choiceOpts != null && choiceTicks > 0) {
			// drawn in a scaled space so the panel follows the screen size like the subtitles do (it used to be fixed and small)
			float pk = Ui.panelScale(h);
			int vw = Math.round(w / pk), vh = Math.round(h / pk);
			ctx.getMatrices().push();
			ctx.getMatrices().scale(pk, pk, 1f);
			float fa = Math.min(1f, (choiceTotal - choiceTicks + 1) / 6f);
			java.util.List<String> q = choicePrompt.isEmpty() ? java.util.List.of() : wrap(choicePrompt, Ui.HEAD, Math.min(300, vw - 120));
			float pw = 0; for (String l : q) pw = Math.max(pw, Ui.width(l, Ui.HEAD));
			for (String o : choiceOpts) pw = Math.max(pw, Ui.width(o, Ui.HEAD) + 22);
			pw = Math.max(pw, 180);
			float ph = 14 + q.size() * 14 + 12 + choiceOpts.length * 20;
			float mid = Director.active() ? vw * 0.70f : vw / 2f;   // in a filmed scene: beside whoever is asking, never over their face
			float x0 = mid - pw / 2f, y0 = Math.max(objective.isEmpty() ? 40 : 70, vh / 2f - ph / 2f - 30);   // stay below the objective
			Ui.scrim(ctx, Math.round(mid), Math.round(y0 - 12), Math.round(y0 + ph + 8), (int) (pw / 2 + 50), 0.75f * fa);
			ctx.fill(Math.round(x0), Math.round(y0), Math.round(x0) + 2, Math.round(y0) + 7, Ui.argb(fa, Ui.RED));
			Ui.text(ctx, "DECISION", Ui.LABEL, x0 + 6, y0 + 1, Ui.RED, fa, Ui.LEFT, 2f);
			float y = y0 + 14;
			for (String l : q) { Ui.text(ctx, l, Ui.HEAD, x0, y, Ui.WHITE, fa, Ui.LEFT); y += 14; }
			float f = MathHelper.clamp(choiceTicks / (float) Math.max(1, choiceTotal), 0f, 1f);
			ctx.fill(Math.round(x0), Math.round(y + 1), Math.round(x0 + pw), Math.round(y + 2), Ui.argb(0.18f * fa, Ui.WHITE));
			ctx.fill(Math.round(x0), Math.round(y + 1), Math.round(x0 + pw * f), Math.round(y + 2), Ui.argb(0.9f * fa, f < 0.3f ? Ui.RED : Ui.WHITE));
			y += 10;
			for (int i = 0; i < choiceOpts.length; i++) {
				boolean sel = (i + 1) == choiceDefault;
				float oa = fa * (sentChoice && !sel ? 0.3f : 1f);
				if (sel) ctx.fill(Math.round(x0 - 6), Math.round(y - 3), Math.round(x0 - 4), Math.round(y + 9), Ui.argb(fa, Ui.RED));
				Ui.keycap(ctx, String.valueOf(i + 1), x0, y + 3, oa * (sel ? 1f : 0.7f));
				Ui.text(ctx, choiceOpts[i], Ui.HEAD, x0 + 17, y - 1, Ui.WHITE, oa * (sel ? 1f : 0.85f), Ui.LEFT);
				y += 20;
			}
			ctx.getMatrices().pop();
		}

		// ---- composure during the head-lift
		if (comp >= 0) {
			int bw = 160, x = w / 2 - bw / 2, y = h - 40;
			Ui.text(ctx, "COMPOSURE", Ui.LABEL, w / 2f, y - 11, comp < 30 ? Ui.RED : Ui.WHITE, 0.9f, Ui.CENTER, 2f);
			ctx.fill(x, y, x + bw, y + 2, Ui.argb(0.2f, Ui.WHITE));
			ctx.fill(w / 2 - (int) (bw / 2 * comp / 100f), y, w / 2 + (int) (bw / 2 * comp / 100f), y + 2, Ui.argb(1f, Ui.RED));
		}
		if (fade > 0.001f) ctx.fill(0, 0, w, h, alpha(fade));   // fades to black cover everything
		// the playback machine's layer sits above the picture, even over black
		
	}
}
