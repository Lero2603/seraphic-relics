package seraphicrelics.sky;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import seraphicrelics.structure.BuiltPiece;

/**
 * The small islands around a big one: what the side rooms are in the citadel. All of them are open to every side,
 * most have a copper roof on four posts. Which pavilion is where is random.
 */
final class SkyPavilions {
	/** The middle of a small island and the direction away from the big one. */
	record Place(int x, int y, int z, Direction out) { }

	private enum Kind { CAMP, STORE, ARMORY, LIBRARY, LAB, SHRINE, VAULT }

	/** Four for every island. */
	private static final Kind[][] KINDS = {
			{Kind.CAMP, Kind.STORE, Kind.ARMORY, Kind.VAULT},
			{Kind.SHRINE, Kind.LAB, Kind.CAMP, Kind.VAULT},
			{Kind.ARMORY, Kind.STORE, Kind.LIBRARY, Kind.VAULT},
			{Kind.LIBRARY, Kind.LIBRARY, Kind.LAB, Kind.VAULT},
			{Kind.SHRINE, Kind.ARMORY, Kind.VAULT, Kind.VAULT},
	};

	private final SkyPiece piece;
	private final BuiltPiece.Brush b;
	private final SkyTheme theme;
	private final int number;

	// The pavilion that is being furnished: u runs to the right, v away from the big island, both from -4 to 4.
	private Place place = new Place(0, 0, 0, Direction.NORTH);

	SkyPavilions(SkyPiece piece, BuiltPiece.Brush b, SkyTheme theme, int number) {
		this.piece = piece;
		this.b = b;
		this.theme = theme;
		this.number = number;
	}

	void build(List<Place> places) {
		List<Kind> kinds = new ArrayList<>(List.of(KINDS[number - 1]));
		Util.shuffle(kinds, b.random);
		for (Place next : places) {
			place = next;
			pavilion(kinds.removeLast());
		}
	}

	// ---- Helpers ----

	private int x(int u, int v) {
		return place.x + SkyPiece.x(place.out, v, u);
	}

	private int z(int u, int v) {
		return place.z + SkyPiece.z(place.out, v, u);
	}

	private void set(int u, int h, int v, BlockState state) {
		b.set(x(u, v), place.y + h, z(u, v), state);
	}

	private void set(int u, int h, int v, Block block) {
		set(u, h, v, block.defaultBlockState());
	}

	private void column(int u, int v, int from, int to, Block block) {
		for (int h = from; h <= to; h++) {
			set(u, h, v, block);
		}
	}

