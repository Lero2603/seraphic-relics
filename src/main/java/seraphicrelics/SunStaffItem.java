package seraphicrelics;

import com.mojang.serialization.Codec;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Right click calls a sunbeam down on the place the player looks at, see {@link SunBeam}.
 * Sneaking, the staff carries a villager instead: right click takes one in, right click on a block lets it out.
 */
public class SunStaffItem extends UniqueItem {
	public static final int COOLDOWN_TICKS = 20 * 20;
	public static final double RANGE = 48;

	/** Everything about the villager inside the staff. */
	public static final DataComponentType<CustomData> CARRIED_VILLAGER = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, SeraphicRelics.id("carried_villager"),
			DataComponentType.<CustomData>builder().persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC).build());

	/** Game time of the next strike. Kept on the staff so that neither relogging nor a friend's hands reset the cooldown. */
	public static final DataComponentType<Long> READY_AT = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, SeraphicRelics.id("ready_at"),
			DataComponentType.<Long>builder().persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());

	public SunStaffItem(Properties properties) {
		super("sun_staff", ChatFormatting.YELLOW, properties);
	}

	public static void init() {
		// Events rather than item methods: a villager can be moved while the strike is on cooldown, and trading does not open.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!isCarryClick(player, stack) || !(entity instanceof Villager villager)) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				takeIn(stack, serverPlayer, villager);
			}
			return InteractionResult.SUCCESS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!isCarryClick(player, stack) || !stack.has(CARRIED_VILLAGER)) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer serverPlayer) {
				letOut(stack, serverPlayer, hit);
			}
			return InteractionResult.SUCCESS;
		});
	}

	private static boolean isCarryClick(Player player, ItemStack stack) {
		return stack.is(SeraphicRelics.SUN_STAFF) && player.isSecondaryUseActive() && !player.isSpectator();
	}

	private static void takeIn(ItemStack stack, ServerPlayer player, Villager villager) {
		if (stack.has(CARRIED_VILLAGER)) {
			hint(player, "full");
			return;
		}
		if (!villager.isAlive() || villager.isTrading()) {
			hint(player, "busy");
			return;
		}
		if (villager.isSleeping()) {
			villager.stopSleeping();
		}
		villager.stopRiding();
		villager.ejectPassengers();
		villager.dropLeash();
		// Free the bed and the workstation for others; at the new place the villager looks for its own.
		releasePoi(villager, MemoryModuleType.HOME);
		releasePoi(villager, MemoryModuleType.JOB_SITE);
		releasePoi(villager, MemoryModuleType.POTENTIAL_JOB_SITE);
		releasePoi(villager, MemoryModuleType.MEETING_POINT);

		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, villager.registryAccess());
		villager.saveWithoutId(output);
		stack.set(CARRIED_VILLAGER, CustomData.of(output.buildResult()));
		HitEffects.sunCarry(player.level(), villager, player);
		villager.discard();
	}

	private static void releasePoi(Villager villager, MemoryModuleType<GlobalPos> memory) {
		villager.releasePoi(memory);
		villager.getBrain().eraseMemory(memory);
	}

	private static void letOut(ItemStack stack, ServerPlayer player, BlockHitResult hit) {
		ServerLevel level = player.level();
		CustomData carried = stack.get(CARRIED_VILLAGER);
		Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.BUCKET);
		if (carried == null || villager == null) {
			return;
		}
		villager.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), carried.copyTag()));
		BlockPos clicked = hit.getBlockPos();
		// Like a spawn egg: grass and the like do not push the villager aside.
		BlockPos pos = level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(hit.getDirection());
		villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot() + 180, 0);
		villager.setDeltaMovement(Vec3.ZERO);
		villager.resetFallDistance();
		villager.clearFire();
		if (!level.getWorldBorder().isWithinBounds(pos) || !level.noCollision(villager) || !level.addFreshEntity(villager)) {
			hint(player, "no_room");
			return;
		}
		stack.remove(CARRIED_VILLAGER);
		HitEffects.sunCarry(level, player, villager);
	}

	private static void hint(Player player, String key) {
		player.displayClientMessage(Component.translatable("message.sun_staff." + key).withStyle(ChatFormatting.YELLOW), true);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isSecondaryUseActive()) {
			// Sneaking is for villagers only, so that a click that misses one does not burn it.
			if (!level.isClientSide() && stack.has(CARRIED_VILLAGER)) {
				hint(player, "too_far_to_let_out");
			}
			return InteractionResult.CONSUME;
		}
		if (!(level instanceof ServerLevel serverLevel)) {
			return InteractionResult.CONSUME;
		}
		int left = cooldownLeft(stack, level);
		if (left > 0) {
			player.getCooldowns().addCooldown(stack, left);
			return InteractionResult.FAIL;
		}
		Vec3 target = findTarget(level, player);
		if (target == null) {
			hint(player, "too_far");
			return InteractionResult.FAIL;
		}
		serverLevel.addFreshEntity(new SunBeam(serverLevel, target, player));
		stack.set(READY_AT, level.getGameTime() + COOLDOWN_TICKS);
		player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** The block or the creature the player looks at, or null if there is nothing within range. */
	private static @Nullable Vec3 findTarget(Level level, Player player) {
		Vec3 eye = player.getEyePosition();
		Vec3 way = player.getViewVector(1).scale(RANGE);
		BlockHitResult block = level.clip(new ClipContext(eye, eye.add(way), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		Vec3 end = block.getLocation();
		AABB area = player.getBoundingBox().expandTowards(way).inflate(1);
		EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, end, area,
				e -> e instanceof LivingEntity && e.isPickable() && !e.isSpectator(), eye.distanceToSqr(end));
		if (entity != null) {
			return entity.getEntity().position();
		}
		if (block.getType() == HitResult.Type.MISS) {
			return null;
		}
		// A little off the surface, or the block itself would shield everyone from the explosion.
		return end.add(block.getDirection().getUnitVec3().scale(0.05));
	}

	private static int cooldownLeft(ItemStack stack, Level level) {
		long left = stack.getOrDefault(READY_AT, 0L) - level.getGameTime();
		// A longer wait is impossible: the staff has come from another world.
		return left > COOLDOWN_TICKS ? 0 : (int) Math.max(0, left);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
		if (entity instanceof Player player) {
			int left = cooldownLeft(stack, level);
			if (left > 0 && !player.getCooldowns().isOnCooldown(stack)) {
				player.getCooldowns().addCooldown(stack, left);
			}
		}
	}

	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
		return false;
	}

	/** Shimmers while there is a villager inside. */
	@Override
	public boolean isFoil(ItemStack stack) {
		return stack.has(CARRIED_VILLAGER) || super.isFoil(stack);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable("item.seraphic_relics.sun_staff.desc", COOLDOWN_TICKS / 20).withStyle(ChatFormatting.GOLD));
		tooltip.accept(Component.translatable("item.seraphic_relics.sun_staff.desc2").withStyle(ChatFormatting.GRAY));
		CustomData carried = stack.get(CARRIED_VILLAGER);
		if (carried != null) {
			String profession = carried.copyTag().getCompoundOrEmpty("VillagerData").getStringOr("profession", "none");
			Identifier id = Identifier.tryParse(profession);
			Component name = Component.translatable("entity.minecraft.villager." + (id == null ? "none" : id.getPath()));
			tooltip.accept(Component.translatable("item.seraphic_relics.sun_staff.carried", name).withStyle(ChatFormatting.YELLOW));
		}
	}
}
