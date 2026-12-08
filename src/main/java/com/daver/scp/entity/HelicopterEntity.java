package com.daver.scp.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The transport helicopter. Spinning rotors; moved by the cutscene code (no AI, no physics). */
public class HelicopterEntity extends Entity implements GeoEntity {
	private static final RawAnimation FLY = RawAnimation.begin().thenLoop("animation.scp_helicopter.fly");
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	/** Body tilt in degrees, set every frame by the cutscene from how the flight path accelerates (client side only, never saved). */
	public float visualRoll, visualPitch;   // roll: + leans to the helicopter's right; pitch: + nose up, - nose down

	public HelicopterEntity(EntityType<? extends Entity> type, World world) {
		super(type, world);
		this.noClip = true;
		this.setNoGravity(true);
	}

	@Override protected void initDataTracker() {}
	@Override protected void readCustomDataFromNbt(NbtCompound nbt) {}
	@Override protected void writeCustomDataToNbt(NbtCompound nbt) {}
	@Override public boolean isPushable() { return false; }
	@Override public boolean shouldSave() { return false; }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(FLY)));
	}

	@Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
