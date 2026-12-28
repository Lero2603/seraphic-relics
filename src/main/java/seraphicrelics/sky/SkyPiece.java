package seraphicrelics.sky;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import seraphicrelics.structure.BuiltPiece;

/**
 * One part of the sanctuary: an island with its pavilions and the stairs to the next one. The height 0 is the floor of the island;
 * for the staircase it is the ground. All parts look the same way, so the directions here are those of the whole plan.
 */
public class SkyPiece extends BuiltPiece {
	/** The highest thing above the floor of an island: the masts of the arena. */
	static final int TOP = 32;
	private static final int BOTTOM = 26;
	/** From the middle of one island to the next. */
	private static final int STEP = 52;
	/** From the middle of the first island to the staircase that leads up from the ground. */
	private static final int LANDING_DISTANCE = 38;
	private static final int LANDING_HEIGHT = 40;
	private static final int ISLAND_RADIUS = 17;
	private static final int GATE_RADIUS = 13;
	private static final int ARENA_RADIUS = 21;
	/** Where the pavilions are, counted from the middle of their island: outwards, and to both sides. */
	private static final int PAVILION_DISTANCE = 27;
	private static final int PAVILION_SIDE = 11;
	/** Guards wait for those who come to their pavilion and do not join the fight on the island. */
	static final int GUARD_RANGE = 9;
	private static final int GATE_RANGE = 8;
	/** Ordinary chests on every island, besides those in the pavilions. */
	private static final int ISLAND_CHESTS = 5;
	private static final String TREASURE_NAME = "container.seraphic_relics.sky_treasure";
	private static final int TREASURE_Z = 12;

	/** The islands stand on a square grid and wind around the arena; {@code sides} are those with pavilions. */
	enum Part {
		STAIRCASE(-STEP - LANDING_DISTANCE, 0, STEP, 26, null, null, SkyTheme.GARDEN),
		GARDEN(-STEP, 40, STEP, 40, Direction.WEST, Direction.EAST, SkyTheme.GARDEN, Direction.WEST, Direction.SOUTH),
		BATHS(0, 50, STEP, 40, Direction.WEST, Direction.EAST, SkyTheme.BATHS, Direction.SOUTH, Direction.NORTH),
		FOUNDRY(STEP, 60, STEP, 40, Direction.WEST, Direction.NORTH, SkyTheme.FOUNDRY, Direction.SOUTH, Direction.EAST),
		OBSERVATORY(STEP, 70, 0, 40, Direction.SOUTH, Direction.NORTH, SkyTheme.OBSERVATORY, Direction.EAST, Direction.WEST),
		ALTAR(STEP, 80, -STEP, 40, Direction.SOUTH, Direction.WEST, SkyTheme.STORM, Direction.EAST, Direction.NORTH),
		GATE(0, 90, -STEP, 40, Direction.EAST, Direction.SOUTH, SkyTheme.STORM),
		ARENA(0, 102, 0, 28, Direction.NORTH, null, SkyTheme.STORM);

		final int x;
		final int y;
		final int z;
		final int radius;
		final Direction entrance;
		final Direction exit;
		final SkyTheme theme;
		final Direction[] sides;

