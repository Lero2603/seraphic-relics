package seraphicrelics.citadel;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/** Finds dry and fairly flat ground for the citadel. */
public class CitadelStructure extends Structure {
	public static final MapCodec<CitadelStructure> CODEC = simpleCodec(CitadelStructure::new);

	private static final int MAX_SLOPE = 18;
	/** How many of the 25 measured points may be under water, such as a pond or the bend of a river. */
	private static final int MAX_WET = 4;

	public CitadelStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int x = context.chunkPos().getMiddleBlockX();
		int z = context.chunkPos().getMiddleBlockZ();
		int lowest = Integer.MAX_VALUE;
		int highest = Integer.MIN_VALUE;
		int sum = 0;
		int wet = 0;
		// From the corners inwards: bad places are mostly found out at once.
		for (int radius = 30; radius >= 0; radius -= 15) {
			for (int dx = -radius; dx <= radius; dx += 15) {
				for (int dz = -radius; dz <= radius; dz += 15) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
						continue;
					}
					int ground = height(context, x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG);
					if (ground < context.chunkGenerator().getSeaLevel() - 1 && ++wet > MAX_WET) {
						return Optional.empty();
					}
					lowest = Math.min(lowest, ground);
					highest = Math.max(highest, ground);
					sum += ground;
					if (highest - lowest > MAX_SLOPE) {
						return Optional.empty();
					}
				}
			}
		}

		BlockPos center = new BlockPos(x, Math.max(Math.round(sum / 25F), context.chunkGenerator().getSeaLevel()), z);
		if (center.getY() + CitadelPiece.HEIGHT > context.heightAccessor().getMaxY()) {
			return Optional.empty();
		}
		Rotation rotation = gateSide(context, center);
		long seed = context.random().nextLong();
		return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new CitadelPiece(center, rotation, seed))));
	}

	/** The gate looks to the side with the most even ground, and to water only if there is nothing else. */
	private static Rotation gateSide(GenerationContext context, BlockPos center) {
		Rotation best = Rotation.NONE;
		int least = Integer.MAX_VALUE;
		for (Rotation rotation : Rotation.getShuffled(context.random())) {
			Direction side = rotation.rotate(Direction.NORTH);
			int bad = 0;
			for (int distance = CitadelPiece.RADIUS + 2; distance <= CitadelPiece.RADIUS + 14; distance += 6) {
				int ground = height(context, center.getX() + side.getStepX() * distance, center.getZ() + side.getStepZ() * distance, Heightmap.Types.OCEAN_FLOOR_WG);
				bad += Math.abs(ground - center.getY()) + (ground < context.chunkGenerator().getSeaLevel() - 1 ? 50 : 0);
			}
			if (bad < least) {
				least = bad;
				best = rotation;
			}
		}
		return best;
	}

	@Override
	public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunk, ChunkPos chunkPos, PiecesContainer pieces) {
		for (StructurePiece piece : pieces.pieces()) {
			if (piece instanceof CitadelPiece citadel) {
				citadel.road(level, chunk);
			}
		}
	}

	private static int height(GenerationContext context, int x, int z, Heightmap.Types type) {
		return context.chunkGenerator().getFirstOccupiedHeight(x, z, type, context.heightAccessor(), context.randomState());
	}

	@Override
	public StructureType<?> type() {
		return Citadel.STRUCTURE;
	}
}
