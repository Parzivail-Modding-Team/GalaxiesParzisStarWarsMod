package dev.pswg.util.worldgen;

import dev.pswg.util.worldgen.biome.TerrainBiome;
import dev.pswg.util.worldgen.decoration.ConfiguredDecoration;
import dev.pswg.util.worldgen.mc.MinecraftChunkView;
import dev.pswg.util.worldgen.terrain.TerrainBuilder;
import dev.pswg.util.worldgen.world.ChunkView;
import dev.pswg.util.worldgen.world.WorldGenView;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseColumn;

public final class TerrainGenerator
{
	/** The terrain model starts at this world Y coordinate. */
	public static final int WORLD_MIN_Y = -64;
	/** The terrain model covers this many vertical blocks. */
	public static final int WORLD_HEIGHT = 384;

	private static final int BLOCKS_PER_CHUNK = 16;
	private static final int BLOCKS_PER_NOISE_CELL_XZ = 4;
	private static final int BLOCKS_PER_NOISE_CELL_Y = 8;
	private static final int NOISE_CELLS_XZ = BLOCKS_PER_CHUNK / BLOCKS_PER_NOISE_CELL_XZ;
	private static final int NOISE_POINTS_XZ = NOISE_CELLS_XZ + 1;
	private static final int NOISE_CELLS_Y = WORLD_HEIGHT / BLOCKS_PER_NOISE_CELL_Y;
	private static final int NOISE_POINTS_Y = NOISE_CELLS_Y + 1;
	private static final int NOISE_MIN_Y = WORLD_MIN_Y / BLOCKS_PER_NOISE_CELL_Y;
	private static final int BIOME_BLEND_RADIUS = 2;
	private static final int BIOME_BLEND_DIAMETER = BIOME_BLEND_RADIUS * 2 + 1;
	private static final int BIOME_BLEND_SAMPLE_COUNT = BIOME_BLEND_DIAMETER * BIOME_BLEND_DIAMETER;

	private final BiomeGenerator biomes;
	private final ChunkGenerator cg;
	private final BlockState geology;

	public TerrainGenerator(long seed, BiomeGenerator biomes, ChunkGenerator cg, BlockState geology)
	{
		this.biomes = biomes;
		this.cg = cg;
		this.geology = geology;
	}

	public void buildNoise(ChunkView chunk)
	{
		ChunkPos pos = chunk.getChunkPos();
		double[][] noises = new double[NOISE_POINTS_XZ * NOISE_POINTS_XZ][NOISE_POINTS_Y];
		sampleNoises(noises, pos.x() * NOISE_CELLS_XZ, pos.z() * NOISE_CELLS_XZ);

		if (chunk instanceof MinecraftChunkView mc)
		{
			buildMinecraftChunk(mc, noises);
		}
		else
		{
			buildGenericChunk(chunk, noises);
		}
	}

	private void buildMinecraftChunk(MinecraftChunkView chunk, double[][] noises)
	{
		Heightmap floor = chunk.chunk().getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		Heightmap surface = chunk.chunk().getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		for (int nX = 0; nX < NOISE_CELLS_XZ; nX++)
		{
			for (int nZ = 0; nZ < NOISE_CELLS_XZ; nZ++)
			{
				for (int nY = NOISE_CELLS_Y - 1; nY >= 0; nY--)
				{
					LevelChunkSection section = chunk.chunk().getSections()[nY * BLOCKS_PER_NOISE_CELL_Y / 16];

					double[] densitiesX0Z0 = noises[getNoiseIndex(nX, nZ)];
					double[] densitiesX1Z0 = noises[getNoiseIndex(nX + 1, nZ)];
					double[] densitiesX0Z1 = noises[getNoiseIndex(nX, nZ + 1)];
					double[] densitiesX1Z1 = noises[getNoiseIndex(nX + 1, nZ + 1)];

					for (int pY = 0; pY < BLOCKS_PER_NOISE_CELL_Y; pY++)
					{
						double yProgress = pY / (double)BLOCKS_PER_NOISE_CELL_Y;
						int rY = (nY * BLOCKS_PER_NOISE_CELL_Y) + pY + WORLD_MIN_Y;
						double x0z0 = lerpVertical(densitiesX0Z0, nY, yProgress);
						double x1z0 = lerpVertical(densitiesX1Z0, nY, yProgress);
						double x0z1 = lerpVertical(densitiesX0Z1, nY, yProgress);
						double x1z1 = lerpVertical(densitiesX1Z1, nY, yProgress);

						for (int pX = 0; pX < BLOCKS_PER_NOISE_CELL_XZ; pX++)
						{
							double xProgress = pX / (double)BLOCKS_PER_NOISE_CELL_XZ;
							int rX = nX * BLOCKS_PER_NOISE_CELL_XZ + pX;
							double z0 = Mth.lerp(xProgress, x0z0, x1z0);
							double z1 = Mth.lerp(xProgress, x0z1, x1z1);

							for (int pZ = 0; pZ < BLOCKS_PER_NOISE_CELL_XZ; pZ++)
							{
								double zProgress = pZ / (double)BLOCKS_PER_NOISE_CELL_XZ;
								int rZ = nZ * BLOCKS_PER_NOISE_CELL_XZ + pZ;
								double density = Mth.lerp(zProgress, z0, z1);

								BlockState state = density > 0 ? geology : Blocks.AIR.defaultBlockState();

								floor.update(rX, rY, rZ, state);
								surface.update(rX, rY, rZ, state);

								section.setBlockState(rX, rY & 15, rZ, state, false);
							}
						}
					}
				}
			}
		}

		//		Heightmap.populateHeightmaps(chunk.chunk(), Set.of(Heightmap.Type.OCEAN_FLOOR_WG, Heightmap.Type.WORLD_SURFACE_WG));
	}

