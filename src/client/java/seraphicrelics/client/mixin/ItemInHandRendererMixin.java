package seraphicrelics.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import seraphicrelics.SeraphicRelics;
import seraphicrelics.client.StaffArms;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
	@Inject(at = @At("HEAD"), method = "renderItem")
	private void seraphicrelics$drawStaffArms(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
			SubmitNodeCollector collector, int light, CallbackInfo info) {
		if (context.firstPerson() && stack.is(SeraphicRelics.SUN_STAFF) && entity instanceof AbstractClientPlayer player) {
			HumanoidArm arm = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
			StaffArms.submit(player, arm, poseStack, collector, light);
		}
	}
}
