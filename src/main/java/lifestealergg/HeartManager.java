package lifestealergg;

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
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

public final class HeartManager {
	/** Hearts gained (positive) or lost (negative) relative to the normal 10. */
	public static final AttachmentType<Integer> BONUS_HEARTS = AttachmentRegistry.<Integer>create(
			Lifestealer.id("bonus_hearts"),
			b -> b.persistent(Codec.INT).copyOnDeath().initializer(() -> 0));

	private static final Identifier MODIFIER_ID = Lifestealer.id("stolen_hearts");
	public static final int MIN_BONUS = -9; // a player always keeps at least 1 heart
	public static final int MAX_BONUS = 10; // up to 20 hearts in total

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
				Commands.literal("lifestealer")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(Commands.literal("reset_craft")
								.executes(ctx -> resetCraft(ctx.getSource(), Lifestealer.LIFESTEALER))
								.then(Commands.literal("golden_reaper")
										.executes(ctx -> resetCraft(ctx.getSource(), Lifestealer.GOLDEN_REAPER)))
								.then(Commands.literal("sun_staff")
										.executes(ctx -> resetCraft(ctx.getSource(), Lifestealer.SUN_STAFF))))
						.then(Commands.literal("hearts").then(Commands.argument("player", EntityArgument.player())
								.then(Commands.argument("bonus", IntegerArgumentType.integer(MIN_BONUS, MAX_BONUS)).executes(ctx -> {
									ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
									int bonus = IntegerArgumentType.getInteger(ctx, "bonus");
									setBonus(target, bonus);
									ctx.getSource().sendSuccess(() -> Component.translatable("commands.lifestealer.hearts", target.getName(), 10 + bonus), true);
									return 1;
								}))))));
	}

	private static int resetCraft(CommandSourceStack source, UniqueSwordItem sword) {
		sword.craftState(source.getServer()).reset();
		source.sendSuccess(() -> Component.translatable("commands.lifestealer.reset_craft", sword.getName()), true);
		return 1;
	}

	private static boolean killedWithLifestealer(DamageSource source) {
		ItemStack weapon = source.getWeaponItem();
		return weapon != null && weapon.is(Lifestealer.LIFESTEALER);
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
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}
}
