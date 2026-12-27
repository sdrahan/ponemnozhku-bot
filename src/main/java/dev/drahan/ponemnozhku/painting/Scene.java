package dev.drahan.ponemnozhku.painting;

import java.awt.Graphics2D;
import java.util.List;

/** What there is to paint on one date. */
interface Scene {

    void sketch(Graphics2D pencil);

    List<Wash> washes(Part part);
}