	private void buildGenericChunk(ChunkView chunk, double[][] noises)
	{
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int nX = 0; nX < NOISE_CELLS_XZ; nX++)
		{
			for (int nZ = 0; nZ < NOISE_CELLS_XZ; nZ++)
			{
				for (int nY = 0; nY < NOISE_CELLS_Y; nY++)
				{
					double[] densitiesX0Z0 = noises[getNoiseIndex(nX, nZ)];
					double[] densitiesX1Z0 = noises[getNoiseIndex(nX + 1, nZ)];
					double[] densitiesX0Z1 = noises[getNoiseIndex(nX, nZ + 1)];
					double[] densitiesX1Z1 = noises[getNoiseIndex(nX + 1, nZ + 1)];

					for (int pY = 0; pY < BLOCKS_PER_NOISE_CELL_Y; pY++)
					{
						double yProgress = pY / (double)BLOCKS_PER_NOISE_CELL_Y;
						int rY = (nY * BLOCKS_PER_NOISE_CELL_Y) + pY + WORLD_MIN_Y;
						double x0z0 = lerpVertical(densitiesX0Z0, nY, yProgress);
						double x1z0 = lerpVertical(densitiesX1Z0, nY, yProgress);
						double x0z1 = lerpVertical(densitiesX0Z1, nY, yProgress);
						double x1z1 = lerpVertical(densitiesX1Z1, nY, yProgress);

						for (int pX = 0; pX < BLOCKS_PER_NOISE_CELL_XZ; pX++)
						{
							double xProgress = pX / (double)BLOCKS_PER_NOISE_CELL_XZ;
							int rX = nX * BLOCKS_PER_NOISE_CELL_XZ + pX;
							double z0 = Mth.lerp(xProgress, x0z0, x1z0);
							double z1 = Mth.lerp(xProgress, x0z1, x1z1);

							for (int pZ = 0; pZ < BLOCKS_PER_NOISE_CELL_XZ; pZ++)
							{
								double zProgress = pZ / (double)BLOCKS_PER_NOISE_CELL_XZ;
								int rZ = nZ * BLOCKS_PER_NOISE_CELL_XZ + pZ;
								double density = Mth.lerp(zProgress, z0, z1);

								pos.set(rX, rY, rZ);
								chunk.setBlockState(pos, density > 0 ? geology : Blocks.AIR.defaultBlockState());
							}
						}
					}
				}
			}
		}
	}

	private static int getNoiseIndex(int x, int z)
	{
		return (x * NOISE_POINTS_XZ) + z;
	}

	private void sampleNoises(double[][] noises, int x, int z)
	{
		for (int x1 = 0; x1 < NOISE_POINTS_XZ; x1++)
		{
			for (int z1 = 0; z1 < NOISE_POINTS_XZ; z1++)
			{
				sampleNoiseColumn(noises[getNoiseIndex(x1, z1)], x + x1, z + z1);
			}
		}
	}

	/**
	 * Samples the pre-surface density column using the same biome blending,
	 * noise lattice, and trilinear interpolation used during chunk generation.
	 */
	public NoiseColumn getBaseColumn(int blockX, int blockZ, int minY, int height)
	{
		NoiseColumn column = new NoiseColumn(minY, height);
		int gridX = Math.floorDiv(blockX, BLOCKS_PER_NOISE_CELL_XZ);
		int gridZ = Math.floorDiv(blockZ, BLOCKS_PER_NOISE_CELL_XZ);
		double xProgress = Math.floorMod(blockX, BLOCKS_PER_NOISE_CELL_XZ) / (double)BLOCKS_PER_NOISE_CELL_XZ;
		double zProgress = Math.floorMod(blockZ, BLOCKS_PER_NOISE_CELL_XZ) / (double)BLOCKS_PER_NOISE_CELL_XZ;

		double[][] cornerDensities = new double[4][NOISE_POINTS_Y];
		sampleNoiseColumn(cornerDensities[0], gridX, gridZ);
		sampleNoiseColumn(cornerDensities[1], gridX + 1, gridZ);
		sampleNoiseColumn(cornerDensities[2], gridX, gridZ + 1);
		sampleNoiseColumn(cornerDensities[3], gridX + 1, gridZ + 1);

		for (int noiseY = NOISE_CELLS_Y - 1; noiseY >= 0; noiseY--)
		{
			for (int localY = 0; localY < BLOCKS_PER_NOISE_CELL_Y; localY++)
			{
				double yProgress = localY / (double)BLOCKS_PER_NOISE_CELL_Y;
				double density = Mth.lerp2(
						xProgress,
						zProgress,
						lerpVertical(cornerDensities[0], noiseY, yProgress),
						lerpVertical(cornerDensities[1], noiseY, yProgress),
						lerpVertical(cornerDensities[2], noiseY, yProgress),
						lerpVertical(cornerDensities[3], noiseY, yProgress));
				int blockY = noiseY * BLOCKS_PER_NOISE_CELL_Y + localY + WORLD_MIN_Y;
				if (density > 0.0 && blockY >= minY && blockY < minY + height)
				{
					column.setSolid(blockY);
				}
			}
		}

		return column;
	}

	private void sampleNoiseColumn(double[] densities, int gridX, int gridZ)
	{
		var weights = getTerrainWeights(gridX, gridZ);
		for (int noiseY = 0; noiseY < NOISE_POINTS_Y; noiseY++)
		{
			densities[noiseY] = sampleDensity(weights, gridX, noiseY + NOISE_MIN_Y, gridZ);
		}
	}

	private Reference2DoubleMap<TerrainBuilder> getTerrainWeights(int gridX, int gridZ)
	{
		Reference2DoubleMap<TerrainBuilder> builders = new Reference2DoubleOpenHashMap<>();
		for (int xOffset = -BIOME_BLEND_RADIUS; xOffset <= BIOME_BLEND_RADIUS; xOffset++)
		{
			for (int zOffset = -BIOME_BLEND_RADIUS; zOffset <= BIOME_BLEND_RADIUS; zOffset++)
			{
				TerrainBiome biome = this.biomes.getBiome(gridX + xOffset, gridZ + zOffset);
				builders.mergeDouble(biome.terrain(), 1.0, Double::sum);
			}
		}

		return builders;
	}

	private static double sampleDensity(Reference2DoubleMap<TerrainBuilder> builders, int x, int y, int z)
	{
		double density = 0.0;
		for (Reference2DoubleMap.Entry<TerrainBuilder> entry : builders.reference2DoubleEntrySet())
		{
			density += entry.getKey().build(x, y, z) * (entry.getDoubleValue() / BIOME_BLEND_SAMPLE_COUNT);
		}

		return density;
	}

	private static double lerpVertical(double[] densities, int noiseY, double yProgress)
	{
		return Mth.lerp(yProgress, densities[noiseY], densities[noiseY + 1]);
	}

	public void buildSurface(ChunkView chunk)
	{
		Random random = new Random();
		int cx = chunk.getChunkPos().x();
		int cz = chunk.getChunkPos().z();
		for (int x = 0; x < 16; x++)
		{
			for (int z = 0; z < 16; z++)
			{
				// TODO: biome interpolator class
				TerrainBiome biome = biomes.getBiome(cx * 4 + (x >> 2), cz * 4 + (z >> 2));
				random.setSeed((cx * 16L + x) * 341873128712L + (cz * 16L + z) * 132897987541L);
				int height = chunk.sampleHeightmap(Heightmap.Types.WORLD_SURFACE_WG, x, z);
				biome.surface().build(chunk, cx * 16 + x, cz * 16 + z, height, random, geology, Blocks.WATER.defaultBlockState());
			}
		}
	}

	public void generateDecorations(WorldGenView world, ChunkView chunk)
	{
		TerrainBiome biome = biomes.getBiome(chunk.getChunkPos().x() * 4 + 2, chunk.getChunkPos().z() * 4 + 2);

		Random random = new Random();
		long popSeed = setPopulationSeed(random, world.getSeed(), chunk.getChunkPos().x(), chunk.getChunkPos().z());
		int i = 0;
		for (ConfiguredDecoration decoration : biome.decorations())
		{
			setDecoratorSeed(random, popSeed, 1, ++i);

			decoration.generate(world, this.cg, random, chunk.getChunkPos().getWorldPosition());
		}
	}

	public long setPopulationSeed(Random random, long worldSeed, int blockX, int blockZ)
	{
		random.setSeed(worldSeed);
		long l = random.nextLong() | 1L;
		long m = random.nextLong() | 1L;
		long n = (long)blockX * l + (long)blockZ * m ^ worldSeed;
		random.setSeed(n);
		return n;
	}

	public void setDecoratorSeed(Random random, long populationSeed, int index, int step)
	{
		long l = populationSeed + (long)index + (long)(10000 * step);
		random.setSeed(l);
	}
}
