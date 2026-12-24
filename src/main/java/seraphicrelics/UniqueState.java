package seraphicrelics;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Remembers whether a unique item has already been crafted in this world. */
public class UniqueState extends SavedData {
	public static final Codec<UniqueState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.optionalFieldOf("crafted", false).forGetter(s -> s.crafted),
			Codec.STRING.optionalFieldOf("crafted_by", "").forGetter(s -> s.craftedBy)
	).apply(i, UniqueState::new));

	private boolean crafted;
	private String craftedBy;

	public UniqueState() {
		this(false, "");
	}

	private UniqueState(boolean crafted, String craftedBy) {
		this.crafted = crafted;
		this.craftedBy = craftedBy;
	}

	static SavedDataType<UniqueState> type(String name) {
		return new SavedDataType<>(name, UniqueState::new, CODEC, null);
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
