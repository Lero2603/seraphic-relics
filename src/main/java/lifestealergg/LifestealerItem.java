package lifestealergg;

import java.lang.ref.WeakReference;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

public class LifestealerItem extends Item {
	public LifestealerItem(Properties properties) {
		super(properties);
	}

	// Crafting table / player crafting.
	@Override
	public void onCraftedBy(ItemStack stack, Player player) {
		if (player.level() instanceof ServerLevel level) {
			claim(stack, level.getServer(), player.getName().getString(), player);
		}
	}

	// Crafter block (no player involved).
	@Override
	public void onCraftedPostProcess(ItemStack stack, Level level) {
		if (level instanceof ServerLevel serverLevel) {
			claim(stack, serverLevel.getServer(), "", null);
		}
	}

	// Shift-click crafting can report the same stack twice; it must not count as a second craft.
	private static WeakReference<ItemStack> lastClaimed = new WeakReference<>(null);

	private static void claim(ItemStack stack, MinecraftServer server, String name, Player player) {
		if (lastClaimed.get() == stack) {
			return;
		}
		LifestealerState state = LifestealerState.get(server);
		if (state.isCrafted()) {
			// Two grids showed the result at the same time: only the first take counts.
			stack.setCount(0);
			if (player != null) {
				player.displayClientMessage(Component.translatable("message.lifestealer.already_crafted").withStyle(ChatFormatting.RED), false);
			}
			return;
		}
		state.markCrafted(name);
		lastClaimed = new WeakReference<>(stack);
		Component who = name.isEmpty() ? Component.translatable("message.lifestealer.someone") : Component.literal(name);
		server.getPlayerList().broadcastSystemMessage(
				Component.translatable("message.lifestealer.crafted", who).withStyle(ChatFormatting.DARK_RED), false);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable("item.lifestealer.lifestealer.desc").withStyle(ChatFormatting.DARK_RED));
	}
}
