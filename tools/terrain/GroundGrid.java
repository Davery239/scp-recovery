import com.daver.scp.world.MountainHeight;
public class GroundGrid {
	public static void main(String[] a) {
		double base = MountainHeight.ST + 2;
		System.out.print("south-east ");
		for (int x = -60; x <= 160; x += 20) System.out.printf("%6d", x);
		System.out.println();
		for (int z = -140; z <= 140; z += 20) {
			System.out.printf("%8d   ", z);
			for (int x = -60; x <= 160; x += 20) System.out.printf("%6.0f", MountainHeight.height(x, z) - base);
			System.out.println();
		}
	}
}
