package com.daver.scp.mixin;

import com.daver.scp.client.gun.GunClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With the rifle in hand, the first-person view shows our animated rifle and arms instead of the flat held item; empty hands are hidden during the mission. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
		at = @At("HEAD"), cancellable = true)
	private void scp$viewmodel(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate vertexConsumers, ClientPlayerEntity player, int light, CallbackInfo ci) {
		if (GunClient.render(tickDelta, matrices, vertexConsumers, player, light)) { ci.cancel(); return; }
		// During the mission, before the rifle is handed over, the game would draw the bare empty hand in the soldier skin: a dark
		// sleeve sticking up from the corner of the screen. Hide it, as shooters do before you have a weapon.
		if (com.daver.scp.client.MissionClient.skinOverride && player.getMainHandStack().isEmpty() && player.getOffHandStack().isEmpty()) ci.cancel();
	}
}
