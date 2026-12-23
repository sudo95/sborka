import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/** Draws the main menu logo:  java Logo.java СУЕТА gangster   (or bloody, scene). The game shows the upper 1024x176 of a 1024x256 texture. */
public class Logo {
    static final int W = 1024, H = 256, SEEN = 176, SS = 3;
    static Graphics2D g;
    static BufferedImage img;
    static Random r;

    static void begin(long seed) {
        img = new BufferedImage(W * SS, H * SS, BufferedImage.TYPE_INT_ARGB);
        g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(SS, SS);
        r = new Random(seed);
    }

    static BufferedImage end() {
        BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D o = out.createGraphics();
        o.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        BufferedImage half = new BufferedImage(W * 3 / 2, H * 3 / 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D hg = half.createGraphics();
        hg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        hg.drawImage(img, 0, 0, half.getWidth(), half.getHeight(), null);
        o.setClip(0, 0, W, SEEN);
        o.drawImage(half, 0, 0, W, H, null);
        return out;
    }

    /** Letters side by side, each a little crooked; the whole word fits the given box. */
    static Area word(String s, String font, double x, double y, double w, double h, double tilt, double jump, double gap) {
        Path2D all = new Path2D.Double();
        double pen = 0;
        for (char c : s.toCharArray()) {
            Shape one = new Font(font, Font.PLAIN, 200).createGlyphVector(g.getFontRenderContext(), "" + c).getOutline();
            Rectangle2D b = one.getBounds2D();
            AffineTransform t = new AffineTransform();
            t.translate(pen, 0);
            t.rotate(Math.toRadians((r.nextDouble() * 2 - 1) * tilt), b.getWidth() / 2, -b.getHeight() / 2);
            double k = 1 + (r.nextDouble() * 2 - 1) * jump;
            t.scale(1, k);
            t.translate(-b.getX(), 0);
            all.append(t.createTransformedShape(one), false);
            pen += b.getWidth() + gap;
        }
        Rectangle2D b = all.getBounds2D();
        AffineTransform fit = new AffineTransform();
        fit.translate(x, y);
        fit.scale(w / b.getWidth(), h / b.getHeight());
        fit.translate(-b.getX(), -b.getY());
        return new Area(fit.createTransformedShape(all));
    }

    static Shape fat(Shape s, double px) { return new BasicStroke((float) px * 2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(s); }

    static void grunge(Shape inside, Color dark, Color light, int n) {
        Shape old = g.getClip();
        g.clip(inside);
        Rectangle2D b = inside.getBounds2D();
        for (int i = 0; i < n; i++) {
            double x = b.getX() + r.nextDouble() * b.getWidth(), y = b.getY() + r.nextDouble() * b.getHeight(), s = 0.6 + Math.pow(r.nextDouble(), 4) * 9;
            Color c = r.nextInt(3) == 0 ? light : dark;
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 25 + r.nextInt(70)));
            g.fill(new Ellipse2D.Double(x, y, s, s * (0.5 + r.nextDouble())));
        }
        for (int i = 0; i < n / 40; i++) {
            double x = b.getX() + r.nextDouble() * b.getWidth(), y = b.getY() + r.nextDouble() * b.getHeight(), a = -0.5 + r.nextDouble() * 0.5, l = 10 + r.nextDouble() * 50;
            g.setStroke(new BasicStroke(0.8f + r.nextFloat()));
            g.setColor(new Color(dark.getRed(), dark.getGreen(), dark.getBlue(), 110));
            g.draw(new Line2D.Double(x, y, x + Math.cos(a) * l, y + Math.sin(a) * l));
        }
        g.setClip(old);
    }

