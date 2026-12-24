package lifestealergg;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Lifestealer implements ModInitializer {
	public static final String MOD_ID = "lifestealer";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static final ResourceKey<Item> LIFESTEALER_KEY = ResourceKey.create(Registries.ITEM, id("lifestealer"));

	// Netherite sword stats with +1 attack damage (9 instead of 8), -2.4 speed, fire resistant.
	public static final UniqueSwordItem LIFESTEALER = Registry.register(BuiltInRegistries.ITEM, LIFESTEALER_KEY,
			new LifestealerItem(new Item.Properties()
					.setId(LIFESTEALER_KEY)
					.sword(ToolMaterial.NETHERITE, 4.0F, -2.4F)
					.fireResistant()
					.rarity(Rarity.EPIC)));

	public static final ResourceKey<Item> GOLDEN_REAPER_KEY = ResourceKey.create(Registries.ITEM, id("golden_reaper"));

	// Exactly the netherite sword stats: 8 attack damage, -2.4 speed, fire resistant.
	public static final UniqueSwordItem GOLDEN_REAPER = Registry.register(BuiltInRegistries.ITEM, GOLDEN_REAPER_KEY,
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

	// A weapon for its sunbeam, not for melee: 6 attack damage, -2.8 speed, fire resistant, never breaks.
	public static final UniqueSwordItem SUN_STAFF = Registry.register(BuiltInRegistries.ITEM, SUN_STAFF_KEY,
			new SunStaffItem(new Item.Properties()
					.setId(SUN_STAFF_KEY)
					.stacksTo(1)
					.attributes(ItemAttributeModifiers.builder()
							.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 5, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
							.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.8, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
							.build())
					.fireResistant()
					.rarity(Rarity.EPIC)));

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

	public static final RecipeSerializer<LifestealerRecipe> UNIQUE_SHAPED = Registry.register(
			BuiltInRegistries.RECIPE_SERIALIZER, id("unique_shaped"), new LifestealerRecipe.Serializer());

	@Override
	public void onInitialize() {
		HeartManager.init();
		HeadDrops.init();
		GoldenReaperItem.init();
		SunStaffItem.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
				.register(entries -> entries.addAfter(Items.NETHERITE_SWORD, LIFESTEALER, GOLDEN_REAPER, WITHER_BLADE, SUN_STAFF));
		LOGGER.info("Lifestealer loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
