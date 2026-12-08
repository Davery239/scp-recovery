package com.daver.scp.client.entity;

import com.daver.scp.ScpMod;
import com.daver.scp.entity.Scp096Entity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.Identifier;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class Scp096Renderer extends GeoEntityRenderer<Scp096Entity> {
	public Scp096Renderer(EntityRendererFactory.Context ctx) {
		super(ctx, new GeoModel<Scp096Entity>() {
			@Override public Identifier getModelResource(Scp096Entity e) { return new Identifier(ScpMod.MOD_ID, "geo/entity/scp096.geo.json"); }
			@Override public Identifier getTextureResource(Scp096Entity e) {
				return new Identifier(ScpMod.MOD_ID, "textures/entity/scp096.png");
			}
			@Override public Identifier getAnimationResource(Scp096Entity e) { return new Identifier(ScpMod.MOD_ID, "animations/entity/scp096.animation.json"); }
		});
	}

	/** Remember where the head cube really is on screen: the average of its drawn vertices, in view space. */
	@Override
	public void renderCube(MatrixStack poseStack, software.bernie.geckolib.cache.object.GeoCube cube, VertexConsumer buffer, int packedLight,
						   int packedOverlay, float red, float green, float blue, float alpha) {
		super.renderCube(poseStack, cube, buffer, packedLight, packedOverlay, red, green, blue, alpha);
		var size = cube.size();
		if (animatable == null || Math.abs(size.x - 5) > 0.01 || Math.abs(size.y - 4) > 0.01 || Math.abs(size.z - 5) > 0.01) return;
		Matrix4f m = poseStack.peek().getPositionMatrix();
		float sx = 0, sy = 0, sz = 0; int n = 0;
		for (var quad : cube.quads()) {
			if (quad == null) continue;
			for (var v : quad.vertices()) {
				Vector4f t = m.transform(new Vector4f(v.position().x(), v.position().y(), v.position().z(), 1));
				sx += t.x(); sy += t.y(); sz += t.z(); n++;
			}
		}
		if (n == 0) return;
		animatable.headView = new Vector3f(sx / n, sy / n, sz / n);
		animatable.headViewNanos = System.nanoTime();
	}
}
