package seraphicrelics.citadel;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The ring of side rooms around the great chamber of one floor. A floor is a grid of 5 by 5 cells, ten blocks each;
 * the chamber takes the nine in the middle, the staircases and alcoves the corners, and twelve rooms the rest.
 * Which room is where and which doors exist is random, but the way up always leads through the chamber.
 */
final class CitadelRooms {
	private static final int CELL = 10;
	private static final int CHAMBER_WALL = 15;
	/** The number of the cell with the gate, which is no ordinary room on the ground floor. */
	private static final int VESTIBULE = 6;
	/** The cells of the ring in order. The staircases are in number 0 and number 8. */
	private static final int[][] RING = {{-2, 2}, {-2, 1}, {-2, 0}, {-2, -1}, {-2, -2}, {-1, -2}, {0, -2}, {1, -2},
			{2, -2}, {2, -1}, {2, 0}, {2, 1}, {2, 2}, {1, 2}, {0, 2}, {-1, 2}};

	private enum Kind { BARRACKS, STORE, ARMORY, KITCHEN, PRISON, SHRINE, STUDY, LAB, GUARD, VAULT, NEST, CRYPT, GARDEN, GEODE, MAPS, SMELTER }

	/** Twelve rooms for every floor; the ground floor has one less because of the gate. */
	private static final Kind[][] KINDS = {
			{Kind.BARRACKS, Kind.BARRACKS, Kind.STORE, Kind.ARMORY, Kind.KITCHEN, Kind.PRISON, Kind.GUARD, Kind.GUARD, Kind.VAULT,
					Kind.GARDEN, Kind.STUDY},
			{Kind.CRYPT, Kind.CRYPT, Kind.CRYPT, Kind.SHRINE, Kind.PRISON, Kind.PRISON, Kind.NEST, Kind.NEST, Kind.VAULT, Kind.GUARD,
					Kind.STORE, Kind.LAB},
			{Kind.STUDY, Kind.STUDY, Kind.STUDY, Kind.LAB, Kind.LAB, Kind.MAPS, Kind.GUARD, Kind.GUARD, Kind.VAULT, Kind.NEST,
					Kind.ARMORY, Kind.GARDEN},
			{Kind.ARMORY, Kind.ARMORY, Kind.STORE, Kind.STORE, Kind.SMELTER, Kind.SMELTER, Kind.GUARD, Kind.GUARD, Kind.VAULT,
					Kind.PRISON, Kind.LAB, Kind.BARRACKS},
			{Kind.SHRINE, Kind.SHRINE, Kind.CRYPT, Kind.STUDY, Kind.LAB, Kind.ARMORY, Kind.GUARD, Kind.GUARD, Kind.VAULT, Kind.VAULT,
					Kind.PRISON, Kind.GEODE},
	};

	private record Palette(Block solid, Block slab, Block stairs, Block post, Block lantern, Block carpet, Block candle) { }

	private static final Palette[] PALETTES = {
			new Palette(Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_STAIRS, Blocks.SPRUCE_FENCE,
					Blocks.LANTERN, Blocks.RED_CARPET, Blocks.CANDLE),
			new Palette(Blocks.POLISHED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE_SLAB, Blocks.POLISHED_DEEPSLATE_STAIRS, Blocks.DEEPSLATE_BRICK_WALL,
					Blocks.SOUL_LANTERN, Blocks.GRAY_CARPET, Blocks.CANDLE),
			new Palette(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_FENCE,
					Blocks.LANTERN, Blocks.RED_CARPET, Blocks.RED_CANDLE),
			new Palette(Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_SLAB, Blocks.POLISHED_BLACKSTONE_STAIRS, Blocks.POLISHED_BLACKSTONE_WALL,
					Blocks.LANTERN, Blocks.BLACK_CARPET, Blocks.ORANGE_CANDLE),
			new Palette(Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS,
					Blocks.DEEPSLATE_TILE_WALL, Blocks.SOUL_LANTERN, Blocks.PURPLE_CARPET, Blocks.PURPLE_CANDLE),
	};

	private final CitadelPiece piece;
	private final CitadelPiece.Brush b;
	private final int floor;
	private final int y;
	private final Palette palette;

	// The room that is being furnished: u runs along the outer wall, v towards it, both from -4 to 4.
	private int centerX;
	private int centerZ;
	private Direction out = Direction.NORTH;

