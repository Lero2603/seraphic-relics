package seraphicrelics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Draws the player's arms on the Staff of the Sun in first person; the game itself shows no arms behind an item.
 * The places of the hands and the directions of the arms come from tools/sun_staff.py.
 */
public final class StaffArms {
	private static final Vector3fc MAIN_HAND = new Vector3f(-0.083F, 0.224F, -0.222F);
	private static final Vector3fc MAIN_WAY = new Vector3f(-0.341F, 0.826F, -0.450F);
	private static final Vector3fc OTHER_HAND = new Vector3f(-0.090F, 0.000F, -0.200F);
	private static final Vector3fc OTHER_WAY = new Vector3f(0.465F, 0.753F, -0.465F);
	private static final float SCALE = 0.65F;

	private StaffArms() {
	}

	/** @param arm the arm that holds the staff; the pose must be the one the staff itself is drawn with */
	public static void submit(AbstractClientPlayer player, HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector collector, int light) {
		if (player.isInvisible()) {
			return;
		}
		boolean mirrored = arm == HumanoidArm.LEFT;
		draw(player, arm, MAIN_HAND, MAIN_WAY, mirrored, poseStack, collector, light);
		// Another item is drawn in that hand by the game, and so is the main hand when it is empty.
		if (arm == player.getMainArm() && player.getItemHeldByArm(arm.getOpposite()).isEmpty()) {
			draw(player, arm.getOpposite(), OTHER_HAND, OTHER_WAY, mirrored, poseStack, collector, light);
		}
	}

	private static void draw(AbstractClientPlayer player, HumanoidArm arm, Vector3fc hand, Vector3fc way, boolean mirrored,
			PoseStack poseStack, SubmitNodeCollector collector, int light) {
		float mirror = mirrored ? -1 : 1;
		float side = arm == HumanoidArm.RIGHT ? 1 : -1;
		// The arm model points down its y axis, from the shoulder to the hand.
		Vector3f y = new Vector3f(way.x() * mirror, way.y(), way.z()).normalize();
		Vector3f z = new Vector3f(0, 0, 1).sub(new Vector3f(y).mul(y.z)).normalize();
		Vector3f x = new Vector3f(y).cross(z);

		poseStack.pushPose();
		poseStack.translate(hand.x() * mirror, hand.y(), hand.z());
		poseStack.mulPose(new Quaternionf().setFromNormalized(new Matrix3f(x, y, z)));
		poseStack.scale(SCALE, SCALE, SCALE);
		// Middle of the fist to the origin, then undo the shoulder and the slight turn that renderHand adds.
		poseStack.translate(side / 16, -8 / 16.0F, 0);
		poseStack.mulPose(Axis.ZP.rotation(-0.1F * side));
		poseStack.translate(5 * side / 16, -2 / 16.0F, 0);

		AvatarRenderer<AbstractClientPlayer> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
		Identifier skin = player.getSkin().body().texturePath();
		if (arm == HumanoidArm.RIGHT) {
			renderer.renderRightHand(poseStack, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
		} else {
			renderer.renderLeftHand(poseStack, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
		}
		poseStack.popPose();
	}
}
