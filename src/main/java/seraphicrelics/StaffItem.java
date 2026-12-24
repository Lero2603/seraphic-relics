package seraphicrelics;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A staff held with both hands. Its main power has a cooldown that is kept on the staff itself. */
public abstract class StaffItem extends UniqueItem {
	/** Game time of the next use. Kept on the staff so that neither relogging nor a friend's hands reset the cooldown. */
	public static final DataComponentType<Long> READY_AT = registerTime("ready_at");

	private final int cooldownTicks;

	protected StaffItem(String name, ChatFormatting color, int cooldownTicks, Properties properties) {
		super(name, color, properties);
		this.cooldownTicks = cooldownTicks;
	}

	protected static DataComponentType<Long> registerTime(String name) {
		return Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, SeraphicRelics.id(name),
				DataComponentType.<Long>builder().persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());
	}

	protected static int ticksLeft(ItemStack stack, DataComponentType<Long> readyAt, int cooldown, Level level) {
		long left = stack.getOrDefault(readyAt, 0L) - level.getGameTime();
		// A longer wait is impossible: the staff has come from another world.
		return left > cooldown ? 0 : (int) Math.max(0, left);
	}

	/** True if the main power has to wait; also shows the wait on the item. */
	protected boolean isCoolingDown(ItemStack stack, Player player) {
		int left = ticksLeft(stack, READY_AT, cooldownTicks, player.level());
		if (left > 0) {
			player.getCooldowns().addCooldown(stack, left);
		}
		return left > 0;
	}

	protected void startCooldown(ItemStack stack, Player player) {
		stack.set(READY_AT, player.level().getGameTime() + cooldownTicks);
		player.getCooldowns().addCooldown(stack, cooldownTicks);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
		if (entity instanceof Player player && !player.getCooldowns().isOnCooldown(stack)) {
			isCoolingDown(stack, player);
		}
	}

	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
		return false;
	}
}
