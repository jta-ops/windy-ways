package io.github.jtaops.windyways.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;

import io.github.jtaops.windyways.climate.SeasonalClimate;

@Mixin(Biome.class)
public abstract class BiomeMixin {
	@Inject(method = "coldEnoughToSnow", at = @At("HEAD"), cancellable = true)
	private void windyways$snowInWinter(BlockPos pos, int seaLevel, CallbackInfoReturnable<Boolean> info) {
		if (SeasonalClimate.makesSnow((Biome) (Object) this, pos.getY())) {
			info.setReturnValue(true);
		}
	}
}
