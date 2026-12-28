package seraphicrelics;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.equipment.ArmorType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import seraphicrelics.citadel.Citadel;
import seraphicrelics.sky.Sky;

public class SeraphicRelics implements ModInitializer {
	public static final String MOD_ID = "seraphic_relics";
	/** The id of the mod before 2.0.0; worlds from that time still have it in their saved data. */
	private static final String OLD_MOD_ID = "lifestealer";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<Item> LIFESTEALER_KEY = ResourceKey.create(Registries.ITEM, id("lifestealer"));

	// Netherite sword stats with +1 attack damage (9 instead of 8), -2.4 speed, fire resistant.
	public static final UniqueItem LIFESTEALER = Registry.register(BuiltInRegistries.ITEM, LIFESTEALER_KEY,
			new LifestealerItem(new Item.Properties()
					.setId(LIFESTEALER_KEY)
					.sword(ToolMaterial.NETHERITE, 4.0F, -2.4F)
					.fireResistant()
					.rarity(Rarity.EPIC)));

	public static final ResourceKey<Item> GOLDEN_REAPER_KEY = ResourceKey.create(Registries.ITEM, id("golden_reaper"));

	// Exactly the netherite sword stats: 8 attack damage, -2.4 speed, fire resistant.
	public static final UniqueItem GOLDEN_REAPER = Registry.register(BuiltInRegistries.ITEM, GOLDEN_REAPER_KEY,
			new GoldenReaperItem(new Item.Properties()
					.setId(GOLDEN_REAPER_KEY)
					.sword(ToolMaterial.NETHERITE, 3.0F, -2.4F)
					.fireResistant()
					.rarity(Rarity.EPIC)));

	public static final ResourceKey<Item> WITHER_BLADE_KEY = ResourceKey.create(Registries.ITEM, id("wither_blade"));

	// Netherite sword stats with +1 attack damage (9 instead of 8), -2.4 speed, fire resistant.
	public static final Item WITHER_BLADE = Registry.register(BuiltInRegistries.ITEM, WITHER_BLADE_KEY,
			new WitherBladeItem(new Item.Properties()
					.setId(WITHER_BLADE_KEY)
					.sword(ToolMaterial.NETHERITE, 4.0F, -2.4F)
					.fireResistant()
					.rarity(Rarity.RARE)));

	public static final ResourceKey<Item> SUN_STAFF_KEY = ResourceKey.create(Registries.ITEM, id("sun_staff"));

	public static final UniqueItem SUN_STAFF = Registry.register(BuiltInRegistries.ITEM, SUN_STAFF_KEY,
			new SunStaffItem(staffProperties(SUN_STAFF_KEY)));

	public static final ResourceKey<Item> WARDEN_STAFF_KEY = ResourceKey.create(Registries.ITEM, id("warden_staff"));

	public static final UniqueItem WARDEN_STAFF = Registry.register(BuiltInRegistries.ITEM, WARDEN_STAFF_KEY,
			new WardenStaffItem(staffProperties(WARDEN_STAFF_KEY)));

	// Every piece is one point better than netherite and has its own power, see SeraphArmorItem.
	public static final UniqueItem SERAPH_HELMET = seraphArmor("seraph_helmet", ArmorType.HELMET);
	public static final UniqueItem SERAPH_CHESTPLATE = seraphArmor("seraph_chestplate", ArmorType.CHESTPLATE);
	public static final UniqueItem SERAPH_LEGGINGS = seraphArmor("seraph_leggings", ArmorType.LEGGINGS);
	public static final UniqueItem SERAPH_BOOTS = seraphArmor("seraph_boots", ArmorType.BOOTS);

	public static final ResourceKey<EntityType<?>> SUN_BEAM_KEY = ResourceKey.create(Registries.ENTITY_TYPE, id("sun_beam"));

	public static final EntityType<SunBeam> SUN_BEAM = Registry.register(BuiltInRegistries.ENTITY_TYPE, SUN_BEAM_KEY,
			EntityType.Builder.<SunBeam>of(SunBeam::new, MobCategory.MISC)
					.noLootTable()
					.noSave()
					.noSummon()
					.fireImmune()
					.sized(0, 0)
					.clientTrackingRange(16)
					.updateInterval(Integer.MAX_VALUE)
					.build(SUN_BEAM_KEY));

	public static final RecipeSerializer<UniqueRecipe> UNIQUE_SHAPED = Registry.register(
			BuiltInRegistries.RECIPE_SERIALIZER, id("unique_shaped"), new UniqueRecipe.Serializer());

	@Override
	public void onInitialize() {
		keepOldIds(BuiltInRegistries.ITEM);
		HeartManager.init();
		HeadDrops.init();
		GoldenReaperItem.init();
		SunStaffItem.init();
		WardenStaffItem.init();
		SeraphArmorItem.init();
		Citadel.init();
		Sky.init();
		keepOldIds(BuiltInRegistries.DATA_COMPONENT_TYPE);
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
				.register(entries -> entries.addAfter(Items.NETHERITE_SWORD, LIFESTEALER, GOLDEN_REAPER, WITHER_BLADE, SUN_STAFF, WARDEN_STAFF));
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
				.register(entries -> entries.addAfter(Items.NETHERITE_BOOTS, SERAPH_HELMET, SERAPH_CHESTPLATE, SERAPH_LEGGINGS, SERAPH_BOOTS));
		LOGGER.info("Seraphic Relics loaded");
	}

	/** Weapons for their powers, not for melee: 6 attack damage, -2.8 speed, fire resistant, never break. */
	private static Item.Properties staffProperties(ResourceKey<Item> key) {
		return new Item.Properties()
				.setId(key)
				.stacksTo(1)
				.attributes(ItemAttributeModifiers.builder()
						.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 5, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
						.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.8, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
						.build())
				.fireResistant()
				.rarity(Rarity.EPIC);
	}

	private static UniqueItem seraphArmor(String name, ArmorType type) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new SeraphArmorItem(name, new Item.Properties()
				.setId(key)
				.humanoidArmor(SeraphArmorItem.MATERIAL, type)
				.fireResistant()
				.rarity(Rarity.EPIC)));
	}

	/** Lets items and item data saved under the old mod id load as the renamed ones. */
	private static void keepOldIds(Registry<?> registry) {
		for (Identifier id : List.copyOf(registry.keySet())) {
			if (id.getNamespace().equals(MOD_ID)) {
				registry.addAlias(savedId(id.getPath()), id);
			}
		}
	}

	/** For data that is saved with players and has no aliases: it keeps the old mod id, or stolen hearts would be lost. */
	static Identifier savedId(String path) {
		return Identifier.fromNamespaceAndPath(OLD_MOD_ID, path);
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
