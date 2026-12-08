package com.daver.scp.entity;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.world.World;

/** SCP-096. Calm and seated until woken. Takes no damage. Behaviour is driven by the mission scripts. */
public class Scp096Entity extends PathAwareEntity implements GeoEntity {
	/** 0 = seated and sobbing, 1 = standing idle/walking, 2 = running, 3 = rising from the sitting cry then screaming, 4 = screaming, 5 = grabbing a victim. */
	public static final TrackedData<Integer> STATE = DataTracker.registerData(Scp096Entity.class, TrackedDataHandlerRegistry.INTEGER);
	private static final RawAnimation SIT = RawAnimation.begin().thenLoop("animation.scp096.sit");
	private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.scp096.idle");
	private static final RawAnimation RUN = RawAnimation.begin().thenLoop("animation.scp096.run");
	private static final RawAnimation RISE = RawAnimation.begin().thenPlay("animation.scp096.rise").thenLoop("animation.scp096.scream");
	private static final RawAnimation SCREAM = RawAnimation.begin().thenLoop("animation.scp096.scream");
	private static final RawAnimation GRAB = RawAnimation.begin().thenLoop("animation.scp096.grab");
	private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.scp096.walk");
	/** Client only: world position of the middle of the head, written by the renderer every frame. */
	public org.joml.Vector3f headView = null;   // head centre in camera view space, from the vertices actually drawn
	public long headViewNanos = 0;
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public Scp096Entity(EntityType<? extends PathAwareEntity> type, World world) {
		super(type, world);
		this.setPersistent();
	}

	public static DefaultAttributeContainer.Builder createAttributes() {
		return PathAwareEntity.createMobAttributes()
			.add(EntityAttributes.GENERIC_MAX_HEALTH, 1000)
			.add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.45)
			.add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0);
	}

	@Override
	protected void initDataTracker() {
		super.initDataTracker();
		this.dataTracker.startTracking(STATE, 0);
	}

	public int getScpState() { return this.dataTracker.get(STATE); }
	public void setScpState(int s) { this.dataTracker.set(STATE, s); }

	@Override public boolean isInvulnerableTo(DamageSource source) { return true; }
	@Override public boolean canBeLeashedBy(net.minecraft.entity.player.PlayerEntity p) { return false; }
	@Override public boolean isPushable() { return false; }
	@Override public boolean cannotDespawn() { return true; }
	@Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 4, state -> {
			int s = getScpState();
			boolean moving = state.isMoving();
			if (s == 0) return state.setAndContinue(SIT);
			if (s == 2) return state.setAndContinue(RUN);
			if (s == 3) return state.setAndContinue(RISE);
			if (s == 4) return state.setAndContinue(SCREAM);
			if (s == 5) return state.setAndContinue(GRAB);
			return state.setAndContinue(moving ? WALK : IDLE);
		}));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
