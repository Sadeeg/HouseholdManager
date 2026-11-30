package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Set;

/**
 * Die Mengenumrechnung des Haushalts — Fachregel ohne Framework.
 *
 * <p>Der Faktor ist die Portionszahl des Haushalts geteilt durch die
 * Basisportionenzahl des Rezepts. Menge und Preis werden mit demselben
 * Faktor skaliert: die Menge auf eine Nachkommastelle gerundet (bei
 * Stückzahl-Einheiten ganzzahlig), der Preis auf zwei (Geld in Euro).
 * Zutaten ohne Zahl bleiben unverändert.
 */
public final class PortionScaler {

    /** Einheiten, in denen ganzzahlig gerechnet wird (Stückzahl). */
    private static final Set<String> PIECE_UNITS = Set.of(
            "st", "stk", "stück", "stueck", "stuck", "ei", "eier");

    private PortionScaler() {
    }

    /** Der Faktor: Portionszahl des Haushalts je Basisportionenzahl. */
    public static BigDecimal factor(int servings, int baseServings) {
        if (baseServings < 1) {
            return BigDecimal.ONE;
        }
        if (servings < 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(servings).divide(BigDecimal.valueOf(baseServings), 4, RoundingMode.HALF_UP);
    }

    /** Die skalierte Menge — eine Nachkommastelle, bei Stückzahl-Einheiten ganzzahlig. */
    public static BigDecimal amount(BigDecimal amount, BigDecimal factor, String unit) {
        if (amount == null) {
            return null;
        }
        BigDecimal scaled = amount.multiply(factor);
        return scaled.setScale(isPieceUnit(unit) ? 0 : 1, RoundingMode.HALF_UP);
    }

    /** Der skalierte Preis — Euro mit zwei Nachkommastellen. */
    public static BigDecimal price(BigDecimal price, BigDecimal factor) {
        if (price == null) {
            return null;
        }
        return price.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }

    /** Ist die Einheit eine Stückzahl-Einheit? */
    public static boolean isPieceUnit(String unit) {
        if (unit == null || unit.isBlank()) {
            return false;
        }
        return PIECE_UNITS.contains(unit.trim().toLowerCase(Locale.ROOT).replace(".", ""));
    }
}
