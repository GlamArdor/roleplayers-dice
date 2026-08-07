import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.render.Solid;
import com.glamardor.roleplayersdice.render.Vec3;

/** Sanity check for the generated geometry: every face should have equal-length edges. */
public final class SolidCheck {
	public static void main(String[] args) {
		for (DiceShape shape : new DiceShape[]{DiceShape.D4, DiceShape.D6, DiceShape.D8,
				DiceShape.D12, DiceShape.D20}) {
			Solid solid = Solid.of(shape);
			double worstSpread = 0.0;
			double minEdge = Double.MAX_VALUE;
			double maxEdge = 0.0;
			for (int f = 0; f < solid.faceCount(); f++) {
				int[] face = solid.face(f);
				for (int i = 0; i < face.length; i++) {
					Vec3 a = solid.vertex(face[i]);
					Vec3 b = solid.vertex(face[(i + 1) % face.length]);
					double edge = a.minus(b).length();
					minEdge = Math.min(minEdge, edge);
					maxEdge = Math.max(maxEdge, edge);
				}
				// How flat the face is: every corner should be the same distance along the normal.
				double min = Double.MAX_VALUE;
				double max = -Double.MAX_VALUE;
				for (int index : face) {
					double along = solid.vertex(index).dot(solid.normal(f));
					min = Math.min(min, along);
					max = Math.max(max, along);
				}
				worstSpread = Math.max(worstSpread, max - min);
			}
			// Every face must be a different set of corners: a duplicate means another face is
			// missing and the solid has a hole in it.
			java.util.Set<java.util.Set<Integer>> seen = new java.util.HashSet<>();
			int duplicates = 0;
			for (int f = 0; f < solid.faceCount(); f++) {
				java.util.Set<Integer> key = new java.util.TreeSet<>();
				for (int index : solid.face(f)) {
					key.add(index);
				}
				if (!seen.add(key)) {
					duplicates++;
				}
			}
			System.out.printf("%-4s faces=%2d  edge %.4f..%.4f  worst out-of-plane %.5f  duplicates %d%n",
					shape, solid.faceCount(), minEdge, maxEdge, worstSpread, duplicates);
		}
	}
}
