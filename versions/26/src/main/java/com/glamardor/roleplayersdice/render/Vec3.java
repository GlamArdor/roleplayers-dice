package com.glamardor.roleplayersdice.render;

/**
 * A point in three dimensions, and the handful of operations the die needs.
 *
 * <p>Written out rather than borrowed from the game or from JOML: the whole point of this mod is to
 * be one jar across a wide span of Minecraft versions, and the fewer of their moving parts it
 * touches, the wider that span is. Vector arithmetic is not where a version boundary should be.
 */
public record Vec3(float x, float y, float z) {

	public Vec3 plus(Vec3 other) {
		return new Vec3(x + other.x, y + other.y, z + other.z);
	}

	public Vec3 minus(Vec3 other) {
		return new Vec3(x - other.x, y - other.y, z - other.z);
	}

	public Vec3 times(float scalar) {
		return new Vec3(x * scalar, y * scalar, z * scalar);
	}

	public float dot(Vec3 other) {
		return x * other.x + y * other.y + z * other.z;
	}

	public Vec3 cross(Vec3 other) {
		return new Vec3(
				y * other.z - z * other.y,
				z * other.x - x * other.z,
				x * other.y - y * other.x);
	}

	public float length() {
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	public Vec3 normalized() {
		float length = length();
		return length < 1.0e-6f ? new Vec3(0.0f, 0.0f, 1.0f) : times(1.0f / length);
	}
}
