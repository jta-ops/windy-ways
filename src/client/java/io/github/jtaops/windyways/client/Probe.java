package io.github.jtaops.windyways.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Temporary: finds which redraw methods exist. Each line that fails to compile names a method that does not. */
final class Probe {
	static void probe(Minecraft client, ClientLevel level, LevelRenderer renderer, BlockPos pos, BlockState state) {
		renderer.setBlocksDirty(0, 0, 0, 1, 1, 1);
		renderer.setSectionDirty(0, 0, 0);
		renderer.setSectionDirtyWithNeighbors(0, 0, 0);
		renderer.setSectionRangeDirty(0, 0, 0, 1, 1, 1);
		renderer.setBlockDirty(pos, state, state);
		renderer.needsUpdate();
		renderer.invalidateCompiledGeometry();
		renderer.resetSectionRenderers();
		renderer.onChunkReadyToRender(null);
		level.setSectionDirtyWithNeighbors(0, 0, 0);
		level.setSectionRangeDirty(0, 0, 0, 1, 1, 1);
		level.setBlocksDirty(pos, state, state);
		level.clearTintCaches();
		client.levelRenderer.resetSampler();
		client.reloadResourcePacks();
		client.levelRenderer.onResourceManagerReload(null);
	}
}
