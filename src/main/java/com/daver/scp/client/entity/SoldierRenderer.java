package com.daver.scp.client.entity;

import com.daver.scp.ScpMod;
import com.daver.scp.entity.SoldierEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Draws a squad soldier with the custom gear model (helmet, plate carrier, pouches, radio, pack, rifle). One texture per soldier. */
public class SoldierRenderer extends GeoEntityRenderer<SoldierEntity> {
	private static final String[] NAMES = {"captain", "walker", "tommo", "dana", "player"};
	private static final float PLAYER_SCALE = 0.9375f;   // PlayerEntityRenderer.scale

	public SoldierRenderer(EntityRendererFactory.Context ctx) {
		super(ctx, new GeoModel<SoldierEntity>() {
			@Override public Identifier getModelResource(SoldierEntity e) { return new Identifier(ScpMod.MOD_ID, "geo/entity/soldier.geo.json"); }
			@Override public Identifier getTextureResource(SoldierEntity e) {
				int v = Math.max(0, Math.min(4, e.getVariant()));
				return new Identifier(ScpMod.MOD_ID, "textures/entity/soldier3d_" + NAMES[v] + ".png");
			}
			@Override public Identifier getAnimationResource(SoldierEntity e) { return new Identifier(ScpMod.MOD_ID, "animations/entity/soldier.animation.json"); }
			@Override public void setCustomAnimations(SoldierEntity e, long id, software.bernie.geckolib.core.animation.AnimationState<SoldierEntity> state) {
				SoldierActing.apply(e, getAnimationProcessor());
			}
		});
		this.shadowRadius = 0.4f;
		// The body is built to the player's measurements (head top at 32 pixels), so it is drawn at the player's own scale: same head,
		// shoulder and eye height as you. The helmet adds a little on top.
		this.scaleHeight = PLAYER_SCALE; this.scaleWidth = PLAYER_SCALE;
	}

	// inside the helicopter cabin the soldiers are lit like faces in a film, not by the open sky: brighter than the cabin behind
	// them, and whoever is speaking a touch brighter still, as if the nearest lamp caught them
	@Override protected int getBlockLight(SoldierEntity e, net.minecraft.util.math.BlockPos pos) {
		if (!e.hasVehicle() && !e.clientSeated) return super.getBlockLight(e, pos);
		return com.daver.scp.client.Stage.speaker() == e.getVariant() && com.daver.scp.client.Stage.live(0.3) ? 15 : 13;
	}
	@Override protected int getSkyLight(SoldierEntity e, net.minecraft.util.math.BlockPos pos) { return e.hasVehicle() || e.clientSeated ? 9 + Math.round(6 * com.daver.scp.client.cinematic.Director.flood()) : super.getSkyLight(e, pos); }

	/** Lying still on his back (pose 2: thrown into the rocks in the incident), a little turned, as if he landed there. */
	@Override protected void applyRotations(SoldierEntity e, net.minecraft.client.util.math.MatrixStack m, float age, float yaw, float pt) {
		super.applyRotations(e, m, age, yaw, pt);
		if (e.getPose2() != 2) return;
		m.translate(0, 0.18, 0);
		m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(8));
		m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(-90));
	}

	/** The player's stand-in is only there for the film camera: never in the player's own eyes. */
	@Override public boolean shouldRender(SoldierEntity e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
		if (e.clientSeated && !com.daver.scp.client.cinematic.Director.filming()) return false;
		return super.shouldRender(e, frustum, x, y, z);
	}
}
