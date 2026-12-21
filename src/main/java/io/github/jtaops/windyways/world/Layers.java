package io.github.jtaops.windyways.world;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;

import io.github.jtaops.windyways.block.LeafPileBlock;
import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Shelter;

/**
 * Shared physics for anything that lies on the ground in layers: snow and leaf piles. Depths and heights are
 * measured in layers, eight to a block.
 */
public final class Layers {
	public static final int PER_BLOCK = 8;

	/**
	 * @param layer     the 1–8 layer block
	 * @param property  its layer count property
	 * @param full      a solid block that counts as eight layers (snow blocks), or {@code null}
	 * @param heightmap which heightmap finds the ground for this material
	 * @param maxDepth  the deepest this material may ever lie, in layers
	 */
	public record Kind(Block layer, IntegerProperty property, @Nullable Block full, Heightmap.Types heightmap, int maxDepth) {
		boolean isLayer(BlockState state) {
			return state.is(layer);
		}

		boolean isFull(BlockState state) {
			return full != null && state.is(full);
		}

		boolean isPart(BlockState state) {
			return isLayer(state) || isFull(state);
		}
	}

	/** Snow settles on top of everything, tree canopies included. */
	public static final Kind SNOW = new Kind(Blocks.SNOW, SnowLayerBlock.LAYERS, Blocks.SNOW_BLOCK, Heightmap.Types.MOTION_BLOCKING, 3 * PER_BLOCK);
	/** Leaves fall through the canopy to the ground. A leaf pile is never more than one block deep. */
	public static final Kind LEAVES = new Kind(ModBlocks.LEAF_PILE, LeafPileBlock.LAYERS, null, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, PER_BLOCK);

	private Layers() {
	}

	/** Y of the first open block above this column's surface, where the next layer block would go. */
	public static int surfaceY(LevelReader level, Kind kind, int x, int z) {
		int y = level.getHeight(kind.heightmap(), x, z);
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y, z);

		if (kind == LEAVES) {
			// Fall through bare and crumbling canopy that the heightmap still counts as solid.
			for (int i = 0; i < 48 && y > level.getMinY(); i++) {
				BlockState below = level.getBlockState(cursor.set(x, y - 1, z));

				if (below.isAir() || Shelter.isLeafy(below)) {
					y--;
				} else {
					break;
				}
			}
		}

