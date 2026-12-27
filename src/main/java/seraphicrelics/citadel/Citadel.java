package seraphicrelics.citadel;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerConfig;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;
import seraphicrelics.SeraphicRelics;

/**
 * The Evoker Citadel: a keep with five floors full of rooms, each harder and richer than the one below, and a boss hall on top.
 * Mobs, equipment and loot are data, written by tools/citadel_data.py; the building itself is {@link CitadelPiece} with {@link CitadelRooms}.
 */
public final class Citadel {
	/** Floors with ordinary mobs; the boss hall comes on top of them. */
	public static final int FLOORS = 5;

	public static final StructureType<CitadelStructure> STRUCTURE = Registry.register(
			BuiltInRegistries.STRUCTURE_TYPE, SeraphicRelics.id("citadel"), () -> CitadelStructure.CODEC);

	public static final StructurePieceType PIECE = Registry.register(
			BuiltInRegistries.STRUCTURE_PIECE, SeraphicRelics.id("citadel"), (StructurePieceType.ContextlessType) CitadelPiece::new);

	public static final ResourceKey<EntityType<?>> BOSS_KEY = ResourceKey.create(Registries.ENTITY_TYPE, SeraphicRelics.id("high_evoker"));

	// The size of a usual evoker: the scale attribute makes the boss bigger.
	// Stays in Peaceful, or its treasure would be lost for good together with it.
	public static final EntityType<HighEvoker> BOSS = Registry.register(BuiltInRegistries.ENTITY_TYPE, BOSS_KEY,
			EntityType.Builder.of(HighEvoker::new, MobCategory.MONSTER)
					.sized(0.6F, 1.95F)
					.passengerAttachments(2.0F)
					.ridingOffset(-0.6F)
					.fireImmune()
					.clientTrackingRange(10)
					.build(BOSS_KEY));

	private Citadel() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(BOSS, HighEvoker.createAttributes());
	}

	/** The loot of a chest on the given floor, counted from 1; the kind is empty for an ordinary one. */
	static ResourceKey<LootTable> chestLoot(int floor, String kind) {
		return loot("chests/citadel/floor_" + floor + (kind.isEmpty() ? "" : "_" + kind));
	}

	/** The first half of the main chest of the floor. */
	static ResourceKey<LootTable> treasureLoot(int floor) {
		return loot("chests/citadel/floor_" + floor + "_treasure");
	}

	/** The second half of the main chest: it always holds something that relics are made of. */
	static ResourceKey<LootTable> relicLoot(int floor) {
		return loot("chests/citadel/floor_" + floor + "_relics");
	}

	/** Whether a trial spawner with this config belongs to a citadel. */
	public static boolean isCitadelSpawner(Holder<TrialSpawnerConfig> config) {
		return config.unwrapKey().map(ResourceKey::identifier)
				.filter(id -> id.getNamespace().equals(SeraphicRelics.MOD_ID) && id.getPath().startsWith("citadel/")).isPresent();
	}

	static ResourceKey<LootTable> loot(String path) {
		return ResourceKey.create(Registries.LOOT_TABLE, SeraphicRelics.id(path));
	}
}
