package seraphicrelics.citadel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.Nullable;
import seraphicrelics.SeraphicRelics;

/**
 * The whole tower. It is built anew for every chunk it touches, always with the same random numbers, and only the blocks
 * inside the chunk are placed. Coordinates are counted from the middle of the ground floor, and the gate looks to -z.
 *
 * <p>A wide square keep with a round turret on every corner and a terrace on top, where the hall of the boss stands. On every
 * floor of the keep a great chamber is surrounded by the rooms of {@link CitadelRooms}. The way up is a spiral staircase in the
 * turrets, and it changes between two opposite corners, so every floor has to be crossed.
 */
public class CitadelPiece extends StructurePiece {
	/** From the ground to the tip of the spire. */
	public static final int HEIGHT = 80;
	static final int RADIUS = 33;
	static final int FLOOR_HEIGHT = 8;
	private static final int WALL = 26;
	/** How far the floors of the keep reach from the middle. */
	static final int ROOM = 24;
	private static final int HALL_WALL = 16;
	/** The same for the hall of the boss, and for the great chambers below it. */
	private static final int HALL = 14;
	private static final int HALL_Y = Citadel.FLOORS * FLOOR_HEIGHT;
	private static final int ROOF_Y = HALL_Y + 16;
	private static final int FOUNDATION = 40;
	/** Half of the width of the gatehouse. */
	private static final int GATEHOUSE = 8;
	/** Ordinary chests in every great chamber, besides those in the side rooms. */
	private static final int CHAMBER_CHESTS = 2;
	/** Half of the angle of the doorway and the landing of a staircase. */
	private static final double LANDING = 0.5;

	private final Rotation rotation;
	private final long seed;

	// Only used while the piece is being placed.
	final class Brush {
		final WorldGenLevel level;
		final BoundingBox chunk;
		final RandomSource random = RandomSource.create(seed);
		final List<BlockPos> connected = new ArrayList<>();
		/** What stands right on the floors, also outside the chunk, where the world must not be read. */
		private final Set<Long> taken = new HashSet<>();
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		Brush(WorldGenLevel level, BoundingBox chunk) {
			this.level = level;
			this.chunk = chunk;
		}

		void set(int x, int y, int z, BlockState state) {
			if (y % FLOOR_HEIGHT == 1) {
				if (state.isAir()) {
					taken.remove(column(x, y, z));
				} else {
					taken.add(column(x, y, z));
				}
			}
			move(pos, x, y, z);
			if (chunk.isInside(pos)) {
				level.setBlock(pos, state.rotate(rotation), Block.UPDATE_CLIENTS);
				Block block = state.getBlock();
				if (block instanceof CrossCollisionBlock || block instanceof WallBlock || block instanceof StairBlock) {
					connected.add(pos.immutable());
				}
			}
		}

		void set(int x, int y, int z, Block block) {
			set(x, y, z, block.defaultBlockState());
		}

		void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
			fill(x1, y1, z1, x2, y2, z2, block.defaultBlockState());
		}

