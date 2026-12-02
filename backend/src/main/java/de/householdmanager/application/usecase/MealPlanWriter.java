package de.householdmanager.application.usecase;

import de.householdmanager.application.port.out.MealPlanDraftRepository;
import de.householdmanager.application.port.out.MealPlanRepository;
import de.householdmanager.domain.model.MealPlan;
import de.householdmanager.domain.model.MealPlanDraft;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Die schreibende Grenze der Planung — die Transaktionen des Plans.
 *
 * <p>Die Use Case ({@code MealPlanUseCaseImpl}) orchestriert und fragt das
 * Modell; das Schreiben passiert hier, in einer Transaktion. So liegt der
 * Modellaufruf vor der schreibenden Transaktion (Issue #38): ein langer
 * Modellaufruf darf keine Datenbanktransaktion offen halten.
 *
 * <p>Die Freigabe ist ein Ganzes: der Entwurf wird zum aktiven Plan, der
 * bisherige aktive Plan endet, der Entwurf gilt als freigegeben — alles in
 * einer Transaktion.
 */
@Service
@RequiredArgsConstructor
public class MealPlanWriter {

    private final MealPlanRepository mealPlanRepository;
    private final MealPlanDraftRepository mealPlanDraftRepository;

    /** Speichert einen Entwurf mit seinen Abenden und Verstößen. */
    @Transactional
    public MealPlanDraft saveDraft(MealPlanDraft draft) {
        return mealPlanDraftRepository.save(draft);
    }

    /** Speichert einen Plan mit seinen Abenden. */
    @Transactional
    public MealPlan savePlan(MealPlan plan) {
        return mealPlanRepository.save(plan);
    }

    /** Verwirft einen Entwurf. */
    @Transactional
    public void discardDraft(MealPlanDraft draft) {
        mealPlanDraftRepository.save(draft);
    }

    /**
     * Gibt einen Entwurf frei: der bisherige aktive Plan endet, der Entwurf
     * wird zum aktiven Plan und gilt als freigegeben.
     */
    @Transactional
    public MealPlan releaseDraft(MealPlan newPlan, MealPlanDraft releasedDraft) {
        mealPlanRepository.endActive(newPlan.householdId());
        MealPlan saved = mealPlanRepository.save(newPlan);
        mealPlanDraftRepository.save(releasedDraft);
        return saved;
    }
}
