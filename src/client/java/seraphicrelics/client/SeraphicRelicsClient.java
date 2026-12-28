package seraphicrelics.client;

import seraphicrelics.SeraphicRelics;
import seraphicrelics.citadel.Citadel;
import seraphicrelics.sky.Sky;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.BreezeRenderer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.EvokerRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;

public class SeraphicRelicsClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		RangeSelectItemModelProperties.ID_MAPPER.put(SeraphicRelics.id("sharpness"), SharpnessProperty.MAP_CODEC);
		EntityRenderers.register(SeraphicRelics.SUN_BEAM, SunBeamRenderer::new);
		EntityRenderers.register(Citadel.BOSS, EvokerRenderer::new);
		EntityRenderers.register(Sky.BOSS, BreezeRenderer::new);
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> addSeraphLayer(renderer, helper));
	}

	/** Players, armor stands, zombies: everyone who can wear armor on a humanoid body. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void addSeraphLayer(LivingEntityRenderer renderer, LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper helper) {
		if (renderer.getModel() instanceof HumanoidModel) {
			helper.register(new SeraphArmorLayer(renderer));
		}
	}
}
