package com.daver.scp.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MarkerEntity;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game glides its eye height from one viewpoint to the next, which makes a film cut drop or rise into place. Film cameras are
 * marker entities: cutting to one, or from one back to the player, sets the right height at once.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private Entity focusedEntity;
	@Shadow private float cameraY;
	@Shadow private float lastCameraY;

	@Inject(method = "update", at = @At("HEAD"))
	private void scp$cutDoNotGlide(BlockView area, Entity focused, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
		if (focused instanceof MarkerEntity || (focusedEntity instanceof MarkerEntity && focused != focusedEntity))
			cameraY = lastCameraY = focused.getStandingEyeHeight();
	}
}
