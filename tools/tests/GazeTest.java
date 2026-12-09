import com.daver.scp.mission.Gaze;

/** Plain-Java test of the escape's look rule (CB's: it faces you, its head is in view, nothing in between) and the warning timer. */
public class GazeTest {
	static int failures = 0, checks = 0;
	static void check(boolean ok, String what) { checks++; if (!ok) { failures++; System.out.println("  FAIL " + what); } }

	public static void main(String[] a) {
		// the player stands at the origin, eyes 1.62 up; 096's head is 2.4 up, 8 blocks south (+z)
		double ey = 1.62, hy = 2.4;
		// looking south (yaw 0), level; 096 faces north (yaw 180) = towards the player
		check(Gaze.seen(0, ey, 0, 0, 0, 0, hy, 8, 180, true), "facing each other, level: seen");
		check(!Gaze.seen(0, ey, 0, 0, 0, 0, hy, 8, 180, false), "a rock in between: not seen");
		check(!Gaze.seen(0, ey, 0, 0, 0, 0, hy, 8, 0, true), "it is turned away: not seen");
		check(Gaze.seen(0, ey, 0, 0, 0, 0, hy, 8, 180 + 80, true), "turned 80 degrees: still faces you");
		check(!Gaze.seen(0, ey, 0, 0, 0, 0, hy, 8, 180 + 100, true), "turned 100 degrees: does not face you");
		check(!Gaze.seen(0, ey, 0, 180, 0, 0, hy, 8, 180, true), "you look the other way: not seen");
		check(!Gaze.seen(0, ey, 0, 70, 0, 0, hy, 8, 180, true), "it is 70 degrees to your side: off screen");
		check(Gaze.seen(0, ey, 0, 40, 0, 0, hy, 8, 180, true), "it is 40 degrees to your side: on screen");
		// eyes down: looking at your boots while it stands 1.5 blocks away, facing you
		check(!Gaze.seen(0, ey, 0, 0, 78, 0, hy, 1.5, 180, true), "beside you, eyes on your boots (pitch 78): not seen");
		check(!Gaze.seen(0, ey, 0, 0, 55, 0, hy, 8, 180, true), "eyes on the snow (pitch 55), 8 blocks away: not seen");
		check(Gaze.seen(0, ey, 0, 0, 10, 0, hy, 8, 180, true), "a little down (pitch 10): its head still in view");
		check(Gaze.seen(0, ey, 0, 0, -20, 0, hy, 1.5, 180, true), "head lifted (pitch -20) beside it: seen");
		// behind the camera never counts
		check(!Gaze.inView(0, ey, 0, 0, 0, 0, hy, -5), "behind you: not in view");
		// the timer: 3 s of grace in the escape, 1 s in the return
		Gaze.Timer t = new Gaze.Timer(60);
		int s = Gaze.Timer.SAFE;
		for (int i = 0; i < 59; i++) s = t.tick(true);
		check(s == Gaze.Timer.WARNING, "59 ticks seen: warning, not caught");
		check(t.tick(true) == Gaze.Timer.CAUGHT, "60 ticks seen: caught");
		t.reset();
		for (int i = 0; i < 40; i++) t.tick(true);
		for (int i = 0; i < 10; i++) t.tick(false);
		check(t.seenTicks() == 40, "half a second away does not reset the count");
		for (int i = 0; i < 10; i++) t.tick(false);
		check(t.seenTicks() == 0 && t.tick(false) == Gaze.Timer.SAFE, "a whole second away resets it");
		Gaze.Timer r = new Gaze.Timer(20);
		int k = 0; while (r.tick(true) != Gaze.Timer.CAUGHT) k++;
		check(k == 19, "the return's grace is one second");
		System.out.println(failures == 0 ? "gaze: all " + checks + " checks passed" : "gaze: " + failures + " of " + checks + " FAILED");
		if (failures > 0) System.exit(1);
	}
}
