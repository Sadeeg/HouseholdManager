package de.householdmanager.application.port.in;

import de.householdmanager.domain.model.RuleType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Eingehender Port: Plan, Entwürfe und Planbedienung (Issue #38, Phase 2).
 *
 * <p>Alle Operationen setzen eine angemeldete Person voraus und prüfen ihre
 * Mitgliedschaft (über {@link MembershipUseCase}).
 *
 * <p>Ein Entwurf umfasst sieben Abende und je Abend genau ein Gericht
 * (AC16, AC17). Der Entwurf entsteht aus einem Vorschlag des Modells, der
 * gegen die Hausregeln geprüft wird: bis zu drei Nachbesserungen, danach
 * bleibt der Entwurf mit seinen Verstößen liegen und ist nicht freigebbar
 * (AC23, AC25).
 *
 * <p>Implementierung: {@code application.usecase.MealPlanUseCaseImpl}.
 */
public interface MealPlanUseCase {

    /** Ein Abend in einem Entwurf. */
    record DraftEntryView(Long id, LocalDate planDate, Long recipeId, String title, String sourceUrl,
                           int servings, boolean recipeMissing, int activeMinutes) {
    }

    /** Ein Regelverstoß eines Entwurfs — die Verstoßart wird benannt (AC24). */
    record DraftViolationView(Long id, RuleType ruleType, String message) {
    }

    /** Der Entwurf mit seinen Abenden, Verstößen und Werten (AC26). */
    record DraftView(Long id, String status, LocalDate periodStart, LocalDate periodEnd, BigDecimal planValue,
                     BigDecimal netValue, int meatDays, int fishDays, int vegetarianDays,
                     List<DraftEntryView> entries, List<DraftViolationView> violations) {
    }

    /** Ein Abend im aktiven Plan. */
    record PlanEntryView(Long id, LocalDate planDate, Long recipeId, String title, int servings,
                          int activeMinutes, boolean skipped) {
    }

    /** Der aktive Plan mit seinen sieben Abenden. */
    record PlanView(Long id, LocalDate periodStart, LocalDate periodEnd, BigDecimal planValue,
                    LocalDate nextDraftDate, List<PlanEntryView> entries) {
    }

    /**
     * Erzeugt einen Entwurf (AC15): sieben Abende nach dem Ende des aktiven
     * Plans — ohne aktiven Plan die nächsten sieben Abende ab morgen.
     *
     * <p>Schlägt die Erzeugung fehl, entsteht kein leerer Entwurf und der
     * aktive Plan bleibt unverändert (AC27).
     */
    DraftView createDraft(String userId, long householdId);

    /**
     * Erzeugt einen Entwurf für eine vom Zeitgeber bestimmte Periode (AC14).
     *
     * <p>Der Zeitgeber entscheidet über den Zeitpunkt, die Anwendung über die
     * Periode: die Datumslogik des Laufs liegt im Adapter.
     */
    void createScheduledDraft(long householdId, LocalDate periodStart, LocalDate periodEnd);

    /** Der letzte Abend des aktiven Plans — leer, wenn es keinen aktiven Plan gibt. */
    Optional<LocalDate> activePlanPeriodEnd(long householdId);

    /** Gibt es einen offenen Entwurf, der mit dieser Periode beginnt? */
    boolean hasOpenDraft(long householdId, LocalDate periodStart);

    /** Gibt es überhaupt einen offenen Entwurf des Haushalts? */
    boolean hasOpenDrafts(long householdId);

    /** Die offenen Entwürfe des Haushalts (AC28). */
    List<DraftView> listDrafts(String userId, long householdId);

    /** Ein Entwurf mit seinen Abenden und Verstößen. */
    DraftView getDraft(String userId, long householdId, long draftId);

    /** Ändert die Portionszahl eines Gerichts im Entwurf (AC19). */
    DraftView updateDraftServings(String userId, long householdId, long draftId, long entryId, int servings);

    /** Übernimmt das fehlende Rezept eines Entwurfsabends (AC21). */
    DraftView importDraftRecipe(String userId, long householdId, long draftId, long entryId);

    /**
     * Gibt den Entwurf frei (AC32): er wird zum aktiven Plan, der bisherige
     * aktive Plan endet an seinem letzten Abend (AC33).
     *
     * <p>Gesperrt, solange ein Rezept fehlt (AC22) oder ein Verstoß offen ist
     * (AC25).
     */
    void releaseDraft(String userId, long householdId, long draftId);

    /** Verwirft den Entwurf (AC30) und erzeugt sofort einen neuen (AC31). */
    void discardDraft(String userId, long householdId, long draftId);

    /** Der aktive Plan des Haushalts — leer, wenn es keinen gibt. */
    Optional<PlanView> getActivePlan(String userId, long householdId);

    /** Markiert einen Abend als ausgefallen: die Gerichte rücken einen Tag weiter (AC35). */
    PlanView skipEvening(String userId, long householdId, long entryId);

    /** Tauscht zwei Abende des aktiven Plans (AC34). */
    PlanView swapEvenings(String userId, long householdId, long firstEntryId, long secondEntryId);

    /** Ersetzt ein Gericht des aktiven Plans durch ein anderes (AC52). */
    PlanView replaceMeal(String userId, long householdId, long entryId, Long recipeId, String sourceUrl);

    /** Ändert die Portionszahl eines Gerichts im aktiven Plan. */
    PlanView updateActiveServings(String userId, long householdId, long entryId, int servings);
}
