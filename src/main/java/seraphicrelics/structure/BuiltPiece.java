package seraphicrelics.structure;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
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
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerConfig;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.Nullable;
import seraphicrelics.SeraphicRelics;

/**
 * A building made by code and not from a template. It is built anew for every chunk it touches, always with the same random
 * numbers, and only the blocks inside the chunk are placed. Coordinates are counted from the middle of the piece and turned with it.
 */
public abstract class BuiltPiece extends StructurePiece {
	/** How near a player has to come to wake a trial spawner, unless it is told otherwise. */
	protected static final int DEFAULT_SPAWNER_RANGE = 14;

	protected final Rotation rotation;
	protected final long seed;

	// Only used while the piece is being placed.
	public final class Brush {
		public final WorldGenLevel level;
		public final BoundingBox chunk;
		public final RandomSource random = RandomSource.create(seed);
		private final List<BlockPos> connected = new ArrayList<>();
		/** What stands right on the floors, also outside the chunk, where the world must not be read. */
		private final Set<Long> taken = new HashSet<>();
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		public Brush(WorldGenLevel level, BoundingBox chunk) {
			this.level = level;
			this.chunk = chunk;
		}

		public void set(int x, int y, int z, BlockState state) {
			if (isOnFloor(y)) {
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

		public void set(int x, int y, int z, Block block) {
			set(x, y, z, block.defaultBlockState());
		}

		public void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
			fill(x1, y1, z1, x2, y2, z2, block.defaultBlockState());
		}

		public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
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

		public boolean isFree(int x, int y, int z) {
			return !taken.contains(column(x, y, z));
		}

		public Block pick(Block... blocks) {
			return blocks[random.nextInt(blocks.length)];
		}

		/** Empties a part of the world before anything is built there. */
		public void clear(int radius, int y1, int y2) {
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
			wiltLeaves(center, radius + 1, y1, y2 + 1);
		}

		/** Leaves around a cleared place notice that their tree is gone, and decay instead of floating there forever. */
		private void wiltLeaves(BlockPos center, int radius, int y1, int y2) {
			for (int x = Math.max(chunk.minX(), center.getX() - radius); x <= Math.min(chunk.maxX(), center.getX() + radius); x++) {
				for (int z = Math.max(chunk.minZ(), center.getZ() - radius); z <= Math.min(chunk.maxZ(), center.getZ() + radius); z++) {
					for (int y = y1; y <= y2; y++) {
						if (chunk.isInside(pos.set(x, center.getY() + y, z)) && level.getBlockState(pos).getBlock() instanceof LeavesBlock
								&& level.getChunk(pos) instanceof ProtoChunk access) {
							access.markPosForPostprocessing(pos.immutable());
						}
					}
				}
			}
		}

		/** Lets fences, bars, walls and stairs join their neighbours. */
		public void connect() {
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

	/** The box reaches {@code radius} blocks from the center to every side, and from {@code bottom} to {@code top} counted from its height. */
	protected BuiltPiece(StructurePieceType type, BlockPos center, int radius, int bottom, int top, Rotation rotation, long seed) {
		super(type, 0, new BoundingBox(center.getX() - radius, center.getY() + bottom, center.getZ() - radius,
				center.getX() + radius, center.getY() + top, center.getZ() + radius));
		this.rotation = rotation;
		this.seed = seed;
	}

	protected BuiltPiece(StructurePieceType type, CompoundTag tag) {
		super(type, tag);
		this.rotation = tag.read("rotation", Rotation.CODEC).orElse(Rotation.NONE);
		this.seed = tag.getLongOr("seed", 0);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.store("rotation", Rotation.CODEC, rotation);
		tag.putLong("seed", seed);
	}

	/** Whether things at this height stand right on a floor; {@link Brush#isFree} knows only about them. */
	protected abstract boolean isOnFloor(int y);

	/** The height 0 of the plan above the bottom of the box. */
	protected int depth() {
		return 0;
	}

	private void move(BlockPos.MutableBlockPos pos, int x, int y, int z) {
		int centerX = (boundingBox.minX() + boundingBox.maxX()) / 2;
		int centerZ = (boundingBox.minZ() + boundingBox.maxZ()) / 2;
		int worldY = boundingBox.minY() + depth() + y;
		switch (rotation) {
			case NONE -> pos.set(centerX + x, worldY, centerZ + z);
			case CLOCKWISE_90 -> pos.set(centerX - z, worldY, centerZ + x);
			case CLOCKWISE_180 -> pos.set(centerX - x, worldY, centerZ - z);
			case COUNTERCLOCKWISE_90 -> pos.set(centerX + z, worldY, centerZ - x);
		}
	}

	protected BlockPos world(int x, int y, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		move(pos, x, y, z);
		return pos.immutable();
	}

	// ---- Blocks ----

	public static BlockState stairs(Block block, Direction facing, boolean upsideDown) {
		return block.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
	}

	public static BlockState slabBlock(Block block, boolean top) {
		return block.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
	}

	public static BlockState log(Block block, Direction.Axis axis) {
		return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
	}

	public static BlockState candles(Block block, int count) {
		return block.defaultBlockState().setValue(CandleBlock.CANDLES, count).setValue(CandleBlock.LIT, true);
	}

	public static void hangingLantern(Brush b, int x, int z, int ceiling, int chain, Block lantern) {
		for (int i = 1; i <= chain; i++) {
			b.set(x, ceiling - i, z, Blocks.IRON_CHAIN);
		}
		b.set(x, ceiling - chain - 1, z, lantern.defaultBlockState().setValue(LanternBlock.HANGING, true));
	}

	public static BlockState banner(Block block, Direction facing) {
		return block.defaultBlockState().setValue(WallBannerBlock.FACING, facing);
	}

	public static BlockState barrel(Direction facing) {
		return Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing);
	}

	// ---- Chests and spawners ----

	/** A double chest that takes the given block and the one clockwise from where it faces. */
	protected static void placeTreasureChest(ServerLevelAccessor level, @Nullable BoundingBox chunk, BlockPos first,
			Direction facing, String name, ResourceKey<LootTable> firstLoot, ResourceKey<LootTable> secondLoot, RandomSource random) {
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
						.set(DataComponents.CUSTOM_NAME, Component.translatable(name)).build(),
						DataComponentPatch.EMPTY);
				chest.setLootTable(i == 0 ? firstLoot : secondLoot, lootSeed);
			}
		}
	}

	/** The treasure of a boss appears where it has been guarded. */
	protected static void placeBossTreasure(ServerLevel level, BlockPos first, Direction facing, String name,
			ResourceKey<LootTable> firstLoot, ResourceKey<LootTable> secondLoot, RandomSource random) {
		for (BlockPos pos : List.of(first, first.relative(facing.getClockWise()))) {
			level.destroyBlock(pos, true);
			level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 60, 0.4, 0.6, 0.4, 0.4);
		}
		placeTreasureChest(level, null, first, facing, name, firstLoot, secondLoot, random);
		level.playSound(null, first, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 2, 1);
	}

	public void spawner(Brush b, int x, int y, int z, String config, int range) {
		b.fill(x - 1, y + 1, z - 1, x + 1, y + 2, z + 1, Blocks.AIR);
		b.set(x, y + 1, z, Blocks.TRIAL_SPAWNER);
		BlockPos pos = world(x, y + 1, z);
		if (!b.chunk.isInside(pos)) {
			return;
		}
		BlockEntity spawner = b.level.getBlockEntity(pos);
		if (spawner != null) {
			CompoundTag tag = new CompoundTag();
			tag.putString("normal_config", SeraphicRelics.id(config).toString());
			tag.putString("ominous_config", SeraphicRelics.id(config + "_ominous").toString());
			if (range != DEFAULT_SPAWNER_RANGE) {
				tag.putInt("required_player_range", range);
			}
			spawner.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, b.level.registryAccess(), tag));
			spawner.setChanged();
		}
	}

	/** Whether a trial spawner with this config belongs to a building of the mod, and so never starts again once it is defeated. */
	public static boolean staysDefeated(Holder<TrialSpawnerConfig> config) {
		return config.unwrapKey().map(ResourceKey::identifier).filter(id -> id.getNamespace().equals(SeraphicRelics.MOD_ID)).isPresent();
	}

	/** A chest or a barrel with random loot, and free space to open it. */
	public void container(Brush b, int x, int y, int z, Direction facing, Block block, ResourceKey<LootTable> loot) {
		b.set(x, y + 1, z, Blocks.AIR);
		b.fill(x + facing.getStepX(), y, z + facing.getStepZ(), x + facing.getStepX(), y + 1, z + facing.getStepZ(), Blocks.AIR);
		b.set(x, y, z, block == Blocks.BARREL ? barrel(facing) : block.defaultBlockState().setValue(ChestBlock.FACING, facing));
		long lootSeed = b.random.nextLong();
		BlockPos pos = world(x, y, z);
		if (b.chunk.isInside(pos) && b.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity container) {
			container.setLootTable(loot, lootSeed);
		}
	}
}
