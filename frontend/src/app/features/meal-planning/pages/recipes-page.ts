import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { apiErrorMessage } from '../data/api-error';
import { RecipeData } from '../data/recipe-data';
import { RecipeImportProposal } from '../model/recipe.model';
import { RecipeImport } from '../ui/recipe-import';
import { RecipeImportConfirm } from '../ui/recipe-import-confirm';
import { RecipeList } from '../ui/recipe-list';

/**
 * Smart Component (Feature-Schicht): der Bereich „Rezepte".
 *
 * Zeigt die Rezepte des Haushalts und führt die Übernahme: Quell-URL
 * eingeben (AC1), den Vorschlag prüfen und korrigieren (AC2) und erst danach
 * speichern (AC3). Fehler kommen als allgemeiner Hinweis (AC7) — der Text
 * entsteht in der Oberfläche, nicht aus der Antwort des Backends.
 */
@Component({
  selector: 'app-recipes-page',
  imports: [RecipeList, RecipeImport, RecipeImportConfirm],
  template: `
    <div class="mp-stack">
      @if (loading()) {
        <p class="mp-state">Rezepte werden geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Die Rezepte konnten nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else {
        @if (importOpen()) {
          <section class="mp-card" aria-labelledby="recipe-import-title">
            <h3 id="recipe-import-title" class="mp-section-title">Rezept übernehmen</h3>

            @if (proposal(); as proposal) {
              <app-recipe-import-confirm
                [proposal]="proposal"
                [busy]="busy()"
                (confirmed)="save($event)"
                (cancelled)="closeImport()"
              />
            } @else {
              <app-recipe-import
                [busy]="busy()"
                (importRequested)="propose($event)"
                (cancelled)="closeImport()"
              />
            }

            @if (error(); as message) {
              <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
            }
          </section>
        }

        <app-recipe-list
          [recipes]="recipes()"
          [empty]="recipes().length === 0"
          (recipeSelected)="open($event)"
          (importRequested)="openImport()"
        />
      }
    </div>
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RecipesPage implements OnInit {
  private readonly recipeData = inject(RecipeData);
  private readonly router = inject(Router);

  protected readonly recipes = computed(() => this.recipeData.recipes.value() ?? []);
  protected readonly loading = computed(() => this.recipeData.recipes.isLoading());
  protected readonly failed = computed(() => this.recipeData.recipes.error() !== null);

  /** Läuft die Übernahme (Vorschlag holen oder speichern)? */
  protected readonly busy = signal(false);
  /** Der Importabschnitt ist offen. */
  protected readonly importOpen = signal(false);
  /** Der Vorschlag des Modells zur Bestätigung (AC2). */
  protected readonly proposal = signal<RecipeImportProposal | null>(null);
  /** Der allgemeine Fehlerhinweis der Oberfläche (AC7). */
  protected readonly error = signal<string | null>(null);

  protected reload(): void {
    this.recipeData.reload();
  }

  protected openImport(): void {
    this.importOpen.set(true);
    this.proposal.set(null);
    this.error.set(null);
  }

  protected closeImport(): void {
    this.importOpen.set(false);
    this.proposal.set(null);
    this.error.set(null);
  }

  /** Holt den Vorschlag des Modells (AC2). */
  protected async propose(sourceUrl: string): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      this.proposal.set(await this.recipeData.proposeImport(sourceUrl));
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Das Rezept konnte nicht übernommen werden.',
          conflict: 'Diese Quell-URL ist bereits gespeichert.',
          invalid: 'Die Quell-URL wurde nicht angenommen.',
          unavailable: 'Für den Vorschlag fehlt der Zugang zum Modell.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Speichert das bestätigte Rezept (AC3). */
  protected async save(confirmed: {
    title: string;
    baseServings: number;
    activeMinutes: number;
    totalMinutes: number;
  }): Promise<void> {
    const proposal = this.proposal();
    if (proposal === null) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      const recipe = await this.recipeData.save({
        sourceUrl: proposal.sourceUrl,
        title: confirmed.title,
        baseServings: confirmed.baseServings,
        activeMinutes: confirmed.activeMinutes,
        totalMinutes: confirmed.totalMinutes,
        sourceHint: proposal.sourceHint,
        ingredients: proposal.ingredients.map((ingredient) => ({
          name: ingredient.name,
          amount: ingredient.amount,
          unit: ingredient.unit,
          note: ingredient.note,
          price: ingredient.price,
          category: ingredient.category,
        })),
        notes: proposal.hints,
      });
      this.closeImport();
      await this.router.navigate(['/essenplanung/rezepte', recipe.id]);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Das Rezept konnte nicht gespeichert werden.',
          conflict: 'Diese Quell-URL ist bereits gespeichert.',
          invalid: 'Die Angaben wurden nicht angenommen.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  protected open(recipeId: number): void {
    void this.router.navigate(['/essenplanung/rezepte', recipeId]);
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.recipeData.onEnter();
  }
}
