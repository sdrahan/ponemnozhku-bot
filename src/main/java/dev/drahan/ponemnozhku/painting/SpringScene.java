package dev.drahan.ponemnozhku.painting;

import static dev.drahan.ponemnozhku.painting.Shapes.BOTTOM;
import static dev.drahan.ponemnozhku.painting.Shapes.LEFT;
import static dev.drahan.ponemnozhku.painting.Shapes.RIGHT;
import static dev.drahan.ponemnozhku.painting.Shapes.between;
import static dev.drahan.ponemnozhku.painting.Shapes.circle;
import static dev.drahan.ponemnozhku.painting.Shapes.line;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;

/** Blossoming trees by a stream, green hills with a cottage and the last snow on far mountains. */
final class SpringScene implements Scene {

    /** Colours that belong together: upper sky, sky at the horizon, sun, grass, blossom and its shaded side. */
    private record Mood(int sky, int horizon, int sun, int grass, int blossom, int shade) {
    }

    private static final List<Mood> MOODS = List.of(
            new Mood(0x7DB4DC, 0xFBE3C0, 0xF2B33D, 0xA9C46C, 0xFBD0DB, 0xE492AE),   // cherry
            new Mood(0x8DBBE0, 0xF8D3CF, 0xF0A95A, 0xB4C96A, 0xFAF1E8, 0xC9C6BC),   // apple, nearly white
            new Mood(0x86B9D2, 0xFAE8AE, 0xF3BE3C, 0x9CC078, 0xFBD6C6, 0xE99F92),   // peach
            new Mood(0x9AAEDC, 0xF9CDB9, 0xEF9A55, 0xA6C07A, 0xEBD5F0, 0xB79ACF),   // lilac
            new Mood(0x74ADD3, 0xE6EFD8, 0xF5C648, 0xB9CC5E, 0xDCE8A6, 0x9FBE63));  // young leaves

    private static final int[] FLOWERS = {0xE8604C, 0xF2BE2E, 0x8C6CC4};

    private record Tree(double x, double foot, double height, Area crown, Area trunk) {
    }

    private final int seed;
    private final Mood mood;
    private final double shift;
    private final Ellipse2D sun;
    private final Path2D birds;
    private final Path2D stream = stream();
    private final List<Tree> trees = new ArrayList<>();
    private final Area treeArea = new Area();
    private final Area bushes = new Area();
    private final Area walls;
    private final Area roof;
    private final Area openings;
    private final List<Area> flowers = new ArrayList<>();
    private final Area flowerArea = new Area();

    SpringScene(LocalDate date) {
        Random random = new Random(date.toEpochDay() * 6151);
        random.nextInt();
        seed = random.nextInt(1_000_000);
        mood = MOODS.get(Math.floorMod(date.toEpochDay() * 3, MOODS.size()));
        shift = random.nextDouble() * 200 - 100;

        double sunX = 400 + random.nextInt(300);
        double sunY = 130 + random.nextInt(50);
        sun = circle(sunX, sunY, 50);
        birds = Shapes.birds(sunX > 550 ? sunX - 230 : sunX + 170, sunY + 10 + random.nextInt(40));

        double[][] places = {{170, 690, 390}, {318, 640, 210}, {900, 672, 330}};
        for (double[] place : places) {
            trees.add(tree(place[0] + random.nextInt(40) - 20, place[1] + random.nextInt(14) - 7,
                    place[2] * (0.92 + random.nextDouble() * 0.16), random));
        }
        // The big trees stand in front of the small one.
        trees.get(1).crown.subtract(trees.getFirst().crown);
        trees.get(1).trunk.subtract(trees.getFirst().crown);
        for (Tree tree : trees) {
            treeArea.add(tree.crown);
            treeArea.add(tree.trunk);
        }

        double houseX = 520 + random.nextInt(170);
        double houseY = nearHill(houseX) + 14;
        walls = polygon(houseX - 34, houseY, houseX - 34, houseY - 30, houseX + 34, houseY - 30, houseX + 34, houseY);
        roof = polygon(houseX - 43, houseY - 29, houseX - 26, houseY - 57, houseX + 26, houseY - 57,
                houseX + 43, houseY - 29);
        openings = new Area(new Rectangle((int) houseX - 5, (int) houseY - 19, 10, 19));
        openings.add(new Area(new Rectangle((int) houseX - 25, (int) houseY - 20, 9, 9)));
        openings.add(new Area(new Rectangle((int) houseX + 16, (int) houseY - 20, 9, 9)));
        for (double x = LEFT + 20; x < RIGHT - 20; x += 15 + random.nextInt(18)) {
            boolean nextToHouse = Math.abs(x - houseX) > 48 && Math.abs(x - houseX) < 105;
            if (nextToHouse || Noise.fractal((float) x / 80, 0, seed, 2) > 0.56) {
                double size = 9 + random.nextInt(10);
                bushes.add(new Area(circle(x, nearHill(x) - size * 0.4, size)));
                bushes.add(new Area(circle(x + size * 0.8, nearHill(x) - size * 0.1, size * 0.75)));
            }
        }
        bushes.subtract(treeArea);
        bushes.subtract(walls);
        bushes.subtract(roof);
        plantFlowers(random);
    }