	private BlockState facing(Block block, Direction direction) {
		return block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, direction);
	}

	/** The direction from the middle line to the side of {@code u}. */
	private Direction side(int u) {
		return u > 0 ? place.out.getClockWise() : place.out.getCounterClockWise();
	}

	private void chest(int u, String kind) {
		container(u, Blocks.CHEST, kind);
	}

	private void container(int u, Block block, String kind) {
		piece.container(b, x(u, 4), place.y + 1, z(u, 4), place.out.getOpposite(), block, Sky.chestLoot(number, kind));
	}

	private void spawner() {
		piece.spawner(b, place.x, place.y, place.z, "sky/floor_" + number + "_guard", SkyPiece.GUARD_RANGE);
	}

	// ---- The pavilions. The way in is at the side of -v. ----

	private void pavilion(Kind kind) {
		posts(kind == Kind.CAMP);
		switch (kind) {
			case CAMP -> camp();
			case STORE -> store();
			case ARMORY -> armory();
			case LIBRARY -> library();
			case LAB -> lab();
			case SHRINE -> shrine();
			case VAULT -> vault();
		}
	}

	/** Four posts and a roof with an opening in the middle; in the open ones the roof has fallen down. */
	private void posts(boolean open) {
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -1; end <= 1; end += 2) {
				int height = open ? 2 + b.random.nextInt(3) : 4;
				column(side * 4, end * 3, 1, height, theme.pillar());
				set(side * 4, 1, end * 3, theme.solid());
				set(side * 4, height + 1, end * 3, open ? theme.wall() : theme.capital());
			}
		}
		if (open) {
			return;
		}
		Direction out = place.out;
		for (int u = -5; u <= 5; u++) {
			for (int v = -4; v <= 4; v++) {
				boolean edgeU = Math.abs(u) == 5;
				boolean edgeV = Math.abs(v) == 4;
				if (edgeU && edgeV) {
					continue;
				}
				if (edgeU) {
					set(u, 5, v, BuiltPiece.stairs(theme.roofStairs(), side(-u), false));
				} else if (edgeV) {
					set(u, 5, v, BuiltPiece.stairs(theme.roofStairs(), v > 0 ? out.getOpposite() : out, false));
				} else {
					int inside = Math.min(4 - Math.abs(u), 3 - Math.abs(v));
					if (inside == 0 && (Math.abs(u) != 4 || Math.abs(v) != 3)) {
						set(u, 5, v, theme.roof());
					}
					if (inside == 0) {
						set(u, 6, v, theme.roofSlab());
					} else if (inside == 1) {
						set(u, 6, v, theme.roof());
					} else if (inside == 2 && Math.abs(u) <= 2) {
						set(u, 7, v, theme.roofSlab());
					}
					// The middle stays open to the sky.
					if (Math.abs(u) <= 1 && v == 0) {
						set(u, 7, v, Blocks.AIR);
					}
				}
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -2; end <= 2; end += 4) {
				set(side * 3, 5, end, theme.roof());
				set(side * 3, 4, end, theme.lantern().defaultBlockState().setValue(LanternBlock.HANGING, true));
			}
		}
	}

	private void camp() {
		for (int side = -1; side <= 1; side += 2) {
			// A tent open to the middle.
			for (int v = -1; v <= 1; v++) {
				set(side * 5, 1, v, theme.carpet() == Blocks.CYAN_CARPET ? Blocks.CYAN_WOOL : Blocks.GREEN_WOOL);
				set(side * 4, 2, v, theme.carpet() == Blocks.CYAN_CARPET ? Blocks.CYAN_WOOL : Blocks.GREEN_WOOL);
				set(side * 4, 1, v, theme.carpet());
			}
			set(side * 2, 1, -4, theme.lantern());
			set(side * 3, 1, 3, BuiltPiece.barrel(Direction.UP));
		}
		spawner();
		chest(-2, "");
		chest(2, "");
		container(0, Blocks.BARREL, "supplies");
	}

	private void store() {
		for (int side = -1; side <= 1; side += 2) {
			for (int v = -2; v <= 2; v++) {
				int height = b.random.nextInt(4);
				for (int h = 1; h <= Math.min(height, 3); h++) {
					set(side * 4, h, v, b.random.nextInt(4) == 0 ? Blocks.HAY_BLOCK.defaultBlockState()
							: BuiltPiece.barrel(b.random.nextBoolean() ? Direction.UP : side(-side)));
				}
			}
			container(side * 2, Blocks.BARREL, "supplies");
			container(side, Blocks.BARREL, "supplies");
		}
		set(3, 1, 2, Blocks.CRAFTING_TABLE);
		chest(0, "");
	}

	private void armory() {
		for (int side = -1; side <= 1; side += 2) {
			set(side * 4, 1, 1, theme.solid());
			set(side * 4, 2, 1, Blocks.TARGET);
			set(side * 4, 1, 0, facing(b.pick(Blocks.ANVIL, Blocks.CHIPPED_ANVIL), place.out));
			set(side * 4, 1, -1, b.pick(Blocks.SMITHING_TABLE, Blocks.FLETCHING_TABLE, Blocks.GRINDSTONE));
			column(side * 4, 2, 1, 3, theme.bars());
		}
		spawner();
		chest(-2, "armory");
		chest(2, "armory");
		chest(0, "");
	}

	private void library() {
		for (int side = -1; side <= 1; side += 2) {
			column(side * 4, 2, 1, 3, Blocks.BOOKSHELF);
			column(side * 4, 1, 1, 3, Blocks.BOOKSHELF);
			column(side * 4, -2, 1, 2, Blocks.BOOKSHELF);
			set(side * 4, 3, -2, BuiltPiece.candles(theme.candle(), 3));
			set(side * 3, 1, 3, Blocks.BOOKSHELF);
		}
		set(4, 1, 0, Blocks.CARTOGRAPHY_TABLE);
		set(-4, 1, 0, Blocks.LECTERN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side(1)));
		spawner();
		chest(-2, "library");
		chest(2, "library");
		chest(0, "");
	}

	private void lab() {
		for (int side = -1; side <= 1; side += 2) {
			for (int v = 0; v <= 2; v++) {
				set(side * 4, 1, v, theme.solid());
			}
			set(side * 4, 2, 1, Blocks.BREWING_STAND);
			set(side * 4, 2, 0, BuiltPiece.candles(theme.candle(), 2));
			set(side * 4, 2, 2, b.pick(Blocks.POTTED_AZALEA, Blocks.POTTED_BLUE_ORCHID, Blocks.POTTED_ALLIUM));
			container(side * 2, Blocks.BARREL, "supplies");
			container(side, Blocks.BARREL, "supplies");
		}
		set(4, 1, -2, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
		for (int u = -1; u <= 1; u++) {
			for (int v = -1; v <= 1; v++) {
				set(u, 1, v, theme.carpet());
			}
		}
		chest(0, "");
	}

	/** The storm is worshipped here. */
	private void shrine() {
		set(0, 1, 3, theme.solid());
		set(0, 2, 3, Blocks.WAXED_CHISELED_COPPER);
		set(0, 3, 3, Blocks.WAXED_LIGHTNING_ROD);
		for (int side = -1; side <= 1; side += 2) {
			set(side, 1, 3, theme.solid());
			set(side, 2, 3, BuiltPiece.candles(theme.candle(), 2 + b.random.nextInt(3)));
			set(side * 4, 1, 0, theme.solid());
			set(side * 4, 2, 0, SkyPiece.bulb(Blocks.WAXED_COPPER_BULB));
			for (int v = -4; v <= 2; v++) {
				set(side * 2, 1, v, theme.carpet());
			}
		}
		spawner();
		chest(-3, "");
		chest(3, "");
		chest(2, "library");
	}

	private void vault() {
		for (int side = -1; side <= 1; side += 2) {
			for (int v = 0; v <= 2; v++) {
				column(side * 4, v, 1, 3, theme.bars());
			}
			set(side * 3, 1, 3, b.pick(Blocks.RAW_COPPER_BLOCK, Blocks.RAW_GOLD_BLOCK));
			set(side * 4, 1, -2, theme.solid());
			set(side * 4, 2, -2, BuiltPiece.candles(theme.candle(), 4));
		}
		set(0, 1, 4, Blocks.WAXED_CHISELED_COPPER);
		set(0, 2, 4, SkyPiece.bulb(Blocks.WAXED_COPPER_BULB));
		spawner();
		chest(-2, "vault");
		chest(2, "vault");
	}
}
