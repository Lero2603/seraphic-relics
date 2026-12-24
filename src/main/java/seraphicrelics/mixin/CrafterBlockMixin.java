package seraphicrelics.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import seraphicrelics.UniqueRecipe;
import seraphicrelics.UniqueCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrafterBlock.class)
public class CrafterBlockMixin {
	/** Crafters cache recipes: without a new check they would use up the ingredients of an item that is already crafted. */
	@Inject(at = @At("RETURN"), method = "getPotentialResults", cancellable = true)
	private static void seraphicrelics$recheckUnique(ServerLevel level, CraftingInput input,
			CallbackInfoReturnable<Optional<RecipeHolder<CraftingRecipe>>> info) {
		if (info.getReturnValue().isPresent() && info.getReturnValue().get().value() instanceof UniqueRecipe recipe
				&& !recipe.matches(input, level)) {
			info.setReturnValue(Optional.empty());
		}
	}

	/** Counts a mace made by a crafter, but not two damaged maces combined into one. */
	@Inject(at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;onCraftedBySystem(Lnet/minecraft/world/level/Level;)V"), method = "dispenseFrom")
	private void seraphicrelics$onMaceCrafted(BlockState state, ServerLevel level, BlockPos pos, CallbackInfo info,
			@Local ItemStack stack, @Local RecipeHolder<CraftingRecipe> recipe) {
		if (stack.is(Items.MACE) && recipe.value() instanceof UniqueRecipe) {
			UniqueCraft.of(Items.MACE).claim(stack, level.getServer(), null);
		}
	}
}
