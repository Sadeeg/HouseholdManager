package de.householdmanager.adapters.inbound.scheduler;

import de.householdmanager.application.port.in.MealPlanUseCase;
import de.householdmanager.application.port.out.HouseholdRepository;
import de.householdmanager.domain.model.Household;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Eingehender Adapter: der geplante Tageslauf der Essensplanung (AC14).
 *
 * <p>Der Adapter löst nur aus. Die Datumslogik liegt hier — über den
 * injizierten {@link Clock}: drei Tage vor dem letzten Abend des aktiven Plans
 * entsteht ein Entwurf für die sieben folgenden Abende; ohne aktiven Plan
 * für die nächsten sieben Abende ab morgen.
 *
 * <p>Der Zeitpunkt kommt aus der Konfiguration
 * ({@code householdmanager.planning.draft-cron}, {@code zone}); die Freigabe
 * der Planung steht im Composition Root.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MealPlanDraftJob {

    /** Wie viele Tage vor dem letzten Abend der Entwurf entsteht. */
    private static final int LEAD_DAYS = 3;

    /** Die Abende eines Entwurfs. */
    private static final int EVENINGS = 7;

    private final HouseholdRepository householdRepository;
    private final MealPlanUseCase mealPlanUseCase;
    private final Clock clock;

    /** Ein Lauf über alle Haushalte — der Zeitpunkt ist konfiguriert. */
    public void createDrafts() {
        LocalDate today = LocalDate.now(clock);
        List<Household> households = householdRepository.findAll();
        if (households.isEmpty()) {
            log.debug("Tageslauf Planung: kein Haushalt vorhanden.");
            return;
        }
        for (Household household : households) {
            try {
                createDraftFor(household.getId(), today);
            } catch (RuntimeException failure) {
                // Ein Haushalt ohne Modellzugang stoppt die anderen nicht.
                log.warn("Planentwurf für Haushalt {} nicht erzeugt: {}",
                        household.getId(), failure.getMessage());
            }
        }
    }

    private void createDraftFor(long householdId, LocalDate today) {
        Optional<LocalDate> planEnd = mealPlanUseCase.activePlanPeriodEnd(householdId);
        LocalDate periodStart;
        if (planEnd.isPresent()) {
            LocalDate end = planEnd.get();
            // Nur im Fenster um den Vortag: der Entwurf entsteht drei Tage vor
            // dem letzten Abend des aktiven Plans.
            if (end.isBefore(today) || end.isAfter(today.plusDays(LEAD_DAYS))) {
                return;
            }
            periodStart = end.plusDays(1);
            if (mealPlanUseCase.hasOpenDraft(householdId, periodStart)) {
                return;
            }
        } else {
            periodStart = today.plusDays(1);
            // Ohne aktiven Plan entsteht nur ein Entwurf — sonst sammeln sich
            // jeden Tag neue an.
            if (mealPlanUseCase.hasOpenDrafts(householdId)) {
                return;
            }
        }
        mealPlanUseCase.createScheduledDraft(householdId, periodStart, periodStart.plusDays(EVENINGS - 1L));
    }
}
