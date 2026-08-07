import com.glamardor.roleplayersdice.config.DiceShape;
import com.glamardor.roleplayersdice.render.Quat;
import com.glamardor.roleplayersdice.render.Solid;
import com.glamardor.roleplayersdice.render.Vec3;

import java.util.Random;

/**
 * Checks the one thing the whole illusion rests on: that the die lands showing the right face.
 *
 * <p>Rebuilds the orientation {@code RollShow} aims at — the winning face turned square on, spun to
 * a random angle around its own centre — and asks whether that face really does end up pointing at
 * the camera, for every face of every solid. A wrong multiplication order here would land the die
 * on some other number, which is the only bug in this mod nobody could laugh off.
 */
public final class LandingCheck {

	public static void main(String[] args) {
		Random random = new Random(11);
		double worst = 0.0;
		for (DiceShape shape : new DiceShape[]{DiceShape.D4, DiceShape.D6, DiceShape.D8,
				DiceShape.D12, DiceShape.D20}) {
			Solid solid = Solid.of(shape);
			for (int face = 0; face < solid.faceCount(); face++) {
				Quat facing = Quat.between(solid.normal(face), new Vec3(0.0f, 0.0f, 1.0f));
				Quat aroundFace = Quat.axisAngle(new Vec3(0.0f, 0.0f, 1.0f),
						(float) (random.nextFloat() * 2.0 * Math.PI));
				Quat target = aroundFace.times(facing);

				Vec3 pointing = target.rotate(solid.normal(face));
				worst = Math.max(worst, Math.hypot(pointing.x(), pointing.y()));
				if (pointing.z() < 0.999f) {
					System.out.printf("FAIL %s face %d points at (%.3f, %.3f, %.3f)%n",
							shape, face, pointing.x(), pointing.y(), pointing.z());
					System.exit(1);
				}
				// And the slerp the throw uses must arrive at exactly that, not near it.
				Quat arrived = Quat.slerp(Quat.random(random), target, 1.0f);
				Vec3 afterSlerp = arrived.rotate(solid.normal(face));
				if (afterSlerp.z() < 0.999f) {
					System.out.printf("FAIL %s face %d after slerp: z=%.4f%n", shape, face, afterSlerp.z());
					System.exit(1);
				}
			}
		}
		System.out.printf("every face of every solid lands square on (worst drift %.5f)%n", worst);
	}
}
