import com.daver.scp.world.MountainHeight;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.regex.*;

/** Draws the baked helicopter flight over the real terrain: a top-down map and a height-over-time chart. args: heli-run.txt out.png */
public class HeliPlot {
	public static void main(String[] a) throws Exception {
		double base = MountainHeight.ST + 2;
		List<double[]> pts = new ArrayList<>();
		Matcher m = Pattern.compile("t=\\s*(\\d+) pos\\(\\s*([-\\d.]+),\\s*([-\\d.]+),\\s*([-\\d.]+)\\)").matcher(Files.readString(Path.of(a[0])));
		while (m.find()) pts.add(new double[] {Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3)), Double.parseDouble(m.group(4))});
		int W = 1400, H = 1030;
		BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(new Color(18, 20, 24)); g.fillRect(0, 0, W, H);
		// left: top-down map, east -40..140 (x), south -270..130 (y down = north up? south increases downward)
		double x0 = -60, x1 = 160, z0 = -270, z1 = 130; int mw = 520, mh = (int) (mw * (z1 - z0) / (x1 - x0)), ox = 30, oy = 50;
		double sc = mw / (x1 - x0);
		for (int py = 0; py < mh; py++) for (int px = 0; px < mw; px++) {
			double x = x0 + px / sc, z = z0 + py / sc;
			double h = MountainHeight.height(x, z) - base;
			double dx = MountainHeight.height(x + 2, z) - MountainHeight.height(x - 2, z), dz = MountainHeight.height(x, z + 2) - MountainHeight.height(x, z - 2);
			double shade = Math.max(0.25, Math.min(1.2, 0.8 + (-dx * 0.5 - dz * 0.35) * 0.12));
			double hh = Math.max(0, Math.min(1, (h + 150) / 330));
			int r = (int) Math.min(255, (60 + 150 * hh) * shade), gr = (int) Math.min(255, (70 + 150 * hh) * shade), b = (int) Math.min(255, (80 + 150 * hh) * shade);
			img.setRGB(ox + px, oy + py, (r << 16) | (gr << 8) | b);
		}
		g.setFont(new Font("SansSerif", Font.BOLD, 15)); g.setColor(new Color(230, 230, 225));
		g.drawString("Flight path, seen from above (north is up)", ox, 30);
		java.awt.geom.Path2D route = new java.awt.geom.Path2D.Double();
		for (int i = 0; i < pts.size(); i++) {
			double[] p = pts.get(i); double sx = ox + (p[1] - x0) * sc, sy = oy + (p[3] - z0) * sc;
			if (i == 0) route.moveTo(sx, sy); else route.lineTo(sx, sy);
		}
		g.setStroke(new BasicStroke(3f)); g.setColor(new Color(255, 170, 40)); g.draw(route);
		g.setFont(new Font("SansSerif", Font.PLAIN, 12));
		for (int t : new int[] {0, 12, 24, 28, 36, 50, 65, 80}) {
			double[] p = pts.get(Math.min(t, pts.size() - 1)); double sx = ox + (p[1] - x0) * sc, sy = oy + (p[3] - z0) * sc;
			g.setColor(Color.WHITE); g.fillOval((int) sx - 4, (int) sy - 4, 8, 8); g.drawString(t + " s", (int) sx + 8, (int) sy + 4);
		}
		// landing clearing and ground camera
		double cx = ox + (0 - x0) * sc, cy = oy + (0 - z0) * sc;
		g.setColor(new Color(255, 80, 80)); g.fillRect((int) cx - 4, (int) cy - 4, 8, 8); g.drawString("landing clearing", (int) cx + 8, (int) cy + 4);
		double kx = ox + (58 - x0) * sc, ky = oy + (-22 - z0) * sc;
		g.setColor(new Color(90, 200, 255)); g.fillRect((int) kx - 4, (int) ky - 4, 8, 8); g.drawString("ground camera", (int) kx + 8, (int) ky - 6);
		// right: height over time
		int cx0 = 640, cy0 = 70, cw = 720, ch = 900;
		g.setFont(new Font("SansSerif", Font.BOLD, 15)); g.setColor(new Color(230, 230, 225));
		g.drawString("Helicopter height and the ground under it, measured from the landing clearing", cx0, 30);
		g.setColor(new Color(28, 31, 36)); g.fillRect(cx0, cy0, cw, ch);
		double lo = -150, hi = 110;
		java.util.function.DoubleUnaryOperator Y = v -> cy0 + ch - (v - lo) / (hi - lo) * ch;
		g.setFont(new Font("SansSerif", Font.PLAIN, 12)); g.setStroke(new BasicStroke(1f));
		for (int v = -150; v <= 100; v += 50) { g.setColor(new Color(60, 64, 70)); g.drawLine(cx0, (int) Y.applyAsDouble(v), cx0 + cw, (int) Y.applyAsDouble(v)); g.setColor(new Color(180, 180, 175)); g.drawString(v + "", cx0 - 32, (int) Y.applyAsDouble(v) + 4); }
		for (int t = 0; t <= 80; t += 10) { int px = cx0 + (int) (t / 86.0 * cw); g.setColor(new Color(180, 180, 175)); g.drawString(t + " s", px - 8, cy0 + ch + 16); }
		java.awt.geom.Path2D gnd = new java.awt.geom.Path2D.Double(), hel = new java.awt.geom.Path2D.Double();
		gnd.moveTo(cx0, Y.applyAsDouble(lo));
		for (int i = 0; i < pts.size(); i++) {
			double[] p = pts.get(i); double px = cx0 + p[0] / 86.0 * cw;
			gnd.lineTo(px, Y.applyAsDouble(MountainHeight.height(p[1], p[3]) - base));
			if (i == 0) hel.moveTo(px, Y.applyAsDouble(p[2])); else hel.lineTo(px, Y.applyAsDouble(p[2]));
		}
		gnd.lineTo(cx0 + cw, Y.applyAsDouble(lo)); gnd.closePath();
		g.setColor(new Color(110, 118, 128)); g.fill(gnd);
		g.setStroke(new BasicStroke(3f)); g.setColor(new Color(255, 170, 40)); g.draw(hel);
		g.setFont(new Font("SansSerif", Font.PLAIN, 13)); g.setColor(new Color(255, 170, 40)); g.drawString("helicopter", cx0 + 20, (int) Y.applyAsDouble(100));
		g.setColor(new Color(200, 205, 212)); g.drawString("ground under it", cx0 + 20, (int) Y.applyAsDouble(-140));
		g.setColor(new Color(90, 200, 255)); g.drawString("cliff edge, flown over at 0:27", cx0 + (int) (27 / 86.0 * cw) + 10, (int) Y.applyAsDouble(-60));
		ImageIO.write(img, "png", new File(a[1]));
	}
}
