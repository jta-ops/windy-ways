package io.github.jtaops.windyways.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.season.Seasons;
import io.github.jtaops.windyways.world.Wildfire;

/** Every fire that appears, however it was lit, is offered to the wildfire system. */
@Mixin(BaseFireBlock.class)
public abstract class BaseFireBlockMixin {
	@Inject(method = "onPlace", at = @At("TAIL"))
	private void windyways$joinWildfire(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston, CallbackInfo info) {
		if (level instanceof ServerLevel serverLevel && Seasons.hasSeasons(serverLevel)) {
			Wildfire.adopt(serverLevel, pos);
		}
	}
}
