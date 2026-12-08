package com.daver.scp.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.biome.source.util.MultiNoiseUtil;
import java.util.stream.Stream;

/** Picks a biome from how high the ground is: forest in the valley, snowy slopes in the middle, frozen peaks on top. */
public class HeightBiomeSource extends BiomeSource {
	public static final Codec<HeightBiomeSource> CODEC = RecordCodecBuilder.create(i -> i.group(
		Biome.REGISTRY_CODEC.fieldOf("valley").forGetter(s -> s.valley),
		Biome.REGISTRY_CODEC.fieldOf("slope").forGetter(s -> s.slope),
		Biome.REGISTRY_CODEC.fieldOf("peak").forGetter(s -> s.peak)
	).apply(i, HeightBiomeSource::new));

	private final RegistryEntry<Biome> valley, slope, peak;

	public HeightBiomeSource(RegistryEntry<Biome> valley, RegistryEntry<Biome> slope, RegistryEntry<Biome> peak) {
		this.valley = valley; this.slope = slope; this.peak = peak;
	}

	@Override protected Codec<? extends BiomeSource> getCodec() { return CODEC; }
	@Override protected Stream<RegistryEntry<Biome>> biomeStream() { return Stream.of(valley, slope, peak); }

	@Override
	public RegistryEntry<Biome> getBiome(int qx, int qy, int qz, MultiNoiseUtil.MultiNoiseSampler sampler) {
		double h = MountainHeight.height(qx * 4 + 2, qz * 4 + 2);
		if (h < MountainGenerator.VALLEY_TOP) return valley;
		if (h < MountainGenerator.PEAK_BASE) return slope;
		return peak;
	}
}
