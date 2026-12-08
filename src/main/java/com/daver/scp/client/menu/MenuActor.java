package com.daver.scp.client.menu;

import com.daver.scp.ScpMod;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** One animated thing in the main-menu room (the room itself, a scientist, SCP-999). Not an entity: there is no world on the title screen. */
public class MenuActor implements GeoAnimatable {
	public final Identifier model, texture, animations;
	public final String animPrefix;
	public String anim;                 // current looping animation, e.g. "walk"
	public double x, y, z;              // blocks
	public float yaw;                   // degrees; 0 = model front faces -z
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public MenuActor(String model, String texture, String animPrefix, String anim) {
		this.model = new Identifier(ScpMod.MOD_ID, "geo/menu/" + model + ".geo.json");
		this.texture = new Identifier(ScpMod.MOD_ID, "textures/menu/" + texture + ".png");
		this.animations = new Identifier(ScpMod.MOD_ID, "animations/menu/" + model + ".animation.json");
		this.animPrefix = animPrefix;
		this.anim = anim;
	}

	public MenuActor at(double bx, double by, double bz, float yaw) { this.x = bx; this.y = by; this.z = bz; this.yaw = yaw; return this; }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 5,
			state -> state.setAndContinue(RawAnimation.begin().thenLoop("animation." + animPrefix + "." + anim))));
	}

	@Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
	@Override public double getTick(Object object) { return System.nanoTime() / 1.0e9 * 20.0; }
	@Override public boolean shouldPlayAnimsWhileGamePaused() { return true; }
}
