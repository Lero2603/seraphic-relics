package seraphicrelics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import seraphicrelics.SeraphicRelics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Blocky ornaments that stick out of the worn Seraph armor: the crest, pauldrons, the gem. The plates under them are drawn
 * by the game as any other armor. The models come from tools/seraph_armor.py.
 */
public class SeraphArmorLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/** Place on the left or middle body part in its own pixels (y down, front is -z). */
	private record Ornament(String model, float x, float y, float z) {
		/** The same ornament on the right side of the body; all models are symmetric in x. */
		Ornament mirrored() {
			return new Ornament(model, -x, y, z);
		}
	}

	private static final Ornament TIARA = new Ornament("seraph_tiara", 0, -7.9F, -4.9F);
	private static final Ornament CREST = new Ornament("seraph_crest", 0, -8.9F, 0);
	private static final Ornament GEM = new Ornament("seraph_gem", 0, 3.6F, -2.9F);
	private static final Ornament PAULDRON = new Ornament("seraph_pauldron", 2.4F, -2.0F, 0);
	private static final Ornament KNEE = new Ornament("seraph_knee", 0, 4.4F, -2.3F);

	public SeraphArmorLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		if (state.isBaby) {
			return;
		}
		M model = getParentModel();
		if (state.headEquipment.is(SeraphicRelics.SERAPH_HELMET)) {
			draw(TIARA, model.head, state.headEquipment, pose, collector, light, state);
			draw(CREST, model.head, state.headEquipment, pose, collector, light, state);
		}
		if (state.chestEquipment.is(SeraphicRelics.SERAPH_CHESTPLATE)) {
			draw(GEM, model.body, state.chestEquipment, pose, collector, light, state);
			draw(PAULDRON, model.leftArm, state.chestEquipment, pose, collector, light, state);
			draw(PAULDRON.mirrored(), model.rightArm, state.chestEquipment, pose, collector, light, state);
		}
		if (state.legsEquipment.is(SeraphicRelics.SERAPH_LEGGINGS)) {
			draw(KNEE, model.leftLeg, state.legsEquipment, pose, collector, light, state);
			draw(KNEE, model.rightLeg, state.legsEquipment, pose, collector, light, state);
		}
	}

	private void draw(Ornament ornament, ModelPart part, ItemStack armor, PoseStack pose, SubmitNodeCollector collector, int light, S state) {
		Minecraft minecraft = Minecraft.getInstance();
		ItemStack stack = new ItemStack(armor.getItem());
		stack.set(DataComponents.ITEM_MODEL, SeraphicRelics.id(ornament.model));
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, armor.hasFoil());
		// Never shared: the game draws later and still reads the model from here.
		ItemStackRenderState item = new ItemStackRenderState();
		minecraft.getItemModelResolver().updateForTopItem(item, stack, ItemDisplayContext.NONE, minecraft.level, null, 0);

		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		part.translateAndRotate(pose);
		pose.translate(ornament.x / 16, ornament.y / 16, ornament.z / 16);
		pose.mulPose(Axis.ZP.rotationDegrees(180));
		item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
	}
}
