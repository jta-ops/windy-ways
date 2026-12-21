package io.github.jtaops.windyways.particle;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;

import io.github.jtaops.windyways.WindyWays;

/** The mod's own particles. How they look and move is client code; this only gives them their names. */
public final class ModParticles {
	/** A loose leaf carried on the wind. It flies until it lands or leaves the player's sight. */
	public static final SimpleParticleType LEAF = Registry.register(BuiltInRegistries.PARTICLE_TYPE, WindyWays.id("leaf"), FabricParticleTypes.simple());
	/** A streak of moving air, drawn so the wind itself can be seen. */
	public static final SimpleParticleType GUST = Registry.register(BuiltInRegistries.PARTICLE_TYPE, WindyWays.id("gust"), FabricParticleTypes.simple());

	private ModParticles() {
	}

	public static void init() {
	}
}
