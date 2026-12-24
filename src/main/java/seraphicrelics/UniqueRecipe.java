package seraphicrelics;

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

/** Shaped recipe that stops matching once its unique item has been crafted in this world. */
public class UniqueRecipe extends ShapedRecipe {
	private final ShapedRecipePattern pattern;
	private final ItemStack result;

	public UniqueRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack result, boolean showNotification) {
		super(group, category, pattern, result, showNotification);
		this.pattern = pattern;
		this.result = result;
	}

	@Override
	public boolean matches(CraftingInput input, Level level) {
		UniqueCraft craft = UniqueCraft.of(result.getItem());
		if (level instanceof ServerLevel serverLevel && craft != null && craft.state(serverLevel.getServer()).isCrafted()) {
			return false;
		}
		return super.matches(input, level);
	}

	@Override
	public RecipeSerializer<UniqueRecipe> getSerializer() {
		return SeraphicRelics.UNIQUE_SHAPED;
	}

	public static class Serializer implements RecipeSerializer<UniqueRecipe> {
		private static final MapCodec<UniqueRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::group),
				CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
				ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern),
				ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result),
				Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
		).apply(i, UniqueRecipe::new));

		private static final StreamCodec<RegistryFriendlyByteBuf, UniqueRecipe> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, ShapedRecipe::group,
				CraftingBookCategory.STREAM_CODEC, ShapedRecipe::category,
				ShapedRecipePattern.STREAM_CODEC, r -> r.pattern,
				ItemStack.STREAM_CODEC, r -> r.result,
				ByteBufCodecs.BOOL, ShapedRecipe::showNotification,
				UniqueRecipe::new);

		@Override
		public MapCodec<UniqueRecipe> codec() {
			return CODEC;
		}

		@Override
		public StreamCodec<RegistryFriendlyByteBuf, UniqueRecipe> streamCodec() {
			return STREAM_CODEC;
		}
	}
}
