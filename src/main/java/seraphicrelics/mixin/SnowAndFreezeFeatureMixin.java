package seraphicrelics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import seraphicrelics.sky.Sky;

/** High in the air it is cold: new worlds would hide the floors of the sky sanctuary under snow. Snow that falls later stays. */
@Mixin(SnowAndFreezeFeature.class)
public abstract class SnowAndFreezeFeatureMixin {
	@WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean seraphicrelics$noSnow(Biome biome, LevelReader level, BlockPos pos, Operation<Boolean> original) {
		return original.call(biome, level, pos) && !Sky.isOnIsland(level, pos);
	}

	@WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z"))
	private boolean seraphicrelics$noIce(Biome biome, LevelReader level, BlockPos pos, boolean mustBeAtEdge, Operation<Boolean> original) {
		return original.call(biome, level, pos, mustBeAtEdge) && !Sky.isOnIsland(level, pos);
	}
}
