package com.daver.scp.item;

import com.daver.scp.ScpMod;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModItems {
	public static final Item RIFLE = Registry.register(Registries.ITEM, new Identifier(ScpMod.MOD_ID, "rifle"), new RifleItem(new FabricItemSettings().maxCount(1)));
	/** The hikers' camera, a prop only (Mission 1 climax, shown by an item display); the "on" model has the lit screen. */
	public static final Item HIKERS_CAMERA = Registry.register(Registries.ITEM, new Identifier(ScpMod.MOD_ID, "hikers_camera"), new Item(new FabricItemSettings().maxCount(1)));
	public static final Item HIKERS_CAMERA_ON = Registry.register(Registries.ITEM, new Identifier(ScpMod.MOD_ID, "hikers_camera_on"), new Item(new FabricItemSettings().maxCount(1)));
	private ModItems() {}
	public static void register() {}
}
