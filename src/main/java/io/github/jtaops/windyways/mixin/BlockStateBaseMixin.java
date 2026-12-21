package io.github.jtaops.windyways.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.season.WinterDormancy;
import io.github.jtaops.windyways.world.Growth;
import io.github.jtaops.windyways.world.WorldSim;

/** Random ticks are how plants grow, so this is where the seasons speed growth up, slow it down or stop it. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
	@Unique
	private static final ThreadLocal<Boolean> WINDYWAYS_EXTRA_TICK = ThreadLocal.withInitial(() -> false);

	@Shadow
	protected abstract BlockState asState();

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void windyways$slowGrowth(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		BlockState state = this.asState();

		if (!state.is(WinterDormancy.SEASONAL_GROWTH)) {
			return;
		}

		Climate climate = WorldSim.climate(level);

		if (climate == null) {
			return;
		}

		float factor = Growth.factor(level, pos, state, climate);

		if (factor < 1.0f && random.nextFloat() >= factor) {
			info.cancel();
		}
	}

	@Inject(method = "randomTick", at = @At("TAIL"))
	private void windyways$boostGrowth(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		BlockState state = this.asState();

		if (WINDYWAYS_EXTRA_TICK.get() || !state.is(WinterDormancy.SEASONAL_GROWTH)) {
			return;
		}

		Climate climate = WorldSim.climate(level);

		if (climate == null) {
			return;
		}

		float extra = Growth.factor(level, pos, state, climate) - 1.0f;
		WINDYWAYS_EXTRA_TICK.set(true);

		try {
			// A factor of 2.5 means one certain extra tick and a 50% chance of another.
			while (extra > 0.0f) {
				BlockState current = level.getBlockState(pos);

				if (!current.is(WinterDormancy.SEASONAL_GROWTH)) {
					break;
				}

				if (random.nextFloat() < extra) {
					current.randomTick(level, pos, random);
				}

				extra -= 1.0f;
			}
		} finally {
			WINDYWAYS_EXTRA_TICK.set(false);
		}
	}
}
