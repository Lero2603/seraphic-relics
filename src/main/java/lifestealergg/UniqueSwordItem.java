package lifestealergg;

import java.lang.ref.WeakReference;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedDataType;

/** A weapon that can be crafted only once per world; the first craft is announced to everyone. */
public class UniqueSwordItem extends Item {
	private final SavedDataType<LifestealerState> stateType;
	private final String messagePrefix;
	private final ChatFormatting color;

	/** @param name used for the saved data file and the "message.&lt;name&gt;.*" translation keys */
	public UniqueSwordItem(String name, ChatFormatting color, Properties properties) {
		super(properties);
		this.stateType = LifestealerState.type(name);
		this.messagePrefix = "message." + name + ".";
		this.color = color;
	}

	public LifestealerState craftState(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(stateType);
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
	private WeakReference<ItemStack> lastClaimed = new WeakReference<>(null);

	private void claim(ItemStack stack, MinecraftServer server, String name, Player player) {
		if (lastClaimed.get() == stack) {
			return;
		}
		LifestealerState state = craftState(server);
		if (state.isCrafted()) {
			// Two grids showed the result at the same time: only the first take counts.
			stack.setCount(0);
			if (player != null) {
				player.displayClientMessage(Component.translatable(messagePrefix + "already_crafted").withStyle(ChatFormatting.RED), false);
			}
			return;
		}
		state.markCrafted(name);
		lastClaimed = new WeakReference<>(stack);
		Component who = name.isEmpty() ? Component.translatable("message.lifestealer.someone") : Component.literal(name);
		server.getPlayerList().broadcastSystemMessage(
				Component.translatable(messagePrefix + "crafted", who).withStyle(color), false);
	}
}
