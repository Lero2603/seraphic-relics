package seraphicrelics;

import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** An item that can be crafted only once per world; the first craft is announced to everyone. */
public class UniqueItem extends Item {
	private final UniqueCraft craft;

	/** @param name see {@link UniqueCraft} */
	public UniqueItem(String name, ChatFormatting color, Properties properties) {
		super(properties);
		this.craft = new UniqueCraft(name, color);
	}

	public UniqueCraft craft() {
		return craft;
	}

	// Crafting table / player crafting.
	@Override
	public void onCraftedBy(ItemStack stack, Player player) {
		if (player.level() instanceof ServerLevel level) {
			craft.claim(stack, level.getServer(), player);
		}
	}

	// Crafter block (no player involved).
	@Override
	public void onCraftedPostProcess(ItemStack stack, Level level) {
		if (level instanceof ServerLevel serverLevel) {
			craft.claim(stack, serverLevel.getServer(), null);
		}
	}
}
