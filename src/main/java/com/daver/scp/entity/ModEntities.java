package com.daver.scp.entity;

import com.daver.scp.ScpMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public final class ModEntities {
	public static final EntityType<Scp096Entity> SCP_096 = Registry.register(Registries.ENTITY_TYPE,
		new Identifier(ScpMod.MOD_ID, "scp096"),
		FabricEntityTypeBuilder.create(SpawnGroup.MISC, Scp096Entity::new)
			.dimensions(EntityDimensions.fixed(0.7f, 2.38f)).trackRangeBlocks(128).build());

	public static final EntityType<HelicopterEntity> HELICOPTER = Registry.register(Registries.ENTITY_TYPE,
		new Identifier(ScpMod.MOD_ID, "helicopter"),
		FabricEntityTypeBuilder.<HelicopterEntity>create(SpawnGroup.MISC, HelicopterEntity::new)
			.dimensions(EntityDimensions.fixed(12f, 6f)).trackRangeBlocks(256).disableSummon().build());

	public static final EntityType<CabinEntity> CABIN = Registry.register(Registries.ENTITY_TYPE,
		new Identifier(ScpMod.MOD_ID, "cabin"),
		FabricEntityTypeBuilder.<CabinEntity>create(SpawnGroup.MISC, CabinEntity::new)
			.dimensions(EntityDimensions.fixed(12f, 5f)).trackRangeBlocks(128).disableSummon().build());

	public static final EntityType<SoldierEntity> SOLDIER = Registry.register(Registries.ENTITY_TYPE,
		new Identifier(ScpMod.MOD_ID, "soldier"),
		FabricEntityTypeBuilder.create(SpawnGroup.MISC, SoldierEntity::new)
			.dimensions(EntityDimensions.fixed(0.6f, 1.8f)).trackRangeBlocks(128).build());

	private ModEntities() {}

	public static void register() {
		FabricDefaultAttributeRegistry.register(SCP_096, Scp096Entity.createAttributes());
		FabricDefaultAttributeRegistry.register(SOLDIER, SoldierEntity.createAttributes());
	}
}
