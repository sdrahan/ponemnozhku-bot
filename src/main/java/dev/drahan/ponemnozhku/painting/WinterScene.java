package dev.drahan.ponemnozhku.painting;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

/** Snowy mountains, a frozen stream and firs. Snow is mostly bare paper with blue shadows. */
final class WinterScene implements Scene {

    private static final int LEFT = 45;
    private static final int RIGHT = Sheet.WIDTH - 45;
    private static final int BOTTOM = 757;

    /** Colours that belong together: upper sky, sky at the horizon, sun, shadows on snow. */
    private record Light(int sky, int horizon, int sun, int shadow) {
    }

    private static final List<Light> LIGHTS = List.of(
            new Light(0x7FA3CC, 0xF2B8AE, 0xEDA64A, 0x8FA8D6),  // rose morning
            new Light(0x86B4CF, 0xF6D9A6, 0xF0B440, 0x93B3D8),  // clear and golden
            new Light(0x8E92C6, 0xF0AFC0, 0xEE9A62, 0x9C9FD6),  // lilac dusk
            new Light(0x6F9FBE, 0xCFE0E2, 0xF1C66B, 0x86AECB),  // icy noon
            new Light(0x7C8DB8, 0xF5BE92, 0xE9873F, 0x8E9CCF)); // amber evening

    private record Peak(double x, double top, double halfWidth) {
    }

    private record Fir(double x, double foot, double height, int shape) {
        double top() {
            return foot - height;
        }
    }

    private final int seed;
    private final Light light;
    private final List<Peak> peaks = new ArrayList<>();
    private final List<Fir> firs = new ArrayList<>();
    private final List<Fir> forest = new ArrayList<>();
    private final double hillShift;
    private final Ellipse2D sun;
    private final Path2D birds;
    private final Path2D stream;
    private final Area treeArea = new Area();
    private final Area streamArea;

    WinterScene(LocalDate date) {
        Random random = new Random(date.toEpochDay() * 7919);
        random.nextInt();
        seed = random.nextInt(1_000_000);
        light = LIGHTS.get(Math.floorMod(date.toEpochDay() * 3, LIGHTS.size()));
        hillShift = random.nextDouble() * 200 - 100;

        double shift = random.nextDouble() * 120 - 60;
        double[][] ranges = {{90, 330, 260}, {285, 235, 270}, {470, 330, 210}, {690, 345, 230}, {890, 265, 260},
                {1040, 330, 200}};
        for (double[] p : ranges) {
            peaks.add(new Peak(p[0] + shift + random.nextInt(50) - 25, p[1] + random.nextInt(50) - 25, p[2]));
        }

        double sunX = 400 + random.nextInt(330);
        double sunY = 125 + random.nextInt(55);
        sun = new Ellipse2D.Double(sunX - 52, sunY - 52, 104, 104);
        birds = birds(sunX > 560 ? sunX - 260 : sunX + 210, sunY + 10 + random.nextInt(40));

        double[][] places = {{128, 662, 265}, {214, 676, 185}, {94, 706, 140}, {880, 655, 215}, {962, 676, 300},
                {812, 646, 130}};
        for (int i = 0; i < places.length; i++) {
            double[] p = places[i];
            firs.add(new Fir(p[0] + random.nextInt(24) - 12, p[1] + random.nextInt(12) - 6,
                    p[2] * (0.9 + random.nextDouble() * 0.2), random.nextInt(1000)));
        }
        for (Fir fir : firs) {
            treeArea.add(new Area(outline(fir)));
        }
        for (double x = LEFT + 14; x < RIGHT - 10; x += 13 + random.nextInt(16)) {
            if (Noise.fractal((float) x / 90, 0, seed, 2) > 0.47) {
                forest.add(new Fir(x, hill(x) + 8, 24 + random.nextInt(24), random.nextInt(1000)));
            }
        }
        stream = stream();
        streamArea = new Area(stream);
    }

