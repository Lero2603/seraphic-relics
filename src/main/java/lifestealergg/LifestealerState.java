package lifestealergg;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remembers whether a unique sword has already been crafted in this world. */
public class LifestealerState extends SavedData {
	public static final Codec<LifestealerState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("crafted", false).forGetter(s -> s.crafted),
			Codec.STRING.optionalFieldOf("crafted_by", "").forGetter(s -> s.craftedBy)
	).apply(i, LifestealerState::new));

	private boolean crafted;
	private String craftedBy;

	public LifestealerState() {
		this(false, "");
	}

	private LifestealerState(boolean crafted, String craftedBy) {
		this.crafted = crafted;
		this.craftedBy = craftedBy;
	}

	static SavedDataType<LifestealerState> type(String name) {
		return new SavedDataType<>(name, LifestealerState::new, CODEC, null);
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