		return stepOver(level, kind, x, y, z);
	}

	/**
	 * Heightmaps do not count every block (thin layers and this mod's own blocks are missed), so from the heightmap's
	 * answer keep stepping up while there is still something solid, or more of this material, in the way.
	 */
	private static int stepOver(LevelReader level, @Nullable Kind kind, int x, int y, int z) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int i = 0; i < 6; i++) {
			BlockState state = level.getBlockState(cursor.set(x, y, z));
			boolean part = kind != null && kind.isPart(state);
			boolean solid = !state.isAir() && state.getFluidState().isEmpty() && !Shelter.isLeafy(state) && state.isCollisionShapeFullBlock(level, cursor);

			if (!part && !solid) {
				break;
			}

			y++;
		}

		return y;
	}

	/** Y of the first open block above the ground itself: under the trees, on top of any solid block. */
	public static int groundY(LevelReader level, int x, int z) {
		return stepOver(level, null, x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	/** Total depth of this material on the column, in layers. */
	public static int depth(LevelReader level, Kind kind, int x, int z) {
		return depthBelow(level, kind, x, surfaceY(level, kind, x, z), z);
	}

	private static int depthBelow(LevelReader level, Kind kind, int x, int surfaceY, int z) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		int depth = 0;

		for (int y = surfaceY - 1; y > surfaceY - 6; y--) {
			BlockState state = level.getBlockState(cursor.set(x, y, z));

			if (kind.isLayer(state)) {
				depth += state.getValue(kind.property());
			} else if (kind.isFull(state)) {
				depth += PER_BLOCK;
			} else {
				break;
			}
		}

		return depth;
	}

	/** Height of the column's surface in layers, counting a partly filled top block by its layers. */
	public static int height(LevelReader level, Kind kind, int x, int z) {
		int y = surfaceY(level, kind, x, z);
		BlockState top = level.getBlockState(new BlockPos(x, y - 1, z));

		if (kind.isLayer(top)) {
			return (y - 1) * PER_BLOCK + top.getValue(kind.property());
		}

		return y * PER_BLOCK;
	}

	/** Adds one layer to the top of the column. Returns false if nothing can rest there. */
	public static boolean add(ServerLevel level, Kind kind, int x, int z) {
		return addAt(level, kind, new BlockPos(x, surfaceY(level, kind, x, z), z));
	}

	/**
	 * Adds one layer at {@code pos}, which must be the first open block above the surface: tops up a partial layer
	 * block underneath, or starts a new one.
	 */
	public static boolean addAt(ServerLevel level, Kind kind, BlockPos pos) {
		BlockPos belowPos = pos.below();
		BlockState below = level.getBlockState(belowPos);

		if (kind.isLayer(below) && below.getValue(kind.property()) < PER_BLOCK) {
			level.setBlockAndUpdate(belowPos, below.setValue(kind.property(), below.getValue(kind.property()) + 1));
			return true;
		}

		if (depthBelow(level, kind, pos.getX(), pos.getY(), pos.getZ()) >= kind.maxDepth()) {
			return false;
		}

		BlockState here = level.getBlockState(pos);
		BlockState fresh = kind.layer().defaultBlockState();
		// Snow buries small flowers as it buries grass.
		boolean open = here.isAir() || here.canBeReplaced() || (kind == SNOW && here.is(BlockTags.SMALL_FLOWERS));

		if (open && here.getFluidState().isEmpty() && !kind.isPart(here) && fresh.canSurvive(level, pos)) {
			level.setBlockAndUpdate(pos, fresh);
			return true;
		}

		return false;
	}

	/** Drops a layer from {@code start} straight down until it lands, then adds it there. */
	public static boolean dropFrom(ServerLevel level, Kind kind, BlockPos start) {
		BlockPos.MutableBlockPos cursor = start.mutable();

		// Starting inside an existing pile: land on top of it.
		for (int i = 0; i < 4 && kind.isPart(level.getBlockState(cursor)); i++) {
			cursor.move(Direction.UP);
		}

		for (int i = 0; i < 48 && cursor.getY() > level.getMinY(); i++) {
			BlockState below = level.getBlockState(cursor.below());

			if (kind.isPart(below) || below.isFaceSturdy(level, cursor.below(), Direction.UP)) {
				return addAt(level, kind, cursor.immutable());
			}

			if (!below.getFluidState().isEmpty()) {
				return false;
			}

			cursor.move(Direction.DOWN);
		}

		return false;
	}

	/** Takes one layer off the top of the column. Returns false if there is none. */
	public static boolean remove(ServerLevel level, Kind kind, int x, int z) {
		BlockPos top = new BlockPos(x, surfaceY(level, kind, x, z) - 1, z);
		BlockState state = level.getBlockState(top);

		if (kind.isLayer(state)) {
			int layers = state.getValue(kind.property());
			level.setBlockAndUpdate(top, layers > 1 ? state.setValue(kind.property(), layers - 1) : Blocks.AIR.defaultBlockState());
			return true;
		}

		if (kind.isFull(state)) {
			level.setBlockAndUpdate(top, kind.layer().defaultBlockState().setValue(kind.property(), PER_BLOCK - 1));
			return true;
		}

		return false;
	}

	private static final int MAX_CARRY = 6;

	/**
	 * Lets the wind move one layer. Material is picked up from columns the wind can reach, carried downwind, and set
	 * down where the wind stops: against the face of a wall, or in the still air behind one. Nothing passes through.
	 *
	 * @return the column the layer landed on, or {@code null} if nothing moved
	 */
	public static @Nullable BlockPos drift(ServerLevel level, Kind kind, int x, int z, Climate climate) {
		int sourceY = surfaceY(level, kind, x, z);

		if (depthBelow(level, kind, x, sourceY, z) == 0) {
			return null;
		}

		int stepX = climate.stepX();
		int stepZ = climate.stepZ();
		BlockPos source = new BlockPos(x, sourceY - 1, z);

		if (Shelter.isSheltered(level, source, stepX, stepZ, Shelter.WIND_SHADOW)) {
			return null;
		}

		int cx = x;
		int cz = z;
		int travelY = sourceY;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int i = 0; i < MAX_CARRY; i++) {
			int nx = cx + stepX;
			int nz = cz + stepZ;

			if (!level.isLoaded(cursor.set(nx, travelY, nz))) {
				break;
			}

			int nextY = surfaceY(level, kind, nx, nz);

			// A single block's rise is blown over. Anything taller is a wall, and what is carried stops in front of it.
			if (nextY > travelY + 1) {
				break;
			}

			cx = nx;
			cz = nz;
			travelY = nextY;

			// Past a wall, in its wind shadow: the wind drops what it carries.
			if (Shelter.isSheltered(level, cursor.set(cx, travelY, cz), stepX, stepZ, Shelter.WIND_SHADOW)) {
				break;
			}
		}

		if (cx == x && cz == z) {
			return null;
		}

		if (depth(level, kind, cx, cz) >= kind.maxDepth() || !remove(level, kind, x, z)) {
			return null;
		}

		if (!add(level, kind, cx, cz)) {
			// Nowhere to land (water, for instance): the layer is simply blown away.
			return null;
		}

		return new BlockPos(cx, travelY, cz);
	}
}