    @Override
    public void sketch(Graphics2D pencil) {
        Area open = new Area(new Rectangle(0, 0, Sheet.WIDTH, Sheet.HEIGHT));
        open.subtract(treeArea);
        pencil.setClip(open);
        pencil.draw(line(this::ridge));
        for (Peak peak : peaks) {
            if (isVisible(peak)) {
                pencil.draw(crest(peak));
            }
        }
        pencil.draw(line(this::hill));
        pencil.draw(line(this::meadow));
        pencil.draw(stream);
        for (Fir fir : forest) {
            pencil.draw(outline(fir));
        }
        pencil.setClip(null);
        pencil.draw(sun);
        pencil.draw(birds);
        for (Fir fir : firs) {
            pencil.draw(outline(fir));
        }
    }

    @Override
    public List<Wash> washes(Part part) {
        return switch (part) {
            case SKY -> sky();
            case SUN -> sun();
            case MOUNTAINS -> mountains();
            case HILLS -> hills();
            case MEADOW -> snow();
            case TREES -> trees();
        };
    }

    private List<Wash> sky() {
        Area sky = band(x -> 50 + 8 * Math.sin(x / 60), this::ridge);
        double gap = 9;
        sky.subtract(new Area(new Ellipse2D.Double(sun.getX() - gap, sun.getY() - gap,
                sun.getWidth() + 2 * gap, sun.getHeight() + 2 * gap)));
        return List.of(
                new Wash(sky, light.sky, 0.95f, 16, 2, 0.5f, (x, y) -> Math.max(0.1f, 1.15f - y / 330f)),
                new Wash(sky, light.horizon, 0.95f, 18, 3, 0.25f, (x, y) -> between(0, (y - 110) / 190f, 1.1f)));
    }

    private List<Wash> sun() {
        return List.of(
                new Wash(sun, light.sun, 1.1f, 4, 1, 0.7f),
                new Wash(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        .createStrokedShape(birds), 0x4A4650, 1.3f, 2, 0, 0));
    }

    private List<Wash> mountains() {
        Area all = band(this::ridge, this::hill);
        Wash.Density fading = (x, y) -> Math.max(0.25f, 1.25f - (float) (y - ridge(x)) / 170f);
        List<Wash> washes = new ArrayList<>();
        washes.add(new Wash(all, light.shadow, 0.42f, 5, 1, 0.8f, fading));
        for (Peak peak : peaks) {
            if (isVisible(peak)) {
                double valley = valleyX(peak);
                Area shaded = new Area(shadedSide(peak, valley));
                shaded.intersect(all);
                double depth = (hill(peak.x) - peak.top) * 0.85;
                washes.add(new Wash(shaded, 0x7480B4, 0.95f, 7, 1, 0.4f, (x, y) ->
                        between(0, (float) (1.15 - (y - peak.top) / depth), 1)
                                * between(0, (float) (Math.abs(valley - x) / 70), 1)));
            }
        }
        return washes;
    }

    private List<Wash> hills() {
        List<Wash> washes = new ArrayList<>();
        washes.add(new Wash(band(this::hill, this::meadow), light.shadow, 0.95f, 5, 1, 0.8f,
                (x, y) -> Math.max(0.2f, 1.2f - (float) (y - hill(x)) / 95f)));
        Area wood = new Area();
        for (Fir fir : forest) {
            wood.add(new Area(outline(fir)));
        }
        wood.subtract(treeArea);
        washes.add(new Wash(wood, 0x5C82A0, 1.05f, 3, 1, 0.4f));
        return washes;
    }

