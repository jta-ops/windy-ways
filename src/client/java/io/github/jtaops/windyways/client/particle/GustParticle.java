package io.github.jtaops.windyways.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;

/** A pale streak of moving air. It travels with the wind, fades in and out, and shows where the wind is and is not. */
public class GustParticle extends SingleQuadParticle {
	private final float peakAlpha;

	public GustParticle(ClientLevel level, double x, double y, double z, double velocityX, double velocityY, double velocityZ, TextureAtlasSprite sprite, RandomSource random) {
		super(level, x, y, z, velocityX, velocityY, velocityZ, sprite);
		this.xd = velocityX;
		this.yd = velocityY;
		this.zd = velocityZ;
		this.quadSize = 0.3f + random.nextFloat() * 0.25f;
		this.lifetime = 30 + random.nextInt(25);
		this.hasPhysics = false;
		this.gravity = 0.0f;
		this.peakAlpha = 0.45f + random.nextFloat() * 0.3f;
		this.alpha = 0.0f;
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}

	@Override
	public void tick() {
		this.xo = this.x;
		this.yo = this.y;
		this.zo = this.z;

		if (this.age++ >= this.lifetime) {
			remove();
			return;
		}

		this.alpha = this.peakAlpha * (float) Math.sin(Math.PI * this.age / this.lifetime);
		this.x += this.xd;
		this.y += this.yd;
		this.z += this.zd;

		LocalPlayer player = Minecraft.getInstance().player;

		if (player == null || player.distanceToSqr(this.x, this.y, this.z) > LeafParticle.VIEW_RANGE * LeafParticle.VIEW_RANGE) {
			remove();
		}
	}
}
