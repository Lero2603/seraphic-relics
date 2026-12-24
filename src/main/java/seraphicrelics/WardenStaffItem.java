package seraphicrelics;

import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Right click releases the sonic boom of a warden. Sneaking, the staff shrieks instead:
 * everyone around the player is slowed down and gets the Darkness effect of a warden.
 */
public class WardenStaffItem extends StaffItem {
	public static final int BOOM_COOLDOWN_TICKS = 15 * 20;
	public static final int SHRIEK_COOLDOWN_TICKS = 30 * 20;
	public static final double BOOM_RANGE = 20;
	public static final double SHRIEK_RADIUS = 15;
	public static final int EFFECT_TICKS = 12 * 20;
	/** Slowness III. */
	private static final int SLOWNESS_AMPLIFIER = 2;

	// Damage and knockback of the warden's own attack, see SonicBoom.
	private static final float BOOM_DAMAGE = 10;
	private static final double PUSH = 2.5;
	private static final double PUSH_UP = 0.5;
	/** How far from the middle of the beam a creature is still hit. */
	private static final double BOOM_WIDTH = 0.5;

	/** Game time of the next shriek. The two powers do not share a cooldown. */
	public static final DataComponentType<Long> SHRIEK_READY_AT = registerTime("shriek_ready_at");

	public WardenStaffItem(Properties properties) {
		super("warden_staff", ChatFormatting.DARK_AQUA, BOOM_COOLDOWN_TICKS, properties);
	}

	public static void init() {
		// An event rather than the item method: the game does not call that one while the boom is on cooldown.
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!stack.is(SeraphicRelics.WARDEN_STAFF) || !player.isSecondaryUseActive() || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			int left = ticksLeft(stack, SHRIEK_READY_AT, SHRIEK_COOLDOWN_TICKS, level);
			if (left > 0) {
				if (level.isClientSide()) {
					player.displayClientMessage(Component.translatable("message.warden_staff.not_ready", (left + 19) / 20)
							.withStyle(ChatFormatting.DARK_AQUA), true);
				}
				return InteractionResult.FAIL;
			}
			if (level instanceof ServerLevel serverLevel) {
				shriek(serverLevel, player);
				stack.set(SHRIEK_READY_AT, level.getGameTime() + SHRIEK_COOLDOWN_TICKS);
			}
			return InteractionResult.SUCCESS;
		});
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.CONSUME;
		}
		ItemStack stack = player.getItemInHand(hand);
		if (isCoolingDown(stack, player)) {
			return InteractionResult.FAIL;
		}
		boom(serverLevel, player);
		startCooldown(stack, player);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Like the warden's, the beam goes through walls and ignores armor; it hits everyone on its way. */
	private static void boom(ServerLevel level, Player player) {
		Vec3 eye = player.getEyePosition();
		Vec3 way = player.getViewVector(1);
		Vec3 end = eye.add(way.scale(BOOM_RANGE));
		HitEffects.sonicBoom(level, player, way, BOOM_RANGE);
		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(BOOM_WIDTH + 1), target -> {
			AABB box = target.getBoundingBox().inflate(BOOM_WIDTH);
			return isTarget(player, target) && (box.contains(eye) || box.clip(eye, end).isPresent());
		});
		for (LivingEntity target : targets) {
			if (target.hurtServer(level, level.damageSources().sonicBoom(player), BOOM_DAMAGE)) {
				double strength = 1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
				target.push(way.x * PUSH * strength, way.y * PUSH_UP * strength, way.z * PUSH * strength);
				target.hurtMarked = true;
			}
		}
	}

	private static void shriek(ServerLevel level, Player player) {
		Vec3 center = player.position();
		AABB area = player.getBoundingBox().inflate(SHRIEK_RADIUS);
		List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area, target -> isTarget(player, target)
				&& !target.isAlliedTo(player) && target.position().closerThan(center, SHRIEK_RADIUS)
				&& !(target instanceof Player other && !player.canHarmPlayer(other)));
		HitEffects.shriek(level, player, targets, SHRIEK_RADIUS);
		for (LivingEntity target : targets) {
			target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, EFFECT_TICKS), player);
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, EFFECT_TICKS, SLOWNESS_AMPLIFIER), player);
		}
	}

	private static boolean isTarget(Player player, LivingEntity target) {
		// Not the horse the player rides, either.
		return target != player && target.isAlive() && !target.isSpectator() && !target.isPassengerOfSameVehicle(player);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable("item.seraphic_relics.warden_staff.desc", BOOM_COOLDOWN_TICKS / 20).withStyle(ChatFormatting.DARK_AQUA));
		tooltip.accept(Component.translatable("item.seraphic_relics.warden_staff.desc2", (int) SHRIEK_RADIUS, SHRIEK_COOLDOWN_TICKS / 20)
				.withStyle(ChatFormatting.GRAY));
	}
}
