package seraphicrelics.client;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

/** Lets item definitions pick a model by Sharpness level; the Golden Reaper grows longer with it. */
public record SharpnessProperty() implements RangeSelectItemModelProperty {
	public static final MapCodec<SharpnessProperty> MAP_CODEC = MapCodec.unit(new SharpnessProperty());

	@Override
	public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
		ItemEnchantments enchantments = stack.getEnchantments();
		for (Holder<Enchantment> enchantment : enchantments.keySet()) {
			if (enchantment.is(Enchantments.SHARPNESS)) {
				return enchantments.getLevel(enchantment);
			}
		}
		return 0;
	}

	@Override
	public MapCodec<SharpnessProperty> type() {
		return MAP_CODEC;
	}
}
