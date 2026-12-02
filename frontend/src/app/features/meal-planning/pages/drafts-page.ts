import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';

import { ConfirmDialog } from '../../../shared/components/confirm-dialog/confirm-dialog';
import { apiErrorMessage } from '../data/api-error';
import { HouseholdRuleData } from '../data/household-rule-data';
import { MealPlanDraftData } from '../data/meal-plan-draft-data';
import { MealPlanDraft } from '../model/meal-plan.model';
import { MealPlanDraft as MealPlanDraftDetail } from '../ui/meal-plan-draft';
import { MealPlanDrafts } from '../ui/meal-plan-drafts';

/**
 * Smart Component (Feature-Schicht): der Bereich „Entwürfe".
 *
 * Zeigt die offenen Entwürfe und prüft den gewählten: Abende, Portionen,
 * Verstöße, fehlende Rezepte. „Freigeben" ist gesperrt, solange ein Rezept
 * fehlt (AC22) oder ein Verstoß offen ist (AC25) — der Grund steht am Knopf.
 * „Verwerfen" fragt nach (AC30).
 *
 * Ein Entwurf entsteht auf Zuruf (AC15) — der Entwurfserzeugung folgt der
 * Hausregel: ohne gesetzten Wert erzeugt das System keinen Entwurf.
 */
@Component({
  selector: 'app-drafts-page',
  imports: [MealPlanDrafts, MealPlanDraftDetail, ConfirmDialog],
  template: `
    <div class="mp-stack">
      <div class="mp-row">
        <button
          type="button"
          class="hm-button hm-button--primary"
          [disabled]="busy() || !rulesSettled()"
          (click)="create()"
        >
          @if (busy()) {
            Wird erzeugt …
          } @else {
            Entwurf erzeugen
          }
        </button>
        @if (!rulesSettled()) {
          <span class="mp-hint">
            Ohne gesetzten Regelwert erzeugt das System keinen Entwurf.
          </span>
        }
      </div>

      @if (loading()) {
        <p class="mp-state">Entwürfe werden geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Die Entwürfe konnten nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else {
        <app-meal-plan-drafts [drafts]="drafts()" [selectedId]="selectedId()" (draftSelected)="select($event)" />

        @if (selected(); as draft) {
          <app-meal-plan-draft
            [draft]="draft"
            [busy]="busy()"
            (releaseRequested)="release($event)"
            (discardRequested)="askDiscard($event)"
            (servingsChanged)="changeServings(draft.id, $event)"
            (importRecipeRequested)="importRecipe(draft.id, $event)"
          />
        }
      }

      @if (error(); as message) {
        <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
      }
    </div>

    @if (discardId(); as draftId) {
      <app-confirm-dialog
        title="Entwurf verwerfen"
        description="Der Entwurf wird verworfen und verschwindet. Das System erzeugt sofort einen neuen Entwurf."
        [detail]="discardDescription()"
        actionLabel="Verwerfen"
        busyLabel="Wird verworfen …"
        [busy]="busy()"
        (confirmed)="discard(draftId)"
        (cancelled)="discardId.set(null)"
      />
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DraftsPage implements OnInit {
  private readonly draftData = inject(MealPlanDraftData);
  private readonly ruleData = inject(HouseholdRuleData);

  protected readonly drafts = computed(() => this.draftData.openDrafts());
  protected readonly loading = computed(() => this.draftData.drafts.isLoading());
  protected readonly failed = computed(() => this.draftData.drafts.error() != null);

  /** Der gerade geprüfte Entwurf. */
  protected readonly selectedId = signal<number | null>(null);
  /** Läuft eine Aktion? */
  protected readonly busy = signal(false);
  /** Der allgemeine Fehlerhinweis der Oberfläche. */
  protected readonly error = signal<string | null>(null);
  /** Der Entwurf, dessen Verwerfen bestätigt werden soll. */
  protected readonly discardId = signal<number | null>(null);

  /**
   * Wirkt mindestens eine Hausregel? Ohne gesetzten Wert erzeugt das System
   * keinen Entwurf — der Knopf bleibt dann gesperrt.
   */
  protected readonly rulesSettled = computed(() => this.ruleData.hasAnyValue());

  /** Der geprüfte Entwurf. */
  protected selected(): MealPlanDraft | null {
    const id = this.selectedId();
    if (id === null) {
      return null;
    }
    return this.drafts().find((draft) => draft.id === id) ?? null;
  }

  /** Die Beschreibung des Verwerfens — nennt den Entwurf. */
  protected discardDescription(): string {
    const draft = this.selected();
    return draft === null
      ? 'Der Entwurf wird verworfen.'
      : `Der Entwurf für die Zeit vom ${draft.periodStart} bis zum ${draft.periodEnd} wird verworfen.`;
  }

  protected reload(): void {
    this.draftData.reload();
  }

  protected select(draftId: number): void {
    this.selectedId.set(this.selectedId() === draftId ? null : draftId);
  }

  /** Erzeugt einen Entwurf (AC15). */
  protected async create(): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      const draft = await this.draftData.create();
      this.selectedId.set(draft.id);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Der Entwurf konnte nicht erzeugt werden.',
          unavailable: 'Das Modell ist gerade nicht erreichbar oder hat zu lange gebraucht.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Gibt den Entwurf frei (AC32). */
  protected async release(draftId: number): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.draftData.release(draftId);
      this.selectedId.set(null);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Der Entwurf konnte nicht freigegeben werden.',
          conflict: 'Der Entwurf ist noch nicht freigebbar — es fehlt ein Rezept oder ein Verstoß ist offen.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  protected askDiscard(draftId: number): void {
    this.selectedId.set(draftId);
    this.discardId.set(draftId);
  }

  /** Verwirft den Entwurf (AC30). */
  protected async discard(draftId: number): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.draftData.discard(draftId);
      this.discardId.set(null);
      this.selectedId.set(null);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Der Entwurf konnte nicht verworfen werden.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Ändert die Portionszahl eines Gerichts (AC19). */
  protected async changeServings(
    draftId: number,
    change: { entryId: number; servings: number },
  ): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.draftData.updateServings(draftId, change.entryId, change.servings);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Die Portionszahl konnte nicht geändert werden.',
          invalid: 'Die Portionszahl wurde nicht angenommen.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Übernimmt das fehlende Rezept eines Abends (AC21). */
  protected async importRecipe(draftId: number, entryId: number): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.draftData.importRecipe(draftId, entryId);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Das Rezept konnte nicht übernommen werden.',
          unavailable: 'Das Modell ist gerade nicht erreichbar oder hat zu lange gebraucht.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.draftData.onEnter();
    this.ruleData.onEnter();
  }
}
