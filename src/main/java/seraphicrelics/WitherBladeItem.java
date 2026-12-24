package seraphicrelics;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** Withers whatever it hits. Unlike the unique swords it can be crafted any number of times. */
public class WitherBladeItem extends Item {
	private static final int WITHER_TICKS = 200;
	/** Wither I deals damage whenever its remaining duration is a multiple of this. */
	private static final int WITHER_INTERVAL = 40;

	public WitherBladeItem(Properties properties) {
		super(properties);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.hurtEnemy(stack, target, attacker);
		// Keep the phase of a running effect: resetting it on every hit would skip the damage ticks.
		MobEffectInstance current = target.getEffect(MobEffects.WITHER);
		int phase = current == null || current.isInfiniteDuration() ? 0 : current.getDuration() % WITHER_INTERVAL;
		target.addEffect(new MobEffectInstance(MobEffects.WITHER, WITHER_TICKS + phase), attacker);
		HitEffects.witherBlade(target);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
		tooltip.accept(Component.translatable("item.seraphic_relics.wither_blade.desc", WITHER_TICKS / 20).withStyle(ChatFormatting.DARK_PURPLE));
	}
}
