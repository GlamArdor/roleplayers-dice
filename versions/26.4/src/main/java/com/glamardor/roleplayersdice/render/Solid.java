package com.glamardor.roleplayersdice.render;

import com.glamardor.roleplayersdice.config.DiceShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The five dice, as geometry.
 *
 * <p>Only the corners are written down. Which corners make up which face is worked out from the
 * face directions, because a hand-written index list for a dodecahedron is sixty numbers that have
 * to be in the right order and stay in it, and one transposed pair produces a solid that looks
 * almost right and is wrong in a way nobody can see until it turns.
 *
 * <p>The trick that makes this cheap: for a regular solid, the corners of a face are exactly the
 * corners furthest along that face's own direction. Sorting them by the angle they make around that
 * direction then puts them in order round the rim.
 */
public final class Solid {

	private static final float PHI = (1.0f + (float) Math.sqrt(5.0)) * 0.5f;
	private static final Map<DiceShape, Solid> CACHE = new EnumMap<>(DiceShape.class);

	private final Vec3[] vertices;
	private final int[][] faces;
	private final Vec3[] normals;
	private final Vec3[] centers;
	private final Vec3[] ups;
	private final Vec3[] rights;
	private final float[] inradii;

	private Solid(Vec3[] vertices, int[][] faces, Vec3[] normals, Vec3[] centers, Vec3[] ups,
			Vec3[] rights, float[] inradii) {
		this.vertices = vertices;
		this.faces = faces;
		this.normals = normals;
		this.centers = centers;
		this.ups = ups;
		this.rights = rights;
		this.inradii = inradii;
	}

	public int faceCount() {
		return faces.length;
	}

	public int[] face(int index) {
		return faces[index];
	}

	public Vec3 vertex(int index) {
		return vertices[index];
	}

	public Vec3 normal(int index) {
		return normals[index];
	}

	/** Where a number written on this face sits. */
	public Vec3 center(int index) {
		return centers[index];
	}

	/**
	 * Which way is up for a number engraved on this face.
	 *
	 * <p>Taken as the direction from the middle of the face's first edge towards its centre, which
	 * stands the number on an edge rather than on a corner. On a triangle that is the only reading
	 * anybody would call right way up; on a square it is the difference between a 6 and a 6 turned
	 * forty-five degrees.
	 */
	public Vec3 up(int index) {
		return ups[index];
	}

	/** The other axis of the face's own plane, so that up × right faces out of the die. */
	public Vec3 right(int index) {
		return rights[index];
	}

	/**
	 * Distance from the centre of the face to the middle of its nearest edge.
	 *
	 * <p>The largest circle that fits inside the face, which is what a number has to fit inside.
	 */
	public float inradius(int index) {
		return inradii[index];
	}

	public static synchronized Solid of(DiceShape shape) {
		return CACHE.computeIfAbsent(shape, Solid::build);
	}

	private static Solid build(DiceShape shape) {
		return switch (shape) {
			case D4 -> tetrahedron();
			case D6 -> cube();
			case D8 -> octahedron();
			case D12 -> dodecahedron();
			default -> icosahedron();
		};
	}

	// ── The five solids ──────────────────────────────────────────────────────

	private static Solid tetrahedron() {
		Vec3[] corners = {
				new Vec3(1.0f, 1.0f, 1.0f),
				new Vec3(1.0f, -1.0f, -1.0f),
				new Vec3(-1.0f, 1.0f, -1.0f),
				new Vec3(-1.0f, -1.0f, 1.0f),
		};
		// Each face sits opposite a corner, so the corners themselves, reversed, are the directions.
		Vec3[] directions = new Vec3[corners.length];
		for (int i = 0; i < corners.length; i++) {
			directions[i] = corners[i].times(-1.0f).normalized();
		}
		return assemble(corners, directions, 3);
	}

