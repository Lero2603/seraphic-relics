package seraphicrelics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import seraphicrelics.SeraphicRelics;
import seraphicrelics.SunBeam;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** A thin ray while the beam is charging, then a wide pillar of light that slowly closes. */
public class SunBeamRenderer extends EntityRenderer<SunBeam, EntityRenderState> {
	private static final Identifier TEXTURE = SeraphicRelics.id("textures/entity/sun_beam.png");
	private static final int HEIGHT = 400;
	/** How far the full beam goes below its place, to reach the bottom of the crater. */
	private static final int DEPTH = 10;
	private static final int CORE = 0xFFFFF3B8;
	private static final int GOLD = 0xA0FFC83C;
	private static final int ORANGE = 0x70FFA01E;
	private static final int HALO = 0x38FF7A10;
	private static final float RAY_WIDTH = 0.12F;
	private static final float BEAM_WIDTH = 2.4F;

	public SunBeamRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public EntityRenderState createRenderState() {
		return new EntityRenderState();
	}

	@Override
	protected boolean affectedByCulling(SunBeam beam) {
		// The entity is a point on the ground, but the beam reaches the sky.
		return false;
	}

	@Override
	public void submit(EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float width = width(state.ageInTicks);
		if (width <= 0.01F) {
			return;
		}
		poseStack.pushPose();
		poseStack.mulPose(Axis.YP.rotationDegrees(state.ageInTicks * 3));
		beam(poseStack, collector, state.ageInTicks, CORE, width * 0.55F);
		beam(poseStack, collector, state.ageInTicks, GOLD, width * 0.8F);
		beam(poseStack, collector, state.ageInTicks, ORANGE, width * 1.15F);
		beam(poseStack, collector, state.ageInTicks, HALO, width * 1.6F);
		poseStack.popPose();
	}

	/** Half the width of the beam at the given age. */
	private static float width(float age) {
		float sinceStrike = age - SunBeam.CHARGE_TICKS;
		if (sinceStrike < 0) {
			return RAY_WIDTH * (0.4F + 0.6F * age / SunBeam.CHARGE_TICKS);
		}
		float opening = Mth.clamp(sinceStrike / 2, 0, 1);
		float closing = Mth.clamp(sinceStrike / SunBeam.FADE_TICKS, 0, 1);
		return Mth.lerp(opening, RAY_WIDTH, BEAM_WIDTH) * (1 - closing * closing);
	}

	/** Four walls of light around the axis; the streaks on them run down. */
	private static void beam(PoseStack poseStack, SubmitNodeCollector collector, float age, int color, float radius) {
		boolean translucent = color >>> 24 != 0xFF;
		int depth = age < SunBeam.CHARGE_TICKS ? 0 : DEPTH;
		float bottom = age * 0.12F - depth / 8.0F;
		float top = age * 0.12F + HEIGHT / 8.0F;
		collector.submitCustomGeometry(poseStack, RenderTypes.beaconBeam(TEXTURE, translucent), (pose, buffer) -> {
			wall(pose, buffer, color, -radius, -radius, radius, -radius, -depth, bottom, top);
			wall(pose, buffer, color, radius, radius, -radius, radius, -depth, bottom, top);
			wall(pose, buffer, color, radius, -radius, radius, radius, -depth, bottom, top);
			wall(pose, buffer, color, -radius, radius, -radius, -radius, -depth, bottom, top);
		});
	}

	private static void wall(PoseStack.Pose pose, VertexConsumer buffer, int color, float x0, float z0, float x1, float z1, float y0, float bottom, float top) {
		vertex(pose, buffer, color, x0, HEIGHT, z0, 1, top);
		vertex(pose, buffer, color, x0, y0, z0, 1, bottom);
		vertex(pose, buffer, color, x1, y0, z1, 0, bottom);
		vertex(pose, buffer, color, x1, HEIGHT, z1, 0, top);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, int color, float x, float y, float z, float u, float v) {
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
	}
}
