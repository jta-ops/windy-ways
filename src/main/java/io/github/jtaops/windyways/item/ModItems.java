package io.github.jtaops.windyways.item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;

import io.github.jtaops.windyways.WindyWays;
import io.github.jtaops.windyways.block.ModBlocks;

public final class ModItems {
	/** Worn on the head: shows which way the wind is blowing and where walls block it. */
	public static final Item WIND_GOGGLES = register("wind_goggles", Item::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.HEAD));
	/** Worn on the head: shows how warm or cold the ground around you is. */
	public static final Item TEMPERATURE_GOGGLES = register("temperature_goggles", Item::new, new Item.Properties().stacksTo(1).equippable(EquipmentSlot.HEAD));
	/** Left by fire. Fertilises plants like bone meal. */
	public static final Item ASH = register("ash", AshItem::new, new Item.Properties());

	public static final Item WEATHER_VANE = blockItem("weather_vane", ModBlocks.WEATHER_VANE);
	public static final Item LEAF_PILE = blockItem("leaf_pile", ModBlocks.LEAF_PILE);
	public static final Item BRITTLE_ICE = blockItem("brittle_ice", ModBlocks.BRITTLE_ICE);
	public static final Item BURNED_GROUND = blockItem("burned_ground", ModBlocks.BURNED_GROUND);
	private static final List<Item> CHARRED = new ArrayList<>();

	public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB, WindyWays.id("windy_ways"));

	static {
		for (Block block : ModBlocks.charredBlocks()) {
			CHARRED.add(blockItem(BuiltInRegistries.BLOCK.getKey(block).getPath(), block));
		}
	}

	private ModItems() {
	}

	public static void init() {
		// Crumbling leaves and trickles are deliberately left out: they only exist as a passing stage of the weather.
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.windyways"))
				.icon(() -> new ItemStack(WIND_GOGGLES))
				.displayItems((context, entries) -> {
					entries.accept(WIND_GOGGLES);
					entries.accept(TEMPERATURE_GOGGLES);
					entries.accept(WEATHER_VANE);
					entries.accept(ASH);
					entries.accept(LEAF_PILE);
					entries.accept(BRITTLE_ICE);
					entries.accept(BURNED_GROUND);

					for (Item charred : CHARRED) {
						entries.accept(charred);
					}
				})
				.build());
	}

	public static boolean isWearing(LivingEntity entity, Item goggles) {
		return entity.getItemBySlot(EquipmentSlot.HEAD).is(goggles);
	}

	private static Item blockItem(String name, Block block) {
		return register(name, properties -> new BlockItem(block, properties), new Item.Properties().useBlockDescriptionPrefix());
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		Identifier id = WindyWays.id(name);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}
}
