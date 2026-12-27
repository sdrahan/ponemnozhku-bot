package dev.drahan.ponemnozhku.painting;

import java.awt.Graphics2D;
import java.time.LocalDate;
import java.util.List;

/** What there is to paint on one date. */
interface Scene {

    /** Which scene a date gets. Winter is the only one so far; other seasons plug in here. */
    static Scene on(LocalDate date) {
        return new WinterScene(date);
    }

    void sketch(Graphics2D pencil);

    List<Wash> washes(Part part);
}
