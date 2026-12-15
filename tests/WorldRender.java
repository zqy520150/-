import com.zqy.zombieempire.World;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import javax.imageio.ImageIO;

public class WorldRender {
    public static void main(String[] a) throws Exception {
        long seed = 12345L;
        World w = new World(seed);
        int ts = 16;
        BufferedImage out = new BufferedImage(w.cols * ts, w.rows * ts, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        HashMap<String, BufferedImage> cache = new HashMap<String, BufferedImage>();
        for (int r = 0; r < w.rows; r++) {
            for (int c = 0; c < w.cols; c++) {
                byte t = w.terrainCell(c, r);
                String name;
                int v = (int) (((c * 7 + 3) * 31 + (r * 13 + 5) * 17) & 1);
                switch (t) {
                    case World.DEEP: name = "tile_deep_0"; break;
                    case World.OCEAN: name = "tile_ocean_" + v; break;
                    case World.SHALLOW: name = "tile_shallow_" + v; break;
                    case World.RIVER: name = "tile_river_" + v; break;
                    case World.BEACH: name = "tile_beach_" + v; break;
                    case World.FOREST: name = "tile_forest_" + v; break;
                    case World.ROCK: name = "tile_rock_" + v; break;
                    default: name = "tile_grass_" + (((c * 7 + r * 13) % 5 + 5) % 5);
                }
                BufferedImage img = cache.get(name);
                if (img == null) {
                    img = ImageIO.read(new File("assets/sprites/" + name + ".png"));
                    cache.put(name, img);
                }
                g.drawImage(img, c * ts, r * ts, ts, ts, null);
            }
        }
        // 殖民地（金框）与墓地（紫框）
        g.setStroke(new BasicStroke(2f));
        // 只有初始的主大陆上有 1 座人类根据地（其余大陆是荒野，等待远征殖民）
        {
            int cc = (int) (w.siteX[0] / World.TILE), rr = (int) (w.siteY[0] / World.TILE);
            g.setColor(new Color(255, 215, 90));
            g.drawRect(cc * ts - 7, rr * ts - 7, 14, 14);
            BufferedImage th = ImageIO.read(new File("assets/sprites/townhall.png"));
            g.drawImage(th, cc * ts - 24, rr * ts - 34, 46, 46, null);
        }
        for (int i = 0; i < w.portalCount; i++) {
            int cc = (int) (w.portalX[i] / World.TILE), rr = (int) (w.portalY[i] / World.TILE);
            BufferedImage gr = ImageIO.read(new File("assets/sprites/graveyard.png"));
            g.drawImage(gr, cc * ts - 18, rr * ts - 28, 36, 28, null);
        }
        g.dispose();
        ImageIO.write(out, "png", new File("tools/preview/world_tiles.png"));
        System.out.println("saved world_tiles.png " + out.getWidth() + "x" + out.getHeight());
    }
}
