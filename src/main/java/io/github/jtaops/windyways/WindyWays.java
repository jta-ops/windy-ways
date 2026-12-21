package io.github.jtaops.windyways;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.item.ModItems;
import io.github.jtaops.windyways.particle.ModParticles;
import io.github.jtaops.windyways.season.SeasonCommand;
import io.github.jtaops.windyways.season.Seasons;
import io.github.jtaops.windyways.settings.Settings;
import io.github.jtaops.windyways.world.WorldSim;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class WindyWays implements ModInitializer {
	public static final String MOD_ID = "windyways";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModBlocks.init();
		ModItems.init();
		ModParticles.init();
		Seasons.init();
		SeasonCommand.init();
		Settings.init();
		WorldSim.init();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
