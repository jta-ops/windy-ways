package io.github.jtaops.windyways.block;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

import io.github.jtaops.windyways.WindyWays;

public final class ModBlocks {
	public static final Block THIN_ICE = register("thin_ice", ThinIceBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.ICE).noLootTable());
	public static final Block LEAF_PILE = register("leaf_pile", LeafPileBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES).noLootTable().replaceable());
	public static final Block PUDDLE = register("puddle", PuddleBlock::new, BlockBehaviour.Properties.of().noCollision().noOcclusion().replaceable().instabreak().noLootTable());
	public static final Block BURNED_GROUND = register("burned_ground", Block::new, BlockBehaviour.Properties.ofFullCopy(Blocks.COARSE_DIRT));

	/** Vanilla leaves → their crumbling twin. Every kind of leaves in the game has one. */
	private static final Map<Block, CrumblingLeavesBlock> CRUMBLING = new LinkedHashMap<>();

	/** Leaves that drop in fall. Evergreens and tropical trees only lose leaves in windstorms. */
	public static final TagKey<Block> DECIDUOUS_LEAVES = TagKey.create(Registries.BLOCK, WindyWays.id("deciduous_leaves"));
	/** Roofing that gives way under a full eight layers of snow. */
	public static final TagKey<Block> WEAK_ROOFS = TagKey.create(Registries.BLOCK, WindyWays.id("weak_roofs"));
	/** Ground a wildfire can run across. */
	public static final TagKey<Block> WILDFIRE_FUEL = TagKey.create(Registries.BLOCK, WindyWays.id("wildfire_fuel"));

	static {
		crumbling("oak", Blocks.OAK_LEAVES);
		crumbling("spruce", Blocks.SPRUCE_LEAVES);
		crumbling("birch", Blocks.BIRCH_LEAVES);
		crumbling("jungle", Blocks.JUNGLE_LEAVES);
		crumbling("acacia", Blocks.ACACIA_LEAVES);
		crumbling("dark_oak", Blocks.DARK_OAK_LEAVES);
		crumbling("mangrove", Blocks.MANGROVE_LEAVES);
		crumbling("cherry", Blocks.CHERRY_LEAVES);
		crumbling("pale_oak", Blocks.PALE_OAK_LEAVES);
		crumbling("azalea", Blocks.AZALEA_LEAVES);
		crumbling("flowering_azalea", Blocks.FLOWERING_AZALEA_LEAVES);
	}

	private ModBlocks() {
	}

	public static void init() {
		// Loading the class registers everything.
	}

	public static @Nullable CrumblingLeavesBlock crumblingFor(Block leaves) {
		return CRUMBLING.get(leaves);
	}

	public static Iterable<CrumblingLeavesBlock> crumblingLeaves() {
		return CRUMBLING.values();
	}

	public static Iterable<Block> leavesWithCrumblingTwin() {
		return CRUMBLING.keySet();
	}

	private static void crumbling(String wood, Block leaves) {
		CrumblingLeavesBlock block = register("crumbling_" + wood + "_leaves", properties -> new CrumblingLeavesBlock(leaves, properties), BlockBehaviour.Properties.ofFullCopy(leaves).noLootTable());
		CRUMBLING.put(leaves, block);
	}

	private static <T extends Block> T register(String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties properties) {
		Identifier id = WindyWays.id(name);
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}
}
