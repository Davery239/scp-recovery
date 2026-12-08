package com.daver.scp.entity;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/** A member of Zulu 9-A. Uses the normal player body with one of four skins. Cannot be hurt except by the mission killing it. */
public class SoldierEntity extends PathAwareEntity implements GeoEntity {
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.soldier.idle");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.soldier.walk");
	private static final RawAnimation AIM = RawAnimation.begin().thenLoop("animation.soldier.aim");
	private static final RawAnimation AIM_WALK = RawAnimation.begin().thenLoop("animation.soldier.aim_walk");
	private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.soldier.sit");
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	public static final int CAPTAIN = 0, WALKER = 1, TOMMO = 2, DANA = 3;
	public static final TrackedData<Integer> VARIANT = DataTracker.registerData(SoldierEntity.class, TrackedDataHandlerRegistry.INTEGER);
	/** 0 = arms down, 1 = rifle held up, 2 = lying on his back (thrown in the incident). */
	public static final TrackedData<Integer> POSE = DataTracker.registerData(SoldierEntity.class, TrackedDataHandlerRegistry.INTEGER);

	/** Client only: sitting without a seat entity (the player's stand-in in the film shots). */
	public boolean clientSeated = false;

	public SoldierEntity(EntityType<? extends PathAwareEntity> type, World world) {
		super(type, world);
		this.setPersistent();
		this.setStepHeight(1.25f);   // climbs the one-block steps of the gully without jumping
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return PathAwareEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 20)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25)
			.add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		this.dataTracker.startTracking(VARIANT, 0);
		this.dataTracker.startTracking(POSE, 0);
	}

	public int getVariant() { return this.dataTracker.get(VARIANT); }
	public void setVariant(int v) { this.dataTracker.set(VARIANT, v); }
	public int getPose2() { return this.dataTracker.get(POSE); }
	public void setPose2(int p) { this.dataTracker.set(POSE, p); }

	@Override public boolean isInvulnerableTo(DamageSource source) { return !source.isOf(DamageTypes.GENERIC_KILL) && !source.isOf(DamageTypes.OUT_OF_WORLD); }
	@Override public boolean isPushable() { return false; }
	@Override public boolean cannotDespawn() { return true; }
	@Override public boolean canImmediatelyDespawn(double d) { return false; }
	/** Sits a little lower on a seat, like a player does. */
	@Override public double getHeightOffset() { return -0.35; }

	@Override
	public void writeCustomDataToNbt(NbtCompound nbt) { super.writeCustomDataToNbt(nbt); nbt.putInt("Variant", getVariant()); }
	@Override
	public void readCustomDataFromNbt(NbtCompound nbt) { super.readCustomDataFromNbt(nbt); setVariant(nbt.getInt("Variant")); }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 6, state -> {
			if (this.hasVehicle() || clientSeated) return state.setAndContinue(SIT);
			boolean aim = getPose2() == 1, moving = state.isMoving();
			return state.setAndContinue(aim ? (moving ? AIM_WALK : AIM) : (moving ? WALK : IDLE));
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
