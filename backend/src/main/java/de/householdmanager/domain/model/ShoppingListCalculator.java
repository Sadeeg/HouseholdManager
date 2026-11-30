package de.householdmanager.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Die Ableitung der Einkaufsliste — Fachregel ohne Framework.
 *
 * <p>Die Liste ist eine Ableitung: aktiver Plan + eigene Artikel −
 * Vorratsbestand. Die Zutaten werden je (Name, Einheit) zusammengefasst; die
 * Menge des Vorratsbestands wird abgezogen. Vollständig gedeckte Artikel
 * entfallen, teilweise gedeckte bleiben mit der Restmenge stehen (AC40).
 *
 * <p>Abgehakte Artikel bleiben sichtbar (AC54): für sie wird nichts abgezogen
 * — die bereits besorgte Menge steht ohnehin im Bestand.
 */
public final class ShoppingListCalculator {

    private ShoppingListCalculator() {
    }

    /**
     * Fasst die Vorkommen zusammen und zieht den Vorratsbestand ab.
     *
     * @param occurrences die Zutaten (skaliert) und die eigenen Artikel
     * @param stocks der Vorratsbestand des Haushalts
     * @return die Zeilen der Einkaufsliste in der Reihenfolge des ersten Auftretens
     */
    public static List<ShoppingListLine> aggregate(List<ShoppingListLine> occurrences,
            List<PantryStock> stocks) {
        Map<String, Group> groups = new LinkedHashMap<>();
        for (ShoppingListLine occurrence : occurrences) {
            if (occurrence == null || occurrence.name() == null || occurrence.name().isBlank()) {
                continue;
            }
            groups.computeIfAbsent(key(occurrence.name(), occurrence.unit()), ignored -> new Group())
                    .add(occurrence);
        }
        Map<String, PantryStock> stockByKey = new LinkedHashMap<>();
        for (PantryStock stock : stocks == null ? List.<PantryStock>of() : stocks) {
            if (stock != null) {
                stockByKey.put(key(stock.name(), stock.unit()), stock);
            }
        }

        List<ShoppingListLine> lines = new ArrayList<>();
        for (Group group : groups.values()) {
            ShoppingListLine line = group.toLine();
            if (line.checked()) {
                // Besorgte Artikel bleiben sichtbar, bis der Plan wechselt (AC54).
                lines.add(line);
                continue;
            }
            BigDecimal available = availableStock(stockByKey.get(group.groupKey), group.boughtAmount());
            if (line.amount() == null || available == null) {
                lines.add(line);
                continue;
            }
            BigDecimal remaining = line.amount().subtract(available);
            if (remaining.signum() <= 0) {
                // Vollständig gedeckt — der Artikel entfällt (AC40).
                continue;
            }
            lines.add(line.withAmount(remaining));
        }
        return List.copyOf(lines);
    }

    /** Die Summe der Preise der Zeilen. */
    public static BigDecimal total(List<ShoppingListLine> lines) {
        BigDecimal total = BigDecimal.ZERO;
        for (ShoppingListLine line : lines) {
            if (line.price() != null) {
                total = total.add(line.price());
            }
        }
        return total.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    /** Der Schlüssel eines Artikels: Name und Einheit in Kleinschreibung. */
    public static String key(String name, String unit) {
        String normalizedName = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        String normalizedUnit = unit == null ? "" : unit.trim().toLowerCase(Locale.ROOT);
        return normalizedName + "\u0001" + normalizedUnit;
    }

    /**
     * Der für die Liste verfügbare Bestand: der vorhandene Bestand abzüglich
     * der in dieser Planperiode bereits besorgten Menge.
     */
    private static BigDecimal availableStock(PantryStock stock, BigDecimal boughtInPeriod) {
        if (stock == null || stock.amount() == null) {
            return null;
        }
        BigDecimal available = stock.amount();
        if (boughtInPeriod != null) {
            available = available.subtract(boughtInPeriod);
        }
        return available.signum() < 0 ? BigDecimal.ZERO : available;
    }

    /** Die zusammengefasste Gruppe gleich benannter Zutaten. */
    private static final class Group {

        private final List<ShoppingListLine> occurrences = new ArrayList<>();
        private String groupKey = "";

        void add(ShoppingListLine occurrence) {
            if (occurrences.isEmpty()) {
                this.groupKey = ShoppingListCalculator.key(occurrence.name(), occurrence.unit());
            }
            occurrences.add(occurrence);
        }

        BigDecimal boughtAmount() {
            BigDecimal sum = null;
            for (ShoppingListLine occurrence : occurrences) {
                if (occurrence.checked() && occurrence.boughtAmount() != null) {
                    sum = sum == null ? occurrence.boughtAmount() : sum.add(occurrence.boughtAmount());
                }
            }
            return sum;
        }

        ShoppingListLine toLine() {
            ShoppingListLine first = occurrences.get(0);
            BigDecimal amount = null;
            BigDecimal price = null;
            RecipeCategory category = null;
            boolean checked = false;
            for (ShoppingListLine occurrence : occurrences) {
                if (occurrence.amount() != null) {
                    amount = amount == null ? occurrence.amount() : amount.add(occurrence.amount());
                }
                if (occurrence.price() != null) {
                    price = price == null ? occurrence.price() : price.add(occurrence.price());
                }
                if (category == null && occurrence.category() != null) {
                    category = occurrence.category();
                }
                checked = checked || occurrence.checked();
            }
            if (price != null) {
                price = price.setScale(2, java.math.RoundingMode.HALF_UP);
            }
            return new ShoppingListLine(first.name(), amount, first.unit(), price, category,
                    first.itemId(), first.planEntryId(), first.ingredientId(), checked, boughtAmount());
        }
    }
}