    @Override
    public void sketch(Graphics2D pencil) {
        Area open = new Area(new Rectangle(0, 0, Sheet.WIDTH, Sheet.HEIGHT));
        open.subtract(treeArea);
        pencil.setClip(open);
        pencil.draw(line(this::ridge));
        pencil.draw(line(this::farHill));
        pencil.draw(bushes);
        pencil.draw(line(this::meadow));
        pencil.draw(stream);
        pencil.draw(walls);
        pencil.draw(roof);
        pencil.draw(openings);
        open.subtract(walls);
        open.subtract(roof);
        pencil.setClip(open);
        pencil.draw(line(this::nearHill));
        pencil.setClip(null);
        pencil.draw(sun);
        pencil.draw(birds);
        for (Area kind : flowers) {
            pencil.draw(kind);
        }
        for (Tree tree : trees) {
            pencil.draw(tree.crown);
            pencil.draw(tree.trunk);
        }
    }

    @Override
    public List<Wash> washes(Part part) {
        return switch (part) {
            case SKY -> sky();
            case SUN -> sun();
            case MOUNTAINS -> mountains();
            case HILLS -> hills();
            case MEADOW -> grass();
            case TREES -> blossom();
        };
    }

    private List<Wash> sky() {
        Area sky = band(x -> 50 + 8 * Math.sin(x / 60), this::ridge);
        sky.subtract(new Area(circle(sun.getCenterX(), sun.getCenterY(), 59)));
        // Clouds are bare paper.
        Wash.Density clouds = (x, y) -> between(0.05f,
                (0.62f - Noise.fractal(x / 210f, y / 75f, seed + 11, 4)) * 7, 1) * Math.max(0.15f, 1.2f - y / 360f);
        return List.of(
                new Wash(sky, mood.sky, 1.15f, 16, 2, 0.4f, clouds),
                new Wash(sky, mood.horizon, 0.9f, 18, 3, 0.2f, (x, y) -> between(0, (y - 130) / 190f, 1.1f)));
    }

    private List<Wash> sun() {
        return List.of(
                new Wash(sun, mood.sun, 1.1f, 4, 1, 0.7f),
                new Wash(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                        .createStrokedShape(birds), 0x4A4650, 1.3f, 2, 0, 0));
    }

    private List<Wash> mountains() {
        Area all = band(this::ridge, this::farHill);
        // The highest places keep some snow.
        Wash.Density belowSnow = (x, y) -> {
            float ragged = (Noise.fractal(x / 22f, y / 34f, seed + 5, 3) - 0.5f) * 110;
            return between(0.12f, (y + ragged - 318) / 22f, 1) * Math.max(0.35f, 1.3f - (y - 300) / 190f);
        };
        return List.of(
                new Wash(all, 0x7F9CC4, 1.0f, 6, 1, 0.6f, belowSnow),
                new Wash(all, 0x9DC0B4, 0.7f, 6, 2, 0.2f, (x, y) -> between(0, (y - 360) / 90f, 1)));
    }

    private List<Wash> hills() {
        Area far = band(this::farHill, this::nearHill);
        Area near = band(this::nearHill, this::meadow);
        for (Area area : List.of(far, near)) {
            area.subtract(walls);
            area.subtract(roof);
            area.subtract(bushes);
        }
        return List.of(
                new Wash(far, 0x8FB58F, 1.0f, 5, 1, 0.8f,
                        (x, y) -> Math.max(0.45f, 1.2f - (float) (y - farHill(x)) / 110f)),
                new Wash(near, 0x9DBB62, 1.05f, 5, 1, 0.8f,
                        (x, y) -> Math.max(0.4f, 1.2f - (float) (y - nearHill(x)) / 130f)),
                new Wash(bushes, 0x5F9160, 1.15f, 3, 1, 0.6f),
                new Wash(roof, 0xCF6A4B, 1.15f, 1.5f, 0, 0.6f),
                new Wash(walls, 0xEBD9BC, 0.8f, 1.5f, 0, 0.6f),
                new Wash(openings, 0x6B6470, 1.1f, 1, 0, 0.2f));
    }

