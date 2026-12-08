package com.daver.scp.client.entity;

import com.daver.scp.ScpMod;
import com.daver.scp.entity.CabinEntity;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Draws the helicopter interior dimly lit (it is a closed metal room), with the lamps, red strip and screens glowing. */
public class CabinRenderer extends GeoEntityRenderer<CabinEntity> {
	public CabinRenderer(EntityRendererFactory.Context ctx) {
		super(ctx, new GeoModel<CabinEntity>() {
			@Override public Identifier getModelResource(CabinEntity e) { return new Identifier(ScpMod.MOD_ID, "geo/entity/cabin.geo.json"); }
			@Override public Identifier getTextureResource(CabinEntity e) { return new Identifier(ScpMod.MOD_ID, "textures/entity/cabin.png"); }
			@Override public Identifier getAnimationResource(CabinEntity e) { return new Identifier(ScpMod.MOD_ID, "animations/entity/cabin.animation.json"); }
		});
		this.shadowRadius = 0f;
		addRenderLayer(new AutoGlowingGeoLayer<>(this));
	}

	@Override public boolean shouldRender(CabinEntity e, Frustum frustum, double x, double y, double z) { return true; }
	@Override protected int getBlockLight(CabinEntity e, BlockPos pos) { return 11 + Math.round(3 * com.daver.scp.client.cinematic.Director.flood()); }
	@Override protected int getSkyLight(CabinEntity e, BlockPos pos) { return 6 + Math.round(9 * com.daver.scp.client.cinematic.Director.flood()); }
}