    static void bullet(Shape inside, double x, double y, double s, Color rim) {
        Shape old = g.getClip();
        g.clip(inside);
        for (int i = 0; i < 9; i++) { // cracks
            double a = i * Math.PI * 2 / 9 + r.nextDouble() * 0.5, l = s * (1.7 + r.nextDouble() * 1.8);
            Path2D p = new Path2D.Double();
            p.moveTo(x, y);
            p.lineTo(x + Math.cos(a) * l * 0.55, y + Math.sin(a) * l * 0.55);
            p.lineTo(x + Math.cos(a + 0.25) * l, y + Math.sin(a + 0.25) * l);
            g.setStroke(new BasicStroke((float) (s * 0.13)));
            g.setColor(new Color(0, 0, 0, 190));
            g.draw(p);
        }
        Path2D ring = new Path2D.Double();
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI * 2 / 14, l = s * (1.05 + r.nextDouble() * 0.4);
            if (i == 0) ring.moveTo(x + Math.cos(a) * l, y + Math.sin(a) * l); else ring.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l);
        }
        ring.closePath();
        g.setPaint(new GradientPaint((float) (x - s), (float) (y - s), rim.darker().darker(), (float) (x + s), (float) (y + s), rim.brighter()));
        g.fill(ring);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) (s * 0.85), new float[] {0f, 0.8f, 1f}, new Color[] {Color.BLACK, new Color(12, 10, 10), new Color(45, 40, 40)}));
        g.fill(new Ellipse2D.Double(x - s * 0.8, y - s * 0.8, s * 1.6, s * 1.6));
        g.setClip(old);
    }

    static final Color BLOOD = new Color(150, 8, 12), BLOOD_DARK = new Color(84, 2, 6);

    static Area drip(double x, double y, double w, double len) {
        Area a = new Area(new RoundRectangle2D.Double(x - w / 2, y - w, w, len + w, w, w));
        a.add(new Area(new Ellipse2D.Double(x - w * 0.72, y + len - w * 1.15, w * 1.44, w * 1.8)));
        Path2D top = new Path2D.Double(); // the wider root of the drop
        top.moveTo(x - w * 1.9, y - w * 0.4);
        top.quadTo(x - w * 0.5, y, x - w * 0.5, y + w * 1.6);
        top.lineTo(x + w * 0.5, y + w * 1.6);
        top.quadTo(x + w * 0.5, y, x + w * 1.9, y - w * 0.4);
        top.closePath();
        a.add(new Area(top));
        return a;
    }

    static void paintBlood(Area a) {
        Rectangle2D b = a.getBounds2D();
        g.setPaint(new GradientPaint(0, (float) b.getY(), BLOOD, 0, (float) b.getMaxY(), BLOOD_DARK));
        g.fill(a);
        AffineTransform t = AffineTransform.getTranslateInstance(-1.6, -1.6);
        Area shine = new Area(a);
        shine.subtract(a.createTransformedArea(AffineTransform.getTranslateInstance(1.6, 1.6)));
        g.setColor(new Color(235, 70, 60, 150));
        g.fill(shine);
    }

    static void splatter(double x, double y, double spread, int n) {
        Area a = new Area();
        for (int i = 0; i < n; i++) {
            double an = r.nextDouble() * Math.PI * 2, d = Math.pow(r.nextDouble(), 1.6) * spread, s = Math.max(1.4, (1 - d / spread) * 9 * r.nextDouble() + 1.5);
            a.add(new Area(new Ellipse2D.Double(x + Math.cos(an) * d - s / 2, y + Math.sin(an) * d * 0.7 - s / 2, s, s * (0.8 + r.nextDouble() * 0.5))));
        }
        paintBlood(a);
    }

    /** Clean white letters with a black and red outline, a few bullet holes and thin red drips. */
    static BufferedImage gangster(String s) {
        begin(4);
        Area w = word(s, "Impact", 172, 24, 680, 118, 0, 0, 15);
        for (int i = 7; i > 0; i--) { // soft shadow
            g.setColor(new Color(0, 0, 0, 26));
            g.fill(AffineTransform.getTranslateInstance(0, 7).createTransformedShape(fat(w, 15 + i * 1.6)));
        }
        g.setColor(new Color(8, 8, 9)); g.fill(fat(w, 18));
        g.setPaint(new GradientPaint(0, 10, new Color(226, 24, 32), 0, 156, new Color(128, 6, 14))); g.fill(fat(w, 14));
        g.setColor(new Color(8, 8, 9)); g.fill(fat(w, 9));
        g.setPaint(new LinearGradientPaint(0, 24, 0, 142, new float[] {0, 0.5f, 0.52f, 1}, new Color[] {
                Color.WHITE, new Color(232, 230, 226), new Color(200, 197, 192), new Color(240, 238, 234)}));
        g.fill(w);
        Shape old = g.getClip();
        g.clip(w);
        Area lower = new Area(w); lower.subtract(w.createTransformedArea(AffineTransform.getTranslateInstance(-3, -3)));
        g.setColor(new Color(60, 56, 54, 120)); g.fill(lower);
        Area upper = new Area(w); upper.subtract(w.createTransformedArea(AffineTransform.getTranslateInstance(2.5, 2.5)));
        g.setColor(new Color(255, 255, 255, 220)); g.fill(upper);
        for (int i = 0; i < 16; i++) {
            double x = 172 + r.nextDouble() * 680, y = 30 + r.nextDouble() * 106, l = 14 + r.nextDouble() * 40;
            g.setStroke(new BasicStroke(0.9f)); g.setColor(new Color(70, 66, 62, 90));
            g.draw(new Line2D.Double(x, y, x + l, y - l * 0.35));
        }
        g.setClip(old);
        double[][] holes = {{196, 82, 10, 26}, {466, 40, 9, 0}, {612, 104, 10, 22}, {820, 122, 9, 0}};
        for (double[] p : holes) {
            if (p[3] > 0) { Area d = drip(p[0], p[1] + p[2] * 0.6, 4.4, p[3]); d.intersect(new Area(fat(w, 9))); paintBlood(d); }
            bullet(w, p[0], p[1], p[2], new Color(166, 162, 156));
        }
        return end();
    }

    /** Dark steel letters covered in blood. */
    static BufferedImage bloody(String s) {
        begin(23);
        Area w = word(s, "Impact", 150, 14, 724, 112, 1.5, 0.03, 12);
        g.setColor(new Color(0, 0, 0, 140)); g.fill(AffineTransform.getTranslateInstance(5, 8).createTransformedShape(fat(w, 9)));
        g.setColor(new Color(8, 6, 6)); g.fill(fat(w, 8));
        g.setPaint(new GradientPaint(0, 14, new Color(128, 126, 128), 0, 126, new Color(44, 42, 46))); g.fill(w);
        grunge(w, new Color(15, 12, 12), new Color(190, 188, 190), 1700);
        Shape old = g.getClip();
        g.clip(w); // blood running down over the letters
        Path2D top = new Path2D.Double(); top.moveTo(120, 0); top.lineTo(904, 0); top.lineTo(904, 40);
        for (double x = 904; x > 120; x -= 14) top.quadTo(x - 3, 30 + r.nextDouble() * 34, x - 14, 30 + r.nextDouble() * 18);
        top.closePath();
        Area flow = new Area(top);
        for (double x = 160; x < 880; x += 22 + r.nextDouble() * 26) flow.add(drip(x, 40, 5 + r.nextDouble() * 5, 18 + r.nextDouble() * 52));
        paintBlood(flow);
        g.setClip(old);
        Area under = new Area(); // drops hanging from the lower edges
        for (int i = 0; i < 400 && under.getBounds().width < 5000; i++) {
            double x = 160 + i * 1.85, w2 = 4 + r.nextDouble() * 4;
            if (r.nextInt(17) == 0 && w.contains(x - w2, 121, w2 * 2, 2)) under.add(drip(x, 126, w2, 10 + r.nextDouble() * 24));
        }
        paintBlood(under);
        bullet(w, 214, 96, 8, new Color(120, 116, 116)); bullet(w, 530, 100, 9, new Color(120, 116, 116)); bullet(w, 700, 92, 7, new Color(120, 116, 116));
        splatter(120, 60, 62, 46); splatter(910, 92, 70, 52);
        return end();
    }

    static void tape(double x, double y, double len, double deg, String text) {
        AffineTransform keep = g.getTransform();
        g.translate(x, y); g.rotate(Math.toRadians(deg));
        double h = 34;
        Path2D band = new Path2D.Double(); band.moveTo(-len / 2, 0);
        for (double q = -len / 2; q <= len / 2; q += 10) band.lineTo(q, Math.sin(q / 60) * 1.5);
        for (double q = len / 2; q >= -len / 2; q -= 10) band.lineTo(q, h + Math.sin(q / 60) * 1.5);
        band.closePath();
        g.setColor(new Color(0, 0, 0, 120)); g.fill(AffineTransform.getTranslateInstance(3, 5).createTransformedShape(band));
        g.setPaint(new GradientPaint(0, 0, new Color(255, 214, 20), 0, (float) h, new Color(222, 168, 0))); g.fill(band);
        Shape old = g.getClip(); g.clip(band);
        g.setColor(new Color(20, 18, 12));
        for (double q = -len; q < len; q += 22) for (int e = 0; e < 2; e++) {
            double y0 = e == 0 ? -1 : h - 6; Path2D st = new Path2D.Double(); st.moveTo(q, y0 + 7); st.lineTo(q + 11, y0 + 7); st.lineTo(q + 18, y0); st.lineTo(q + 7, y0); st.closePath(); g.fill(st);
        }
        g.setFont(new Font("Impact", Font.PLAIN, 19));
        double tw = g.getFontMetrics().stringWidth(text);
        for (double q = -len / 2 - 40; q < len / 2; q += tw) g.drawString(text, (float) q, (float) (h / 2 + 7));
        g.setClip(old); g.setTransform(keep);
    }

    /** A crime scene: dark letters behind police tape. */
    static BufferedImage scene(String s) {
        begin(5);
        Area w = word(s, "Impact", 150, 12, 724, 134, 2, 0.03, 12);
        g.setColor(new Color(0, 0, 0, 130)); g.fill(AffineTransform.getTranslateInstance(6, 8).createTransformedShape(fat(w, 10)));
        g.setColor(new Color(240, 238, 230)); g.fill(fat(w, 10));
        g.setColor(new Color(14, 13, 14)); g.fill(fat(w, 6));
        g.setPaint(new GradientPaint(0, 12, new Color(206, 26, 28), 0, 146, new Color(92, 4, 10))); g.fill(w);
        grunge(w, new Color(30, 0, 0), new Color(255, 120, 100), 1300);
        double[][] h = {{214, 40, 9}, {384, 40, 8}, {520, 128, 8}, {668, 34, 9}, {838, 122, 9}, {250, 128, 7}};
        for (double[] p : h) bullet(w, p[0], p[1], p[2], new Color(150, 90, 86));
        tape(512, 70, 860, -4, "НЕ ПЕРЕСЕКАТЬ   •   МЕСТО ПРЕСТУПЛЕНИЯ   •   ");
        return end();
    }

    public static void main(String[] a) throws Exception {
        BufferedImage logo = switch (a[1]) {
            case "gangster" -> gangster(a[0].toUpperCase());
            case "bloody" -> bloody(a[0].toUpperCase());
            case "scene" -> scene(a[0].toUpperCase());
            default -> throw new IllegalArgumentException("gangster, bloody or scene");
        };
        File dir = new File("mod/assets/minecraft/textures/gui/title");
        dir.mkdirs();
        for (String name : new String[] {"minecraft.png", "minceraft.png"}) { // the second one is the game's rare joke logo
            ImageIO.write(logo, "png", new File(dir, name));
            java.nio.file.Files.writeString(new File(dir, name + ".mcmeta").toPath(), "{ \"texture\": { \"blur\": true, \"clamp\": true } }\n");
        }
        ImageIO.write(new BufferedImage(128, 16, BufferedImage.TYPE_INT_ARGB), "png", new File(dir, "edition.png")); // no "Java Edition" under it
    }
}