    private List<Wash> snow() {
        Area snow = band(this::meadow, x -> BOTTOM + 7 * Math.sin(x / 50));
        snow.subtract(streamArea);
        Area shadows = new Area();
        double lean = sun.getCenterX() < Sheet.WIDTH / 2.0 ? 1 : -1;
        for (Fir fir : firs) {
            AffineTransform slanted = new AffineTransform();
            slanted.translate(fir.x + lean * fir.height * 0.33, fir.foot + 7);
            slanted.shear(0, 0.06 * lean);
            shadows.add(new Area(slanted.createTransformedShape(
                    new Ellipse2D.Double(-fir.height * 0.42, -fir.height * 0.055, fir.height * 0.84,
                            fir.height * 0.11))));
        }
        shadows.intersect(snow);
        Wash.Density drifts = (x, y) -> {
            float wave = Noise.fractal(x / 260f, y / 42f, seed + 3, 3);
            return between(0.06f, (wave - 0.36f) * 3.2f, 1) * (0.55f + (y - 560) / 330f);
        };
        return List.of(
                new Wash(snow, light.shadow, 0.95f, 7, 2, 0.9f, drifts),
                new Wash(snow, light.horizon, 0.4f, 9, 4, 0.1f, (x, y) -> between(0, (690 - y) / 110f, 1)),
                new Wash(shadows, light.shadow, 1.0f, 6, 3, 0.2f),
                new Wash(streamArea, 0x6FA9C4, 0.9f, 4, 1, 0.8f));
    }

    private List<Wash> trees() {
        List<Wash> washes = new ArrayList<>();
        for (int i = 0; i < firs.size(); i++) {
            Fir fir = firs.get(i);
            washes.add(new Wash(outline(fir), i % 2 == 0 ? 0x34606A : 0x3F6F6C, 1.45f, 3, 0, 0.4f,
                    (x, y) -> underSnow(fir, x, y)));
        }
        return washes;
    }

    /** Little pigment on top of each bough, where the snow lies, and plenty below. */
    private float underSnow(Fir fir, float x, float y) {
        double drooping = y - Math.abs(x - fir.x) * 0.55 + (Noise.fractal(x / 15, y / 15, seed + 5, 2) - 0.5) * 18;
        double bough = (drooping - fir.top()) / (fir.height * 0.93 / 9);
        float below = (float) (bough - Math.floor(bough));
        return 0.12f + between(0, (below - 0.2f) * 2.2f, 0.95f);
    }

    // --- Shapes ---

    private double ridge(double x) {
        double y = 415;
        for (Peak peak : peaks) {
            double slope = Math.abs(x - peak.x) / peak.halfWidth;
            y = Math.min(y, peak.top + (430 - peak.top) * Math.pow(slope, 0.88));
        }
        return y + (Noise.fractal((float) x / 26, 0, seed + 1, 3) - 0.5) * 26;
    }

    private double hill(double x) {
        return 492 - 42 * Math.sin((x + hillShift) / 210 + 2.6) - 14 * Math.sin((x - hillShift) / 63);
    }

    private double meadow(double x) {
        return 606 - 50 * Math.sin((x + hillShift / 2) / 300 + 0.3) - 8 * Math.sin(x / 80);
    }

    private boolean isVisible(Peak peak) {
        return peak.x > LEFT + 15 && peak.x < RIGHT - 15 && ridge(peak.x) > peak.top - 16
                && ridge(peak.x) < peak.top + 16;
    }

    /** The line that runs down from a summit and separates its bright side from the shaded one. */
    private Path2D crest(Peak peak) {
        Path2D line = new Path2D.Double();
        line.moveTo(peak.x, ridge(peak.x));
        for (int step = 1; step <= 7; step++) {
            line.lineTo(crestX(peak, step), crestY(peak, step));
        }
        return line;
    }

    private double crestX(Peak peak, int step) {
        return peak.x + shadeDirection() * step * 5 + (Noise.hash(step, (int) peak.top, seed) - 0.5) * 34;
    }

    private double crestY(Peak peak, int step) {
        double top = ridge(peak.x);
        return top + (hill(peak.x) - top) * 0.8 * step / 7;
    }

    private Shape shadedSide(Peak peak, double valley) {
        Path2D side = new Path2D.Double();
        side.moveTo(peak.x, ridge(peak.x) - 12);
        for (int step = 1; step <= 7; step++) {
            side.lineTo(crestX(peak, step), crestY(peak, step));
        }
        side.lineTo(crestX(peak, 7), Sheet.HEIGHT);
        side.lineTo(valley, Sheet.HEIGHT);
        side.lineTo(valley, 0);
        side.lineTo(peak.x, 0);
        side.closePath();
        return side;
    }

