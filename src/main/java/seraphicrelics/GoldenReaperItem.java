package seraphicrelics;

import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.item.v1.EnchantingContext;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Gains one level of Sharpness per player kill, or per totem of undying it makes a player use up.
 * The sword is bound to whoever carries it:
 * as soon as it reaches another player's inventory it loses Sharpness and every other enchantment.
 */
public class GoldenReaperItem extends UniqueItem {
	public static final int MAX_SHARPNESS = 10;

	public static final DataComponentType<UUID> OWNER = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, SeraphicRelics.id("owner"),
			DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build());

	public GoldenReaperItem(Properties properties) {
		super("golden_reaper", ChatFormatting.GOLD, properties);
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer victim) {
				onLethalHit(victim, source);
			}
		});
	}

	/** Called when a player dies, and when a totem saves them from dying. */
	public static void onLethalHit(ServerPlayer victim, DamageSource source) {
		if (source.getEntity() instanceof ServerPlayer killer && killer != victim) {
			ItemStack weapon = source.getWeaponItem();
			if (weapon != null && weapon.is(SeraphicRelics.GOLDEN_REAPER)) {
				sharpen(weapon, killer);
			}
		}
	}

	private static void sharpen(ItemStack stack, ServerPlayer killer) {
		bindTo(stack, killer);
		Holder<Enchantment> sharpness = sharpness(killer);
		int level = stack.getEnchantments().getLevel(sharpness);
		if (level >= MAX_SHARPNESS) {
			return;
		}
		stack.enchant(sharpness, level + 1);
		killer.displayClientMessage(Component.translatable("message.golden_reaper.sharpened", level + 1, MAX_SHARPNESS).withStyle(ChatFormatting.GOLD), false);
	}

	private static Holder<Enchantment> sharpness(Entity entity) {
		return entity.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
	}

	/** Makes the player the owner, wiping the enchantments if the sword belonged to somebody else. */
	private static void bindTo(ItemStack stack, Player player) {
		UUID owner = stack.get(OWNER);
		if (player.getUUID().equals(owner)) {
			return;
		}
		stack.set(OWNER, player.getUUID());
		if (owner == null) {
			return;
		}
		boolean hadEnchantments = stack.isEnchanted();
		stack.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		// Otherwise the anvil would keep charging the new owner for the wiped enchantments.
		stack.set(DataComponents.REPAIR_COST, 0);
		if (hadEnchantments) {
			player.displayClientMessage(Component.translatable("message.golden_reaper.new_owner").withStyle(ChatFormatting.RED), false);
		}
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		if (entity instanceof Player player) {
			bindTo(stack, player);
		}
	}

	@Override
	public boolean canBeEnchantedWith(ItemStack stack, Holder<Enchantment> enchantment, EnchantingContext context) {
		return !enchantment.is(Enchantments.SHARPNESS)
				&& !enchantment.is(Enchantments.SMITE)
				&& !enchantment.is(Enchantments.BANE_OF_ARTHROPODS)
				&& super.canBeEnchantedWith(stack, enchantment, context);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.hurtEnemy(stack, target, attacker);
		HitEffects.goldenReaper(target, attacker, stack.getEnchantments().getLevel(sharpness(attacker)));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable("item.seraphic_relics.golden_reaper.desc", MAX_SHARPNESS).withStyle(ChatFormatting.GOLD));
		tooltip.accept(Component.translatable("item.seraphic_relics.golden_reaper.desc2").withStyle(ChatFormatting.GRAY));
	}
}
