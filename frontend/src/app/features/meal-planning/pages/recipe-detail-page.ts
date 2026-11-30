import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { ConfirmDialog } from '../../../shared/components/confirm-dialog/confirm-dialog';
import { apiErrorMessage } from '../data/api-error';
import { RecipeDetailData } from '../data/recipe-detail-data';
import { RecipeDetail } from '../ui/recipe-detail';

/**
 * Smart Component (Feature-Schicht): die Rezeptdetailseite.
 *
 * Zeigt Zutaten, Zeiten, Quellhinweise und die eigenen Notizen (AC6). Eine
 * Notiz wird geschrieben (AC6), ein Rezept gelöscht (AC51) — das Löschen
 * fragt nach, weil es nicht zurückkommt.
 */
@Component({
  selector: 'app-recipe-detail-page',
  imports: [RecipeDetail, ConfirmDialog, RouterLink],
  template: `
    <div class="mp-stack">
      <a class="hm-link-action" routerLink="/essenplanung/rezepte">Zurück zu den Rezepten</a>

      @if (loading()) {
        <p class="mp-state">Rezept wird geladen …</p>
      } @else if (failed()) {
        <p class="mp-state mp-state--error" role="alert">
          Das Rezept konnte nicht geladen werden.
          <button type="button" class="hm-link-action" (click)="reload()">ERNEUT VERSUCHEN</button>
        </p>
      } @else if (recipe(); as recipe) {
        <app-recipe-detail
          [recipe]="recipe"
          (noteAdded)="addNote($event)"
          (deleteRequested)="askDelete()"
        />
      }

      @if (error(); as message) {
        <p class="mp-state mp-state--error" role="alert">{{ message }}</p>
      }
    </div>

    @if (deleteOpen()) {
      <app-confirm-dialog
        title="Rezept löschen"
        description="Das Rezept wird gelöscht. Die Notizen am Rezept werden mitgelöscht."
        [detail]="deleteDetail()"
        actionLabel="Rezept löschen"
        busyLabel="Wird gelöscht …"
        [busy]="busy()"
        (confirmed)="remove()"
        (cancelled)="deleteOpen.set(false)"
      />
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RecipeDetailPage implements OnInit {
  private readonly detailData = inject(RecipeDetailData);
  private readonly router = inject(Router);

  protected readonly recipe = computed(() => this.detailData.recipe.value() ?? null);
  protected readonly loading = computed(() => this.detailData.recipe.isLoading());
  protected readonly failed = computed(() => this.detailData.recipe.error() !== null);

  /** Läuft eine Aktion? */
  protected readonly busy = signal(false);
  /** Der allgemeine Fehlerhinweis der Oberfläche. */
  protected readonly error = signal<string | null>(null);
  /** Das Löschen wartet auf die Bestätigung. */
  protected readonly deleteOpen = signal(false);

  protected reload(): void {
    this.detailData.reload();
  }

  /** Schreibt eine eigene Notiz zum Gericht (AC6). */
  protected async addNote(text: string): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.detailData.addNote(text);
    } catch (error) {
      this.error.set(
        apiErrorMessage(error, {
          action: 'Die Notiz konnte nicht gespeichert werden.',
          invalid: 'Der Notiztext wurde nicht angenommen.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  protected askDelete(): void {
    this.deleteOpen.set(true);
  }

  /** Die Beschreibung des Löschens — nennt das Rezept. */
  protected deleteDetail(): string {
    const recipe = this.recipe();
    return recipe === null
      ? 'Das Rezept wird gelöscht.'
      : `„${recipe.title}" wird gelöscht.`;
  }

  /** Löscht das Rezept samt Notizen (AC51). */
  protected async remove(): Promise<void> {
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.detailData.remove();
      this.deleteOpen.set(false);
      await this.router.navigate(['/essenplanung/rezepte']);
    } catch (error) {
      this.deleteOpen.set(false);
      this.error.set(
        apiErrorMessage(error, {
          action: 'Das Rezept konnte nicht gelöscht werden.',
          conflict: 'Das Rezept kommt in einem aktiven Plan oder einem offenen Entwurf vor.',
        }),
      );
    } finally {
      this.busy.set(false);
    }
  }

  /** Beim erneuten Betreten der Seite wird der Stand neu gelesen. */
  ngOnInit(): void {
    this.detailData.onEnter();
  }
}
