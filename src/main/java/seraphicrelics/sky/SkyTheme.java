package seraphicrelics.sky;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * What an island is made of. {@code rock} lies in layers from top to bottom, {@code soil} covers the island around the paving.
 * All copper is waxed: neither time nor lightning changes its color.
 */
record SkyTheme(Block[] rock, Block soil, Block[] paving, Block accent, Block pillar, Block capital, Block solid, Block stairs, Block slab,
		Block wall, Block lantern, Block roof, Block roofStairs, Block roofSlab, Block bars, Block chain, Block carpet, Block candle) {

	private static final Block[] STONE = {Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE, Blocks.TUFF, Blocks.TUFF, Blocks.DEEPSLATE};
	private static final Block[] TUFF = {Blocks.TUFF, Blocks.STONE, Blocks.TUFF, Blocks.ANDESITE, Blocks.TUFF, Blocks.DEEPSLATE, Blocks.DEEPSLATE};
	private static final Block[] CALCITE = {Blocks.CALCITE, Blocks.CALCITE, Blocks.DIORITE, Blocks.STONE, Blocks.TUFF, Blocks.SMOOTH_BASALT, Blocks.SMOOTH_BASALT};

	static final SkyTheme GARDEN = new SkyTheme(STONE, Blocks.GRASS_BLOCK,
			new Block[]{Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.MOSS_BLOCK},
			Blocks.CHISELED_STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICK_STAIRS,
			Blocks.STONE_BRICK_SLAB, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.COPPER_LANTERN.waxedWeathered(), Blocks.WAXED_WEATHERED_CUT_COPPER,
			Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS, Blocks.WAXED_WEATHERED_CUT_COPPER_SLAB, Blocks.COPPER_BARS.waxedWeathered(),
			Blocks.COPPER_CHAIN.waxedWeathered(), Blocks.GREEN_CARPET, Blocks.GREEN_CANDLE);

	static final SkyTheme BATHS = new SkyTheme(STONE, Blocks.PRISMARINE,
			new Block[]{Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE},
			Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.SEA_LANTERN, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICK_STAIRS,
			Blocks.PRISMARINE_BRICK_SLAB, Blocks.PRISMARINE_WALL, Blocks.COPPER_LANTERN.waxedOxidized(), Blocks.DARK_PRISMARINE,
			Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE_SLAB, Blocks.COPPER_BARS.waxedOxidized(),
			Blocks.COPPER_CHAIN.waxedOxidized(), Blocks.CYAN_CARPET, Blocks.CYAN_CANDLE);

	static final SkyTheme FOUNDRY = new SkyTheme(TUFF, Blocks.TUFF,
			new Block[]{Blocks.TUFF_BRICKS, Blocks.TUFF_BRICKS, Blocks.TUFF_BRICKS, Blocks.POLISHED_TUFF},
			Blocks.WAXED_CUT_COPPER, Blocks.TUFF_BRICKS, Blocks.WAXED_CHISELED_COPPER, Blocks.CHISELED_TUFF_BRICKS, Blocks.TUFF_BRICK_STAIRS,
			Blocks.TUFF_BRICK_SLAB, Blocks.TUFF_BRICK_WALL, Blocks.COPPER_LANTERN.waxed(), Blocks.WAXED_CUT_COPPER,
			Blocks.WAXED_CUT_COPPER_STAIRS, Blocks.WAXED_CUT_COPPER_SLAB, Blocks.COPPER_BARS.waxed(),
			Blocks.COPPER_CHAIN.waxed(), Blocks.ORANGE_CARPET, Blocks.ORANGE_CANDLE);

	static final SkyTheme OBSERVATORY = new SkyTheme(CALCITE, Blocks.CALCITE,
			new Block[]{Blocks.POLISHED_DIORITE, Blocks.POLISHED_DIORITE, Blocks.POLISHED_DIORITE, Blocks.CALCITE, Blocks.DIORITE},
			Blocks.AMETHYST_BLOCK, Blocks.POLISHED_DIORITE, Blocks.AMETHYST_BLOCK, Blocks.POLISHED_BASALT, Blocks.POLISHED_DIORITE_STAIRS,
			Blocks.POLISHED_DIORITE_SLAB, Blocks.DIORITE_WALL, Blocks.COPPER_LANTERN.waxedExposed(), Blocks.WAXED_EXPOSED_CUT_COPPER,
			Blocks.WAXED_EXPOSED_CUT_COPPER_STAIRS, Blocks.WAXED_EXPOSED_CUT_COPPER_SLAB, Blocks.COPPER_BARS.waxedExposed(),
			Blocks.COPPER_CHAIN.waxedExposed(), Blocks.BLUE_CARPET, Blocks.BLUE_CANDLE);

	static final SkyTheme STORM = new SkyTheme(TUFF, Blocks.TUFF,
			new Block[]{Blocks.POLISHED_TUFF, Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS, Blocks.CHISELED_TUFF_BRICKS},
			Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.POLISHED_TUFF, Blocks.WAXED_OXIDIZED_CHISELED_COPPER, Blocks.CHISELED_TUFF, Blocks.POLISHED_TUFF_STAIRS,
			Blocks.POLISHED_TUFF_SLAB, Blocks.POLISHED_TUFF_WALL, Blocks.COPPER_LANTERN.waxedOxidized(), Blocks.WAXED_OXIDIZED_CUT_COPPER,
			Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB, Blocks.COPPER_BARS.waxedOxidized(),
			Blocks.COPPER_CHAIN.waxedOxidized(), Blocks.LIGHT_BLUE_CARPET, Blocks.LIGHT_BLUE_CANDLE);
}