    private List<Wash> grass() {
        Area grass = band(this::meadow, x -> BOTTOM + 7 * Math.sin(x / 50));
        Area water = new Area(stream);
        water.subtract(treeArea);
        grass.subtract(water);
        Area shadows = new Area();
        double lean = sun.getCenterX() < Sheet.WIDTH / 2.0 ? 1 : -1;
        for (Tree tree : trees) {
            shadows.add(new Area(new Ellipse2D.Double(tree.x + (lean * 0.16 - 0.36) * tree.height, tree.foot - 6,
                    tree.height * 0.72, tree.height * 0.1)));
        }
        shadows.intersect(grass);
        grass.subtract(flowerArea);
        shadows.subtract(flowerArea);
        Wash.Density waves = (x, y) ->
                0.55f + between(0, (Noise.fractal(x / 190f, y / 34f, seed + 3, 3) - 0.35f) * 2.4f, 0.8f);
        List<Wash> washes = new ArrayList<>(List.of(
                new Wash(grass, mood.grass, 1.0f, 3, 1, 0.8f, waves),
                new Wash(grass, 0x6FA067, 0.6f, 3, 3, 0.1f, (x, y) -> between(0, (y - 640) / 110f, 1)),
                new Wash(shadows, 0x6C9C78, 0.8f, 6, 3, 0.2f),
                new Wash(water, 0x6DB2D2, 0.95f, 4, 1, 0.8f)));
        for (int i = 0; i < flowers.size(); i++) {
            washes.add(new Wash(flowers.get(i), FLOWERS[i], 1.25f, 1, 0, 0.3f));
        }
        return washes;
    }

    private List<Wash> blossom() {
        List<Wash> washes = new ArrayList<>();
        for (Tree tree : trees) {
            double lit = sun.getCenterX() < tree.x ? -1 : 1;
            double middle = tree.foot - tree.height * 0.66;
            // Clumps of blossom: bright on top and towards the sun, darker below.
            Wash.Density clumps = (x, y) -> {
                float side = (float) ((y - middle) / tree.height * 1.5 - lit * (x - tree.x) / tree.height * 0.8);
                return between(0, (Noise.fractal(x / 17f, y / 14f, seed + 21, 3) - 0.5f) * 4 + side, 1.1f);
            };
            washes.add(new Wash(tree.crown, mood.blossom, 0.95f, 5, 1, 0.9f));
            washes.add(new Wash(tree.crown, mood.shade, 0.75f, 5, 1, 0.1f, clumps));
            washes.add(new Wash(tree.crown, 0xA9C46C, 0.7f, 5, 1, 0, (x, y) ->
                    between(0, (Noise.fractal(x / 9f, y / 9f, seed + 31, 2) - 0.68f) * 8, 1)));
            // Bare below, half hidden behind blossom above.
            washes.add(new Wash(tree.trunk, 0x7A5A4C, 1.35f, 2, 0, 0.5f, (x, y) -> {
                float bare = between(0, (float) ((y - middle) / tree.height * 5 - 0.3), 1);
                float peeking = (Noise.fractal(x / 14f, y / 14f, seed + 41, 2) - 0.32f) * 3;
                return Math.max(bare, between(0.1f, peeking, 0.85f));
            }));
        }
        return washes;
    }

    // --- Shapes ---

    private double ridge(double x) {
        return 338 - 52 * Math.sin((x + shift) / 118) - 26 * Math.sin((x - shift) / 51 + 1)
                + (Noise.fractal((float) x / 30, 0, seed + 1, 3) - 0.5) * 46;
    }

    private double farHill(double x) {
        return 432 - 26 * Math.sin((x + shift) / 170 + 2.2) - 8 * Math.sin((x - shift) / 57);
    }

    private double nearHill(double x) {
        return 512 - 30 * Math.sin((x - shift) / 230 + 0.6) - 7 * Math.sin(x / 74);
    }

    private double meadow(double x) {
        return 606 - 24 * Math.sin((x + shift / 2) / 280 + 0.3) - 6 * Math.sin(x / 80);
    }

