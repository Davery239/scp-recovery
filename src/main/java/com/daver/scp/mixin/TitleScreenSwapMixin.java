package com.daver.scp.mixin;

import com.daver.scp.client.menu.SiteMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every time the game would show the Minecraft title screen, show the Site-19 main menu instead (unless the player chose the Minecraft menu). */
@Mixin(MinecraftClient.class)
public abstract class TitleScreenSwapMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen scp$swapTitle(Screen screen) {
		if (screen instanceof TitleScreen) {
			if (SiteMenuScreen.allowVanilla) { SiteMenuScreen.allowVanilla = false; return screen; }
			return new SiteMenuScreen();
		}
		return screen;
	}
}
