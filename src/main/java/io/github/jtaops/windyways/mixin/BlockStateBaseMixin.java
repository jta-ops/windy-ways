package io.github.jtaops.windyways.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.season.WinterDormancy;

@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Shadow
	protected abstract BlockState asState();

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void windyways$skipGrowthInWinter(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (WinterDormancy.isDormant(level, this.asState())) {
			info.cancel();
		}
	}
}