    private Area band(DoubleUnaryOperator top, DoubleUnaryOperator bottom) {
        Area area = Shapes.band(top, bottom);
        area.subtract(treeArea);
        return area;
    }

    /** Many small clumps make a loose crown with gaps to look through; the branches reach into it. */
    private static Tree tree(double x, double foot, double height, Random random) {
        double middle = foot - height * 0.64;
        double fork = foot - height * 0.33;
        Area crown = new Area();
        for (int i = 0; i < 90; i++) {
            double angle = random.nextDouble() * 2 * Math.PI;
            double reach = Math.pow(random.nextDouble(), 0.42);
            double flat = Math.sin(angle) > 0 ? 0.17 : 0.27;
            double radius = height * (0.024 + random.nextDouble() * 0.036);
            Ellipse2D clump = new Ellipse2D.Double(x + Math.cos(angle) * reach * height * 0.29 - radius * 1.25,
                    middle + Math.sin(angle) * reach * height * flat - radius, radius * 2.5, radius * 2);
            crown.add(new Area(clump));
        }
        Path2D stem = new Path2D.Double();
        double lean = (random.nextDouble() - 0.5) * height * 0.05;
        stem.moveTo(x - height * 0.045, foot + 2);
        stem.quadTo(x - height * 0.018, foot - height * 0.05, x + lean - height * 0.016, fork);
        stem.lineTo(x + lean + height * 0.016, fork);
        stem.quadTo(x + height * 0.02, foot - height * 0.05, x + height * 0.045, foot + 2);
        stem.quadTo(x, foot - height * 0.012, x - height * 0.045, foot + 2);
        Area trunk = new Area(stem);
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI * (0.1 + 0.8 * (i + random.nextDouble() * 0.6) / 5.6);
            double tipX = x + Math.cos(angle) * height * 0.23;
            double tipY = middle - Math.sin(angle) * height * 0.17 + height * 0.05;
            trunk.add(branch(x + lean, fork + height * 0.02, tipX, tipY, height * 0.011));
        }
        return new Tree(x, foot, height, crown, trunk);
    }

    /** Thick where it starts, a point where it ends. */
    private static Area branch(double fromX, double fromY, double toX, double toY, double thickness) {
        double bendX = fromX + (toX - fromX) * 0.3;
        double bendY = fromY + (toY - fromY) * 0.6;
        Path2D path = new Path2D.Double();
        path.moveTo(fromX - thickness, fromY);
        path.quadTo(bendX - thickness * 0.7, bendY, toX, toY);
        path.quadTo(bendX + thickness * 0.7, bendY + thickness * 0.7, fromX + thickness, fromY);
        path.closePath();
        return new Area(path);
    }

    /** Small and dense far away, larger towards the viewer. */
    private void plantFlowers(Random random) {
        Area taken = new Area(treeArea);
        taken.add(new Area(stream));
        for (int kind = 0; kind < FLOWERS.length; kind++) {
            Path2D dots = new Path2D.Double();
            for (int i = 0; i < 46; i++) {
                double near = random.nextDouble();
                double x = LEFT + 15 + random.nextDouble() * (RIGHT - LEFT - 30);
                double y = meadow(x) + 14 + near * (BOTTOM - 26 - meadow(x));
                double radius = 2.4 + near * 3.8;
                boolean patch = Noise.fractal((float) x / 120, (float) y / 50, seed + 60 + kind, 2) > 0.47;
                if (patch && !taken.intersects(x - radius - 4, y - radius - 4, 2 * radius + 8, 2 * radius + 8)) {
                    Shape dot = new Ellipse2D.Double(x - radius, y - radius * 0.8, 2 * radius, 1.6 * radius);
                    dots.append(dot, false);
                    flowerArea.add(new Area(circle(x, y, radius + 1)));
                }
            }
            flowers.add(new Area(dots));
        }
    }

    private static Path2D stream() {
        Path2D path = new Path2D.Double();
        path.moveTo(470, BOTTOM + 4);
        path.curveTo(505, 712, 700, 700, 640, 660);
        path.curveTo(600, 636, 590, 626, 622, 600);
        path.lineTo(634, 600);
        path.curveTo(616, 626, 640, 640, 690, 656);
        path.curveTo(785, 694, 665, 716, 672, BOTTOM + 4);
        path.closePath();
        return path;
    }

    private static Area polygon(double... points) {
        Path2D path = new Path2D.Double();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) {
            path.lineTo(points[i], points[i + 1]);
        }
        path.closePath();
        return new Area(path);
    }
}
