package com.daver.scp.client.entity;

import com.daver.scp.ScpMod;
import com.daver.scp.entity.HelicopterEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Draws the helicopter and gives it the restless motion of a real one in mountain wind: slow sway and pitch, sharp gust jolts,
 * banking into turns, nose down when it speeds up, and a fine rotor shake. The motion is purely visual.
 */
public class HelicopterRenderer extends GeoEntityRenderer<HelicopterEntity> {
	public HelicopterRenderer(EntityRendererFactory.Context ctx) {
		super(ctx, new GeoModel<HelicopterEntity>() {
			@Override public Identifier getModelResource(HelicopterEntity e) { return new Identifier(ScpMod.MOD_ID, "geo/entity/scp_helicopter.geo.json"); }
			@Override public Identifier getTextureResource(HelicopterEntity e) { return new Identifier(ScpMod.MOD_ID, "textures/entity/scp_helicopter.png"); }
			@Override public Identifier getAnimationResource(HelicopterEntity e) { return new Identifier(ScpMod.MOD_ID, "animations/entity/scp_helicopter.animation.json"); }
		});
		this.shadowRadius = 0f;
	}

	@Override
	protected void applyRotations(HelicopterEntity e, MatrixStack m, float age, float yaw, float pt) {
		// GeckoLib only passes a heading for living entities; for this plain entity it passes 0, so the helicopter never turned and slid
		// sideways along its path. Use the entity's own heading instead.
		float heading = MathHelper.lerpAngleDegrees(pt, e.prevYaw, e.getYaw());
		super.applyRotations(e, m, age, heading, pt);
		double t = (age) / 20.0;
		double seed = (e.getId() & 0xFF) * 0.37;
		// small restless motion on top of the flight's own bank and pitch: slow sway, sharp gust jolts, a fine rotor shake
		double gust = Math.pow(Math.max(0, Math.sin(t * 0.47 + seed * 3)), 9) * Math.sin(t * 6.3);
		double roll = e.visualRoll + 1.5 * Math.sin(t * 1.1 + seed) + 0.7 * Math.sin(t * 2.7 + 2 * seed) + 0.3 * Math.sin(t * 5.3) + 1.8 * gust + 0.12 * Math.sin(t * 61);
		double pitch = e.visualPitch + 1.0 * Math.sin(t * 0.8 + 1 + seed) + 0.6 * Math.sin(t * 2.1 + 3) + 0.25 * Math.sin(t * 6.1) + 1.2 * gust + 0.1 * Math.sin(t * 53);
		double bob = 0.05 * Math.sin(t * 1.3 + seed) + 0.025 * Math.sin(t * 3.1) + 0.02 * gust + 0.006 * Math.sin(t * 83);
		// rotate about the fuselage's centre of mass, not the ground point under it
		m.translate(0, 2.7 + bob, 0.9);
		m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) -roll));
		m.multiply(RotationAxis.POSITIVE_X.rotationDegrees((float) pitch));
		m.translate(0, -2.7, -0.9);
	}
}