	CitadelRooms(CitadelPiece piece, CitadelPiece.Brush b, int floor, int y) {
		this.piece = piece;
		this.b = b;
		this.floor = floor;
		this.y = y;
		this.palette = PALETTES[floor];
	}

	void build() {
		walls();
		List<Kind> kinds = new ArrayList<>(List.of(KINDS[floor]));
		Util.shuffle(kinds, b.random);
		for (int i = 0; i < RING.length; i++) {
			enter(i);
			if (i % 4 == 0) {
				lobby();
			} else if (floor == 0 && i == VESTIBULE) {
				vestibule();
			} else {
				room(kinds.removeLast());
			}
		}
		doors();
	}

	// ---- Walls and doors ----

	private void walls() {
		for (int h = 1; h < CitadelPiece.FLOOR_HEIGHT; h++) {
			for (int a = -CHAMBER_WALL; a <= CHAMBER_WALL; a++) {
				for (int side = 0; side < 4; side++) {
					CitadelPiece.onSide(b, side, a, y + h, CHAMBER_WALL, CitadelPiece.lining(b, floor));
				}
			}
			for (int side = 0; side < 4; side++) {
				for (int a : new int[]{-15, -5, 5, 15}) {
					for (int d = CHAMBER_WALL + 1; d <= CitadelPiece.ROOM; d++) {
						CitadelPiece.onSide(b, side, a, y + h, d, CitadelPiece.lining(b, floor));
					}
				}
			}
		}
	}

	/** A random maze without closed rooms. One door of the ring is always missing on both ways around, so the chamber has to be crossed. */
	private void doors() {
		int chamber = RING.length;
		int[] group = new int[chamber + 1];
		for (int i = 0; i <= chamber; i++) {
			group[i] = i;
		}
		if (floor == 0) {
			chamberDoor(VESTIBULE, 2);
			group[VESTIBULE] = chamber;
		}
		int firstGap = 1 + b.random.nextInt(6);
		int secondGap = 9 + b.random.nextInt(6);
		List<int[]> edges = new ArrayList<>();
		for (int i = 0; i < chamber; i++) {
			if (i != firstGap && i != secondGap) {
				edges.add(new int[]{i, (i + 1) % chamber});
			}
			if (i % 2 == 1) {
				edges.add(new int[]{i, chamber});
			}
		}
		Util.shuffle(edges, b.random);
		for (int[] edge : edges) {
			int from = group[edge[0]];
			int to = group[edge[1]];
			boolean extra = b.random.nextInt(4) == 0;
			if (from == to && !extra) {
				continue;
			}
			for (int i = 0; i <= chamber; i++) {
				if (group[i] == from) {
					group[i] = to;
				}
			}
			if (edge[1] == chamber) {
				chamberDoor(edge[0], 1);
			} else {
				int[] one = RING[edge[0]];
				int[] two = RING[edge[1]];
				door((one[0] + two[0]) * CELL / 2, (one[1] + two[1]) * CELL / 2, one[0] == two[0], 1);
			}
		}
	}

	private void chamberDoor(int cell, int halfWidth) {
		int i = RING[cell][0];
		int j = RING[cell][1];
		if (Math.abs(i) == 2) {
			door(Integer.signum(i) * CHAMBER_WALL, j * CELL, false, halfWidth);
		} else {
			door(i * CELL, Integer.signum(j) * CHAMBER_WALL, true, halfWidth);
		}
	}

	private void door(int x, int z, boolean alongX, int halfWidth) {
		int height = halfWidth + 2;
		for (int s = -halfWidth - 1; s <= halfWidth + 1; s++) {
			int dx = alongX ? s : 0;
			int dz = alongX ? 0 : s;
			boolean jamb = Math.abs(s) > halfWidth;
			for (int h = 1; h <= height + 1; h++) {
				b.set(x + dx, y + h, z + dz, jamb || h > height ? palette.solid : Blocks.AIR);
			}
			if (jamb) {
				continue;
			}
			// Nothing may stand right before or behind the door.
			int nx = alongX ? 0 : 1;
			int nz = alongX ? 1 : 0;
			b.fill(x + dx - nx, y + 1, z + dz - nz, x + dx - nx, y + height, z + dz - nz, Blocks.AIR);
			b.fill(x + dx + nx, y + 1, z + dz + nz, x + dx + nx, y + height, z + dz + nz, Blocks.AIR);
			if (Math.abs(s) == halfWidth) {
				Direction towardsJamb = alongX ? s < 0 ? Direction.WEST : Direction.EAST : s < 0 ? Direction.NORTH : Direction.SOUTH;
				b.set(x + dx, y + height, z + dz, CitadelPiece.stairs(palette.stairs, towardsJamb, true));
			}
		}
	}

