package dev.drahan.ponemnozhku.painting;

import java.awt.Graphics2D;
import java.time.LocalDate;
import java.util.List;

/** What there is to paint on one date. */
interface Scene {

    /**
     * Which scene a date gets. Summer and autumn have none of their own yet and borrow the green one; they plug in
     * here.
     */
    static Scene on(LocalDate date) {
        int month = date.getMonthValue();
        return month >= 3 && month <= 11 ? new SpringScene(date) : new WinterScene(date);
    }

    void sketch(Graphics2D pencil);

    List<Wash> washes(Part part);
}
