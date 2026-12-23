package lifestealergg;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public class LifestealerState extends SavedData {
	public static final Codec<LifestealerState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("crafted", false).forGetter(s -> s.crafted),
			Codec.STRING.optionalFieldOf("crafted_by", "").forGetter(s -> s.craftedBy)
	).apply(i, LifestealerState::new));

	public static final SavedDataType<LifestealerState> TYPE =
			new SavedDataType<>("lifestealer", LifestealerState::new, CODEC, null);

	private boolean crafted;
	private String craftedBy;

	public LifestealerState() {
		this(false, "");
	}

	private LifestealerState(boolean crafted, String craftedBy) {
		this.crafted = crafted;
		this.craftedBy = craftedBy;
	}

	public static LifestealerState get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public boolean isCrafted() {
		return crafted;
	}

	public String craftedBy() {
		return craftedBy;
	}

	public void markCrafted(String by) {
		crafted = true;
		craftedBy = by;
		setDirty();
	}

	public void reset() {
		crafted = false;
		craftedBy = "";
		setDirty();
	}
}