    /** Where the next mountain begins on the shaded side. */
    private double valleyX(Peak peak) {
        double end = peak.x + shadeDirection() * peak.halfWidth;
        for (Peak other : peaks) {
            if ((other.x - peak.x) * shadeDirection() > 0) {
                double share = peak.halfWidth / (peak.halfWidth + other.halfWidth);
                double height = (other.top - peak.top) * 0.35;
                double between = peak.x + (other.x - peak.x) * share + shadeDirection() * height;
                end = shadeDirection() > 0 ? Math.min(end, between) : Math.max(end, between);
            }
        }
        return end;
    }

    private double shadeDirection() {
        return sun.getCenterX() < Sheet.WIDTH / 2.0 ? 1 : -1;
    }

    private static Path2D line(DoubleUnaryOperator top) {
        Path2D path = new Path2D.Double();
        path.moveTo(LEFT, top.applyAsDouble(LEFT));
        for (int x = LEFT + 5; x <= RIGHT; x += 5) {
            path.lineTo(x, top.applyAsDouble(x));
        }
        return path;
    }

    /** The area between two lines, with the big firs left out so that they stay white until painted. */
    private Area band(DoubleUnaryOperator top, DoubleUnaryOperator bottom) {
        Path2D path = line(top);
        for (int x = RIGHT; x >= LEFT; x -= 5) {
            path.lineTo(x, bottom.applyAsDouble(x));
        }
        path.closePath();
        Area area = new Area(path);
        area.subtract(treeArea);
        return area;
    }

    private Path2D stream() {
        double top = meadow(600) + 2;
        Path2D path = new Path2D.Double();
        path.moveTo(455, BOTTOM + 4);
        path.curveTo(495, 705, 690, 692, 612, 648);
        path.curveTo(572, 628, 566, 618, 602, top);
        path.lineTo(613, top);
        path.curveTo(592, 620, 612, 630, 660, 646);
        path.curveTo(765, 690, 645, 712, 650, BOTTOM + 4);
        path.closePath();
        return path;
    }

    private static Path2D birds(double x, double y) {
        Path2D path = new Path2D.Double();
        double[][] birds = {{0, 0, 15}, {42, -23, 11}, {78, 7, 9}};
        for (double[] bird : birds) {
            double bx = x + bird[0];
            double by = y + bird[1];
            double wing = bird[2];
            path.moveTo(bx - wing, by - wing * 0.4);
            path.quadTo(bx - wing * 0.4, by - wing * 0.7, bx, by);
            path.quadTo(bx + wing * 0.4, by - wing * 0.7, bx + wing, by - wing * 0.4);
        }
        return path;
    }

    private static Shape outline(Fir fir) {
        Path2D path = new Path2D.Double();
        int boughs = 9;
        double h = fir.height;
        path.moveTo(fir.x, fir.top());
        for (int i = 1; i <= boughs; i++) {
            double width = h * 0.25 * i / boughs * (0.75 + 0.5 * Noise.hash(i, fir.shape, 3));
            double y = fir.top() + h * 0.93 * i / boughs;
            path.lineTo(fir.x + width, y);
            path.lineTo(fir.x + width * 0.45, y - h * 0.02);
        }
        path.lineTo(fir.x + h * 0.02, fir.foot);
        path.lineTo(fir.x - h * 0.02, fir.foot);
        for (int i = boughs; i >= 1; i--) {
            double width = h * 0.25 * i / boughs * (0.75 + 0.5 * Noise.hash(i, fir.shape, 4));
            double y = fir.top() + h * 0.93 * i / boughs;
            path.lineTo(fir.x - width * 0.45, y - h * 0.02);
            path.lineTo(fir.x - width, y);
        }
        path.closePath();
        return path;
    }

    private static float between(float low, float value, float high) {
        return Math.max(low, Math.min(high, value));
    }
}
