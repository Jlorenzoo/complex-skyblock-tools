import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import javax.imageio.ImageIO;

/** Rebuild the original monochrome glyphs from the repository root with java scripts/MenuIcons.java. */
public class MenuIcons {
    private static final Path DIR = Path.of("src/main/resources/assets/skyblocktoolkit/textures/gui/icons");
    private final Graphics2D g;

    private MenuIcons(Graphics2D graphics) {
        g = graphics;
        g.scale(2, 2);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Color.WHITE);
    }

    private void line(int... coordinates) {
        var path = new java.awt.geom.Path2D.Float();
        path.moveTo(coordinates[0], coordinates[1]);
        for (int i = 2; i < coordinates.length; i += 2) path.lineTo(coordinates[i], coordinates[i + 1]);
        g.draw(path);
    }

    private void rect(int x, int y, int w, int h) { g.draw(new RoundRectangle2D.Float(x, y, w, h, 4, 4)); }
    private void oval(int x, int y, int w, int h) { g.draw(new Ellipse2D.Float(x, y, w, h)); }

    private static void icon(String name, Consumer<MenuIcons> draw) throws IOException {
        var image = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try { draw.accept(new MenuIcons(graphics)); }
        finally { graphics.dispose(); }
        ImageIO.write(image, "png", DIR.resolve(name + ".png").toFile());
        Files.writeString(DIR.resolve(name + ".png.mcmeta"), "{\"texture\":{\"blur\":true,\"clamp\":true}}\n");
    }

    public static void main(String[] args) throws IOException {
        icon("globe", i -> { i.oval(2, 2, 20, 20); i.oval(8, 2, 8, 20); i.line(2, 12, 22, 12); });
        icon("access", i -> { i.oval(10, 2, 4, 4); i.line(3, 8, 12, 10, 21, 8);
            i.line(12, 10, 12, 14); i.line(7, 22, 12, 14, 17, 22); });
        icon("audio", i -> { i.line(2, 9, 6, 9, 12, 4, 12, 20, 6, 15, 2, 15, 2, 9);
            i.g.drawArc(10, 7, 7, 10, -60, 120); i.g.drawArc(9, 3, 13, 18, -55, 110); });
        icon("profile", i -> { i.oval(8, 3, 8, 8); i.rect(4, 15, 16, 6); });
        icon("monitor", i -> { i.rect(2, 4, 20, 13); i.line(12, 17, 12, 21); i.line(8, 21, 16, 21); });
        icon("keyboard", i -> { i.rect(2, 5, 20, 14); i.line(8, 15, 16, 15);
            for (int x = 6; x <= 18; x += 4) for (int y : new int[]{9, 12}) i.line(x, y, x, y); });
        icon("bubble", i -> { i.line(3, 4, 21, 4, 21, 17, 10, 17, 4, 21, 4, 17, 3, 17, 3, 4);
            i.line(7, 9, 17, 9); i.line(7, 12, 13, 12); });
        icon("layers", i -> { i.line(2, 7, 12, 2, 22, 7, 12, 12, 2, 7);
            i.line(2, 12, 12, 17, 22, 12); i.line(2, 17, 12, 22, 22, 17); });
        icon("heart", i -> i.line(12, 21, 2, 11, 2, 7, 5, 4, 9, 4, 12, 7, 15, 4, 19, 4, 22, 7, 22, 11, 12, 21));
        icon("check", i -> i.line(4, 12, 10, 18, 20, 6));
        icon("crown", i -> { i.line(5, 17, 2, 6, 8, 10, 12, 3, 16, 10, 22, 6, 19, 17, 5, 17);
            i.line(6, 21, 18, 21); });
    }
}
