package seraphicrelics.sky;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;
import seraphicrelics.SeraphicRelics;

/**
 * The Sky Sanctuary: a spiral of open floating islands. It plays like the citadel, with five steps that are each harder and richer
 * than the one before, a guarded gate and a boss. One winding staircase leads up from the ground.
 * Mobs, equipment and loot are data, written by tools/sky_data.py; the islands are {@link SkyPiece} with {@link SkyPavilions}.
 */
public final class Sky {
	/** Islands with ordinary mobs; the gate and the arena of the boss come after them. */
	public static final int ISLANDS = 5;
	/** Who falls deeper than this is caught by the wind, if there is no ground close below. */
	private static final double CATCH_FALL = 12;
	private static final int CATCH_GROUND = 24;
	private static final int CATCH_TICKS = 240;

	public static final StructureType<SkyStructure> STRUCTURE = Registry.register(
			BuiltInRegistries.STRUCTURE_TYPE, SeraphicRelics.id("sky_sanctuary"), () -> SkyStructure.CODEC);

	public static final StructurePieceType PIECE = Registry.register(
			BuiltInRegistries.STRUCTURE_PIECE, SeraphicRelics.id("sky_sanctuary"), (StructurePieceType.ContextlessType) SkyPiece::new);

	/** The structure itself, as the data of the mod defines it. */
	public static final ResourceKey<Structure> SANCTUARY = ResourceKey.create(Registries.STRUCTURE, SeraphicRelics.id("sky_sanctuary"));

	public static final ResourceKey<EntityType<?>> BOSS_KEY = ResourceKey.create(Registries.ENTITY_TYPE, SeraphicRelics.id("storm_lord"));

	// The size of a usual breeze: the scale attribute makes the boss bigger.
	// Stays in Peaceful, or its treasure would be lost for good together with it.
	public static final EntityType<StormLord> BOSS = Registry.register(BuiltInRegistries.ENTITY_TYPE, BOSS_KEY,
			EntityType.Builder.of(StormLord::new, MobCategory.MONSTER)
					.sized(0.6F, 1.77F)
					.eyeHeight(1.3452F)
					.fireImmune()
					.clientTrackingRange(10)
					.build(BOSS_KEY));

	private Sky() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(BOSS, StormLord.createAttributes());
		ServerTickEvents.END_WORLD_TICK.register(Sky::catchFalling);
	}

	/** Nobody dies because of one wrong step: the wind of the sanctuary carries those down who fall off it. */
	private static void catchFalling(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (player.fallDistance > CATCH_FALL && !player.isFallFlying() && !player.isSpectator()
					&& !player.hasEffect(MobEffects.SLOW_FALLING) && !groundBelow(level, player.blockPosition()) && inSanctuary(level, player.blockPosition())) {
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, CATCH_TICKS, 0, false, false, true));
				level.playSound(null, player.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.AMBIENT, 1, 0.8F);
			}
		}
	}

	/** A jump with a mace has the ground close below it and must stay as fast as it is. */
	private static boolean groundBelow(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos below = pos.mutable();
		for (int i = 0; i < CATCH_GROUND; i++) {
			if (!level.getBlockState(below.move(0, -1, 0)).getCollisionShape(level, below).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private static boolean inSanctuary(ServerLevel level, BlockPos pos) {
		return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(SANCTUARY)
				.map(structure -> level.structureManager().getStructureAt(pos, structure.value()).isValid()).orElse(false);
	}

	/** Asked while a chunk is generated: whether the place is on one of the islands and not on the ground below them. */
	public static boolean isOnIsland(LevelReader level, BlockPos pos) {
		if (!(level instanceof WorldGenRegion region)) {
			return false;
		}
		return region.getLevel().structureManager().forWorldGenRegion(region)
				.startsForStructure(new ChunkPos(pos), structure -> structure instanceof SkyStructure).stream()
				.flatMap(start -> start.getPieces().stream())
				.anyMatch(piece -> piece instanceof SkyPiece part && part.isOnTop(pos));
	}

	/** The loot of a chest on the given island, counted from 1; the kind is empty for an ordinary one. */
	static ResourceKey<LootTable> chestLoot(int island, String kind) {
		return loot("chests/sky/floor_" + island + (kind.isEmpty() ? "" : "_" + kind));
	}

	static ResourceKey<LootTable> loot(String path) {
		return ResourceKey.create(Registries.LOOT_TABLE, SeraphicRelics.id(path));
	}
}
