package io.github.jtaops.windyways.client.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.RandomSource;

import io.github.jtaops.windyways.client.ClientWeather;
import io.github.jtaops.windyways.climate.Climate;

/**
 * A loose leaf. It is carried by the wind rather than just falling: in a light breeze it drifts down at a slant, and
 * in a storm it flies almost flat. It lasts until it touches the ground or is 30 blocks from the player, so leaves
 * never hang in the air or blink out in front of you.
 */
public class LeafParticle extends SingleQuadParticle {
	/** Leaves are gone once they are this far from the player. */
	public static final double VIEW_RANGE = 30.0;
	private static final int[] COLORS = {0xD9772B, 0xC8452A, 0xE2A93B, 0xB5651D, 0xD95B2B, 0xC79A3A, 0x9A6A2C};

	private final float spin;
	private final double sink;

	public LeafParticle(ClientLevel level, double x, double y, double z, double velocityX, double velocityY, double velocityZ, TextureAtlasSprite sprite, RandomSource random) {
		super(level, x, y, z, velocityX, velocityY, velocityZ, sprite);
		this.xd = velocityX;
		this.yd = velocityY;
		this.zd = velocityZ;
		this.quadSize = 0.07f + random.nextFloat() * 0.05f;
		this.lifetime = 1200;
		this.hasPhysics = true;
		this.gravity = 0.0f;
		this.spin = (random.nextFloat() - 0.5f) * 0.5f;
		this.sink = 0.035 + random.nextDouble() * 0.03;
		this.roll = random.nextFloat() * 6.28f;
		this.oRoll = this.roll;

		int color = COLORS[random.nextInt(COLORS.length)];
		setColor(((color >> 16) & 0xFF) / 255.0f, ((color >> 8) & 0xFF) / 255.0f, (color & 0xFF) / 255.0f);
	}

	@Override
	protected Layer getLayer() {
		return Layer.OPAQUE;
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

		Climate climate = ClientWeather.climate();
		double speed = climate == null ? 0.0 : Math.min(0.9, 0.04 + climate.windStrength() * 0.22);
		double windX = climate == null ? 0.0 : climate.windX() * speed;
		double windZ = climate == null ? 0.0 : climate.windZ() * speed;

		// The leaf is pulled up to the wind's speed, and sinks at its own steady rate.
		this.xd += (windX - this.xd) * 0.12;
		this.zd += (windZ - this.zd) * 0.12;
		this.yd += (-this.sink - this.yd) * 0.1;
		this.oRoll = this.roll;
		this.roll += this.spin * (float) (0.4 + speed * 3.0);

		move(this.xd, this.yd, this.zd);

		LocalPlayer player = Minecraft.getInstance().player;

		if (this.onGround || player == null || player.distanceToSqr(this.x, this.y, this.z) > VIEW_RANGE * VIEW_RANGE) {
			remove();
		}
	}
}
