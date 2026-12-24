package seraphicrelics;

import java.lang.ref.WeakReference;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.RecipeCraftingHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The once-per-world craft of one item: remembers it, announces the first and cancels any other. */
public final class UniqueCraft {
	/** The vanilla mace; its recipe is replaced in data/minecraft/recipe/mace.json. */
	private static final UniqueCraft MACE = new UniqueCraft("lifestealer_mace", ChatFormatting.AQUA);

	private final SavedDataType<UniqueState> stateType;
	private final String messagePrefix;
	private final ChatFormatting color;

	// One shift-click reports the same craft twice, with different stacks: remember who crafted and when.
	private WeakReference<Player> lastPlayer = new WeakReference<>(null);
	private int lastTick;

	/** @param name used for the saved data file and the "message.&lt;name&gt;.*" translation keys */
	UniqueCraft(String name, ChatFormatting color) {
		this.stateType = UniqueState.type(name);
		this.messagePrefix = "message." + name + ".";
		this.color = color;
	}

	/** @return null if the item can be crafted any number of times */
	public static UniqueCraft of(Item item) {
		if (item instanceof UniqueItem unique) {
			return unique.craft();
		}
		return item == Items.MACE ? MACE : null;
	}

	/** False when the result comes from another recipe, such as combining two damaged maces. */
	public static boolean isCraftingUnique(Player player) {
		return player.containerMenu instanceof AbstractCraftingMenu menu
				&& menu.getResultSlot().container instanceof RecipeCraftingHolder holder
				&& holder.getRecipeUsed() != null
				&& holder.getRecipeUsed().value() instanceof UniqueRecipe;
	}

	public UniqueState state(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(stateType);
	}

	/** @param player null when a crafter block made the item */
	public void claim(ItemStack stack, MinecraftServer server, Player player) {
		UniqueState state = state(server);
		if (state.isCrafted()) {
			if (player != null && player == lastPlayer.get() && server.getTickCount() == lastTick) {
				return;
			}
			// Two grids showed the result at the same time: only the first take counts.
			stack.setCount(0);
			if (player != null) {
				player.displayClientMessage(Component.translatable(messagePrefix + "already_crafted").withStyle(ChatFormatting.RED), false);
			}
			return;
		}
		String name = player == null ? "" : player.getName().getString();
		state.markCrafted(name);
		lastPlayer = new WeakReference<>(player);
		lastTick = server.getTickCount();
		Component who = name.isEmpty() ? Component.translatable("message.lifestealer.someone") : Component.literal(name);
		server.getPlayerList().broadcastSystemMessage(
				Component.translatable(messagePrefix + "crafted", who).withStyle(color), false);
	}
}
