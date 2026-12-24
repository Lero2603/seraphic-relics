package seraphicrelics.mixin;

import seraphicrelics.GoldenReaperItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
	/** Returns true only when a totem has just been used up to save the entity. */
	@Inject(at = @At("RETURN"), method = "checkTotemDeathProtection")
	private void seraphicrelics$onTotemUsed(DamageSource source, CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValueZ() && (Object) this instanceof ServerPlayer victim) {
			GoldenReaperItem.onLethalHit(victim, source);
		}
	}
}
