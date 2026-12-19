package dev.pswg.util.worldgen.mc;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.pswg.util.worldgen.TerrainGenerator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;

/**
 * Generates Tatooine terrain using PSWG's custom terrain and decoration layers.
 */
public class GalaxiesChunkGenerator extends ChunkGenerator
{
	public static final MapCodec<GalaxiesChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(
			instance -> instance.group(BiomeSource.CODEC.fieldOf("biome_source").forGetter(GalaxiesChunkGenerator::getBiomeSource)).apply(instance, GalaxiesChunkGenerator::new));

	private final TerrainGenerator backing;

	public GalaxiesChunkGenerator(BiomeSource biomeSource)
	{
		super(biomeSource);

		if (!(biomeSource instanceof GalaxiesBiomeSource bs))
		{
			throw new IllegalStateException("Biome source must be galaxies biome source");
		}

		this.backing = new TerrainGenerator(100, bs.getBackingGen(), this, Blocks.STONE.defaultBlockState());
	}

	@Override
	public BiomeSource getBiomeSource()
	{
		return super.getBiomeSource();
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec()
	{
		return CODEC;
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region)
	{

	}

	@Override
	public int getGenDepth()
	{
		return TerrainGenerator.WORLD_HEIGHT;
	}

	/**
	 * Builds custom terrain and surface layers during Minecraft's terrain stage.
	 *
	 * @param chunk the chunk being generated
	 * @param blender the blender for old-world terrain transitions
	 * @param randomState the worldgen random state
	 * @param structureManager the structure manager
	 * @param carverBiomeRegion the optional region used for carver biome sampling
	 * @param possibleBiomes the possible biomes in the generated chunk
	 * @return the completed chunk
	 */
	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(
			ChunkAccess chunk,
			Blender blender,
			RandomState randomState,
			StructureManager structureManager,
			@Nullable WorldGenRegion carverBiomeRegion,
			Set<Holder<Biome>> possibleBiomes)
	{
		this.backing.buildNoise(new MinecraftChunkView(chunk));
		this.backing.buildSurface(new MinecraftChunkView(chunk));

		return CompletableFuture.completedFuture(chunk);
	}

	@Override
	public void applyBiomeDecoration(WorldGenLevel world, ChunkAccess chunk, StructureManager structureAccessor)
	{
		this.backing.generateDecorations(new MinecraftWorldView(world), new MinecraftChunkView(chunk));
	}

	@Override
	public int getSeaLevel()
	{
		return 0;
	}

	@Override
	public int getMinY()
	{
		return TerrainGenerator.WORLD_MIN_Y;
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor world, RandomState noiseConfig)
	{
		return this.backing.getBaseColumn(x, z, world.getMinY(), world.getHeight());
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> addFact, RandomState noiseConfig, BlockPos pos, SamplerContext samplerContext)
	{

	}
}
