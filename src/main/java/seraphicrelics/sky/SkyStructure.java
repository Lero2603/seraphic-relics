package seraphicrelics.sky;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** Finds dry ground for the foot of the staircase, with no mountains that would reach up to the islands. */
public class SkyStructure extends Structure {
	public static final MapCodec<SkyStructure> CODEC = simpleCodec(SkyStructure::new);

	/** How much the ground may differ around the foot of the staircase. */
	private static final int MAX_SLOPE = 6;
	/** How far the ground anywhere below may rise above the foot of the staircase. */
	private static final int MAX_HILL = 18;
	/** In chunks; the staircase must not end in a house. */
	private static final int VILLAGE_DISTANCE = 5;

	public SkyStructure(StructureSettings settings) {
		super(settings);
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		BlockPos middle = new BlockPos(context.chunkPos().getMiddleBlockX(), 0, context.chunkPos().getMiddleBlockZ());
		for (Rotation rotation : Rotation.getShuffled(context.random())) {
			Optional<BlockPos> ground = foot(context, middle, rotation);
			if (ground.isPresent()) {
				BlockPos center = middle.atY(ground.get().getY());
				long seed = context.random().nextLong();
				return Optional.of(new GenerationStub(center, builder -> addPieces(builder, center, rotation, seed)));
			}
		}
		return Optional.empty();
	}

	/** The place where the staircase starts, if this side is good for it. */
	private static Optional<BlockPos> foot(GenerationContext context, BlockPos middle, Rotation rotation) {
		BlockPos foot = middle.offset(new BlockPos(SkyPiece.Part.STAIRCASE.x, 0, SkyPiece.Part.STAIRCASE.z).rotate(rotation));
		int lowest = Integer.MAX_VALUE;
		int highest = Integer.MIN_VALUE;
		int sum = 0;
		for (int dx = -8; dx <= 8; dx += 8) {
			for (int dz = -8; dz <= 8; dz += 8) {
				int ground = height(context, foot.getX() + dx, foot.getZ() + dz);
				if (ground < context.chunkGenerator().getSeaLevel() - 1) {
					return Optional.empty();
				}
				lowest = Math.min(lowest, ground);
				highest = Math.max(highest, ground);
				sum += ground;
			}
		}
		int y = Math.round(sum / 9F);
		if (highest - lowest > MAX_SLOPE || y + SkyPiece.Part.ARENA.y + SkyPiece.TOP > context.heightAccessor().getMaxY()) {
			return Optional.empty();
		}
		for (int x = -80; x <= 80; x += 20) {
			for (int z = -80; z <= 80; z += 20) {
				if (height(context, middle.getX() + x, middle.getZ() + z) > y + MAX_HILL) {
					return Optional.empty();
				}
			}
		}
		return nearVillage(context, new ChunkPos(foot)) ? Optional.empty() : Optional.of(foot.atY(y));
	}

	/** The exclusion zone of the placement is already taken by the citadels, and it does not know about the foot of the staircase. */
	private static boolean nearVillage(GenerationContext context, ChunkPos foot) {
		return context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).get(BuiltinStructureSets.VILLAGES)
				.map(set -> set.value().placement() instanceof RandomSpreadStructurePlacement villages && isNear(context, villages, foot)).orElse(false);
	}

	private static boolean isNear(GenerationContext context, RandomSpreadStructurePlacement villages, ChunkPos foot) {
		for (int dx = -VILLAGE_DISTANCE; dx <= VILLAGE_DISTANCE; dx += VILLAGE_DISTANCE) {
			for (int dz = -VILLAGE_DISTANCE; dz <= VILLAGE_DISTANCE; dz += VILLAGE_DISTANCE) {
				ChunkPos village = villages.getPotentialStructureChunk(context.seed(), foot.x + dx, foot.z + dz);
				if (village.getChessboardDistance(foot) <= VILLAGE_DISTANCE) {
					return true;
				}
			}
		}
		return false;
	}

	/** Every island is a piece of its own, or each chunk would have to calculate all of them. */
	private static void addPieces(StructurePiecesBuilder builder, BlockPos center, Rotation rotation, long seed) {
		RandomSource random = RandomSource.create(seed);
		for (SkyPiece.Part part : SkyPiece.Part.values()) {
			BlockPos offset = new BlockPos(part.x, part.y, part.z).rotate(rotation);
			builder.addPiece(new SkyPiece(part, center.offset(offset), rotation, random.nextLong()));
		}
	}

	private static int height(GenerationContext context, int x, int z) {
		return context.chunkGenerator().getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
	}

	@Override
	public StructureType<?> type() {
		return Sky.STRUCTURE;
	}
}
