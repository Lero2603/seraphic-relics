package lifestealergg;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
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

	public static final RecipeSerializer<LifestealerRecipe> UNIQUE_SHAPED = Registry.register(
			BuiltInRegistries.RECIPE_SERIALIZER, id("unique_shaped"), new LifestealerRecipe.Serializer());

	@Override
	public void onInitialize() {
		HeartManager.init();
		HeadDrops.init();
		GoldenReaperItem.init();
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
				.register(entries -> entries.addAfter(Items.NETHERITE_SWORD, LIFESTEALER, GOLDEN_REAPER, WITHER_BLADE));
		LOGGER.info("Lifestealer loaded");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
