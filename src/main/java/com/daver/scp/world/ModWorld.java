package com.daver.scp.world;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** Registers the mountain world type ("SCP Mountains" in the Create World screen). */
public final class ModWorld {
	private ModWorld() {}

	public static void register() {
		// Vanilla scatters water and lava springs through the whole build height. On a 1024-block mountain that puts lava and waterfalls
		// halfway up the cliffs, so these features are removed everywhere.
		net.fabricmc.fabric.api.biome.v1.BiomeModifications.create(new Identifier("scp_recovery", "no_springs"))
			.add(net.fabricmc.fabric.api.biome.v1.ModificationPhase.REMOVALS, net.fabricmc.fabric.api.biome.v1.BiomeSelectors.all(), ctx -> {
				var g = ctx.getGenerationSettings();
				g.removeFeature(net.minecraft.world.gen.feature.MiscPlacedFeatures.SPRING_WATER);
				g.removeFeature(net.minecraft.world.gen.feature.MiscPlacedFeatures.SPRING_LAVA);
				g.removeFeature(net.minecraft.world.gen.feature.MiscPlacedFeatures.SPRING_LAVA_FROZEN);
				g.removeFeature(net.minecraft.world.gen.feature.MiscPlacedFeatures.LAKE_LAVA_UNDERGROUND);
				g.removeFeature(net.minecraft.world.gen.feature.MiscPlacedFeatures.LAKE_LAVA_SURFACE);
			});
		Registry.register(Registries.CHUNK_GENERATOR, new Identifier("scp_recovery", "mountain"), MountainGenerator.CODEC);
		Registry.register(Registries.BIOME_SOURCE, new Identifier("scp_recovery", "height"), HeightBiomeSource.CODEC);
	}
}