	private static Solid cube() {
		List<Vec3> corners = new ArrayList<>();
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				for (int sz = -1; sz <= 1; sz += 2) {
					corners.add(new Vec3(sx, sy, sz));
				}
			}
		}
		Vec3[] directions = {
				new Vec3(1.0f, 0.0f, 0.0f), new Vec3(-1.0f, 0.0f, 0.0f),
				new Vec3(0.0f, 1.0f, 0.0f), new Vec3(0.0f, -1.0f, 0.0f),
				new Vec3(0.0f, 0.0f, 1.0f), new Vec3(0.0f, 0.0f, -1.0f),
		};
		return assemble(corners.toArray(new Vec3[0]), directions, 4);
	}

	private static Solid octahedron() {
		Vec3[] corners = {
				new Vec3(1.0f, 0.0f, 0.0f), new Vec3(-1.0f, 0.0f, 0.0f),
				new Vec3(0.0f, 1.0f, 0.0f), new Vec3(0.0f, -1.0f, 0.0f),
				new Vec3(0.0f, 0.0f, 1.0f), new Vec3(0.0f, 0.0f, -1.0f),
		};
		List<Vec3> directions = new ArrayList<>();
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				for (int sz = -1; sz <= 1; sz += 2) {
					directions.add(new Vec3(sx, sy, sz).normalized());
				}
			}
		}
		return assemble(corners, directions.toArray(new Vec3[0]), 3);
	}

	private static Solid dodecahedron() {
		// Its faces point at the corners of an icosahedron, and the other way round: the two solids
		// are each other's duals, which is why both are built from the same two lists.
		return assemble(dodecahedronCorners(), icosahedronCorners(), 5);
	}

	private static Solid icosahedron() {
		return assemble(icosahedronCorners(), dodecahedronCorners(), 3);
	}

	private static Vec3[] icosahedronCorners() {
		List<Vec3> corners = new ArrayList<>();
		for (int sa = -1; sa <= 1; sa += 2) {
			for (int sb = -1; sb <= 1; sb += 2) {
				corners.add(new Vec3(0.0f, sa * 1.0f, sb * PHI).normalized());
				corners.add(new Vec3(sa * 1.0f, sb * PHI, 0.0f).normalized());
				corners.add(new Vec3(sa * PHI, 0.0f, sb * 1.0f).normalized());
			}
		}
		return corners.toArray(new Vec3[0]);
	}

	private static Vec3[] dodecahedronCorners() {
		List<Vec3> corners = new ArrayList<>();
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				for (int sz = -1; sz <= 1; sz += 2) {
					corners.add(new Vec3(sx, sy, sz).normalized());
				}
			}
		}
		// The axes of these three families are not the obvious ones. They are the dual of the
		// icosahedron written above – each of these points is the centre of one of its faces – and
		// getting the cycle wrong produces a dodecahedron that is correct in isolation and turned a
		// tenth of a turn against the solid it is supposed to describe.
		float inverse = 1.0f / PHI;
		for (int sa = -1; sa <= 1; sa += 2) {
			for (int sb = -1; sb <= 1; sb += 2) {
				corners.add(new Vec3(sa * inverse, 0.0f, sb * PHI).normalized());
				corners.add(new Vec3(0.0f, sa * PHI, sb * inverse).normalized());
				corners.add(new Vec3(sa * PHI, sb * inverse, 0.0f).normalized());
			}
		}
		return corners.toArray(new Vec3[0]);
	}

	// ── Corners into faces ───────────────────────────────────────────────────

	private static Solid assemble(Vec3[] rawCorners, Vec3[] rawDirections, int cornersPerFace) {
		Vec3[] corners = new Vec3[rawCorners.length];
		for (int i = 0; i < rawCorners.length; i++) {
			corners[i] = rawCorners[i].normalized();
		}
		int[][] faces = new int[rawDirections.length][];
		Vec3[] normals = new Vec3[rawDirections.length];
		Vec3[] centers = new Vec3[rawDirections.length];
		Vec3[] ups = new Vec3[rawDirections.length];
		Vec3[] rights = new Vec3[rawDirections.length];
		float[] inradii = new float[rawDirections.length];

		for (int f = 0; f < rawDirections.length; f++) {
			Vec3 direction = rawDirections[f].normalized();
			Integer[] order = new Integer[corners.length];
			for (int i = 0; i < corners.length; i++) {
				order[i] = i;
			}
			// Furthest along this face's direction first: those are its corners.
			java.util.Arrays.sort(order, Comparator.comparingDouble(i -> -corners[i].dot(direction)));
			int[] onFace = new int[cornersPerFace];
			for (int i = 0; i < cornersPerFace; i++) {
				onFace[i] = order[i];
			}

			Vec3 center = new Vec3(0.0f, 0.0f, 0.0f);
			for (int index : onFace) {
				center = center.plus(corners[index]);
			}
			center = center.times(1.0f / cornersPerFace);

			faces[f] = sortAroundRim(onFace, corners, direction, center);
			// Taken from the corners that were actually picked rather than from the direction that
			// picked them: for a solid centred on the origin the two are the same thing, and using
			// the corners means a face and its normal can never disagree.
			normals[f] = center.normalized();
			centers[f] = center;

			// The face's own plane, built from the edge the number will stand on.
			Vec3 first = corners[faces[f][0]];
			Vec3 second = corners[faces[f][1]];
			Vec3 edgeMiddle = first.plus(second).times(0.5f);
			Vec3 up = center.minus(edgeMiddle);
			inradii[f] = up.length();
			ups[f] = up.normalized();
			rights[f] = ups[f].cross(normals[f]).normalized();
		}
		return new Solid(corners, faces, normals, centers, ups, rights, inradii);
	}

	/** Puts a face's corners in order round its rim, anticlockwise seen from outside. */
	private static int[] sortAroundRim(int[] onFace, Vec3[] corners, Vec3 direction, Vec3 center) {
		Vec3 across = Math.abs(direction.x()) < 0.9f
				? new Vec3(1.0f, 0.0f, 0.0f).cross(direction).normalized()
				: new Vec3(0.0f, 1.0f, 0.0f).cross(direction).normalized();
		Vec3 up = direction.cross(across).normalized();
		Integer[] boxed = new Integer[onFace.length];
		for (int i = 0; i < onFace.length; i++) {
			boxed[i] = onFace[i];
		}
		java.util.Arrays.sort(boxed, Comparator.comparingDouble(index -> {
			Vec3 offset = corners[index].minus(center);
			return Math.atan2(offset.dot(up), offset.dot(across));
		}));
		int[] sorted = new int[boxed.length];
		for (int i = 0; i < boxed.length; i++) {
			sorted[i] = boxed[i];
		}
		return sorted;
	}
}
