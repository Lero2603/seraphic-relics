package lifestealergg;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

/** Shaped recipe that stops matching once its unique sword has been crafted in this world. */
public class LifestealerRecipe extends ShapedRecipe {
	private final ShapedRecipePattern pattern;
	private final ItemStack result;

	public LifestealerRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack result, boolean showNotification) {
		super(group, category, pattern, result, showNotification);
		this.pattern = pattern;
		this.result = result;
	}

	@Override
	public boolean matches(CraftingInput input, Level level) {
		if (level instanceof ServerLevel serverLevel && result.getItem() instanceof UniqueSwordItem sword
				&& sword.craftState(serverLevel.getServer()).isCrafted()) {
			return false;
		}
		return super.matches(input, level);
	}

	@Override
	public RecipeSerializer<LifestealerRecipe> getSerializer() {
		return Lifestealer.UNIQUE_SHAPED;
	}

	public static class Serializer implements RecipeSerializer<LifestealerRecipe> {
		private static final MapCodec<LifestealerRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::group),
				CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
				ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern),
				ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result),
				Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
		).apply(i, LifestealerRecipe::new));

		private static final StreamCodec<RegistryFriendlyByteBuf, LifestealerRecipe> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, ShapedRecipe::group,
				CraftingBookCategory.STREAM_CODEC, ShapedRecipe::category,
				ShapedRecipePattern.STREAM_CODEC, r -> r.pattern,
				ItemStack.STREAM_CODEC, r -> r.result,
				ByteBufCodecs.BOOL, ShapedRecipe::showNotification,
				LifestealerRecipe::new);

		@Override
		public MapCodec<LifestealerRecipe> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, LifestealerRecipe> streamCodec() {
			return STREAM_CODEC;
		}
	}
}
