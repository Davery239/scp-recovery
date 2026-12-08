package com.daver.scp.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.biome.source.BiomeAccess;
import net.minecraft.world.biome.source.BiomeSource;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.Blender;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.VerticalBlockSample;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.noise.NoiseConfig;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** The world generator for the Mission 1 mountain. The ground comes from {@link MountainHeight}; vanilla features (trees, snow) still run on top. */
public class MountainGenerator extends ChunkGenerator {
	public static final Codec<MountainGenerator> CODEC = RecordCodecBuilder.create(i -> i.group(
		BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)
	).apply(i, MountainGenerator::new));

	/** Ground below this is the forest valley, above PEAK_BASE is bare frozen summit. */
	public static final int VALLEY_TOP = 95, PEAK_BASE = 430;
	private static final int GRASS_TOP = 36;

	public MountainGenerator(BiomeSource biomeSource) { super(biomeSource); }

	@Override protected Codec<? extends ChunkGenerator> getCodec() { return CODEC; }
	@Override public void carve(ChunkRegion region, long seed, NoiseConfig noise, BiomeAccess access, StructureAccessor structures, Chunk chunk, GenerationStep.Carver step) { }
	@Override public void buildSurface(ChunkRegion region, StructureAccessor structures, NoiseConfig noise, Chunk chunk) { }
	@Override public void populateEntities(ChunkRegion region) { }
	@Override public int getWorldHeight() { return MountainHeight.MAX_Y - MountainHeight.MIN_Y + 1; }
	@Override public int getSeaLevel() { return MountainHeight.MIN_Y; }
	@Override public int getMinimumY() { return MountainHeight.MIN_Y; }
	@Override public int getSpawnHeight(HeightLimitView world) { return MountainHeight.heightInt(8, 8) + 1; }
	@Override public void getDebugHudText(List<String> text, NoiseConfig noise, BlockPos pos) { }
	// no villages, mineshafts or other vanilla structures on this mountain
	@Override public void setStructureStarts(DynamicRegistryManager reg, StructurePlacementCalculator calc, StructureAccessor acc, Chunk chunk, StructureTemplateManager tm) { }
	@Override public void addStructureReferences(StructureWorldAccess world, StructureAccessor acc, Chunk chunk) { }

	@Override
	public int getHeight(int x, int z, Heightmap.Type type, HeightLimitView world, NoiseConfig noise) {
		return MountainHeight.heightInt(x, z) + 1;
	}

	@Override
	public VerticalBlockSample getColumnSample(int x, int z, HeightLimitView world, NoiseConfig noise) {
		int h = MountainHeight.heightInt(x, z);
		BlockState[] col = new BlockState[world.getHeight()];
		for (int i = 0; i < col.length; i++) col[i] = blockAt(x, world.getBottomY() + i, z, h, 0.5, false);
		return new VerticalBlockSample(world.getBottomY(), col);
	}

	// ---- the actual blocks ----
	private static final BlockState AIR = Blocks.AIR.getDefaultState();
	private static final BlockState[] BANDS = {
		Blocks.STONE.getDefaultState(), Blocks.ANDESITE.getDefaultState(), Blocks.STONE.getDefaultState(),
		Blocks.TUFF.getDefaultState(), Blocks.STONE.getDefaultState(), Blocks.CALCITE.getDefaultState(), Blocks.ANDESITE.getDefaultState()
	};

	/** What a column is made of at height y (h = ground height). slope: steepness; rock: forces bare rock. */
	private static BlockState blockAt(int x, int y, int z, int h, double slope, boolean rockSurface) { return blockAt(x, y, z, h, slope, rockSurface, false); }

	/** nearPath: along the climbing route the ground is snow at every height, so the path never shows brown earth. */
	private static BlockState blockAt(int x, int y, int z, int h, double slope, boolean rockSurface, boolean nearPath) {
		if (y > h) return AIR;
		if (y == MountainHeight.MIN_Y) return Blocks.BEDROCK.getDefaultState();
		int depth = h - y;
		boolean rock = rockSurface || slope >= 1.7;
		if (rock) {
			double n = MountainHeight.perlin(x / 26.0, z / 26.0, 61) * 9;
			int band = Math.floorMod((int) Math.floor((y + n) / 4.0), BANDS.length);
			return BANDS[band];
		}
		// grass and dirt only on the deep valley floor: higher up (the whole climb) the ground is snow, so no brown earth walls
		boolean earth = h < GRASS_TOP && slope < 1.6 && !nearPath;
		if (depth == 0) return earth ? Blocks.GRASS_BLOCK.getDefaultState() : Blocks.SNOW_BLOCK.getDefaultState();
		if (depth <= 3) return earth ? Blocks.DIRT.getDefaultState() : Blocks.SNOW_BLOCK.getDefaultState();
		return y < 0 ? Blocks.DEEPSLATE.getDefaultState() : Blocks.STONE.getDefaultState();
	}

	private static final BlockState SNOW_BLOCK = Blocks.SNOW_BLOCK.getDefaultState();

	@Override
	public CompletableFuture<Chunk> populateNoise(Executor executor, Blender blender, NoiseConfig noise, StructureAccessor structures, Chunk chunk) {
		return CompletableFuture.supplyAsync(() -> {
			int cx = chunk.getPos().getStartX(), cz = chunk.getPos().getStartZ();
			Heightmap floor = chunk.getHeightmap(Heightmap.Type.OCEAN_FLOOR_WG), surface = chunk.getHeightmap(Heightmap.Type.WORLD_SURFACE_WG);
			for (int lx = 0; lx < 16; lx++) for (int lz = 0; lz < 16; lz++) {
				int x = cx + lx, z = cz + lz;
				double hd = MountainHeight.height(x, z);
				int h = (int) Math.round(hd);
				double slope = MountainHeight.slope(x, z);
				// convex (a crest, wind-scoured) or concave (a hollow where snow piles up)
				double curv = hd - 0.25 * (MountainHeight.height(x + 6, z) + MountainHeight.height(x - 6, z) + MountainHeight.height(x, z + 6) + MountainHeight.height(x, z - 6));
				double pathD = MountainHeight.pathDistance(x, z);
				boolean walkway = pathD < 6.5 || Math.hypot(x, z) < 22 || Math.hypot(x - 93, z + 12) < 14 || Math.hypot(x - 96, z - 18) < 13
					|| Math.hypot(x - MountainHeight.CAMP[0], z - MountainHeight.CAMP[1]) < 14 || Math.hypot(x - MountainHeight.DROP_ZONE[0], z - MountainHeight.DROP_ZONE[1]) < 22;
				// the hiding rocks are bare stone
				boolean hideRock = false;
				for (double[] r : MountainHeight.HIDE_ROCKS) if (Math.hypot(x - r[0], z - r[1]) < 3.2) hideRock = true;
				boolean path = pathD < 1.9 && slope < 0.8 && h > 120 && h < 190;
				double rockPatch = MountainHeight.fbm(x / 15.0, z / 15.0, 2, 9);
				// bare rock: steep faces, wind-scoured crests, and scattered outcrops
				boolean rockTop = hideRock || (!walkway && (slope >= 1.55 || (curv > 1.8 && slope > 0.7) || (rockPatch > 0.42 && slope > 0.9)));
				// stripes of hard blue-white ice running across the wind
				double stripe = Math.sin((x * 0.8 + z * 0.35) / 5.5 + MountainHeight.perlin(x / 28.0, z / 28.0, 5) * 4);
				boolean ice = !walkway && !rockTop && h < 560 && slope < 1.1 && (stripe > 0.86 || MountainHeight.fbm(x / 11.0, z / 11.0, 2, 17) > 0.5);
				int topY = h;
				for (int y = MountainHeight.MIN_Y; y <= h; y++) {
					BlockState s;
					if (path && h - y <= 1) s = MountainHeight.perlin(x / 2.5, z / 2.5, 3) > 0 ? Blocks.COARSE_DIRT.getDefaultState() : Blocks.GRAVEL.getDefaultState();
					else if (ice && y == h) s = (stripe > 0.94 && h > 200) ? Blocks.BLUE_ICE.getDefaultState() : Blocks.PACKED_ICE.getDefaultState();
					else s = blockAt(x, y, z, h, slope, rockTop, pathD < 14);
					if (s.isAir()) continue;
					chunk.getSection(chunk.getSectionIndex(y)).setBlockState(lx, y & 15, lz, s, false);
				}
				// loose snow on top: deeper in hollows, thin on gentle ground, none on bare rock, ice or the walkways
				if (!rockTop && !ice && !path && h > 100 && h + 1 < MountainHeight.MAX_Y) {
					// The snow shows the ground's true height between whole blocks, so a slope ramps up smoothly into each step instead of
					// random depths making saw-teeth along every step edge (checked offline with tools/terrain/SnowCheck.java: half the
					// saw-teeth). Hollows still collect a deeper drift.
					int layers = (int) Math.round(Math.max(0, hd - h) * 8) + (curv < -0.8 ? 1 : 0);
					layers = Math.min(layers, walkway ? 2 : 4);
					if (layers > 0 && slope < 1.3) {
						chunk.getSection(chunk.getSectionIndex(h + 1)).setBlockState(lx, (h + 1) & 15, lz, Blocks.SNOW.getDefaultState().with(net.minecraft.block.SnowBlock.LAYERS, layers), false);
						if (layers >= 2) topY = h + 1;
					}
				}
				BlockState top = chunk.getBlockState(new BlockPos(x, topY, z));
				floor.trackUpdate(lx, topY, lz, top);
				surface.trackUpdate(lx, topY, lz, top);
			}
			return chunk;
		}, executor);
	}
}
