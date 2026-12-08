package com.daver.scp.mixin;

import com.daver.scp.client.gun.GunClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** With the rifle in hand, left click fires instead of punching or breaking blocks, and right click aims instead of "using" it. */
@Mixin(MinecraftClient.class)
public abstract class GunInputMixin {
	@Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
	private void scp$fire(CallbackInfoReturnable<Boolean> cir) {
		if (GunClient.holding()) { GunClient.tryFire(); cir.setReturnValue(false); }
	}

	@Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
	private void scp$noBreaking(boolean breaking, CallbackInfo ci) {
		if (GunClient.holding()) ci.cancel();
	}

	@Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
	private void scp$aimInstead(CallbackInfo ci) {
		if (GunClient.holding()) ci.cancel();
	}
}
