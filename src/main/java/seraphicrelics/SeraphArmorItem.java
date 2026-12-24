package seraphicrelics;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

/** A piece of the Seraph armor. Each one can be crafted once per world and gives its own power while it is worn. */
public class SeraphArmorItem extends UniqueItem {
	public static final ResourceKey<EquipmentAsset> ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID, SeraphicRelics.id("seraph"));

	/** Netherite with one more point of everything: armor, toughness and knockback resistance (0.1 is shown as 1). */
	public static final ArmorMaterial MATERIAL = new ArmorMaterial(38,
			Map.of(ArmorType.HELMET, 4, ArmorType.CHESTPLATE, 9, ArmorType.LEGGINGS, 7, ArmorType.BOOTS, 4),
			16, SoundEvents.ARMOR_EQUIP_NETHERITE, 4.0F, 0.2F, ItemTags.REPAIRS_NETHERITE_ARMOR, ASSET);

	/** The endless effect that a worn piece gives; the chestplate gives hearts instead, see {@link HeartManager}. */
	private record Power(EquipmentSlot slot, Holder<MobEffect> effect, int amplifier) {
		boolean isWorn(ServerPlayer player) {
			return player.getItemBySlot(slot).getItem() instanceof SeraphArmorItem;
		}
	}

	private static final List<Power> POWERS = List.of(
			new Power(EquipmentSlot.HEAD, MobEffects.STRENGTH, 1),
			new Power(EquipmentSlot.LEGS, MobEffects.RESISTANCE, 0),
			new Power(EquipmentSlot.FEET, MobEffects.SPEED, 0));

	/** Bit i is set while the player has the effect of POWERS[i] from the armor, so that it is taken back later. */
	private static final AttachmentType<Integer> GIVEN_POWERS = AttachmentRegistry.createPersistent(SeraphicRelics.savedId("seraph_powers"), Codec.INT);

	public SeraphArmorItem(String name, Properties properties) {
		super(name, ChatFormatting.RED, properties);
	}

	public static void init() {
		// Checked every tick: milk, totems and commands take effects away, and armor leaves its slot in many ways.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.isAlive()) {
					update(player);
				}
			}
		});
	}

	private static void update(ServerPlayer player) {
		HeartManager.updateArmorHearts(player);
		int before = player.getAttachedOrElse(GIVEN_POWERS, 0);
		int given = 0;
		for (int i = 0; i < POWERS.size(); i++) {
			Power power = POWERS.get(i);
			if (power.isWorn(player)) {
				give(player, power);
				given |= 1 << i;
			} else if ((before & 1 << i) != 0) {
				takeBack(player, power);
			}
		}
		if (given != before) {
			player.setAttached(GIVEN_POWERS, given);
		}
	}

	private static void give(ServerPlayer player, Power power) {
		MobEffectInstance current = player.getEffect(power.effect);
		boolean stronger = current != null && current.getAmplifier() > power.amplifier;
		boolean present = current != null && current.getAmplifier() == power.amplifier && current.isInfiniteDuration() && !current.isVisible();
		if (!stronger && !present) {
			// No particles, only the icon.
			player.addEffect(new MobEffectInstance(power.effect, MobEffectInstance.INFINITE_DURATION, power.amplifier, true, false, true));
		}
	}

	private static void takeBack(ServerPlayer player, Power power) {
		MobEffectInstance current = player.getEffect(power.effect);
		if (current == null) {
			return;
		}
		if (current.isInfiniteDuration()) {
			if (current.getAmplifier() == power.amplifier) {
				player.removeEffect(power.effect);
			}
			return;
		}
		// A stronger potion runs on top and would bring the endless effect back when it ends: keep only the potion.
		player.removeEffect(power.effect);
		player.addEffect(new MobEffectInstance(power.effect, current.getDuration(), current.getAmplifier(),
				current.isAmbient(), current.isVisible(), current.showIcon()));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.RED));
	}
}
