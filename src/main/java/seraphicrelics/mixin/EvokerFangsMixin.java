package seraphicrelics.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.projectile.EvokerFangs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import seraphicrelics.citadel.HighEvoker;

@Mixin(EvokerFangs.class)
public class EvokerFangsMixin {
	/** The fangs of the boss bite harder than the usual ones. */
	@ModifyExpressionValue(method = "dealDamageTo", at = @At(value = "CONSTANT", args = "floatValue=6.0"))
	private float seraphicrelics$bossDamage(float damage) {
		return ((EvokerFangs) (Object) this).getOwner() instanceof HighEvoker ? HighEvoker.FANG_DAMAGE : damage;
	}
}
