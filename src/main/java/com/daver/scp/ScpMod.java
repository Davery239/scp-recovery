package com.daver.scp;

import com.daver.scp.entity.ModEntities;
import com.daver.scp.entity.Scp096Entity;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScpMod implements ModInitializer {
	public static final String MOD_ID = "scp_recovery";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModEntities.register();
		com.daver.scp.world.ModWorld.register();
		// Debug: /scp096 spawn [state 0 sit, 1 stand, 2 run] puts SCP-096 in front of you.
		CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(CommandManager.literal("scp096")
			.requires(src -> src.hasPermissionLevel(2))
			.then(CommandManager.literal("spawn").executes(c -> spawn(c.getSource(), 0))
				.then(CommandManager.argument("state", IntegerArgumentType.integer(0, 2)).executes(c -> spawn(c.getSource(), IntegerArgumentType.getInteger(c, "state")))))));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(com.daver.scp.stage.StageBuilder::tick);
		// Debug: /scp_stage build confirm  builds the snowy valley around you (overwrites ~260x220 blocks; use a Superflat test world).
		CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(CommandManager.literal("scp_stage")
			.requires(src -> src.hasPermissionLevel(2))
			.then(CommandManager.literal("build").then(CommandManager.literal("confirm").executes(c -> {
				var src = c.getSource(); var pl = src.getPlayer();
				if (pl == null) return 0;
				com.daver.scp.mission.StageInfo.set(src.getServer(), pl.getBlockPos().getX(), pl.getBlockPos().getZ());
				com.daver.scp.stage.StageBuilder.start(src, pl.getBlockPos(), pl.getBlockPos().getY() - 1);
				return 1;
			})))));
		com.daver.scp.item.ModItems.register();
		com.daver.scp.mission.MissionNet.registerServer();
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(com.daver.scp.mission.StageInfo::load);
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(com.daver.scp.mission.MissionController::tick);
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((p, w, hand, entity, hit) -> {
			if (!w.isClient) com.daver.scp.mission.MissionController.onUse(p, entity);
			return net.minecraft.util.ActionResult.PASS;
		});
		// /scp_mission start | scene <name> | reset | origin   (origin = remember where you stand as the landing clearing)
		CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(CommandManager.literal("scp_mission")
			.requires(src -> src.hasPermissionLevel(2))
			.then(CommandManager.literal("start").executes(c -> { com.daver.scp.mission.MissionController.start(c.getSource().getPlayer(), "s0"); return 1; }))
			.then(CommandManager.literal("scene").then(CommandManager.argument("name", com.mojang.brigadier.arguments.StringArgumentType.word())
				.executes(c -> { com.daver.scp.mission.MissionController.start(c.getSource().getPlayer(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name")); return 1; })))
			.then(CommandManager.literal("storm").then(CommandManager.argument("percent", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 100))
				.executes(c -> { com.daver.scp.mission.MissionController.storm(c.getSource().getPlayer(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "percent"), 3); return 1; })))
			.then(CommandManager.literal("reset").executes(c -> { com.daver.scp.mission.MissionController.reset(c.getSource().getPlayer()); return 1; }))
			.then(CommandManager.literal("origin").executes(c -> {
				var pl = c.getSource().getPlayer();
				com.daver.scp.mission.StageInfo.set(c.getSource().getServer(), pl.getBlockPos().getX(), pl.getBlockPos().getZ());
				c.getSource().sendFeedback(() -> net.minecraft.text.Text.literal("Landing clearing set here."), false);
				return 1; }))));
		if (System.getProperty("scp.selftest") != null) com.daver.scp.mission.SelfTest.install();
		LOGGER.info("SCP: Recovery loaded (common side).");
	}

	private static int spawn(net.minecraft.server.command.ServerCommandSource src, int state) {
		var player = src.getPlayer();
		if (player == null) return 0;
		Scp096Entity e = ModEntities.SCP_096.create(src.getWorld());
		if (e == null) return 0;
		var look = player.getRotationVector();
		e.refreshPositionAndAngles(player.getX() + look.x * 6, player.getY(), player.getZ() + look.z * 6, player.getYaw() + 180, 0);
		e.setScpState(state);
		src.getWorld().spawnEntity(e);
		return 1;
	}
}
