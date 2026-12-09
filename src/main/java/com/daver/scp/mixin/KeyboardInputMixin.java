package com.daver.scp.mixin;

import com.daver.scp.client.MissionClient;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During look-only scenes the player cannot walk. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends net.minecraft.client.input.Input {
	@Inject(method = "tick", at = @At("TAIL"))
	private void scp$freeze(boolean slowDown, float f, CallbackInfo ci) {
		if (MissionClient.freeze > 0) {
			this.movementForward = 0; this.movementSideways = 0; this.jumping = false;
			this.sneaking = MissionClient.freeze == 3;   // 3: crouched in the rocks; otherwise no getting up from the bench
			this.pressingForward = false; this.pressingBack = false; this.pressingLeft = false; this.pressingRight = false;
		}
	}
}
