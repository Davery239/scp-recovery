package com.daver.scp.client.gun;

import com.daver.scp.ScpMod;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The first-person rifle and arms. Not an item or entity: the game draws it itself in place of the normal held item. */
public class ViewModelActor implements GeoAnimatable {
	public static final Identifier MODEL = new Identifier(ScpMod.MOD_ID, "geo/item/viewmodel.geo.json");
	public static final Identifier TEXTURE = new Identifier(ScpMod.MOD_ID, "textures/item/viewmodel.png");
	public static final Identifier ANIMS = new Identifier(ScpMod.MOD_ID, "animations/item/viewmodel.animation.json");

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private String anim = "idle";
	private AnimationController<ViewModelActor> ctrl;

	/** Starts an animation from its first frame (fire can restart itself every shot). */
	public void play(String name) {
		anim = name;
		if (ctrl != null) ctrl.forceAnimationReset();
	}

	public String current() { return anim; }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		ctrl = new AnimationController<>(this, "main", 0, state -> state.setAndContinue(anim.equals("idle")
			? RawAnimation.begin().thenLoop("animation.viewmodel.idle")
			: RawAnimation.begin().thenPlayAndHold("animation.viewmodel." + anim)));
		controllers.add(ctrl);
	}

	@Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
	@Override public double getTick(Object object) { return System.nanoTime() / 1.0e9 * 20.0; }
}
