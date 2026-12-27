package dev.drahan.ponemnozhku.painting;

import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.function.DoubleUnaryOperator;

/** Shapes that more than one scene needs. */
final class Shapes {

    static final int LEFT = 45;
    static final int RIGHT = Sheet.WIDTH - 45;
    static final int BOTTOM = 757;

    private Shapes() {
    }

    static Path2D line(DoubleUnaryOperator top) {
        Path2D path = new Path2D.Double();
        path.moveTo(LEFT, top.applyAsDouble(LEFT));
        for (int x = LEFT + 5; x <= RIGHT; x += 5) {
            path.lineTo(x, top.applyAsDouble(x));
        }
        return path;
    }

    /** The area between two lines. */
    static Area band(DoubleUnaryOperator top, DoubleUnaryOperator bottom) {
        Path2D path = line(top);
        for (int x = RIGHT; x >= LEFT; x -= 5) {
            path.lineTo(x, bottom.applyAsDouble(x));
        }
        path.closePath();
        return new Area(path);
    }

    static Ellipse2D circle(double x, double y, double radius) {
        return new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius);
    }

    static Path2D birds(double x, double y) {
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

    static float between(float low, float value, float high) {
        return Math.max(low, Math.min(high, value));
    }
}