		Part(int x, int y, int z, int radius, Direction entrance, Direction exit, SkyTheme theme, Direction... sides) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.radius = radius;
			this.entrance = entrance;
			this.exit = exit;
			this.theme = theme;
			this.sides = sides;
		}
	}

	private final Part part;
	private final SkyTheme theme;

	SkyPiece(Part part, BlockPos center, Rotation rotation, long seed) {
		super(Sky.PIECE, center, part.radius, part == Part.STAIRCASE ? 0 : -BOTTOM,
				part == Part.STAIRCASE ? LANDING_HEIGHT + 14 : TOP, rotation, seed);
		this.part = part;
		this.theme = part.theme;
	}

	public SkyPiece(CompoundTag tag) {
		super(Sky.PIECE, tag);
		this.part = Part.values()[Mth.clamp(tag.getIntOr("part", 0), 0, Part.values().length - 1)];
		this.theme = part.theme;
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putInt("part", part.ordinal());
	}

	@Override
	protected boolean isOnFloor(int y) {
		return y == 1;
	}

	@Override
	protected int depth() {
		return part == Part.STAIRCASE ? 0 : BOTTOM;
	}

	/** Whether a place is at the height of the floors or above them; the lowest pavilions are two blocks below the island. */
	boolean isOnTop(BlockPos pos) {
		int floor = part == Part.STAIRCASE ? LANDING_HEIGHT : BOTTOM;
		return boundingBox.isInside(pos) && pos.getY() >= boundingBox.minY() + floor - 4;
	}

	/** The number of the island in the names of the loot and the spawners. The gate counts as a part of the last island. */
	int number() {
		return Mth.clamp(part.ordinal(), 1, Sky.ISLANDS);
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource ignored,
			BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
		Brush b = new Brush(level, chunk);
		switch (part) {
			case STAIRCASE -> staircase(b);
			case GATE -> gate(b);
			case ARENA -> arena(b);
			default -> island(b);
		}
		b.connect();
		if (part == Part.ARENA) {
			spawnBoss(level, chunk);
		}
	}

	// ---- Rock ----

	/** The outline of a floating rock: how deep it goes in every column, and nothing where there is no rock. */
	private record Rock(int centerX, int centerZ, int size, Map<Long, Integer> depths) {
		boolean has(int x, int z) {
			return depths.containsKey(BlockPos.asLong(x, 0, z));
		}

		boolean isRim(int x, int z) {
			return has(x, z) && !(has(x + 1, z) && has(x - 1, z) && has(x, z + 1) && has(x, z - 1));
		}
	}

	/** An island that hangs in the air like a turned mountain, with its top at the height {@code top}. */
	private Rock rock(Brush b, int centerX, int top, int centerZ, double radius, double depth) {
		double wave1 = b.random.nextDouble() * Math.PI * 2;
		double wave2 = b.random.nextDouble() * Math.PI * 2;
		double wave3 = b.random.nextDouble() * Math.PI * 2;
		int size = Mth.ceil(radius * 1.1);
		Map<Long, Integer> depths = new HashMap<>();
		for (int dx = -size; dx <= size; dx++) {
			for (int dz = -size; dz <= size; dz++) {
				double angle = Math.atan2(dz, dx);
				double edge = radius * (1 + 0.05 * Math.sin(3 * angle + wave1) + 0.04 * Math.sin(5 * angle + wave2));
				double distance = Math.sqrt(dx * dx + dz * dz) / edge;
				int rough = b.random.nextInt(3);
				if (distance > 1) {
					continue;
				}
				double bumps = 0.8 + 0.2 * Math.sin(dx * 0.7 + wave2) * Math.cos(dz * 0.6 + wave3);
				int down = 1 + (int) (depth * (1 - Math.pow(distance, 1.5)) * bumps) + (distance < 0.85 ? rough : 0);
				int x = centerX + dx;
				int z = centerZ + dz;
				depths.put(BlockPos.asLong(x, 0, z), down);
				double tilt = 1.5 * Math.sin(dx * 0.25 + wave1) + 1.5 * Math.cos(dz * 0.22 + wave3);
				for (int i = 0; i <= down; i++) {
					Block block;
					if (i == 0) {
						block = theme.soil();
					} else if (theme.soil() == Blocks.GRASS_BLOCK && i <= 2) {
						block = Blocks.DIRT;
					} else {
						block = theme.rock()[Mth.clamp((int) ((i + tilt) / 3), 0, theme.rock().length - 1)];
					}
					b.set(x, top - i, z, block);
				}
			}
		}
		return new Rock(centerX, centerZ, size, depths);
	}

	/** Chains with lanterns below an island: they show it from the ground, also at night. */
	private void hangingLights(Brush b, Rock rock, int top, int count) {
		int reach = rock.size / 2;
		for (int i = 0; i < count; i++) {
			int x = rock.centerX + b.random.nextInt(2 * reach + 1) - reach;
			int z = rock.centerZ + b.random.nextInt(2 * reach + 1) - reach;
			int length = 2 + b.random.nextInt(4);
			Integer depth = rock.depths.get(BlockPos.asLong(x, 0, z));
			if (depth == null) {
				continue;
			}
			int y = top - depth - 1;
			b.fill(x, y - length + 1, z, x, y, z, theme.chain());
			b.set(x, y - length, z, theme.lantern().defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
	}

	/** Small rocks that float at the corners of an island. */
	private void debris(Brush b, int distance) {
		for (int sideX = -1; sideX <= 1; sideX += 2) {
			for (int sideZ = -1; sideZ <= 1; sideZ += 2) {
				int y = b.random.nextInt(13) - 9;
				rock(b, sideX * (distance + b.random.nextInt(3)), y, sideZ * (distance + b.random.nextInt(3)),
						1.6 + b.random.nextDouble() * 1.4, 3 + b.random.nextInt(3));
			}
		}
	}

	private void paving(Brush b, double radius) {
		int size = Mth.ceil(radius);
		for (int x = -size; x <= size; x++) {
			for (int z = -size; z <= size; z++) {
				Block block = b.pick(theme.paving());
				double distance = Math.sqrt(x * x + z * z);
				if (distance > radius) {
					continue;
				}
				boolean ring = radius - distance < 1 || Math.abs(distance - 5.5) < 0.5;
				boolean ray = distance > 6 && (Math.abs(x) == Math.abs(z) || x == 0 || z == 0);
				boolean lawn = part == Part.GARDEN && distance > 6 && Math.min(Math.abs(x), Math.abs(z)) > 2;
				b.set(x, 0, z, ring || ray && !lawn ? theme.accent() : lawn ? Blocks.GRASS_BLOCK : block);
			}
		}
	}

	/** A low wall along the edge, with a few gaps where it has fallen down, but always open where a bridge begins. */
	private void parapet(Brush b, Rock rock, double damage) {
		for (int x = rock.centerX - rock.size; x <= rock.centerX + rock.size; x++) {
			for (int z = rock.centerZ - rock.size; z <= rock.centerZ + rock.size; z++) {
				boolean fallen = b.random.nextDouble() < damage;
				if (rock.isRim(x, z) && !fallen && !isLane(x, z)) {
					b.set(x, 1, z, theme.wall());
				}
			}
		}
	}

	/** The ways between the middle of the island and its bridges. */
	private boolean isLane(int x, int z) {
		for (Direction way : new Direction[]{part.entrance, part.exit}) {
			if (way != null && forward(way, x, z) > 0 && Math.abs(sideways(way, x, z)) <= 2) {
				return true;
			}
		}
		for (Direction side : part.sides) {
			if (forward(side, x, z) > 0 && Math.abs(Math.abs(sideways(side, x, z)) - PAVILION_SIDE) <= 1) {
				return true;
			}
		}
		return false;
	}

	// ---- Directions: steps forward and to the right ----

	static int x(Direction way, int forward, int right) {
		return way.getStepX() * forward + way.getClockWise().getStepX() * right;
	}

	static int z(Direction way, int forward, int right) {
		return way.getStepZ() * forward + way.getClockWise().getStepZ() * right;
	}

	private static int forward(Direction way, int x, int z) {
		return way.getStepX() * x + way.getStepZ() * z;
	}

	private static int sideways(Direction way, int x, int z) {
		return forward(way.getClockWise(), x, z);
	}

	private static void put(Brush b, Direction way, int forward, int y, int right, BlockState state) {
		b.set(x(way, forward, right), y, z(way, forward, right), state);
	}

	private static void put(Brush b, Direction way, int forward, int y, int right, Block block) {
		put(b, way, forward, y, right, block.defaultBlockState());
	}

	static BlockState bulb(Block block) {
		return block.defaultBlockState().setValue(CopperBulbBlock.LIT, true);
	}

	// ---- Stairs and bridges ----

	/** The way up to the next island: two flights of stairs with a landing between them. */
	private void stairway(Brush b, Direction way, int from, int to, int rise) {
		int flat = to - from + 1 - rise;
		int landing = 4;
		int first = (flat - landing) / 2;
		int half = rise / 2;
		int y = 0;
		for (int f = from; f <= to; f++) {
			int i = f - from;
			boolean step = i >= first && i < first + half || i >= first + half + landing && i < first + half + landing + half;
			for (int right = -3; right <= 3; right++) {
				boolean edge = Math.abs(right) == 3;
				int top = step ? y + 1 : y;
				// Everything in the way, also the rim of the next island, gives place to the passage.
				for (int h = top + 1; h <= top + 4; h++) {
					put(b, way, f, h, right, Blocks.AIR);
				}
				put(b, way, f, y, right, edge ? theme.accent() : b.pick(theme.paving()));
				if (edge) {
					if (step) {
						put(b, way, f, top, right, theme.accent());
					}
					put(b, way, f, top + 1, right, theme.wall());
				} else if (step) {
					put(b, way, f, top, right, stairs(theme.stairs(), way, false));
				}
				if (Math.abs(right) <= 1 || b.random.nextInt(3) == 0) {
					put(b, way, f, y - 1, right, b.pick(theme.rock()[0], theme.rock()[1], theme.solid()));
				}
			}
			if (step) {
				y++;
			}
			// Lamps at both ends of the landing.
			if (i == first + half || i == first + half + landing - 1) {
				for (int right = -3; right <= 3; right += 6) {
					put(b, way, f, y + 1, right, theme.solid());
					put(b, way, f, y + 2, right, theme.wall());
					put(b, way, f, y + 3, right, theme.lantern());
				}
				for (int h = 2; h < 5; h++) {
					put(b, way, f, y - h, 0, theme.chain());
				}
			}
		}
		// Further into the next island, whose edge is not everywhere at the same distance.
		for (int f = to + 1; f <= to + 5; f++) {
			for (int right = -3; right <= 3; right++) {
				put(b, way, f, y, right, theme.paving()[0]);
			}
		}
	}

	/** A narrow bridge with a slope of slabs, between the heights 0 and {@code rise}. */
	private void bridge(Brush b, Direction way, int right, int from, int to, int rise) {
		int length = to - from + 1;
		for (int f = from; f <= to; f++) {
			// The height of the way in halves of a block.
			int height = Math.round(2F * rise * (f - from + 0.5F) / length);
			int full = Math.floorDiv(height, 2);
			boolean half = Math.floorMod(height, 2) == 1;
			for (int side = -2; side <= 2; side++) {
				boolean edge = Math.abs(side) == 2;
				int top = edge && half ? full + 1 : full;
				for (int h = top + 1; h <= top + 3; h++) {
					put(b, way, f, h, right + side, Blocks.AIR);
				}
				put(b, way, f, full, right + side, edge ? theme.accent() : b.pick(theme.paving()));
				if (edge) {
					put(b, way, f, top, right + side, theme.accent());
					if (f > from && f < to) {
						put(b, way, f, top + 1, right + side, theme.wall());
					}
				} else if (half) {
					put(b, way, f, full + 1, right + side, slabBlock(theme.slab(), false));
				}
			}
		}
	}

	/** A pillar on every eighth of the circle, but not in the lanes; broken ones have no capital. */
	private void colonnade(Brush b) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			boolean whole = b.random.nextInt(5) < 3;
			for (int right = -7; right <= 7; right += 14) {
				int height = whole ? 7 : 3 + b.random.nextInt(4);
				int px = x(side, 13, right);
				int pz = z(side, 13, right);
				b.fill(px, 1, pz, px, height, pz, theme.pillar());
				b.set(px, 1, pz, theme.solid());
				if (whole) {
					b.set(px, height, pz, theme.capital());
				} else {
					b.set(px, height + 1, pz, theme.wall());
				}
				// A lamp on the inner side of every pillar.
				Direction inwards = side.getOpposite();
				b.set(px + inwards.getStepX(), 4, pz + inwards.getStepZ(), stairs(theme.stairs(), side, true));
				b.set(px + inwards.getStepX(), 5, pz + inwards.getStepZ(), theme.lantern());
			}
			for (int right = -8; right <= 8; right++) {
				boolean hole = b.random.nextInt(9) == 0;
				if (whole && !(hole && Math.abs(right) < 6)) {
					put(b, side, 13, 8, right, Math.abs(right) == 8 ? stairs(theme.roofStairs(), right > 0 ? side.getCounterClockWise() : side.getClockWise(), false)
							: theme.roof().defaultBlockState());
				}
			}
			if (whole) {
				put(b, side, 13, 9, 0, theme.solid());
				put(b, side, 13, 10, 0, Blocks.WAXED_LIGHTNING_ROD);
			}
		}
	}

	// ---- The ground and the staircase ----

	/** An open spiral around a pillar: the only way up. It ends in the middle of a small island next to the first one. */
	private void staircase(Brush b) {
		b.clear(8, 1, 26);
		b.clear(6, 27, LANDING_HEIGHT);
		foundation(b);
		Rock landing = rock(b, 0, LANDING_HEIGHT, 0, 10, 7);
		int size = landing.size;
		for (int x = -size; x <= size; x++) {
			for (int z = -size; z <= size; z++) {
				int r2 = x * x + z * z;
				Block paving = b.pick(theme.paving());
				if (r2 <= 64) {
					b.set(x, LANDING_HEIGHT, z, r2 > 49 ? theme.accent() : paving);
				}
				boolean way = x > 0 && Math.abs(z) <= 2;
				boolean fallen = b.random.nextInt(8) == 0;
				if (landing.isRim(x, z) && !way && !fallen) {
					b.set(x, LANDING_HEIGHT + 1, z, theme.wall());
				}
			}
		}
		for (int x = -6; x <= 6; x++) {
			for (int z = -6; z <= 6; z++) {
				spiral(b, x, z);
			}
		}
		// The pillar in the middle ends in a lamp that is seen from afar.
		b.fill(0, LANDING_HEIGHT + 1, 0, 0, LANDING_HEIGHT + 5, 0, theme.pillar());
		b.set(0, LANDING_HEIGHT + 6, 0, bulb(Blocks.WAXED_COPPER_BULB));
		b.set(0, LANDING_HEIGHT + 7, 0, theme.roof());
		b.set(0, LANDING_HEIGHT + 8, 0, Blocks.WAXED_LIGHTNING_ROD);
		// Two pillars mark the entrance on the ground.
		for (int side = -1; side <= 1; side += 2) {
			b.fill(7, 1, side * 3, 7, 4, side * 3, theme.pillar());
			b.set(7, 1, side * 3, theme.solid());
			b.set(7, 5, side * 3, theme.roof());
			b.set(7, 6, side * 3, theme.lantern());
			b.set(6, 5, side * 2, Blocks.AIR);
		}
		// The bridge to the first island.
		for (int x = 8; x <= LANDING_DISTANCE - ISLAND_RADIUS + 3; x++) {
			for (int z = -3; z <= 3; z++) {
				b.set(x, LANDING_HEIGHT, z, Math.abs(z) == 3 ? theme.accent() : b.pick(theme.paving()));
				b.set(x, LANDING_HEIGHT + 1, z, Math.abs(z) == 3 ? theme.wall() : Blocks.AIR);
				if (Math.abs(z) <= 1) {
					b.set(x, LANDING_HEIGHT - 1, z, theme.rock()[0]);
				}
			}
			if (x % 6 == 0) {
				for (int z = -3; z <= 3; z += 6) {
					b.set(x, LANDING_HEIGHT + 2, z, theme.lantern());
				}
			}
		}
	}

	/** One column of the spiral. It starts and ends to the east and makes a turn every eight blocks. */
	private void spiral(Brush b, int x, int z) {
		int r2 = x * x + z * z;
		if (r2 > 34) {
			return;
		}
		double angle = Mth.positiveModulo(Math.atan2(z, x), Math.PI * 2);
		boolean exit = angle < 0.75;
		int step = Mth.clamp((int) (angle / (Math.PI * 2) * 16), 0, 15) + 1;
		for (int y = 1; y <= LANDING_HEIGHT; y++) {
			if (r2 <= 27) {
				b.set(x, y, z, Blocks.AIR);
			}
		}
		if (r2 <= 2) {
			for (int y = 1; y <= LANDING_HEIGHT; y++) {
				boolean lamp = r2 == 1 && y % 8 == 4;
				b.set(x, y, z, lamp ? bulb(Blocks.WAXED_COPPER_BULB) : r2 == 2 && y % 8 == 0 ? theme.accent().defaultBlockState()
						: b.pick(theme.paving()[0], theme.paving()[1], theme.paving()[2], Blocks.STONE_BRICKS).defaultBlockState());
			}
			return;
		}
		if (r2 <= 27) {
			for (int turn = 0; turn < LANDING_HEIGHT / 8; turn++) {
				// The height of the step in halves of a block.
				int height = turn * 16 + step;
				boolean rail = r2 > 19 && height > 3;
				if (rail) {
					int top = (height + 1) / 2;
					b.set(x, top, z, theme.solid());
					b.set(x, top - 1, z, stairs(theme.stairs(), Direction.getApproximateNearest(-x, 0, -z), true));
					b.set(x, top + 1, z, theme.wall());
				} else {
					b.set(x, (height + 1) / 2, z, slabBlock(theme.slab(), height % 2 == 0));
				}
			}
			if (exit) {
				b.set(x, LANDING_HEIGHT, z, theme.accent());
				b.set(x, LANDING_HEIGHT + 1, z, Blocks.AIR);
			}
		} else if (!exit && angle < Math.PI * 2 - 0.5) {
			// A wall around the opening in the floor of the landing.
			b.set(x, LANDING_HEIGHT + 1, z, theme.wall());
		}
	}

	/** Solid ground under the foot of the staircase, also on a slope. */
	private void foundation(Brush b) {
		for (int x = -8; x <= 8; x++) {
			for (int z = -8; z <= 8; z++) {
				Block paving = b.pick(theme.paving());
				if (x * x + z * z > 68) {
					continue;
				}
				b.set(x, 0, z, paving);
				BlockPos.MutableBlockPos pos = world(x, -1, z).mutable();
				if (!b.chunk.isInside(pos)) {
					continue;
				}
				for (int i = 0; i < 24 && pos.getY() > b.level.getMinY() && !b.level.getBlockState(pos).isSolidRender(); i++) {
					b.level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
					pos.move(Direction.DOWN);
				}
			}
		}
	}

	// ---- The five islands ----

	private void island(Brush b) {
		Rock rock = rock(b, 0, 0, 0, ISLAND_RADIUS, 17);
		hangingLights(b, rock, 0, 7);
		debris(b, 20);
		paving(b, 13.4);
		floor(b);
		parapet(b, rock, 0.15);
		colonnade(b);
		for (int side = -1; side <= 1; side += 2) {
			for (int other = -1; other <= 1; other += 2) {
				monument(b, side * 9, other * 9, side, other);
			}
		}
		new SkyPavilions(this, b, theme, number()).build(pavilions(b));
		stairway(b, part.exit, 14, STEP - 14, 10);
		chests(b);
		dais(b, 0, 0, Direction.NORTH);
		placeTreasureChest(b.level, b.chunk, world(0, 2, 0), rotation.rotate(Direction.NORTH), TREASURE_NAME,
				Sky.chestLoot(number(), "treasure"), Sky.chestLoot(number(), "relics"), b.random);
		spawners(b);
	}

	/** Builds the small islands with their bridges and says where they are. */
	private List<SkyPavilions.Place> pavilions(Brush b) {
		List<SkyPavilions.Place> places = new ArrayList<>();
		for (Direction side : part.sides) {
			for (int right = -PAVILION_SIDE; right <= PAVILION_SIDE; right += 2 * PAVILION_SIDE) {
				int y = b.random.nextInt(5) - 2;
				int px = x(side, PAVILION_DISTANCE, right);
				int pz = z(side, PAVILION_DISTANCE, right);
				Rock rock = rock(b, px, y, pz, 7.2, 8);
				hangingLights(b, rock, y, 2);
				for (int dx = -5; dx <= 5; dx++) {
					for (int dz = -5; dz <= 5; dz++) {
						Block paving = b.pick(theme.paving());
						if (dx * dx + dz * dz <= 34) {
							b.set(px + dx, y, pz + dz, dx * dx + dz * dz > 26 ? theme.accent() : paving);
						}
					}
				}
				for (int dx = -rock.size; dx <= rock.size; dx++) {
					for (int dz = -rock.size; dz <= rock.size; dz++) {
						boolean fallen = b.random.nextInt(6) == 0;
						boolean way = forward(side, dx, dz) < 0 && Math.abs(sideways(side, dx, dz)) <= 1;
						if (rock.isRim(px + dx, pz + dz) && !fallen && !way) {
							b.set(px + dx, y + 1, pz + dz, theme.wall());
						}
					}
				}
				bridge(b, side, right, 11, PAVILION_DISTANCE - 6, y);
				places.add(new SkyPavilions.Place(px, y, pz, side));
			}
		}
		return places;
	}

	/** What is special about the floor: a ring that shines, burns or carries water. */
	private void floor(Brush b) {
		for (int x = -11; x <= 11; x++) {
			for (int z = -11; z <= 11; z++) {
				double distance = Math.sqrt(x * x + z * z);
				boolean ring = Math.abs(distance - 10) <= (part == Part.GARDEN ? 3 : 0.8);
				boolean crossing = Math.abs(x) <= 1 || Math.abs(z) <= 1;
				int chance = b.random.nextInt(4);
				switch (part) {
					case GARDEN -> {
						if (ring && Math.min(Math.abs(x), Math.abs(z)) > 2 && chance == 0) {
							b.set(x, 1, z, b.pick(Blocks.SHORT_GRASS, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.SHORT_GRASS, Blocks.MOSS_CARPET));
						}
					}
					case BATHS -> {
						if (ring) {
							b.set(x, -1, z, chance == 0 ? Blocks.SEA_LANTERN : Blocks.DARK_PRISMARINE);
							b.set(x, 0, z, crossing ? Blocks.WAXED_OXIDIZED_COPPER_GRATE : Blocks.WATER);
						}
					}
					case FOUNDRY -> {
						if (ring) {
							// Lava under grates: it only shines.
							b.set(x, -2, z, Blocks.TUFF);
							b.set(x, -1, z, Blocks.LAVA);
							b.set(x, 0, z, Blocks.WAXED_COPPER_GRATE);
						}
					}
					case OBSERVATORY -> {
						// The stars in the floor.
						if (distance > 6.5 && distance < 12 && b.random.nextInt(11) == 0) {
							b.set(x, 0, z, b.pick(Blocks.SEA_LANTERN, Blocks.PEARLESCENT_FROGLIGHT));
						} else if (ring) {
							b.set(x, 0, z, Blocks.SMOOTH_BASALT);
						}
					}
					case ALTAR -> {
						if (ring) {
							b.set(x, 0, z, (x + z) % 4 == 0 ? bulb(Blocks.WAXED_EXPOSED_COPPER_BULB) : Blocks.WAXED_OXIDIZED_COPPER.defaultBlockState());
						}
					}
					default -> {
					}
				}
			}
		}
		if (part == Part.FOUNDRY) {
			// Lava must not find a way out sideways.
			for (int x = -13; x <= 13; x++) {
				for (int z = -13; z <= 13; z++) {
					double distance = Math.sqrt(x * x + z * z);
					if (Math.abs(distance - 10) > 0.8 && Math.abs(distance - 10) < 2.3) {
						b.set(x, -1, z, Blocks.TUFF);
					}
				}
			}
		}
	}

	/** The four landmarks of an island, one for each quarter. */
	private void monument(Brush b, int x, int z, int sideX, int sideZ) {
		switch (part) {
			case GARDEN -> {
				b.fill(x, 1, z, x, 4, z, Blocks.OAK_LOG);
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						for (int y = 4; y <= 6; y++) {
							int reach = Math.abs(dx) + Math.abs(dz) + (y == 6 ? 2 : 0);
							boolean thin = b.random.nextInt(3) == 0;
							if (reach <= 2 || reach == 3 && !thin) {
								Block leaves = b.pick(Blocks.AZALEA_LEAVES, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES);
								if (dx != 0 || dz != 0 || y > 4) {
									b.set(x + dx, y, z + dz, leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
								}
							}
						}
					}
				}
				b.set(x, 0, z, Blocks.ROOTED_DIRT);
			}
			case BATHS -> {
				// A fountain that never overflows.
				b.fill(x - 1, 1, z - 1, x + 1, 1, z + 1, Blocks.DARK_PRISMARINE_SLAB);
				b.fill(x, 1, z, x, 3, z, Blocks.PRISMARINE_BRICKS);
				b.set(x, 4, z, Blocks.SEA_LANTERN);
				b.set(x, 5, z, Blocks.PRISMARINE_WALL);
			}
			case FOUNDRY -> {
				b.fill(x, 1, z, x, 7, z, Blocks.WAXED_COPPER_BLOCK);
				b.set(x, 1, z, Blocks.WAXED_CHISELED_COPPER);
				b.set(x, 4, z, bulb(Blocks.WAXED_COPPER_BULB));
				b.set(x, 8, z, Blocks.CAMPFIRE);
				b.set(x - sideX, 1, z, b.pick(Blocks.SMITHING_TABLE, Blocks.ANVIL, Blocks.GRINDSTONE));
				b.set(x, 1, z - sideZ, b.pick(Blocks.RAW_COPPER_BLOCK, Blocks.WAXED_COPPER_BLOCK));
			}
			case OBSERVATORY -> {
				int height = 4 + b.random.nextInt(3);
				b.fill(x, 1, z, x, height, z, Blocks.AMETHYST_BLOCK);
				b.set(x, height + 1, z, Blocks.AMETHYST_CLUSTER);
				b.fill(x - sideX, 1, z, x - sideX, 2, z, Blocks.AMETHYST_BLOCK);
				b.set(x - sideX, 3, z, Blocks.AMETHYST_CLUSTER);
				b.set(x, 1, z - sideZ, Blocks.CALCITE);
				b.set(x, 2, z - sideZ, Blocks.END_ROD);
			}
			case ALTAR -> mast(b, x, z, 9);
			default -> {
			}
		}
	}

	/** An obelisk with a lightning rod. */
	private void mast(Brush b, int x, int z, int height) {
		b.fill(x, 1, z, x, height, z, theme.pillar());
		b.set(x, 1, z, theme.solid());
		b.set(x, 3, z, bulb(Blocks.WAXED_COPPER_BULB));
		b.fill(x, height - 2, z, x, height, z, Blocks.WAXED_OXIDIZED_COPPER);
		b.set(x, height - 3, z, theme.capital());
		b.set(x, height + 1, z, theme.wall());
		b.set(x, height + 2, z, Blocks.WAXED_OXIDIZED_LIGHTNING_ROD);
	}

	private void spawners(Brush b) {
		String floor = "sky/floor_" + number() + "_";
		switch (part) {
			case GARDEN -> {
				guard(b, -7, -6, floor + "melee");
				guard(b, 7, 6, floor + "melee");
				guard(b, -6, 7, floor + "ranged");
			}
			case BATHS -> {
				guard(b, -7, -6, floor + "melee");
				guard(b, 7, 6, floor + "melee");
				guard(b, 6, -7, floor + "ranged");
				guard(b, -6, 7, floor + "ranged");
			}
			case FOUNDRY -> {
				guard(b, -7, -6, floor + "melee");
				guard(b, 7, 6, floor + "melee");
				guard(b, 6, -7, floor + "ranged");
				guard(b, -6, 7, floor + "ranged");
				guard(b, 9, 0, floor + "melee");
			}
			case OBSERVATORY -> {
				guard(b, -7, -6, floor + "melee");
				guard(b, 7, 6, floor + "melee");
				guard(b, 6, -7, floor + "ranged");
				guard(b, -6, 7, floor + "ranged");
				guard(b, -9, 0, floor + "melee");
			}
			case ALTAR -> {
				guard(b, -7, -6, floor + "melee");
				guard(b, 7, 6, floor + "melee");
				guard(b, 6, -7, floor + "ranged");
				guard(b, -6, 7, floor + "melee");
				guard(b, 9, 0, floor + "melee");
				guard(b, 0, -9, floor + "ranged");
			}
			default -> {
			}
		}
	}

	private void guard(Brush b, int x, int z, String config) {
		spawner(b, x, 0, z, config, DEFAULT_SPAWNER_RANGE);
	}

	/** Ordinary chests at the feet of the pillars. */
	private void chests(Brush b) {
		List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
		List<int[]> places = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			places.add(new int[]{i / 2, i % 2 == 0 ? -7 : 7});
		}
		Util.shuffle(places, b.random);
		for (int[] place : places.subList(0, ISLAND_CHESTS)) {
			Direction side = sides.get(place[0]);
			container(b, x(side, 12, place[1]), 1, z(side, 12, place[1]), side.getOpposite(), Blocks.CHEST, Sky.chestLoot(number(), ""));
		}
	}

	/**
	 * The same copper dais on every island, so that its double chest is known as the main one at first sight.
	 * The chest takes the given block and the one to the right of where it looks.
	 */
	private void dais(Brush b, int centerX, int centerZ, Direction facing) {
		Direction right = facing.getClockWise();
		for (int u = -2; u <= 3; u++) {
			for (int v = -2; v <= 2; v++) {
				int x = centerX + right.getStepX() * u + facing.getStepX() * v;
				int z = centerZ + right.getStepZ() * u + facing.getStepZ() * v;
				boolean chest = v == 0 && (u == 0 || u == 1);
				boolean corner = Math.abs(v) == 2 && (u == -2 || u == 3);
				boolean edge = Math.abs(v) == 2 || u == -2 || u == 3;
				b.fill(x, 1, z, x, 5, z, Blocks.AIR);
				if (corner) {
					b.set(x, 1, z, Blocks.WAXED_CHISELED_COPPER);
					b.set(x, 2, z, bulb(Blocks.WAXED_COPPER_BULB));
					b.set(x, 3, z, Blocks.WAXED_LIGHTNING_ROD);
				} else if (edge) {
					b.set(x, 1, z, slabBlock(Blocks.WAXED_CUT_COPPER_SLAB, false));
				} else {
					b.set(x, 1, z, chest ? Blocks.WAXED_CHISELED_COPPER : Blocks.WAXED_CUT_COPPER);
					if (!chest && v == 0) {
						b.set(x, 2, z, candles(theme.candle(), 4));
					} else if (v == 1) {
						b.set(x, 2, z, theme.carpet());
					}
				}
			}
		}
	}

	// ---- The gate and the arena ----

	/** The last guards wait on a small island in front of the arena. */
	private void gate(Brush b) {
		Rock rock = rock(b, 0, 0, 0, GATE_RADIUS, 13);
		hangingLights(b, rock, 0, 5);
		debris(b, 16);
		paving(b, 10.4);
		parapet(b, rock, 0.1);
		for (int side = -1; side <= 1; side += 2) {
			mast(b, side * 9, -6, 8);
			mast(b, side * 9, 6, 8);
			mast(b, side * 5, -10, 6);
		}
		stairway(b, part.exit, 11, STEP - ARENA_RADIUS + 2, 12);
		// The gate itself, over the first steps to the arena.
		for (int side = -1; side <= 1; side += 2) {
			b.fill(side * 4, 1, 10, side * 4, 8, 10, theme.pillar());
			b.fill(side * 5, 1, 10, side * 5, 5, 10, theme.pillar());
			b.set(side * 5, 6, 10, stairs(theme.stairs(), side > 0 ? Direction.WEST : Direction.EAST, false));
			b.set(side * 4, 1, 10, theme.solid());
			b.set(side * 4, 4, 10, bulb(Blocks.WAXED_COPPER_BULB));
			b.set(side * 3, 8, 10, stairs(theme.roofStairs(), side > 0 ? Direction.EAST : Direction.WEST, true));
			b.set(side * 5, 9, 10, stairs(theme.roofStairs(), side > 0 ? Direction.WEST : Direction.EAST, false));
			b.set(side * 4, 10, 10, theme.wall());
			b.set(side * 4, 11, 10, Blocks.WAXED_OXIDIZED_LIGHTNING_ROD);
		}
		b.fill(-4, 9, 10, 4, 9, 10, theme.roof());
		b.fill(-1, 10, 10, 1, 10, 10, theme.roof());
		b.set(0, 10, 10, theme.capital());
		b.set(0, 11, 10, theme.wall());
		b.set(0, 12, 10, Blocks.WAXED_OXIDIZED_LIGHTNING_ROD);
		b.set(0, 8, 10, theme.lantern().defaultBlockState().setValue(LanternBlock.HANGING, true));

		container(b, -8, 1, 0, Direction.EAST, Blocks.CHEST, Sky.chestLoot(number(), ""));
		container(b, 2, 1, -9, Direction.SOUTH, Blocks.CHEST, Sky.chestLoot(number(), ""));
		container(b, -2, 1, -9, Direction.SOUTH, Blocks.CHEST, Sky.chestLoot(number(), ""));
		for (int[] place : new int[][]{{7, -5}, {-6, -6}, {-6, 6}, {6, 6}, {0, 0}}) {
			spawner(b, place[0], 0, place[1], "sky/floor_" + number() + "_guard", GATE_RANGE);
		}
	}

	private void arena(Brush b) {
		Rock rock = rock(b, 0, 0, 0, ARENA_RADIUS, 21);
		hangingLights(b, rock, 0, 12);
		for (int x = -18; x <= 18; x++) {
			for (int z = -18; z <= 18; z++) {
				Block paving = b.pick(theme.paving());
				double distance = Math.sqrt(x * x + z * z);
				if (distance <= 18.3) {
					b.set(x, 0, z, arenaFloor(x, z, distance, paving));
				}
			}
		}
		// Hardly any gaps: the storm throws people around here.
		parapet(b, rock, 0.03);
		halo(b);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			// Broken pillars to hide behind.
			int px = x(side, 7, 7);
			int pz = z(side, 7, 7);
			b.fill(px, 1, pz, px + 1, 2, pz + 1, theme.pillar());
			b.set(px, 3, pz, theme.pillar());
			b.set(px + 1, 3, pz + 1, slabBlock(theme.slab(), false));
			b.set(px, 4, pz, theme.wall());
		}
		// The place where the treasure of the boss appears.
		dais(b, 0, TREASURE_Z, Direction.NORTH);
	}

	private BlockState arenaFloor(int x, int z, double distance, Block paving) {
		if (Math.abs(distance - 13) < 0.5 || Math.abs(distance - 5) < 0.5) {
			return (x + 2 * z) % 5 == 0 ? bulb(Blocks.WAXED_COPPER_BULB) : Blocks.WAXED_OXIDIZED_CUT_COPPER.defaultBlockState();
		}
		if (distance < 1.5) {
			return Blocks.WAXED_OXIDIZED_CHISELED_COPPER.defaultBlockState();
		}
		// Three arms of a whirl from the middle to the edge.
		double turn = Mth.positiveModulo(Math.atan2(z, x) + distance * 0.17, Math.PI * 2 / 3);
		if (distance < 17.3 && turn < 3 / Math.max(distance, 3)) {
			return (distance < 9 ? Blocks.WAXED_WEATHERED_CUT_COPPER : Blocks.WAXED_OXIDIZED_CUT_COPPER).defaultBlockState();
		}
		return (distance > 17.3 ? Blocks.WAXED_OXIDIZED_COPPER : paving).defaultBlockState();
	}

	/** Eight high masts that carry a broken ring of copper over the arena. */
	private void halo(Brush b) {
		for (int x = -18; x <= 18; x++) {
			for (int z = -18; z <= 18; z++) {
				double distance = Math.sqrt(x * x + z * z);
				double angle = Math.atan2(z, x);
				boolean hole = b.random.nextInt(12) == 0 || Math.sin(angle * 2 + 0.6) > 0.93;
				if (distance > 15.4 && distance < 18.2 && !hole) {
					boolean edge = distance < 16.3 || distance > 17.3;
					b.set(x, 15, z, edge ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.WAXED_OXIDIZED_COPPER_GRATE);
				}
			}
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			for (int right = -7; right <= 7; right += 14) {
				int px = x(side, 16, right);
				int pz = z(side, 16, right);
				b.fill(px, 1, pz, px, 17, pz, theme.pillar());
				b.set(px, 1, pz, theme.solid());
				b.set(px, 4, pz, bulb(Blocks.WAXED_COPPER_BULB));
				b.set(px, 10, pz, bulb(Blocks.WAXED_COPPER_BULB));
				b.set(px, 14, pz, theme.capital());
				b.fill(px, 16, pz, px, 19, pz, Blocks.WAXED_OXIDIZED_COPPER);
				b.set(px, 20, pz, theme.wall());
				b.set(px, 21, pz, Blocks.WAXED_OXIDIZED_LIGHTNING_ROD);
				for (int i = 1; i <= 2; i++) {
					b.set(px - side.getStepX() * i, 15 - i, pz - side.getStepZ() * i, i == 1 ? theme.chain().defaultBlockState()
							: Blocks.AIR.defaultBlockState());
				}
				b.set(px - side.getStepX(), 13, pz - side.getStepZ(), theme.lantern().defaultBlockState().setValue(LanternBlock.HANGING, true));
				Direction inwards = side.getOpposite();
				b.set(px + inwards.getStepX(), 7, pz + inwards.getStepZ(), banner(right < 0 ? Blocks.LIGHT_BLUE_WALL_BANNER : Blocks.CYAN_WALL_BANNER, inwards));
			}
		}
	}

	private void spawnBoss(WorldGenLevel level, BoundingBox chunk) {
		BlockPos home = world(0, 1, 0);
		if (!chunk.isInside(home)) {
			return;
		}
		StormLord boss = Sky.BOSS.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (boss == null) {
			return;
		}
		boss.guard(home, world(0, 2, TREASURE_Z), rotation.rotate(Direction.NORTH));
		boss.setPersistenceRequired();
		boss.snapTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0, 0);
		boss.finalizeSpawn(level, level.getCurrentDifficultyAt(home), EntitySpawnReason.STRUCTURE, null);
		level.addFreshEntityWithPassengers(boss);
	}

	/** Called when the boss dies: its treasure appears on the dais. */
	static void placeTreasure(ServerLevel level, BlockPos first, Direction facing, RandomSource random) {
		placeBossTreasure(level, first, facing, TREASURE_NAME, Sky.loot("chests/sky/boss_relics"), Sky.loot("chests/sky/boss"), random);
	}
}
