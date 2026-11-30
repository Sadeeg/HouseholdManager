import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { apiErrorMessage } from '../data/api-error';
import { MealPlanData } from '../data/meal-plan-data';
import { MealPlanDraftData } from '../data/meal-plan-draft-data';
import { RecipeData } from '../data/recipe-data';
import { formatDate } from '../model/format.model';
import { ActivePlan } from '../ui/active-plan';

/**
 * Smart Component (Feature-Schicht): der Bereich „Plan".
 *
 * Zeigt die sieben Abende des aktiven Plans mit Gericht und Portionen. Je
 * Abend lassen sich der Abend ausfallen (AC35), zwei Abende tauschen (AC34)
 * und das Gericht ersetzen (AC52).
 *
 * Ohne aktiven Plan nennt der Leerzustand den fehlenden Plan und die
 * Wartezeit des Entwurfs — der Entwurf entsteht im System, nicht hier.
 */
@Component({
  selector: 'app-plan-page',
  imports: [ActivePlan, RouterLink],
  template: `
    <div class="mp-stack">
      @if (loading()) {
        <p class="mp-state">Plan wird geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Der aktive Plan konnte nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else if (plan(); as plan) {
        <app-active-plan
          [plan]="plan"
          [recipes]="recipes()"
          [busy]="busy()"
          (skipRequested)="skip($event)"
          (swapRequested)="swap($event)"
          (replaceRequested)="replace($event)"
        />
      } @else {
        <p class="mp-empty" role="status">
          Kein aktiver Plan. Der Plan entsteht, sobald ein Entwurf freigegeben ist.
        </p>
        @if (waitingDraft(); as draft) {
          <p class="mp-hint">
            Der Entwurf für die Zeit vom {{ formatDate(draft.periodStart) }} bis zum
            {{ formatDate(draft.periodEnd) }} wartet noch auf seine Freigabe.
          </p>
          <a class="hm-link-action" routerLink="/essenplanung/entwuerfe">Zum Entwurf</a>
        } @else {
          <p class="mp-hint">
            Ohne aktiven Plan erzeugt das System den Entwurf für die nächsten sieben Abende — er
            erscheint dann unter „Entwürfe".
          </p>
        }
      }

      @if (error(); as message) {
        <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PlanPage implements OnInit {
  private readonly planData = inject(MealPlanData);
  private readonly draftData = inject(MealPlanDraftData);
  private readonly recipeData = inject(RecipeData);

  protected readonly plan = computed(() => this.planData.plan.value() ?? null);
  protected readonly loading = computed(() => this.planData.plan.isLoading());
  protected readonly failed = computed(() => this.planData.plan.error() !== null);

  /** Die Rezepte des Haushalts — als Ersatz für einen Abend (AC52). */
  protected readonly recipes = computed(() =>
    // Im Fehlerfall liefert der Resource-Stand keinen Wert — dann bleibt die
    // Auswahl leer, statt die Anzeige zu zerreißen.
    this.recipeData.recipes.error() !== null ? [] : (this.recipeData.recipes.value() ?? []),
  );

  /** Der Entwurf, der auf seine Freigabe wartet — im Leerzustand benannt. */
  protected readonly waitingDraft = computed(() => this.draftData.openDrafts()[0] ?? null);

  /** Läuft eine Aktion? */
  protected readonly busy = signal(false);
  /** Der allgemeine Fehlerhinweis der Oberfläche. */
  protected readonly error = signal<string | null>(null);

  /** Das Datum — für die Wartezeit des Entwurfs. */
  protected readonly formatDate = formatDate;

  protected reload(): void {
    this.planData.reload();
  }

  /** Markiert einen Abend als ausgefallen (AC35). */
  protected async skip(entryId: number): Promise<void> {
    await this.run(() => this.planData.skipEvening(entryId), 'Der Abend konnte nicht ausfallen.');
  }

  /** Tauscht zwei Abende (AC34). */
  protected async swap(change: { firstEntryId: number; secondEntryId: number }): Promise<void> {
    await this.run(
      () => this.planData.swapEvenings(change.firstEntryId, change.secondEntryId),
      'Die Abende konnten nicht getauscht werden.',
    );
  }

  /** Ersetzt das Gericht eines Abends (AC52). */
  protected async replace(change: { entryId: number; recipeId: number }): Promise<void> {
    await this.run(
      () => this.planData.replaceEntry(change.entryId, change.recipeId),
      'Das Gericht konnte nicht ersetzt werden.',
    );
  }

  /** Führt eine Planaktion aus und meldet einen Fehler allgemein. */
  private async run(action: () => Promise<void>, failure: string): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await action();
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: failure,
          invalid: 'Die Änderung wurde nicht angenommen.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.planData.onEnter();
    this.draftData.onEnter();
    this.recipeData.onEnter();
  }
}
