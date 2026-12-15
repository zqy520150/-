import com.zqy.zombieempire.World;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

public class WorldDebug {
    public static void main(String[] a) throws Exception {
        for (long seed : new long[]{12345L, 777L, 20261215L}) {
            World w = new World(seed);
            int[] cnt = new int[10];
            for (byte t : w.terrain) cnt[t]++;
            System.out.println("seed=" + seed + " rivers=" + w.riverCount() + " portals=" + w.portalCount);
            for (int i = 0; i < 10; i++) System.out.print(" t" + i + "=" + cnt[i]);
            System.out.println();
            for (int c = 0; c < World.CONTINENTS; c++) {
                System.out.println("  site " + c + " = (" + (int) w.siteX[c] + "," + (int) w.siteY[c] + ")");
            }
            for (int i = 0; i < w.portalCount; i++) {
                System.out.println("  portal " + i + " c" + w.portalContinent[i] + " (" + (int) w.portalX[i] + "," + (int) w.portalY[i] + ")");
            }
            int sc = 8;
            BufferedImage img = new BufferedImage(World.COLS * sc, World.ROWS * sc, BufferedImage.TYPE_INT_RGB);
            for (int r = 0; r < World.ROWS; r++) for (int c2 = 0; c2 < World.COLS; c2++) {
                int col = World.terrainColor(w.terrain[r * World.COLS + c2]) & 0xFFFFFF;
                for (int dy = 0; dy < sc; dy++) for (int dx = 0; dx < sc; dx++) img.setRGB(c2 * sc + dx, r * sc + dy, col);
            }
            // 标记殖民地（金色）与墓地（紫色）
            for (int c = 0; c < World.CONTINENTS; c++) {
                int cc = (int) (w.siteX[c] / World.TILE), rr = (int) (w.siteY[c] / World.TILE);
                for (int dy = -3; dy <= 3; dy++) for (int dx = -3; dx <= 3; dx++) {
                    int x = cc * sc + dx + sc / 2, y = rr * sc + dy + sc / 2;
                    if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, 0xFFD70066);
                }
            }
            for (int i = 0; i < w.portalCount; i++) {
                int cc = (int) (w.portalX[i] / World.TILE), rr = (int) (w.portalY[i] / World.TILE);
                for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
                    int x = cc * sc + dx + sc / 2, y = rr * sc + dy + sc / 2;
                    if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, 0x9B30FF);
                }
            }
            ImageIO.write(img, "png", new File("tools/preview/world_" + seed + ".png"));
        }
    }
}
