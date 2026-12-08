import com.daver.scp.world.MountainHeight;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/** Offline preview of the mountain: top-down map and first-person style views. Run via tools/terrain/preview.ps1 */
public class Preview {
	static int col(double h, double shade, double slope) {
		double r, g, b;
		if (slope > 1.7) { r = 112; g = 110; b = 106; }
		else if (h < 110) { r = 70; g = 96; b = 74; }
		else { r = 232; g = 238; b = 246; }
		double s = 0.35 + 0.8 * shade;
		r = Math.min(255, r * s); g = Math.min(255, g * s); b = Math.min(255, b * s);
		return ((int) r << 16) | ((int) g << 8) | (int) b;
	}
	public static void main(String[] a) throws Exception {
		String out = a[0];
		// top-down map
		int x0 = -350, x1 = 450, z0 = -350, z1 = 300;
		BufferedImage m = new BufferedImage(x1 - x0, z1 - z0, BufferedImage.TYPE_INT_RGB);
		double hmin = 1e9, hmax = -1e9;
		for (int z = z0; z < z1; z++) for (int x = x0; x < x1; x++) {
			double h = MountainHeight.height(x, z);
			hmin = Math.min(hmin, h); hmax = Math.max(hmax, h);
			double dx = MountainHeight.height(x + 1, z) - MountainHeight.height(x - 1, z), dz = MountainHeight.height(x, z + 1) - MountainHeight.height(x, z - 1);
			double shade = 0.5 + (-dx * 0.7 - dz * 0.7) / 6.0; shade = Math.max(0, Math.min(1, shade));
			int c = col(h, shade, MountainHeight.slope(x, z));
			double t = (h - 60) / 640.0; // tint by height
			int r = (c >> 16) & 255, g = (c >> 8) & 255, bl = c & 255;
			r = (int) (r * (0.75 + 0.25 * t)); bl = (int) Math.min(255, bl * (1.05));
			m.setRGB(x - x0, z - z0, (r << 16) | (g << 8) | bl);
		}
		// landmarks
		int[][] L = {{0, 0}, {95, -15}, {96, 16}};
		for (int[] p : L) for (int d = -3; d <= 3; d++) { m.setRGB(p[0] - x0 + d, p[1] - z0, 0xFF0000); m.setRGB(p[0] - x0, p[1] - z0 + d, 0xFF0000); }
		ImageIO.write(m, "png", new File(out + "-map.png"));
		System.out.println("height range " + hmin + " .. " + hmax);

		// views: eye position (x,z,eyeY) looking along yaw degrees (0 = south, 90 = west, -90 = east, 180 = north)
		double[][] V = {
			{95, -15, -1, 0},      // overwatch looking south to the hollow
			{95, -15, -1, 180},    // overwatch looking north across the drop
			{0, 0, -1, -90},       // clearing looking east along the walk
			{60, -4, -1, 160},     // on the ridge walk, looking north-ish at the far peaks
			{0, 0, -1, 90},        // clearing looking west
		};
		String[] N = {"overwatch-south", "overwatch-north", "clearing-east", "walk-north", "clearing-west"};
		for (int i = 0; i < V.length; i++) ImageIO.write(view(V[i][0], V[i][1], V[i][3], 1000, 460), "png", new File(out + "-" + N[i] + ".png"));
	}

	static BufferedImage view(double ex, double ez, double yawDeg, int W, int H) {
		double eyeY = MountainHeight.height(ex, ez) + 1.7;
		double yaw = Math.toRadians(yawDeg);
		double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -fz, rz = fx; // forward, right
		rx = Math.cos(yaw); rz = Math.sin(yaw);
		BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		double fov = Math.toRadians(70), tanH = Math.tan(fov / 2) * W / H; // horizontal scale
		for (int px = 0; px < W; px++) {
			double sx = (px - W / 2.0) / (W / 2.0) * Math.tan(fov / 2) ;
			double dirx = fx + rx * sx, dirz = fz + rz * sx; double len = Math.hypot(dirx, dirz); dirx /= len; dirz /= len;
			double maxTop = -1e9; // per column march: track the highest screen row covered so far
			int topRow = H; // rows below topRow are painted
			double pitchTan = Math.tan(Math.toRadians(0));
			for (double t = 2; t < 380; t += 1 + t * 0.012) {
				double x = ex + dirx * t, z = ez + dirz * t;
				double h = MountainHeight.height(x, z);
				// project the terrain top to a screen row
				double tt = t * len / Math.sqrt(1 + 0) ;
				double vy = (h - eyeY) / (t * Math.hypot(1, 0));
				int row = (int) (H / 2.0 - vy / Math.tan(fov / 2) * (W / 2.0) * 1.0 / (W / (double) H) * (H / (double) W) * (W / (double) H) * 1.0 * (H / 2.0) / (H / 2.0));
				row = (int) (H / 2.0 - vy / (Math.tan(fov / 2)) * (W / 2.0));
				if (row < topRow) {
					double fog = Math.min(1, t / 380.0);
					double dx = MountainHeight.height(x + 1, z) - MountainHeight.height(x - 1, z), dz = MountainHeight.height(x, z + 1) - MountainHeight.height(x, z - 1);
					double sl = Math.hypot(dx, dz) / 2;
					double shade = 0.62 + 0.38 * Math.max(-1, Math.min(1, (dx * 0.5 - dz * 0.35) * -0.5));
					int c = col(h, shade, sl);
					int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
					double fr = 168, fg = 186, fb = 208;
					r = (int) (r + (fr - r) * fog * 0.85); g = (int) (g + (fg - g) * fog * 0.85); b = (int) (b + (fb - b) * fog * 0.85);
					for (int y = Math.max(0, row); y < topRow && y < H; y++) im.setRGB(px, y, (r << 16) | (g << 8) | b);
					topRow = Math.max(0, row);
				}
			}
			for (int y = 0; y < topRow; y++) { double k = y / (double) H; im.setRGB(px, y, ((int) (110 + 70 * k) << 16) | ((int) (150 + 50 * k) << 8) | (int) (205 + 30 * k)); }
		}
		return im;
	}
}
