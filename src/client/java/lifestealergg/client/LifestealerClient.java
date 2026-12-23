package lifestealergg.client;

import lifestealergg.Lifestealer;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;

public class LifestealerClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		RangeSelectItemModelProperties.ID_MAPPER.put(Lifestealer.id("sharpness"), SharpnessProperty.MAP_CODEC);
	}
}
