package seraphicrelics;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HeartManager {
	/** Hearts gained (positive) or lost (negative) relative to the normal 10. */
	public static final AttachmentType<Integer> BONUS_HEARTS = AttachmentRegistry.<Integer>create(
			SeraphicRelics.savedId("bonus_hearts"),
			b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0));

	private static final Identifier MODIFIER_ID = SeraphicRelics.savedId("stolen_hearts");
	private static final Identifier ARMOR_MODIFIER_ID = SeraphicRelics.savedId("seraph_hearts");
	/** Hearts from the worn Seraph chestplate; they come on top of the limit of stolen hearts, 24 in total. */
	private static final int ARMOR_HEARTS = 4;
	public static final int MIN_BONUS = -9; // a player always keeps at least 1 heart
	public static final int MAX_BONUS = 10; // up to 20 hearts in total without the Seraph chestplate

	private HeartManager() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer victim && source.getEntity() instanceof ServerPlayer killer
					&& killer != victim && killedWithLifestealer(source)) {
				steal(killer, victim);
			}
		});
		ServerPlayerEvents.JOIN.register(HeartManager::apply);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			apply(newPlayer);
			newPlayer.setHealth(newPlayer.getMaxHealth());
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("seraphic_relics")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("reset_craft")
								.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.LIFESTEALER))
								.then(Commands.literal("lifestealer")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.LIFESTEALER)))
								.then(Commands.literal("golden_reaper")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.GOLDEN_REAPER)))
								.then(Commands.literal("sun_staff")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.SUN_STAFF)))
								.then(Commands.literal("warden_staff")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.WARDEN_STAFF)))
								.then(Commands.literal("seraph_helmet")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.SERAPH_HELMET)))
								.then(Commands.literal("seraph_chestplate")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.SERAPH_CHESTPLATE)))
								.then(Commands.literal("seraph_leggings")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.SERAPH_LEGGINGS)))
								.then(Commands.literal("seraph_boots")
										.executes(ctx -> resetCraft(ctx.getSource(), SeraphicRelics.SERAPH_BOOTS)))
								.then(Commands.literal("mace")
										.executes(ctx -> resetCraft(ctx.getSource(), Items.MACE))))
						.then(Commands.literal("hearts").then(Commands.argument("player", EntityArgument.player())
								.then(Commands.argument("bonus", IntegerArgumentType.integer(MIN_BONUS, MAX_BONUS)).executes(ctx -> {
									ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
									int bonus = IntegerArgumentType.getInteger(ctx, "bonus");
									setBonus(target, bonus);
									ctx.getSource().sendSuccess(() -> Component.translatable("commands.seraphic_relics.hearts", target.getName(), Math.round(target.getMaxHealth() / 2)), true);
									return 1;
								}))))));
	}

	private static int resetCraft(CommandSourceStack source, Item item) {
		UniqueCraft.of(item).state(source.getServer()).reset();
		source.sendSuccess(() -> Component.translatable("commands.seraphic_relics.reset_craft", item.getName()), true);
		return 1;
	}

	private static boolean killedWithLifestealer(DamageSource source) {
		ItemStack weapon = source.getWeaponItem();
		return weapon != null && weapon.is(SeraphicRelics.LIFESTEALER);
	}

	private static void steal(ServerPlayer killer, ServerPlayer victim) {
		int victimBonus = getBonus(victim);
		if (victimBonus <= MIN_BONUS) {
			killer.displayClientMessage(Component.translatable("message.lifestealer.no_heart", victim.getName()).withStyle(ChatFormatting.GRAY), false);
			return;
		}
		setBonus(victim, victimBonus - 1);
		victim.displayClientMessage(Component.translatable("message.lifestealer.lost", killer.getName()).withStyle(ChatFormatting.RED), false);

		int killerBonus = getBonus(killer);
		if (killerBonus >= MAX_BONUS) {
			killer.displayClientMessage(Component.translatable("message.lifestealer.max", victim.getName()).withStyle(ChatFormatting.GRAY), false);
			return;
		}
		setBonus(killer, killerBonus + 1);
		killer.heal(2.0F);
		killer.displayClientMessage(Component.translatable("message.lifestealer.gained", victim.getName()).withStyle(ChatFormatting.DARK_RED), false);
	}

	public static int getBonus(ServerPlayer player) {
		// Clamped because older versions of the mod allowed more hearts.
		return clamp(player.getAttachedOrCreate(BONUS_HEARTS));
	}

	private static int clamp(int bonus) {
		return Math.max(MIN_BONUS, Math.min(MAX_BONUS, bonus));
	}

	public static void setBonus(ServerPlayer player, int bonus) {
		player.setAttached(BONUS_HEARTS, clamp(bonus));
		apply(player);
	}

	public static void apply(ServerPlayer player) {
		AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth == null) {
			return;
		}
		int bonus = getBonus(player);
		maxHealth.removeModifier(MODIFIER_ID);
		if (bonus != 0) {
			maxHealth.addPermanentModifier(new AttributeModifier(MODIFIER_ID, bonus * 2.0, AttributeModifier.Operation.ADD_VALUE));
		}
		updateArmorHearts(player);
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	/** Adds or removes the hearts of the Seraph chestplate. Saved with the player, so relogging does not cut their health. */
	static void updateArmorHearts(ServerPlayer player) {
		AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
		boolean worn = player.getItemBySlot(EquipmentSlot.CHEST).is(SeraphicRelics.SERAPH_CHESTPLATE);
		if (maxHealth == null || worn == maxHealth.hasModifier(ARMOR_MODIFIER_ID)) {
			return;
		}
		if (worn) {
			maxHealth.addPermanentModifier(new AttributeModifier(ARMOR_MODIFIER_ID, ARMOR_HEARTS * 2.0, AttributeModifier.Operation.ADD_VALUE));
		} else {
			maxHealth.removeModifier(ARMOR_MODIFIER_ID);
		}
	}
}