	// ---- Helpers for furniture ----

	private void enter(int cell) {
		int i = RING[cell][0];
		int j = RING[cell][1];
		centerX = i * CELL;
		centerZ = j * CELL;
		out = Math.abs(i) == 2 ? i > 0 ? Direction.EAST : Direction.WEST : j > 0 ? Direction.SOUTH : Direction.NORTH;
	}

	private int x(int u, int v) {
		return centerX + out.getClockWise().getStepX() * u + out.getStepX() * v;
	}

	private int z(int u, int v) {
		return centerZ + out.getClockWise().getStepZ() * u + out.getStepZ() * v;
	}

	private void set(int u, int h, int v, BlockState state) {
		b.set(x(u, v), y + h, z(u, v), state);
	}

	private void set(int u, int h, int v, Block block) {
		set(u, h, v, block.defaultBlockState());
	}

	private void column(int u, int v, int from, int to, Block block) {
		for (int h = from; h <= to; h++) {
			set(u, h, v, block);
		}
	}

	private static BlockState facing(Block block, Direction direction) {
		return block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, direction);
	}

	private Direction side(int u) {
		return u > 0 ? out.getClockWise() : out.getCounterClockWise();
	}

	private void chest(int u, int v, String kind) {
		piece.container(b, x(u, v), y + 1, z(u, v), out.getOpposite(), Blocks.CHEST, Citadel.chestLoot(floor + 1, kind));
	}

	/** A chest at the outer wall, in one of the given places. */
	private void chestAtWall(String kind, int... places) {
		chest(places[b.random.nextInt(places.length)], 4, kind);
	}

	private void spawner() {
		piece.spawner(b, centerX, y, centerZ, "floor_" + (floor + 1) + "_guard");
	}

	private void rug(int radius) {
		for (int u = -radius; u <= radius; u++) {
			for (int v = -radius; v <= radius; v++) {
				set(u, 1, v, palette.carpet);
			}
		}
	}

	// ---- The rooms. Doors can be in the middle of every side but the outer one, so the middle lines stay passable. ----

	private void lobby() {
		CitadelPiece.hangingLantern(b, centerX, centerZ, y + 8, 1, palette.lantern);
	}

	private void vestibule() {
		CitadelPiece.hangingLantern(b, centerX, centerZ, y + 8, 1, palette.lantern);
		for (int v = -4; v <= 4; v++) {
			for (int u = -1; u <= 1; u++) {
				set(u, 1, v, palette.carpet);
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			for (int v = -3; v <= 3; v += 6) {
				column(side * 3, v, 1, 7, Blocks.STONE_BRICKS);
				set(side * 3, 1, v, palette.solid);
				set(side * 3, 5, v, palette.solid);
			}
		}
	}

	private void room(Kind kind) {
		for (int u = -4; u <= 4; u++) {
			set(u, 7, 4, CitadelPiece.stairs(palette.stairs, out, true));
			set(u, 7, -4, CitadelPiece.stairs(palette.stairs, out.getOpposite(), true));
		}
		CitadelPiece.hangingLantern(b, centerX, centerZ, y + 8, 1, palette.lantern);
		if (floor > 0) {
			// The dark walls of the upper floors need more light.
			for (int side = -1; side <= 1; side += 2) {
				CitadelPiece.hangingLantern(b, x(side * 3, side * 2), z(side * 3, side * 2), y + 8, 1, Blocks.LANTERN);
				CitadelPiece.hangingLantern(b, x(side * 3, side * -3), z(side * 3, side * -3), y + 8, 1, Blocks.LANTERN);
			}
		}
		switch (kind) {
			case BARRACKS -> barracks();
			case STORE -> store();
			case ARMORY -> armory();
			case KITCHEN -> kitchen();
			case PRISON -> prison();
			case SHRINE -> shrine();
			case STUDY -> study();
			case LAB -> lab();
			case GUARD -> guard();
			case VAULT -> vault();
			case NEST -> nest();
			case CRYPT -> crypt();
			case GARDEN -> garden();
			case GEODE -> geode();
			case MAPS -> maps();
			case SMELTER -> smelter();
		}
	}

	private void barracks() {
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -1; end <= 1; end += 2) {
				// A bunk: straw below, planks above.
				for (int v = 3; v <= 4; v++) {
					set(side * 4, 1, end * v, Blocks.HAY_BLOCK);
					set(side * 4, 2, end * v, v == 4 ? Blocks.WHITE_CARPET : palette.carpet);
					set(side * 4, 4, end * v, Blocks.SPRUCE_PLANKS);
					set(side * 4, 5, end * v, v == 4 ? Blocks.WHITE_CARPET : palette.carpet);
				}
				column(side * 4, end * 2, 1, 4, Blocks.SPRUCE_FENCE);
			}
		}
		set(0, 1, 0, Blocks.SPRUCE_FENCE);
		set(0, 2, 0, Blocks.SPRUCE_PRESSURE_PLATE);
		chestAtWall("", -1, 1);
	}

	private void store() {
		for (int u = -4; u <= 4; u++) {
			for (int v = -4; v <= 4; v++) {
				if (Math.abs(u) < 3 || Math.abs(v) < 3) {
					continue;
				}
				int height = b.random.nextInt(Math.abs(u) + Math.abs(v) == 8 ? 4 : 3);
				for (int h = 1; h <= height; h++) {
					set(u, h, v, b.random.nextInt(4) == 0 ? Blocks.HAY_BLOCK.defaultBlockState()
							: CitadelPiece.barrel(b.random.nextBoolean() ? Direction.UP : out.getOpposite()));
				}
			}
		}
		piece.container(b, x(-2, 4), y + 1, z(-2, 4), out.getOpposite(), Blocks.BARREL, Citadel.chestLoot(floor + 1, "supplies"));
		piece.container(b, x(2, 4), y + 1, z(2, 4), out.getOpposite(), Blocks.BARREL, Citadel.chestLoot(floor + 1, "supplies"));
		chest(0, 4, "");
	}

	private void armory() {
		for (int side = -1; side <= 1; side += 2) {
			set(side * 4, 1, 4, palette.solid);
			set(side * 4, 2, 4, Blocks.TARGET);
			set(side * 4, 3, 4, palette.solid);
			set(side * 4, 1, 2, facing(b.pick(Blocks.ANVIL, Blocks.CHIPPED_ANVIL), out));
			set(side * 4, 1, -3, b.pick(Blocks.SMITHING_TABLE, Blocks.FLETCHING_TABLE, Blocks.GRINDSTONE));
			set(side * 4, 1, -4, CitadelPiece.barrel(Direction.UP));
			set(side * 4, 2, -4, palette.post);
			set(side * 4, 5, 3, CitadelPiece.banner(Blocks.PURPLE_WALL_BANNER, side(-side)));
		}
		chestAtWall("armory", -2, 2);
	}

	private void kitchen() {
		set(-4, 1, 4, facing(Blocks.SMOKER, out.getOpposite()));
		set(-3, 1, 4, facing(Blocks.FURNACE, out.getOpposite()));
		set(-4, 2, 4, Blocks.BRICK_WALL);
		set(-2, 1, 4, Blocks.CRAFTING_TABLE);
		set(4, 1, 4, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
		piece.container(b, x(3, 4), y + 1, z(3, 4), out.getOpposite(), Blocks.BARREL, Citadel.chestLoot(floor + 1, "supplies"));
		for (int side = -1; side <= 1; side += 2) {
			set(side * 3, 1, -3, Blocks.SPRUCE_FENCE);
			set(side * 3, 2, -3, Blocks.SPRUCE_PRESSURE_PLATE);
			set(side * 4, 1, -3, CitadelPiece.stairs(Blocks.SPRUCE_STAIRS, side(side), false));
			set(side * 3, 1, -4, CitadelPiece.stairs(Blocks.SPRUCE_STAIRS, out.getOpposite(), false));
		}
		chestAtWall("supplies", 0, 1);
	}

	private void prison() {
		// A cage at the outer wall with its door torn out.
		for (int u = -4; u <= 4; u++) {
			if (u != 0) {
				column(u, 2, 1, 7, Blocks.IRON_BARS);
			} else {
				column(u, 2, 4, 7, Blocks.IRON_BARS);
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			set(side * 4, 1, 4, b.pick(Blocks.SKELETON_SKULL, Blocks.COBWEB, Blocks.HAY_BLOCK));
			column(side * 3, 3, 5, 7, Blocks.IRON_CHAIN);
			column(side * 3, -3, 4, 7, Blocks.IRON_CHAIN);
			set(side * 4, 1, -4, b.pick(Blocks.COBWEB, Blocks.BONE_BLOCK, palette.solid));
		}
		chestAtWall("", -2, 0, 2);
	}

	private void shrine() {
		for (int u = -1; u <= 1; u++) {
			set(u, 1, 4, palette.solid);
			set(u, 2, 4, CitadelPiece.candles(palette.candle, 2 + b.random.nextInt(3)));
			set(u, 1, 3, CitadelPiece.slabBlock(palette.slab, false));
			for (int v = -4; v <= 1; v++) {
				set(u, 1, v, palette.carpet);
			}
		}
		set(0, 2, 4, floor == 4 ? Blocks.WITHER_SKELETON_SKULL : Blocks.SKELETON_SKULL);
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -1; end <= 1; end += 2) {
				set(side * 4, 1, end * 4, Blocks.SOUL_SOIL);
				set(side * 4, 2, end * 4, Blocks.SOUL_FIRE);
			}
			set(side * 4, 5, 3, CitadelPiece.banner(Blocks.BLACK_WALL_BANNER, side(-side)));
		}
		chestAtWall("", -3, 3);
	}

	private void study() {
		for (int side = -1; side <= 1; side += 2) {
			for (int u = 3; u <= 4; u++) {
				column(side * u, 4, 1, 4, Blocks.BOOKSHELF);
				column(side * u, -4, 1, 4, Blocks.BOOKSHELF);
			}
			column(side * 4, 3, 1, 3, Blocks.BOOKSHELF);
			set(side * 4, 5, 4, Blocks.COBWEB);
		}
		rug(2);
		set(0, 1, 0, facing(Blocks.LECTERN, out.getOpposite()));
		set(-4, 1, -3, Blocks.CARTOGRAPHY_TABLE);
		set(4, 1, -3, palette.solid);
		set(4, 2, -3, CitadelPiece.candles(palette.candle, 3));
		chestAtWall("library", -1, 0, 1);
	}

	private void lab() {
		for (int u = -4; u <= -2; u++) {
			set(u, 1, 4, palette.solid);
		}
		set(-4, 2, 4, Blocks.BREWING_STAND);
		set(-2, 2, 4, Blocks.BREWING_STAND);
		set(-3, 2, 4, CitadelPiece.candles(palette.candle, 2));
		set(4, 1, 4, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 2));
		set(4, 1, 3, Blocks.SOUL_SAND);
		set(4, 2, 3, Blocks.NETHER_WART);
		for (int side = -1; side <= 1; side += 2) {
			set(side * 4, 1, -4, Blocks.BOOKSHELF);
			set(side * 4, 2, -4, Blocks.BOOKSHELF);
			set(side * 4, 3, -4, Blocks.AMETHYST_CLUSTER);
			set(side * 3, 1, -4, palette.solid);
			set(side * 3, 2, -4, b.pick(Blocks.POTTED_WARPED_FUNGUS, Blocks.POTTED_CRIMSON_FUNGUS, Blocks.POTTED_WITHER_ROSE));
		}
		chestAtWall("supplies", 0, 1, 2);
	}

	private void guard() {
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -1; end <= 1; end += 2) {
				column(side * 4, end * 4, 1, 6, palette.solid);
				set(side * 3, 1, end * 4, CitadelPiece.barrel(Direction.UP));
			}
			set(side * 4, 5, 3, CitadelPiece.banner(Blocks.PURPLE_WALL_BANNER, side(-side)));
		}
		spawner();
		chestAtWall("", -1, 0, 1);
	}

	private void vault() {
		for (int side = -1; side <= 1; side += 2) {
			for (int u = 2; u <= 4; u++) {
				column(side * u, 2, 1, 4, Blocks.IRON_BARS);
			}
			column(side * 4, 4, 1, 1 + b.random.nextInt(2), Blocks.RAW_GOLD_BLOCK);
			set(side * 4, 1, 3, Blocks.GILDED_BLACKSTONE);
			column(side * 4, -4, 1, 6, Blocks.POLISHED_BLACKSTONE_BRICKS);
			set(side * 4, 3, -4, Blocks.GILDED_BLACKSTONE);
		}
		set(0, 1, 4, Blocks.GOLD_BLOCK);
		set(0, 2, 4, CitadelPiece.candles(Blocks.YELLOW_CANDLE, 4));
		spawner();
		chest(-2, 4, "vault");
		chest(2, 4, "vault");
	}

	private void nest() {
		for (int i = 0; i < 26; i++) {
			int u = b.random.nextInt(9) - 4;
			int v = b.random.nextInt(9) - 4;
			int h = 1 + b.random.nextInt(7);
			if (Math.abs(u) >= 2 && Math.abs(v) >= 2 || h >= 5) {
				set(u, h, v, Blocks.COBWEB);
			}
		}
		spawner();
		chestAtWall("", -3, 0, 3);
	}

	private void crypt() {
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -1; end <= 1; end += 2) {
				set(side * 3, 1, end * 3, palette.solid);
				set(side * 3, 1, end * 4, palette.solid);
				set(side * 3, 2, end * 3, CitadelPiece.slabBlock(palette.slab, false));
				set(side * 3, 2, end * 4, b.random.nextBoolean() ? Blocks.SKELETON_SKULL : palette.slab);
			}
			set(side * 4, 1, 2, CitadelPiece.candles(palette.candle, 1 + b.random.nextInt(4)));
		}
		set(b.random.nextBoolean() ? 4 : -4, 5, -4, Blocks.COBWEB);
		chestAtWall("", -1, 0, 1);
	}

	private void garden() {
		for (int u = -4; u <= 4; u++) {
			for (int v = -4; v <= 4; v++) {
				boolean corner = Math.abs(u) >= 3 && Math.abs(v) >= 3;
				if (corner || b.random.nextInt(3) > 0) {
					set(u, 0, v, Blocks.MOSS_BLOCK);
					if (corner) {
						set(u, 1, v, b.pick(Blocks.AZALEA, Blocks.FLOWERING_AZALEA, Blocks.MOSS_CARPET, Blocks.OAK_LEAVES));
					} else if (b.random.nextInt(4) == 0) {
						set(u, 1, v, Blocks.MOSS_CARPET);
					}
				}
				if (b.random.nextInt(9) == 0 && Math.abs(v) < 4 && (u != 0 || v != 0)) {
					set(u, 7, v, Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true));
				}
			}
		}
		chestAtWall("", -2, 0, 2);
	}

	private void geode() {
		for (int u = -4; u <= 4; u++) {
			for (int v = -4; v <= 4; v++) {
				int corner = Math.min(Math.abs(u), Math.abs(v));
				if (corner >= 3) {
					int height = corner == 4 ? 3 : 1 + b.random.nextInt(2);
					column(u, v, 1, height, b.pick(Blocks.AMETHYST_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.CALCITE));
					set(u, height + 1, v, Blocks.AMETHYST_CLUSTER);
				} else if (b.random.nextInt(3) == 0) {
					set(u, 0, v, Blocks.AMETHYST_BLOCK);
				}
			}
		}
		chestAtWall("", -1, 0, 1);
	}

	private void maps() {
		rug(2);
		set(0, 1, 0, Blocks.CARTOGRAPHY_TABLE);
		set(0, 2, 0, CitadelPiece.candles(palette.candle, 3));
		for (int side = -1; side <= 1; side += 2) {
			set(side * 4, 1, 4, facing(Blocks.LOOM, out.getOpposite()));
			set(side * 4, 1, 3, Blocks.BOOKSHELF);
			set(side * 4, 1, -4, Blocks.BOOKSHELF);
			set(side * 4, 2, -4, CitadelPiece.candles(palette.candle, 2));
			set(side * 4, 5, 3, CitadelPiece.banner(Blocks.LIGHT_BLUE_WALL_BANNER, side(-side)));
			set(side * 4, 5, -3, CitadelPiece.banner(Blocks.LIGHT_BLUE_WALL_BANNER, side(-side)));
		}
		chestAtWall("library", -2, 0, 2);
	}

	private void smelter() {
		for (int side = -1; side <= 1; side += 2) {
			set(side * 4, 1, 4, facing(Blocks.BLAST_FURNACE, out.getOpposite()).setValue(BlockStateProperties.LIT, true));
			column(side * 4, 4, 2, 6, Blocks.POLISHED_BLACKSTONE_WALL);
			set(side * 3, 1, 4, Blocks.LAVA_CAULDRON);
			set(side * 4, 1, -4, Blocks.MAGMA_BLOCK);
			set(side * 4, 1, -3, facing(Blocks.ANVIL, out));
			set(side * 3, 1, -4, CitadelPiece.log(Blocks.POLISHED_BASALT, Direction.Axis.Y));
			column(side * 3, 3, 5, 7, Blocks.IRON_CHAIN);
		}
		chestAtWall("armory", -1, 0, 1);
	}
}
