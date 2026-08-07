package com.glamardor.roleplayersdice.render;

import java.util.Random;

/**
 * A rotation, as a unit quaternion.
 *
 * <p>Quaternions rather than angles because the throw has to end somewhere exact – one particular
 * face square on to the camera – and getting there from wherever the tumble happens to be is a
 * shortest-arc interpolation between two orientations, which is the one thing Euler angles cannot
 * do without flipping over on the way.
 */
public record Quat(float w, float x, float y, float z) {

	public static final Quat IDENTITY = new Quat(1.0f, 0.0f, 0.0f, 0.0f);

	public static Quat axisAngle(Vec3 axis, float radians) {
		Vec3 unit = axis.normalized();
		float half = radians * 0.5f;
		float sin = (float) Math.sin(half);
		return new Quat((float) Math.cos(half), unit.x() * sin, unit.y() * sin, unit.z() * sin);
	}

	/** {@code this} applied after {@code other}. */
	public Quat times(Quat other) {
		return new Quat(
				w * other.w - x * other.x - y * other.y - z * other.z,
				w * other.x + x * other.w + y * other.z - z * other.y,
				w * other.y - x * other.z + y * other.w + z * other.x,
				w * other.z + x * other.y - y * other.x + z * other.w).normalized();
	}

	public Vec3 rotate(Vec3 point) {
		// v + 2q_v × (q_v × v + w·v) – the usual expansion, without building a matrix for it.
		Vec3 axis = new Vec3(x, y, z);
		Vec3 t = axis.cross(point).times(2.0f);
		return point.plus(t.times(w)).plus(axis.cross(t));
	}

	public Quat normalized() {
		float length = (float) Math.sqrt(w * w + x * x + y * y + z * z);
		if (length < 1.0e-6f) {
			return IDENTITY;
		}
		return new Quat(w / length, x / length, y / length, z / length);
	}

	public Quat conjugate() {
		return new Quat(w, -x, -y, -z);
	}

	/** Shortest-arc interpolation, which is what makes a die settle rather than unwind. */
	public static Quat slerp(Quat from, Quat to, float t) {
		float cos = from.w * to.w + from.x * to.x + from.y * to.y + from.z * to.z;
		Quat end = to;
		if (cos < 0.0f) {
			// Same rotation, opposite sign: taking it as written would go the long way round.
			end = new Quat(-to.w, -to.x, -to.y, -to.z);
			cos = -cos;
		}
		if (cos > 0.9995f) {
			return new Quat(
					from.w + (end.w - from.w) * t,
					from.x + (end.x - from.x) * t,
					from.y + (end.y - from.y) * t,
					from.z + (end.z - from.z) * t).normalized();
		}
		float angle = (float) Math.acos(cos);
		float sin = (float) Math.sin(angle);
		float a = (float) Math.sin((1.0f - t) * angle) / sin;
		float b = (float) Math.sin(t * angle) / sin;
		return new Quat(
				from.w * a + end.w * b,
				from.x * a + end.x * b,
				from.y * a + end.y * b,
				from.z * a + end.z * b).normalized();
	}

	/** The rotation that brings {@code from} onto {@code to}. */
	public static Quat between(Vec3 from, Vec3 to) {
		Vec3 a = from.normalized();
		Vec3 b = to.normalized();
		float dot = a.dot(b);
		if (dot > 0.99999f) {
			return IDENTITY;
		}
		if (dot < -0.99999f) {
			// Exactly opposite: any perpendicular axis will do, so pick one that cannot be parallel.
			Vec3 axis = Math.abs(a.x()) < 0.9f
					? new Vec3(1.0f, 0.0f, 0.0f).cross(a)
					: new Vec3(0.0f, 1.0f, 0.0f).cross(a);
			return axisAngle(axis, (float) Math.PI);
		}
		Vec3 axis = a.cross(b);
		return new Quat(1.0f + dot, axis.x(), axis.y(), axis.z()).normalized();
	}

	public static Quat random(Random random) {
		// Shoemake's method: uniform over the sphere of orientations, so no starting pose is favoured.
		float u1 = random.nextFloat();
		float u2 = random.nextFloat();
		float u3 = random.nextFloat();
		float r1 = (float) Math.sqrt(1.0f - u1);
		float r2 = (float) Math.sqrt(u1);
		float t1 = (float) (2.0 * Math.PI * u2);
		float t2 = (float) (2.0 * Math.PI * u3);
		return new Quat(r2 * (float) Math.cos(t2), r1 * (float) Math.sin(t1),
				r1 * (float) Math.cos(t1), r2 * (float) Math.sin(t2)).normalized();
	}
}
