package com.daver.scp.client;

import com.daver.scp.ScpMod;
import com.daver.scp.client.cinematic.IntroCommand;
import net.fabricmc.api.ClientModInitializer;

public class ScpModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ScpMod.LOGGER.info("SCP: Recovery loaded (client side).");
		IntroCommand.register();
		MissionClient.register();
		com.daver.scp.client.cinematic.Director.register();
		Atmosphere.register();
		UiOptions.register();
		com.daver.scp.client.gun.GunClient.register();
		com.daver.scp.client.test.TestTour.register();
		com.daver.scp.client.menu.MenuDemo.register();
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(com.daver.scp.entity.ModEntities.SOLDIER, com.daver.scp.client.entity.SoldierRenderer::new);
		com.daver.scp.client.fx.Scramble.register();
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(com.daver.scp.entity.ModEntities.SCP_096, com.daver.scp.client.entity.Scp096Renderer::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(com.daver.scp.entity.ModEntities.CABIN, com.daver.scp.client.entity.CabinRenderer::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(com.daver.scp.entity.ModEntities.HELICOPTER, com.daver.scp.client.entity.HelicopterRenderer::new);
	}
}
