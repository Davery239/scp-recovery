package com.daver.scp.client.cinematic;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

/** Debug command: /scp_intro plays the prologue. /scp_intro true also returns to the title screen at the end. */
public final class IntroCommand {
	private static boolean pendingOpening = false;
	private static int pendingTicks = -1;
	private static boolean pendingReturn = false;
	private static double pendingStart = 0;
	private static boolean pendingBlur = true;

	private IntroCommand() {}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommandManager.literal("scp_intro")
				.executes(ctx -> {
					queue(false);
					return 1;
				})
				.then(ClientCommandManager.argument("return_to_title", BoolArgumentType.bool())
					.executes(ctx -> {
						queue(BoolArgumentType.getBool(ctx, "return_to_title"));
						return 1;
					})));

			// /scp_opening [seconds] plays the Mission 1 opening (flyover, credits, recording). Run it where the stage landing clearing is.
			dispatcher.register(ClientCommandManager.literal("scp_opening")
				.executes(ctx -> { queueOpening(0); return 1; })
				.then(ClientCommandManager.argument("seconds", DoubleArgumentType.doubleArg(0, 80))
					.executes(ctx -> { queueOpening(DoubleArgumentType.getDouble(ctx, "seconds")); return 1; })));

			// Debug: /scp_fx <name> loads a built-in screen effect by name; /scp_fx off removes it.
			dispatcher.register(ClientCommandManager.literal("scp_fx")
				.then(ClientCommandManager.argument("name", StringArgumentType.word())
					.executes(ctx -> {
						PostFx.loadByName(MinecraftClient.getInstance(), StringArgumentType.getString(ctx, "name"));
						return 1;
					})));

			// Debug: /scp_dazed <0 to 1> turns the dying-vision effect on (0 = off) outside the cinematic.
			dispatcher.register(ClientCommandManager.literal("scp_dazed")
				.then(ClientCommandManager.argument("amount", DoubleArgumentType.doubleArg(0, 1))
					.executes(ctx -> {
						PostFx.setDazed(MinecraftClient.getInstance(), (float) DoubleArgumentType.getDouble(ctx, "amount"));
						return 1;
					})));

			// Debug: /scp_intro_at <seconds> [effects true/false] starts the intro part-way through.
			dispatcher.register(ClientCommandManager.literal("scp_intro_at")
				.then(ClientCommandManager.argument("seconds", DoubleArgumentType.doubleArg(0, 200))
					.executes(ctx -> {
						queue(false, DoubleArgumentType.getDouble(ctx, "seconds"), true);
						return 1;
					})
					.then(ClientCommandManager.argument("blur", BoolArgumentType.bool())
						.executes(ctx -> {
							queue(false, DoubleArgumentType.getDouble(ctx, "seconds"), BoolArgumentType.getBool(ctx, "blur"));
							return 1;
						}))));
		});

		// The chat window closes itself right after a command, so open the cinematic a few ticks later.
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (pendingTicks < 0) return;
			if (--pendingTicks > 0) return;
			pendingTicks = -1;
			if (mc.player != null && mc.world != null) {
				mc.setScreen(new CinematicScreen(pendingOpening ? Opening.build() : Intro.build(), pendingReturn, pendingStart, pendingBlur));
			}
		});
	}

	private static void queueOpening(double start) {
		pendingOpening = true;
		pendingReturn = false;
		pendingStart = start;
		pendingBlur = true;
		pendingTicks = 4;
		MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(Text.literal("Starting opening..."));
	}

	private static void queue(boolean returnToTitle) {
		pendingOpening = false;
		queue(returnToTitle, 0, true);
	}

	private static void queue(boolean returnToTitle, double start, boolean blur) {
		pendingOpening = false;
		pendingReturn = returnToTitle;
		pendingStart = start;
		pendingBlur = blur;
		pendingTicks = 4;
		MinecraftClient.getInstance().inGameHud.getChatHud().addMessage(Text.literal("Starting intro..."));
	}
}