		void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
			for (int y = y1; y <= y2; y++) {
				for (int x = x1; x <= x2; x++) {
					for (int z = z1; z <= z2; z++) {
						set(x, y, z, state);
					}
				}
			}
		}

		private static long column(int x, int y, int z) {
			return BlockPos.asLong(x, y, z);
		}

		boolean isFree(int x, int y, int z) {
			return !taken.contains(column(x, y, z));
		}

		Block pick(Block... blocks) {
			return blocks[random.nextInt(blocks.length)];
		}

		/** Empties a part of the world before anything is built there. */
		void clear(int radius, int y1, int y2) {
			BlockPos center = world(0, 0, 0);
			for (int x = Math.max(chunk.minX(), center.getX() - radius); x <= Math.min(chunk.maxX(), center.getX() + radius); x++) {
				for (int z = Math.max(chunk.minZ(), center.getZ() - radius); z <= Math.min(chunk.maxZ(), center.getZ() + radius); z++) {
					for (int y = y1; y <= y2; y++) {
						if (chunk.isInside(pos.set(x, center.getY() + y, z))) {
							level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
						}
					}
				}
			}
		}

		/** Lets fences, bars, walls and stairs join their neighbours. */
		void connect() {
			for (BlockPos pos : connected) {
				ChunkAccess access = level.getChunk(pos);
				if (access instanceof ProtoChunk) {
					access.markPosForPostprocessing(pos);
				} else {
					level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	public CitadelPiece(BlockPos center, Rotation rotation, long seed) {
		super(Citadel.PIECE, 0, new BoundingBox(center.getX() - RADIUS, center.getY(), center.getZ() - RADIUS,
				center.getX() + RADIUS, center.getY() + HEIGHT, center.getZ() + RADIUS));
		this.rotation = rotation;
		this.seed = seed;
	}

	public CitadelPiece(CompoundTag tag) {
		super(Citadel.PIECE, tag);
		this.rotation = tag.read("rotation", Rotation.CODEC).orElse(Rotation.NONE);
		this.seed = tag.getLongOr("seed", 0);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.store("rotation", Rotation.CODEC, rotation);
		tag.putLong("seed", seed);
	}

	private void move(BlockPos.MutableBlockPos pos, int x, int y, int z) {
		int centerX = boundingBox.minX() + RADIUS;
		int centerZ = boundingBox.minZ() + RADIUS;
		int worldY = boundingBox.minY() + y;
		switch (rotation) {
			case NONE -> pos.set(centerX + x, worldY, centerZ + z);
			case CLOCKWISE_90 -> pos.set(centerX - z, worldY, centerZ + x);
			case CLOCKWISE_180 -> pos.set(centerX - x, worldY, centerZ - z);
			case COUNTERCLOCKWISE_90 -> pos.set(centerX + z, worldY, centerZ - x);
		}
	}

	private BlockPos world(int x, int y, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		move(pos, x, y, z);
		return pos.immutable();
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource ignored,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
		Brush b = new Brush(level, chunk);
		foundation(b);
		keep(b);
		for (int floor = 0; floor <= Citadel.FLOORS; floor++) {
			int y = floor * FLOOR_HEIGHT;
			slab(b, floor, y);
			switch (floor) {
				case 0 -> garrison(b, y);
				case 1 -> crypt(b, y);
				case 2 -> library(b, y);
				case 3 -> forge(b, y);
				case 4 -> sanctum(b, y);
				default -> hall(b, y);
			}
			if (floor < Citadel.FLOORS) {
				new CitadelRooms(this, b, floor, y).build();
			}
		}
		roof(b);
		// After the floors: the turrets stand in the corners of the rooms.
		for (int x = -1; x <= 1; x += 2) {
			for (int z = -1; z <= 1; z += 2) {
				turret(b, x, z);
			}
		}
		gate(b);
		for (int floor = 0; floor <= Citadel.FLOORS; floor++) {
			chests(b, floor);
		}
		b.connect();
		spawnBoss(level, chunk);
	}

	// ---- The building ----

	private static boolean inTurret(int x, int z) {
		int dx = Math.abs(x) - WALL;
		int dz = Math.abs(z) - WALL;
		return dx * dx + dz * dz <= 30;
	}

	/** Down to solid ground under everything, so that the citadel never hangs over a slope. */
	private void foundation(Brush b) {
		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				boolean keep = Math.max(Math.abs(x), Math.abs(z)) <= WALL + 2;
				boolean porch = Math.abs(x) <= GATEHOUSE + 1 && z < 0;
				if (!keep && !porch && !inTurret(x, z)) {
					continue;
				}
				BlockPos.MutableBlockPos pos = world(x, -1, z).mutable();
				if (!b.chunk.isInside(pos)) {
					continue;
				}
				for (int i = 0; i < FOUNDATION && pos.getY() > b.level.getMinY(); i++) {
					BlockState state = b.level.getBlockState(pos);
					if (state.isSolidRender() && i > 1) {
						break;
					}
					b.level.setBlock(pos, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
					pos.move(Direction.DOWN);
				}
			}
		}
	}

	/** Dark at the bottom, lighter above, like a tower that grew out of the deep. */
	private static BlockState masonry(Brush b, int y) {
		if (b.random.nextInt(20) > y - 4) {
			return b.pick(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS,
					Blocks.COBBLED_DEEPSLATE).defaultBlockState();
		}
		if (y < 32 && b.random.nextInt(5) == 0) {
			return b.pick(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE).defaultBlockState();
		}
		return b.pick(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS,
				Blocks.ANDESITE).defaultBlockState();
	}

	private void keep(Brush b) {
		b.clear(WALL + 1, 1, ROOF_Y + 1);
		for (int y = 0; y < HALL_Y; y++) {
			boolean band = y % FLOOR_HEIGHT == 0;
			for (int along = -WALL; along <= WALL; along++) {
				for (int side = 0; side < 4; side++) {
					onSide(b, side, along, y, WALL, band ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : masonry(b, y));
					onSide(b, side, along, y, WALL - 1, lining(b, y / FLOOR_HEIGHT));
				}
			}
		}
		for (int side = 0; side < 4; side++) {
			for (int along = -15; along <= 15; along += 10) {
				buttress(b, side, along);
			}
			// A cornice under the parapet of the terrace.
			parapet(b, side, 21, HALL_Y, WALL + 1);
			for (int floor = 0; floor < Citadel.FLOORS; floor++) {
				for (int along = -10; along <= 10; along += 10) {
					if (floor > 0 || side > 0 || along != 0) {
						window(b, side, along - 1, along + 1, floor * FLOOR_HEIGHT + 3, 3, WALL, Blocks.IRON_BARS);
					}
				}
			}
		}
		hallWalls(b);
	}

	/** Gets thinner in two steps on its way up. */
	private static void buttress(Brush b, int side, int along) {
		for (int y = 0; y < HALL_Y - 2; y++) {
			onSide(b, side, along, y, WALL + 1, masonry(b, y));
		}
		for (int i = -1; i <= 1; i++) {
			for (int y = 0; y < 26; y++) {
				onSide(b, side, along + i, y, WALL + 1, masonry(b, y));
			}
			for (int y = 0; y < 14; y++) {
				onSide(b, side, along + i, y, WALL + 2, masonry(b, y));
			}
			if (i != 0) {
				onSide(b, side, along + i, 26, WALL + 1, stairs(Blocks.DEEPSLATE_TILE_STAIRS, inwards(side), false));
			}
			onSide(b, side, along + i, 14, WALL + 2, stairs(Blocks.DEEPSLATE_TILE_STAIRS, inwards(side), false));
		}
	}

	private static void parapet(Brush b, int side, int length, int y, int distance) {
		for (int along = -length; along <= length; along++) {
			onSide(b, side, along, y - 2, distance, stairs(Blocks.DEEPSLATE_TILE_STAIRS, inwards(side), true));
			onSide(b, side, along, y - 1, distance, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
			onSide(b, side, along, y, distance, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
			onSide(b, side, along, y + 1, distance, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
			if (Math.floorMod(along, 4) < 2) {
				onSide(b, side, along, y + 2, distance, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
				onSide(b, side, along, y + 3, distance, slabBlock(Blocks.DEEPSLATE_BRICK_SLAB, false));
			}
		}
	}

	/** The second step of the citadel: the hall of the boss in the middle of the terrace. */
	private static void hallWalls(Brush b) {
		for (int y = HALL_Y; y < ROOF_Y; y++) {
			for (int along = -HALL_WALL; along <= HALL_WALL; along++) {
				for (int side = 0; side < 4; side++) {
					onSide(b, side, along, y, HALL_WALL, y == HALL_Y ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : masonry(b, y));
					onSide(b, side, along, y, HALL_WALL - 1, lining(b, Citadel.FLOORS));
				}
			}
		}
		for (int side = 0; side < 4; side++) {
			for (int along : new int[]{-9, -4, 4, 9}) {
				for (int y = HALL_Y + 1; y < ROOF_Y - 2; y++) {
					onSide(b, side, along, y, HALL_WALL + 1, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
				}
				onSide(b, side, along, HALL_Y + 1, HALL_WALL + 2, stairs(Blocks.POLISHED_DEEPSLATE_STAIRS, inwards(side), false));
			}
			parapet(b, side, 15, ROOF_Y, HALL_WALL + 1);
			boolean entrance = side == 2;
			window(b, side, -7, -6, HALL_Y + 3, 8, HALL_WALL, Blocks.PURPLE_STAINED_GLASS_PANE);
			window(b, side, 6, 7, HALL_Y + 3, 8, HALL_WALL, Blocks.PURPLE_STAINED_GLASS_PANE);
			window(b, side, -1, 1, HALL_Y + (entrance ? 9 : 3), entrance ? 3 : 9, HALL_WALL, Blocks.MAGENTA_STAINED_GLASS_PANE);
			// A pinnacle on every corner.
			int cornerX = side == 0 || side == 3 ? -HALL_WALL : HALL_WALL;
			int cornerZ = side < 2 ? -HALL_WALL : HALL_WALL;
			for (int y = HALL_Y + 1; y < ROOF_Y + 6; y++) {
				for (int dx = -1; dx <= 1; dx++) {
					for (int dz = -1; dz <= 1; dz++) {
						// Only outside: the corner of the hall itself stays free.
						if (Math.max(Math.abs(cornerX + dx), Math.abs(cornerZ + dz)) >= HALL_WALL - 1) {
							b.set(cornerX + dx, y, cornerZ + dz, (y - HALL_Y) % 8 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS);
						}
					}
				}
			}
			for (int i = 0; i < 4; i++) {
				Direction facing = Direction.from2DDataValue(i);
				b.set(cornerX - facing.getStepX(), ROOF_Y + 6, cornerZ - facing.getStepZ(), stairs(Blocks.DEEPSLATE_TILE_STAIRS, facing, false));
			}
			b.fill(cornerX, ROOF_Y + 6, cornerZ, cornerX, ROOF_Y + 7, cornerZ, Blocks.DEEPSLATE_TILES);
			b.set(cornerX, ROOF_Y + 8, cornerZ, Blocks.POLISHED_DEEPSLATE_WALL);
			b.set(cornerX, ROOF_Y + 9, cornerZ, Blocks.SOUL_LANTERN);
		}
		// The only way in, on the side away from the treasure.
		for (int x = -3; x <= 3; x++) {
			for (int y = HALL_Y + 1; y <= HALL_Y + 7; y++) {
				boolean open = Math.abs(x) <= 2 && y <= HALL_Y + (Math.abs(x) == 2 ? 5 : 6);
				b.set(x, y, HALL_WALL, open ? Blocks.AIR : Blocks.CRYING_OBSIDIAN);
				b.set(x, y, HALL_WALL - 1, open ? Blocks.AIR : Blocks.POLISHED_BLACKSTONE_BRICKS);
			}
		}
	}

	/** The walls of a floor as they look from inside. */
	static BlockState lining(Brush b, int floor) {
		Block block = switch (floor) {
			case 0 -> b.pick(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
			case 1 -> b.pick(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE);
			case 2 -> b.pick(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_PLANKS,
					Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_WOOD);
			case 3 -> b.pick(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
			case 4 -> b.pick(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICKS);
			default -> b.pick(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES);
		};
		return block.defaultBlockState();
	}

	/** Side 0 is the front (-z), then clockwise. */
	static void onSide(Brush b, int side, int along, int y, int distance, BlockState state) {
		switch (side) {
			case 0 -> b.set(along, y, -distance, state);
			case 1 -> b.set(distance, y, along, state);
			case 2 -> b.set(-along, y, distance, state);
			default -> b.set(-distance, y, -along, state);
		}
	}

	private static Direction inwards(int side) {
		return switch (side) {
			case 0 -> Direction.SOUTH;
			case 1 -> Direction.WEST;
			case 2 -> Direction.NORTH;
			default -> Direction.EAST;
		};
	}

	private static void window(Brush b, int side, int from, int to, int y, int height, int wall, Block filling) {
		for (int along = from; along <= to; along++) {
			for (int i = 0; i < height; i++) {
				onSide(b, side, along, y + i, wall, filling.defaultBlockState());
				onSide(b, side, along, y + i, wall - 1, Blocks.AIR.defaultBlockState());
			}
			onSide(b, side, along, y - 1, wall, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
			onSide(b, side, along, y + height, wall, Blocks.CHISELED_DEEPSLATE.defaultBlockState());
		}
	}

	static BlockState stairs(Block block, Direction facing, boolean upsideDown) {
		return block.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	static BlockState slabBlock(Block block, boolean top) {
		return block.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	static BlockState log(Block block, Direction.Axis axis) {
		return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
	}

	static BlockState candles(Block block, int count) {
		return block.defaultBlockState().setValue(CandleBlock.CANDLES, count).setValue(CandleBlock.LIT, true);
	}

	static void hangingLantern(Brush b, int x, int z, int ceiling, int chain, Block lantern) {
		for (int i = 1; i <= chain; i++) {
			b.set(x, ceiling - i, z, Blocks.IRON_CHAIN);
		}
		b.set(x, ceiling - chain - 1, z, lantern.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	private void slab(Brush b, int floor, int y) {
		int size = floor == Citadel.FLOORS ? WALL : ROOM;
		for (int x = -size; x <= size; x++) {
			for (int z = -size; z <= size; z++) {
				if (floor == Citadel.FLOORS && Math.max(Math.abs(x), Math.abs(z)) > HALL) {
					terraceFloor(b, x, y, z);
					continue;
				}
				Block block = switch (floor) {
					case 0 -> b.pick(Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.STONE_BRICKS);
					case 1 -> b.pick(Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.SOUL_SOIL);
					case 2 -> Math.floorMod(x, 5) == 0 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS;
					case 3 -> b.pick(Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE,
							Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
					case 4 -> (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES;
					default -> hallFloor(x, z);
				};
				b.set(x, y, z, block);
			}
		}
	}

	private static void terraceFloor(Brush b, int x, int y, int z) {
		int distance = Math.max(Math.abs(x), Math.abs(z));
		if (distance > HALL_WALL) {
			b.set(x, y, z, distance == 21 ? Blocks.POLISHED_DEEPSLATE
					: b.pick(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.DEEPSLATE_BRICKS));
		}
	}

	private static Block hallFloor(int x, int z) {
		if (Math.abs(x) + Math.abs(z) == 6 && (x == 0 || z == 0 || Math.abs(x) == Math.abs(z))) {
			return Blocks.PEARLESCENT_FROGLIGHT; // or the boss would stand in the dark
		}
		double distance = Math.sqrt(x * x + z * z);
		if (Math.abs(distance - 9) < 0.55 || Math.abs(distance - 3) < 0.55) {
			return Blocks.CRYING_OBSIDIAN;
		}
		if (distance < 9 && (x == 0 || z == 0 || Math.abs(x) == Math.abs(z))) {
			return Blocks.GILDED_BLACKSTONE;
		}
		return (x + z) % 2 == 0 ? Blocks.POLISHED_BLACKSTONE : Blocks.DEEPSLATE_TILES;
	}

	private void roof(Brush b) {
		for (int x = -HALL_WALL; x <= HALL_WALL; x++) {
			for (int z = -HALL_WALL; z <= HALL_WALL; z++) {
				int d = Math.max(Math.abs(x), Math.abs(z));
				if (d >= HALL) {
					b.set(x, ROOF_Y, z, Blocks.DEEPSLATE_TILES);
				} else if (d >= 3) {
					int y = ROOF_Y + HALL - 1 - d;
					b.set(x, y, z, Blocks.DEEPSLATE_TILES);
					b.set(x, y + 1, z, Math.abs(x) == Math.abs(z) ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES);
				} else {
					b.set(x, ROOF_Y + HALL - 3, z, d == 2 ? Blocks.POLISHED_DEEPSLATE : Blocks.PURPLE_STAINED_GLASS);
				}
			}
		}
		// A lantern tower with a spire over the glass.
		int base = ROOF_Y + HALL - 2;
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				int d = Math.max(Math.abs(x), Math.abs(z));
				if (Math.abs(x) == 2 && Math.abs(z) == 2) {
					b.fill(x, base, z, x, base + 3, z, Blocks.POLISHED_DEEPSLATE);
				} else if (d == 2) {
					b.fill(x, base, z, x, base + 3, z, Blocks.PURPLE_STAINED_GLASS_PANE);
				}
				for (int i = 0; i < 7; i++) {
					if (d <= 2 - i / 3) {
						b.set(x, base + 4 + i, z, Blocks.DEEPSLATE_TILES);
					}
				}
			}
		}
		b.set(0, base + 3, 0, Blocks.SEA_LANTERN);
		b.set(0, base + 11, 0, Blocks.LIGHTNING_ROD);
	}

	/** The corner with the staircase that leads up from the floor: back left, front right and so on. */
	private static boolean stairsUp(int floor, int sideX, int sideZ) {
		return floor < Citadel.FLOORS && (floor % 2 == 0 ? sideX < 0 && sideZ > 0 : sideX > 0 && sideZ < 0);
	}

	private void turret(Brush b, int sideX, int sideZ) {
		int top = HALL_Y + 14;
		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				int x = sideX * WALL + dx;
				int z = sideZ * WALL + dz;
				int r2 = dx * dx + dz * dz;
				// The angle from the direction to the middle of the keep, 0 to 2 pi.
				double angle = Mth.positiveModulo(Math.atan2(dz, dx) - Math.atan2(-sideZ, -sideX), Math.PI * 2);
				boolean landing = angle <= LANDING || angle >= Math.PI * 2 - LANDING;
				if (r2 <= 30) {
					for (int y = 0; y < top; y++) {
						int floor = Math.min(y / FLOOR_HEIGHT, Citadel.FLOORS);
						int above = y - floor * FLOOR_HEIGHT;
						boolean room = Math.max(Math.abs(x), Math.abs(z)) <= ROOM;
						if (r2 > 20) {
							boolean doorway = room && above >= 1 && (above <= 3 && landing || above == 4 && (angle < 0.25 || angle > Math.PI * 2 - 0.25));
							boolean slit = !room && angle > 2 && angle < 4.3 && above >= 3 && above <= 4 && (dx == 0 || dz == 0);
							if (doorway) {
								b.set(x, y, z, Blocks.AIR);
							} else if (slit) {
								b.set(x, y, z, Blocks.IRON_BARS);
							} else if (above == 0 && y <= HALL_Y) {
								b.set(x, y, z, Blocks.POLISHED_DEEPSLATE);
							} else {
								b.set(x, y, z, room && floor < Citadel.FLOORS ? lining(b, floor) : masonry(b, y));
							}
						} else {
							b.set(x, y, z, turretInside(floor, above, r2, angle, landing, sideX, sideZ));
						}
					}
				}
				if (r2 <= 42) {
					b.set(x, top, z, Blocks.POLISHED_DEEPSLATE);
					if (r2 > 30) {
						b.set(x, top - 1, z, slabBlock(Blocks.DEEPSLATE_TILE_SLAB, true));
					}
				}
				for (int i = 0; i < 12; i++) {
					double radius = 6.5 - i * 0.55;
					if (r2 <= radius * radius) {
						b.set(x, top + 1 + i, z, Blocks.DEEPSLATE_TILES);
					}
				}
			}
		}
		b.set(sideX * WALL, top + 13, sideZ * WALL, Blocks.POLISHED_DEEPSLATE_WALL);
		b.set(sideX * WALL, top + 14, sideZ * WALL, Blocks.LIGHTNING_ROD);
	}

	private static BlockState turretInside(int floor, int above, int r2, double angle, boolean landing, int sideX, int sideZ) {
		boolean up = stairsUp(floor, sideX, sideZ);
		boolean arrival = floor > 0 && stairsUp(floor - 1, sideX, sideZ);
		if (r2 == 0 && (up || arrival && above == 0)) {
			// Lights in the pillar of the staircase.
			return above == 3 || above == 6 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
		}
		// A slab every half block: the spiral starts at one edge of the landing and ends at the other, one floor above.
		int step = landing ? 0 : Mth.clamp(Mth.ceil((angle - LANDING) / (2 * Math.PI - 2 * LANDING) * 2 * FLOOR_HEIGHT), 1, 2 * FLOOR_HEIGHT);
		if (r2 == 0 && above == FLOOR_HEIGHT - 1 && floor < Citadel.FLOORS) {
			return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
		}
		if (above == 0) {
			if (!arrival || landing) {
				return Blocks.POLISHED_DEEPSLATE.defaultBlockState();
			}
			return step >= 2 * FLOOR_HEIGHT - 1 ? slabBlock(Blocks.POLISHED_DEEPSLATE_SLAB, step == 2 * FLOOR_HEIGHT) : Blocks.AIR.defaultBlockState();
		}
		if (up && !landing && (step + 1) / 2 == above) {
			return slabBlock(Blocks.POLISHED_DEEPSLATE_SLAB, step % 2 == 0);
		}
		return Blocks.AIR.defaultBlockState();
	}

	/** A gatehouse in front of the wall, with a tower on each side of the passage. */
	private void gate(Brush b) {
		int front = -RADIUS + 1;
		for (int x = -GATEHOUSE; x <= GATEHOUSE; x++) {
			for (int z = front; z < -WALL; z++) {
				boolean passage = Math.abs(x) <= 2;
				b.set(x, 0, z, Blocks.POLISHED_DEEPSLATE);
				for (int y = 1; y <= 12; y++) {
					boolean open = passage && y <= (Math.abs(x) == 2 ? 4 : 5);
					b.set(x, y, z, open ? Blocks.AIR.defaultBlockState() : y == 8 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : masonry(b, y));
				}
				b.set(x, 13, z, Blocks.DEEPSLATE_TILES);
				if (z == front && Math.floorMod(x, 2) == 0) {
					b.set(x, 14, z, Blocks.DEEPSLATE_BRICKS);
				}
			}
			b.set(x, 0, -RADIUS, stairs(Blocks.POLISHED_DEEPSLATE_STAIRS, Direction.SOUTH, false));
			b.fill(x, 1, -RADIUS, x, 9, -RADIUS, Blocks.AIR);
		}
		for (int side = -1; side <= 1; side += 2) {
			int towerX = side * (GATEHOUSE - 1);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = 0; dz <= 2; dz++) {
					for (int y = 13; y <= 18; y++) {
						b.set(towerX + dx, y, front + dz, y == 18 ? Blocks.POLISHED_DEEPSLATE.defaultBlockState() : masonry(b, y));
					}
				}
			}
			for (int i = 0; i < 4; i++) {
				Direction facing = Direction.from2DDataValue(i);
				b.set(towerX - facing.getStepX(), 19, front + 1 - facing.getStepZ(), stairs(Blocks.DEEPSLATE_TILE_STAIRS, facing, false));
			}
			b.fill(towerX, 19, front + 1, towerX, 20, front + 1, Blocks.DEEPSLATE_TILES);
			b.set(towerX, 21, front + 1, Blocks.POLISHED_DEEPSLATE_WALL);
			b.set(side * 4, 6, -RADIUS, banner(Blocks.PURPLE_WALL_BANNER, Direction.NORTH));
			b.set(side * 3, 1, -RADIUS, Blocks.DEEPSLATE_BRICK_WALL);
			b.set(side * 3, 2, -RADIUS, Blocks.SOUL_LANTERN);
		}
		for (int x = -3; x <= 3; x++) {
			for (int y = 1; y <= 6; y++) {
				boolean open = Math.abs(x) <= 2 && y <= (Math.abs(x) == 2 ? 4 : 5);
				if (!open) {
					b.set(x, y, front, Blocks.CHISELED_DEEPSLATE);
				}
				b.set(x, y, -WALL, open ? Blocks.AIR : Blocks.CHISELED_DEEPSLATE);
				b.set(x, y, -WALL + 1, open ? Blocks.AIR : Blocks.POLISHED_DEEPSLATE);
			}
		}
		// The raised portcullis.
		for (int x = -1; x <= 1; x++) {
			b.set(x, 5, front, Blocks.IRON_BARS);
			b.set(x, 5, -WALL, Blocks.IRON_BARS);
		}
		hangingLantern(b, 0, -WALL - 3, 6, 0, Blocks.SOUL_LANTERN);
	}

	/**
	 * A paved road to the gate: trees do not grow on it, so the entrance stays open. It lies outside the box of the piece,
	 * so the structure places it on its own, also in chunks that the building itself does not touch.
	 */
	void road(WorldGenLevel level, BoundingBox chunk) {
		Brush b = new Brush(level, chunk);
		for (int z = -RADIUS - 8; z < -RADIUS; z++) {
			for (int x = -5; x <= 5; x++) {
				Block paving = b.pick(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLED_DEEPSLATE);
				boolean worn = Math.abs(x) == 5 && b.random.nextInt(3) > 0;
				BlockPos.MutableBlockPos pos = world(x, 6, z).mutable();
				if (worn || !b.chunk.isInside(pos)) {
					continue;
				}
				for (int i = 0; i < 16 && b.level.getBlockState(pos).isAir(); i++) {
					pos.move(Direction.DOWN);
				}
				if (b.level.getBlockState(pos).isSolidRender()) {
					b.level.setBlock(pos, paving.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	static BlockState banner(Block block, Direction facing) {
		return block.defaultBlockState().setValue(WallBannerBlock.FACING, facing);
	}

	// ---- The floors, y is the level of the floor itself ----

	private void garrison(Brush b, int y) {
		for (int z = -9; z <= 9; z += 6) {
			for (int x = -6; x <= 6; x += 12) {
				b.fill(x, y + 1, z, x, y + 6, z, Blocks.STONE_BRICKS);
				b.set(x, y + 1, z, Blocks.CHISELED_STONE_BRICKS);
				b.set(x, y + 4, z, b.random.nextInt(3) == 0 ? Blocks.COBWEB : Blocks.CRACKED_STONE_BRICKS);
			}
			b.fill(-HALL, y + 7, z, HALL, y + 7, z, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
			hangingLantern(b, 0, z, y + 7, 1, Blocks.LANTERN);
		}
		// Mess tables and beds of straw along the walls.
		for (int side = -1; side <= 1; side += 2) {
			for (int z = -6; z <= 6; z += 4) {
				b.set(side * 13, y + 1, z, Blocks.HAY_BLOCK);
				b.set(side * 13, y + 1, z + 1, Blocks.RED_CARPET);
			}
			b.set(side * 9, y + 1, -6, Blocks.SPRUCE_FENCE);
			b.set(side * 9, y + 2, -6, Blocks.SPRUCE_PRESSURE_PLATE);
			b.set(side * 8, y + 1, -6, stairs(Blocks.SPRUCE_STAIRS, side > 0 ? Direction.WEST : Direction.EAST, false));
			b.set(side * 10, y + 1, -6, stairs(Blocks.SPRUCE_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, false));
			b.set(side * 6, y + 1, 13, barrel(Direction.UP));
			b.set(side * 5, y + 1, 13, barrel(Direction.NORTH));
			b.set(side * 5, y + 2, 13, barrel(Direction.UP));
		}
		rubble(b, y, 14, Blocks.COBBLESTONE_SLAB, Blocks.COBWEB, Blocks.STONE_BRICK_SLAB);
		treasury(b, 0, 9, y, Direction.NORTH, 1);
		spawner(b, -10, y, 1, "floor_1_melee");
		spawner(b, 10, y, 1, "floor_1_melee");
		spawner(b, 0, y, 3, "floor_1_ranged");
	}

	static BlockState barrel(Direction facing) {
		return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing);
	}

	private void crypt(Brush b, int y) {
		// Four chambers around the tomb, each open to both neighbours.
		for (int i = 6; i <= HALL; i++) {
			for (int h = 1; h <= 7; h++) {
				if (i >= 8 && i <= 10 && h <= 3) {
					continue;
				}
				b.set(i, y + h, 0, lining(b, 1));
				b.set(-i, y + h, 0, lining(b, 1));
				b.set(0, y + h, i, lining(b, 1));
				b.set(0, y + h, -i, lining(b, 1));
			}
		}
		for (int x = -5; x <= 5; x += 10) {
			for (int z = -5; z <= 5; z += 10) {
				b.fill(x, y + 1, z, x, y + 7, z, Blocks.POLISHED_DEEPSLATE);
				b.fill(x, y + 3, z, x, y + 5, z, log(Blocks.BONE_BLOCK, Direction.Axis.Y));
				int sx = Integer.signum(x);
				int sz = Integer.signum(z);
				// Sarcophagi, some of them robbed.
				for (int i = 0; i < 2; i++) {
					int tombX = sx * (4 + i * 5);
					int tombZ = sz * 11;
					b.fill(tombX, y + 1, Math.min(tombZ, tombZ + sz), tombX, y + 1, Math.max(tombZ, tombZ + sz), Blocks.POLISHED_DEEPSLATE);
					b.set(tombX, y + 2, tombZ, slabBlock(Blocks.POLISHED_DEEPSLATE_SLAB, false));
					b.set(tombX, y + 2, tombZ + sz, b.random.nextBoolean() ? Blocks.SKELETON_SKULL : Blocks.POLISHED_DEEPSLATE_SLAB);
				}
				b.set(sx * 13, y + 1, sz * 5, Blocks.CHISELED_DEEPSLATE);
				b.set(sx * 13, y + 2, sz * 5, candles(Blocks.CANDLE, 1 + b.random.nextInt(4)));
				hangingLantern(b, sx * 8, sz * 8, y + 8, 2, Blocks.SOUL_LANTERN);
				hangingLantern(b, sx * 13, sz * 13, y + 8, 2, Blocks.LANTERN);
				hangingLantern(b, sx * 3, sz * 3, y + 8, 1, Blocks.LANTERN);
			}
		}
		rubble(b, y, 22, Blocks.COBWEB, Blocks.BONE_BLOCK, Blocks.COBBLED_DEEPSLATE_SLAB);
		treasury(b, 0, 0, y, Direction.SOUTH, 2);
		spawner(b, -7, y, 7, "floor_2_melee");
		spawner(b, 7, y, -7, "floor_2_melee");
		spawner(b, 7, y, 7, "floor_2_ranged");
		spawner(b, -7, y, -7, "floor_2_ranged");
	}

	private void library(Brush b, int y) {
		// Two walls with gaps on different sides make a long way through the floor.
		for (int x = -HALL; x <= HALL; x++) {
			for (int side = -1; side <= 1; side += 2) {
				int along = x * side;
				boolean gap = along >= 7 && along <= 10 || along >= -5 && along <= -3;
				for (int h = 1; h <= 7; h++) {
					if (!gap || h > 3) {
						boolean pillar = Math.floorMod(x, 4) == 0;
						b.set(x, y + h, side * 5, pillar ? log(Blocks.DARK_OAK_LOG, Direction.Axis.Y)
								: h >= 2 && h <= 4 ? Blocks.BOOKSHELF.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState());
					}
				}
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			// Rows of shelves in the reading rooms.
			for (int x = -6; x <= 6; x += 6) {
				b.fill(x, y + 1, side * 9 - 1, x, y + 3, side * 9 + 1, Blocks.BOOKSHELF);
				b.set(x, y + 4, side * 9, candles(Blocks.RED_CANDLE, 3));
			}
			b.fill(-10, y + 1, side * 7, 10, y + 1, side * 7, Blocks.RED_CARPET);
			for (int x = -9; x <= 9; x += 6) {
				hangingLantern(b, x, side * 8, y + 8, 1, Blocks.LANTERN);
			}
			b.set(side * 3, y + 5, 13, Blocks.COBWEB);
			b.set(side * 3, y + 4, -HALL, banner(Blocks.BLACK_WALL_BANNER, Direction.SOUTH));
			b.set(side * 3, y + 4, HALL, banner(Blocks.BLACK_WALL_BANNER, Direction.NORTH));
		}
		hangingLantern(b, 0, 0, y + 8, 1, Blocks.LANTERN);
		hangingLantern(b, 8, 0, y + 8, 1, Blocks.LANTERN);
		b.set(12, y + 1, 3, Blocks.LECTERN.defaultBlockState());
		b.set(12, y + 1, -3, Blocks.CARTOGRAPHY_TABLE);
		b.set(13, y + 1, 0, Blocks.ENCHANTING_TABLE);
		rubble(b, y, 8, Blocks.COBWEB, Blocks.GRAY_CARPET);
		treasury(b, -9, 0, y, Direction.EAST, 3);
		spawner(b, 3, y, -11, "floor_3_melee");
		spawner(b, -3, y, 11, "floor_3_melee");
		spawner(b, 5, y, 0, "floor_3_ranged");
		spawner(b, 9, y, 11, "floor_3_ranged");
		spawner(b, -9, y, -11, "floor_3_melee");
	}

	private void forge(Brush b, int y) {
		// A moat of lava around the treasure, with two bridges.
		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				int d = Math.max(Math.abs(x), Math.abs(z));
				if (d >= 5) {
					b.set(x, y - 1, z, Blocks.POLISHED_BLACKSTONE);
				}
				if ((d == 6 || d == 7) && Math.abs(z) > 1) {
					b.set(x, y, z, Blocks.LAVA);
				} else if (d >= 5) {
					b.set(x, y, z, d == 5 || d == 8 ? b.pick(Blocks.POLISHED_BLACKSTONE, Blocks.GILDED_BLACKSTONE, Blocks.MAGMA_BLOCK)
							: Blocks.CHISELED_POLISHED_BLACKSTONE);
				}
			}
		}
		for (int x = -8; x <= 8; x += 16) {
			for (int z = -8; z <= 8; z += 16) {
				b.fill(x, y + 1, z, x, y + 7, z, log(Blocks.POLISHED_BASALT, Direction.Axis.Y));
				b.set(x, y + 3, z, Blocks.SHROOMLIGHT);
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			for (int x = -6; x <= 6; x += 4) {
				b.set(x, y + 1, side * 13, b.pick(Blocks.ANVIL, Blocks.SMITHING_TABLE, Blocks.CHIPPED_ANVIL, Blocks.GRINDSTONE));
			}
			b.set(side * 13, y + 1, 4, Blocks.BLAST_FURNACE);
			b.set(side * 13, y + 2, 4, Blocks.BLACKSTONE_WALL);
			b.set(side * 13, y + 1, -4, Blocks.LAVA_CAULDRON);
			for (int z = -10; z <= 10; z += 20) {
				hangingLantern(b, side * 4, z, y + 8, 2, Blocks.LANTERN);
			}
			b.fill(side * 6, y + 5, 0, side * 6, y + 7, 0, Blocks.IRON_CHAIN);
		}
		rubble(b, y, 8, Blocks.BLACKSTONE_SLAB, Blocks.COBWEB);
		treasury(b, 0, 0, y, Direction.WEST, 4);
		spawner(b, -11, y, 0, "floor_4_melee");
		spawner(b, 11, y, 0, "floor_4_melee");
		spawner(b, 0, y, 10, "floor_4_ranged");
		spawner(b, 0, y, -10, "floor_4_melee");
		spawner(b, 3, y, 3, "floor_4_ranged");
	}

	private void sanctum(Brush b, int y) {
		// A ring corridor around the inner sanctum.
		for (int x = -7; x <= 7; x++) {
			for (int z = -7; z <= 7; z++) {
				int d = Math.max(Math.abs(x), Math.abs(z));
				if (d < 7) {
					b.set(x, y, z, b.random.nextInt(6) == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.POLISHED_BLACKSTONE_BRICKS);
					continue;
				}
				int along = Math.min(Math.abs(x), Math.abs(z));
				for (int h = 1; h <= 7; h++) {
					if (along <= 1 && h <= 4) {
						continue;
					}
					Block block = along == 7 || along == 2 ? Blocks.CRYING_OBSIDIAN
							: h == 3 || h == 4 ? Blocks.PURPLE_STAINED_GLASS : Blocks.POLISHED_BLACKSTONE_BRICKS;
					b.set(x, y + h, z, block);
				}
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			for (int other = -1; other <= 1; other += 2) {
				b.fill(side * 5, y + 1, other * 5, side * 5, y + 2, other * 5, Blocks.AMETHYST_BLOCK);
				b.set(side * 5, y + 3, other * 5, Blocks.AMETHYST_CLUSTER);
				b.set(side * 13, y + 1, other * 4, Blocks.SOUL_SOIL);
				b.set(side * 13, y + 2, other * 4, Blocks.SOUL_FIRE);
				b.set(other * 4, y + 1, side * 13, Blocks.SOUL_SOIL);
				b.set(other * 4, y + 2, side * 13, Blocks.SOUL_FIRE);
				b.set(side * 8, y + 1, other * 8, Blocks.CHISELED_POLISHED_BLACKSTONE);
				b.set(side * 8, y + 2, other * 8, Blocks.WITHER_SKELETON_SKULL);
				hangingLantern(b, side * 10, other * 3, y + 8, 2, Blocks.SOUL_LANTERN);
				hangingLantern(b, side * 12, other * 12, y + 8, 2, Blocks.LANTERN);
				hangingLantern(b, side * 3, other * 3, y + 8, 1, Blocks.LANTERN);
			}
			b.fill(side * 8, y + 1, -1, side * 8, y + 1, 1, Blocks.PURPLE_CARPET);
			b.fill(-1, y + 1, side * 8, 1, y + 1, side * 8, Blocks.PURPLE_CARPET);
		}
		rubble(b, y, 10, Blocks.COBWEB, Blocks.AMETHYST_CLUSTER);
		treasury(b, 0, 0, y, Direction.SOUTH, 5);
		spawner(b, -11, y, 0, "floor_5_melee");
		spawner(b, 11, y, 0, "floor_5_melee");
		spawner(b, 0, y, 11, "floor_5_melee");
		spawner(b, 0, y, -11, "floor_5_ranged");
		spawner(b, 5, y, 0, "floor_5_melee");
		spawner(b, -5, y, 0, "floor_5_ranged");
	}

	private void hall(Brush b, int y) {
		for (int side = -1; side <= 1; side += 2) {
			for (int other = -1; other <= 1; other += 2) {
				hallPillar(b, side * 12, y, other * 4);
				hallPillar(b, other * 4, y, side * 12);
				hangingLantern(b, side * 5, other * 5, y + 23, 13, Blocks.SOUL_LANTERN);
				// Light at the foot of every pillar.
				b.set(side * 13, y + 1, other * 4, Blocks.SOUL_LANTERN);
				b.set(other * 4, y + 1, side * 13, Blocks.SOUL_LANTERN);
				b.set(side * 11, y + 6, other * 4, stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, side > 0 ? Direction.EAST : Direction.WEST, true));
				b.set(side * 11, y + 7, other * 4, Blocks.SOUL_LANTERN);
				b.set(other * 4, y + 6, side * 11, stairs(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, side > 0 ? Direction.SOUTH : Direction.NORTH, true));
				b.set(other * 4, y + 7, side * 11, Blocks.SOUL_LANTERN);
			}
			b.set(side * 3, y + 9, HALL, banner(Blocks.PURPLE_WALL_BANNER, Direction.NORTH));
			b.set(side * 3, y + 9, -HALL, banner(Blocks.PURPLE_WALL_BANNER, Direction.SOUTH));
			b.set(HALL, y + 9, side * 3, banner(Blocks.PURPLE_WALL_BANNER, Direction.WEST));
			b.set(-HALL, y + 9, side * 3, banner(Blocks.PURPLE_WALL_BANNER, Direction.EAST));
		}
		// The place where the treasure of the boss appears.
		treasury(b, 0, -11, y, Direction.SOUTH, 0);
		terrace(b, y);
	}

	/** The last guards wait outside, on the way from the staircase to the hall. */
	private void terrace(Brush b, int y) {
		for (int side = 0; side < 4; side++) {
			for (int along = -12; along <= 12; along += 8) {
				onSide(b, side, along, y + 1, 24, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
				onSide(b, side, along, y + 2, 24, Blocks.SOUL_CAMPFIRE.defaultBlockState());
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			b.fill(side * 4, y + 1, 18, side * 4, y + 3, 18, Blocks.POLISHED_BLACKSTONE_BRICKS);
			b.set(side * 4, y + 4, 18, Blocks.WITHER_SKELETON_SKULL);
		}
		spawner(b, -10, y, 21, "floor_5_guard");
		spawner(b, 10, y, 21, "floor_5_guard");
		spawner(b, -21, y, 8, "floor_5_guard");
		spawner(b, 21, y, 0, "floor_5_guard");
		spawner(b, 0, y, -21, "floor_5_guard");
	}

	private static void hallPillar(Brush b, int x, int y, int z) {
		b.fill(x, y + 1, z, x, y + 15, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
		b.set(x, y + 1, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
		b.set(x, y + 5, z, Blocks.CRYING_OBSIDIAN);
		b.set(x, y + 10, z, Blocks.CRYING_OBSIDIAN);
		b.set(x, y + 15, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
	}

	/** Small things on the floor; they never block the way because what matters is placed over them. */
	private static void rubble(Brush b, int y, int count, Block... blocks) {
		for (int i = 0; i < count; i++) {
			int x = b.random.nextInt(2 * 12 + 1) - 12;
			int z = b.random.nextInt(2 * 12 + 1) - 12;
			Block block = b.pick(blocks);
			if (Math.max(Math.abs(x), Math.abs(z)) > 9 && b.isFree(x, y + 1, z)) {
				b.set(x, y + 1, z, block);
			}
		}
	}

	/**
	 * The same golden dais on every floor, so that its double chest is known as the main one at first sight.
	 * The chest looks to {@code facing}. Floor 0 stands for the boss hall, where the dais waits for its chest.
	 */
	private void treasury(Brush b, int centerX, int centerZ, int y, Direction facing, int floor) {
		Direction right = facing.getClockWise();
		for (int u = -2; u <= 3; u++) {
			for (int v = -2; v <= 2; v++) {
				int x = centerX + right.getStepX() * u + facing.getStepX() * v;
				int z = centerZ + right.getStepZ() * u + facing.getStepZ() * v;
				boolean chest = v == 0 && (u == 0 || u == 1);
				boolean corner = Math.abs(v) == 2 && (u == -2 || u == 3);
				boolean edge = Math.abs(v) == 2 || u == -2 || u == 3;
				b.fill(x, y + 1, z, x, y + 5, z, Blocks.AIR);
				if (corner) {
					b.set(x, y + 1, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
					b.set(x, y + 2, z, Blocks.GOLD_BLOCK);
					b.set(x, y + 3, z, candles(Blocks.YELLOW_CANDLE, 4));
				} else if (edge) {
					b.set(x, y + 1, z, slabBlock(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, false));
				} else {
					b.set(x, y + 1, z, chest ? Blocks.GOLD_BLOCK : Blocks.GILDED_BLACKSTONE);
					if (!chest && v == 0) {
						b.set(x, y + 2, z, Blocks.END_ROD);
					} else if (v == 1) {
						b.set(x, y + 2, z, Blocks.RED_CARPET);
					}
				}
			}
		}
		if (floor > 0) {
			BlockPos first = world(centerX, y + 2, centerZ);
			placeTreasureChest(b.level, b.chunk, first, rotation.rotate(facing), Citadel.treasureLoot(floor), Citadel.relicLoot(floor), b.random);
		}
	}

	/** A double chest that takes the given block and the one clockwise from where it faces. */
	private static void placeTreasureChest(ServerLevelAccessor level, @Nullable BoundingBox chunk, BlockPos first,
			Direction facing, ResourceKey<LootTable> firstLoot, ResourceKey<LootTable> secondLoot, RandomSource random) {
		for (int i = 0; i < 2; i++) {
			BlockPos pos = i == 0 ? first : first.relative(facing.getClockWise());
			long lootSeed = random.nextLong();
			if (chunk != null && !chunk.isInside(pos)) {
				continue;
			}
			level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing)
					.setValue(ChestBlock.TYPE, i == 0 ? ChestType.LEFT : ChestType.RIGHT), chunk == null ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
			if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
				chest.applyComponents(DataComponentMap.builder()
						.set(DataComponents.CUSTOM_NAME, Component.translatable("container.seraphic_relics.citadel_treasure")).build(),
						DataComponentPatch.EMPTY);
				chest.setLootTable(i == 0 ? firstLoot : secondLoot, lootSeed);
			}
		}
	}

	/** Called when the boss dies: its treasure appears on the dais. */
	static void placeTreasure(ServerLevel level, BlockPos first, Direction facing, RandomSource random) {
		for (BlockPos pos : List.of(first, first.relative(facing.getClockWise()))) {
			level.destroyBlock(pos, true);
			level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 60, 0.4, 0.6, 0.4, 0.4);
		}
		placeTreasureChest(level, null, first, facing, Citadel.loot("chests/citadel/boss_relics"), Citadel.loot("chests/citadel/boss"), random);
		level.playSound(null, first, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 2, 1);
	}

	void spawner(Brush b, int x, int y, int z, String config) {
		b.fill(x - 1, y + 1, z - 1, x + 1, y + 2, z + 1, Blocks.AIR);
		b.set(x, y + 1, z, Blocks.TRIAL_SPAWNER);
		BlockPos pos = world(x, y + 1, z);
		if (!b.chunk.isInside(pos)) {
			return;
		}
		BlockEntity spawner = b.level.getBlockEntity(pos);
		if (spawner != null) {
			CompoundTag tag = new CompoundTag();
			tag.putString("normal_config", SeraphicRelics.id("citadel/" + config).toString());
			tag.putString("ominous_config", SeraphicRelics.id("citadel/" + config + "_ominous").toString());
			spawner.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, b.level.registryAccess(), tag));
			spawner.setChanged();
		}
	}

	/** Ordinary chests at the walls of the great chamber and in the turrets without a staircase. */
	private void chests(Brush b, int floor) {
		int y = floor * FLOOR_HEIGHT + 1;
		ResourceKey<LootTable> loot = Citadel.chestLoot(Math.min(floor + 1, Citadel.FLOORS), "");
		for (int side = -1; side <= 1; side += 2) {
			container(b, side * (WALL + 1), y, side * (WALL + 1), side > 0 ? Direction.NORTH : Direction.SOUTH, Blocks.CHEST, loot);
		}
		if (floor == Citadel.FLOORS) {
			container(b, WALL + 1, y, -WALL - 1, Direction.SOUTH, Blocks.CHEST, loot);
			return;
		}
		List<int[]> places = new ArrayList<>();
		for (int along : new int[]{-6, -2, 2, 6}) {
			for (int side = 0; side < 4; side++) {
				if (floor > 0 || side > 0 || Math.abs(along) != 2) { // not next to the gate
					places.add(new int[]{along, side});
				}
			}
		}
		Util.shuffle(places, b.random);
		for (int[] place : places.subList(0, CHAMBER_CHESTS)) {
			int along = place[0];
			Direction facing = inwards(place[1]);
			int x = facing.getStepX() != 0 ? -facing.getStepX() * HALL : along;
			int z = facing.getStepZ() != 0 ? -facing.getStepZ() * HALL : along;
			container(b, x, y, z, facing, Blocks.CHEST, loot);
		}
	}

	/** A chest or a barrel with random loot, and free space to open it. */
	void container(Brush b, int x, int y, int z, Direction facing, Block block, ResourceKey<LootTable> loot) {
		b.set(x, y + 1, z, Blocks.AIR);
		b.fill(x + facing.getStepX(), y, z + facing.getStepZ(), x + facing.getStepX(), y + 1, z + facing.getStepZ(), Blocks.AIR);
		b.set(x, y, z, block == Blocks.BARREL ? barrel(facing) : block.defaultBlockState().setValue(ChestBlock.FACING, facing));
		long lootSeed = b.random.nextLong();
		BlockPos pos = world(x, y, z);
		if (b.chunk.isInside(pos) && b.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) {
			container.setLootTable(loot, lootSeed);
		}
	}

	private void spawnBoss(WorldGenLevel level, BoundingBox chunk) {
		BlockPos home = world(0, HALL_Y + 1, 0);
		if (!chunk.isInside(home)) {
			return;
		}
		HighEvoker boss = Citadel.BOSS.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (boss == null) {
			return;
		}
		boss.guard(home, world(0, HALL_Y + 2, -11), rotation.rotate(Direction.SOUTH));
		boss.setPersistenceRequired();
		boss.snapTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0, 0);
		boss.finalizeSpawn(level, level.getCurrentDifficultyAt(home), EntitySpawnReason.STRUCTURE, null);
		level.addFreshEntityWithPassengers(boss);
	}
}
