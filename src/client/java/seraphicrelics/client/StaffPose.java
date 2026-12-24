package seraphicrelics.client;

import seraphicrelics.SeraphicRelics;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Third person pose of a player who holds the Staff of the Sun with both hands.
 * The angles come from tools/sun_staff.py: with them both fists end up on the shaft.
 */
public final class StaffPose {
	private static final float MAIN_X = -0.582F;
	private static final float MAIN_Y = -0.905F;
	private static final float OTHER_X = -1.345F;
	private static final float OTHER_Y = 1.120F;

	private StaffPose() {
	}

	/** The arm that holds the staff, the main one if there is a staff in both, or null. */
	private static @Nullable HumanoidArm staffArm(AvatarRenderState state) {
		if (state.getMainHandItemStack().is(SeraphicRelics.SUN_STAFF)) {
			return state.mainArm;
		}
		HumanoidArm other = state.mainArm.getOpposite();
		return state.getUseItemStackForArm(other).is(SeraphicRelics.SUN_STAFF) ? other : null;
	}

	public static void apply(AvatarRenderState state, ModelPart body, ModelPart rightArm, ModelPart leftArm) {
		HumanoidArm arm = staffArm(state);
		if (arm == null || state.isUsingItem || state.swimAmount > 0) {
			return;
		}
		// Both shoulders lie on one axis, so tilting around it moves the arms together with the staff between them.
		float tilt = -Mth.sin(state.attackTime * Mth.PI) * 0.9F;
		if (state.isCrouching) {
			tilt += 0.2F;
		}
		boolean right = arm == HumanoidArm.RIGHT;
		pose(right ? rightArm : leftArm, MAIN_X, right ? MAIN_Y : -MAIN_Y, tilt);
		pose(right ? leftArm : rightArm, OTHER_X, right ? OTHER_Y : -OTHER_Y, tilt);
		// The swing of an attack turns the shoulders away from that axis.
		body.yRot = 0;
	}

	private static void pose(ModelPart arm, float x, float y, float tilt) {
		Vector3f angles = new Quaternionf().rotationX(tilt).rotateY(y).rotateX(x).getEulerAnglesZYX(new Vector3f());
		arm.xRot = angles.x;
		arm.yRot = angles.y;
		arm.zRot = angles.z;
		arm.x = arm.getInitialPose().x();
		arm.z = arm.getInitialPose().z();
	}
}
