package com.daver.scp.mixin;

import com.daver.scp.client.MissionClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During the mission the game's hearts, hunger and hotbar are hidden; the mission draws its own interface. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "renderStatusBars", at = @At("HEAD"), cancellable = true)
	private void scp$noBars(DrawContext ctx, CallbackInfo ci) { if (MissionClient.skinOverride) ci.cancel(); }

	@Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
	private void scp$noHotbar(float tickDelta, DrawContext ctx, CallbackInfo ci) { if (MissionClient.skinOverride) ci.cancel(); }

	@Inject(method = "renderExperienceBar", at = @At("HEAD"), cancellable = true)
	private void scp$noXp(DrawContext ctx, int x, CallbackInfo ci) { if (MissionClient.skinOverride) ci.cancel(); }

	@Inject(method = "renderMountHealth", at = @At("HEAD"), cancellable = true)
	private void scp$noSeatHearts(DrawContext ctx, CallbackInfo ci) { if (MissionClient.skinOverride) ci.cancel(); }   // sitting on the cabin bench

	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	private void scp$noCrosshair(DrawContext ctx, CallbackInfo ci) {
		if (MissionClient.skinOverride) ci.cancel();   // the mission draws its own crosshair
	}
}
