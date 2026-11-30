package de.householdmanager.adapters.inbound.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.householdmanager.application.port.in.MealPlanUseCase;
import de.householdmanager.application.port.out.HouseholdRepository;
import de.householdmanager.domain.model.Household;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Test des Tageslaufs der Planung (AC14): drei Tage vor dem letzten Abend des
 * aktiven Plans entsteht ein Entwurf für die sieben folgenden Abende.
 */
@ExtendWith(MockitoExtension.class)
class MealPlanDraftJobTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    @Mock
    private HouseholdRepository householdRepository;

    @Mock
    private MealPlanUseCase mealPlanUseCase;

    private MealPlanDraftJob job;

    @BeforeEach
    void setUp() {
        job = new MealPlanDraftJob(householdRepository, mealPlanUseCase,
                Clock.fixed(Instant.parse("2026-01-01T04:00:00Z"), ZoneOffset.UTC));
        when(householdRepository.findAll()).thenReturn(List.of(
                Household.builder().id(1L).name("Haushalt Müller").build()));
    }

    @Test
    void createDrafts_threeDaysBeforeThePlanEnd_createsADraft() {
        when(mealPlanUseCase.activePlanPeriodEnd(1L)).thenReturn(Optional.of(TODAY.plusDays(3)));
        when(mealPlanUseCase.hasOpenDraft(anyLong(), any())).thenReturn(false);

        job.createDrafts();

        // Die sieben Abende nach dem letzten Abend des aktiven Plans.
        verify(mealPlanUseCase).createScheduledDraft(1L, TODAY.plusDays(4), TODAY.plusDays(10));
    }

    @Test
    void createDrafts_withoutActivePlan_createsADraftForTheNextSevenEvenings() {
        when(mealPlanUseCase.activePlanPeriodEnd(1L)).thenReturn(Optional.empty());
        when(mealPlanUseCase.hasOpenDrafts(1L)).thenReturn(false);

        job.createDrafts();

        verify(mealPlanUseCase).createScheduledDraft(1L, TODAY.plusDays(1), TODAY.plusDays(7));
    }

    @Test
    void createDrafts_withAnOpenDraft_createsNothing() {
        when(mealPlanUseCase.activePlanPeriodEnd(1L)).thenReturn(Optional.of(TODAY.plusDays(3)));
        when(mealPlanUseCase.hasOpenDraft(anyLong(), any())).thenReturn(true);

        job.createDrafts();

        verify(mealPlanUseCase, never()).createScheduledDraft(anyLong(), any(), any());
    }

    @Test
    void createDrafts_withAnExistingOpenDraftAndWithoutActivePlan_createsNothing() {
        when(mealPlanUseCase.activePlanPeriodEnd(1L)).thenReturn(Optional.empty());
        when(mealPlanUseCase.hasOpenDrafts(1L)).thenReturn(true);

        job.createDrafts();

        verify(mealPlanUseCase, never()).createScheduledDraft(anyLong(), any(), any());
    }

    @Test
    void createDrafts_whenThePlanEndsLater_createsNothing() {
        when(mealPlanUseCase.activePlanPeriodEnd(1L)).thenReturn(Optional.of(TODAY.plusDays(10)));

        job.createDrafts();

        verify(mealPlanUseCase, never()).createScheduledDraft(anyLong(), any(), any());
    }
}
