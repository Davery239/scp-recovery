package com.daver.scp.mixin;

import com.daver.scp.client.MissionClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** During the mission the player wears a soldier skin. */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class PlayerSkinMixin {
	@Inject(method = "getSkinTexture", at = @At("HEAD"), cancellable = true)
	private void scp$skin(CallbackInfoReturnable<Identifier> cir) {
		if (MissionClient.skinOverride) cir.setReturnValue(MissionClient.SOLDIER_SKIN);
	}
	@Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
	private void scp$model(CallbackInfoReturnable<String> cir) {
		if (MissionClient.skinOverride) cir.setReturnValue("default");
	}
}
