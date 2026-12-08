package com.daver.scp.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The inside of the transport helicopter: a custom 3D model (ribs, benches, windows, cockpit, rear ramp). Purely visual; the player stands on a floor of invisible blocks. */
public class CabinEntity extends Entity implements GeoEntity {
	public static final TrackedData<Boolean> OPEN = DataTracker.registerData(CabinEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
	private static final RawAnimation CLOSED = RawAnimation.begin().thenLoop("animation.cabin.closed");
	private static final RawAnimation OPENING = RawAnimation.begin().thenPlayAndHold("animation.cabin.open");
	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

	public CabinEntity(EntityType<? extends Entity> type, World world) {
		super(type, world);
		this.noClip = true;
		this.setNoGravity(true);
	}

	public boolean isOpen() { return this.dataTracker.get(OPEN); }
	public void setOpen(boolean open) { this.dataTracker.set(OPEN, open); }

	@Override protected void initDataTracker() { this.dataTracker.startTracking(OPEN, false); }
	@Override protected void readCustomDataFromNbt(NbtCompound nbt) {}
	@Override protected void writeCustomDataToNbt(NbtCompound nbt) {}
	@Override public boolean isPushable() { return false; }
	@Override public boolean shouldSave() { return false; }
	@Override public boolean canHit() { return false; }

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(isOpen() ? OPENING : CLOSED)));
	}

	@Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
