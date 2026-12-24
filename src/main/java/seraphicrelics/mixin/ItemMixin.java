package seraphicrelics.mixin;

import seraphicrelics.UniqueCraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Item.class)
public class ItemMixin {
	/** The mace is a vanilla item, so its craft by a player is caught here; UniqueItem handles the mod's own items. */
	@Inject(at = @At("HEAD"), method = "onCraftedBy")
	private void seraphicrelics$onMaceCrafted(ItemStack stack, Player player, CallbackInfo info) {
		if ((Object) this == Items.MACE && player.level() instanceof ServerLevel level && UniqueCraft.isCraftingUnique(player)) {
			UniqueCraft.of(Items.MACE).claim(stack, level.getServer(), player);
		}
	}
}
