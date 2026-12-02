import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRouteSnapshot, NavigationEnd, Router } from '@angular/router';
import { filter, firstValueFrom, map, startWith } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import { Recipe, RecipeNote } from '../model/recipe.model';
import { RecipeApi } from './recipe-api';

/**
 * Reaktiver Lesezugriff auf ein einzelnes Rezept des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange die
 * Rezeptseite aktiv ist. Die Kennung steht in der Route — der Service liest
 * sie aus dem Router-Zustand, damit die Seite sie nicht doppelt hält.
 */
@Injectable()
export class RecipeDetailData {
  private readonly recipeApi = inject(RecipeApi);
  private readonly workspace = inject(WorkspaceService);
  private readonly router = inject(Router);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  /**
   * Der Wert des Route-Parameters `recipeId` — null, wenn die aktive Route
   * ihn nicht trägt.
   *
   * Warum der Router-Zustand statt `ActivatedRoute`: Der route-scoped Provider
   * der Route liegt **unterhalb** des Outlet-Injektoren. `ActivatedRoute` ist
   * aber nur dort — und in der Root-Route — an eine Route gebunden. Der
   * Provider sah deshalb die **Root**-Route ohne Parameter: die Kennung blieb
   * `null`, die URL der Ressource `undefined`, der `httpResource` blieb
   * untätig und die Seite zeigte gar nichts (Issue #38). Der Router-Zustand
   * kennt die Route mit dem Parameter; er wird nach jeder Navigation neu
   * gelesen.
   */
  private readonly recipeIdParam = toSignal(
    this.router.events.pipe(
      filter((event): event is NavigationEnd => event instanceof NavigationEnd),
      startWith(null),
      map(() => recipeIdOf(this.router.routerState.snapshot.root)),
    ),
  );

  /** Die Kennung des gezeigten Rezepts — null, wenn die Route sie nicht nennt. */
  readonly recipeId = computed(() => {
    const raw = this.recipeIdParam();
    const parsed = raw === null ? Number.NaN : Number(raw);
    return Number.isInteger(parsed) && parsed > 0 ? parsed : null;
  });

  readonly recipe = httpResource<Recipe>(() => {
    const householdId = this.householdId();
    const recipeId = this.recipeId();
    if (householdId === null || recipeId === null) {
      return undefined;
    }
    return this.recipeApi.detailUrl(householdId, recipeId);
  });

  private readonly visited = signal(false);

  /** Beim erneuten Betreten der Seite wird neu gelesen. */
  onEnter(): void {
    if (this.visited()) {
      this.reload();
    }
    this.visited.set(true);
  }

  reload(): void {
    if (this.householdId() !== null && this.recipeId() !== null) {
      this.recipe.reload();
    }
  }

  /** Schreibt eine eigene Notiz zum Gericht (AC6). */
  async addNote(text: string): Promise<RecipeNote> {
    const note = await firstValueFrom(
      this.recipeApi.addNote(this.requiredHouseholdId(), this.requiredRecipeId(), text),
    );
    this.reload();
    return note;
  }

  /** Löscht das Rezept samt Notizen (AC51). */
  async remove(): Promise<void> {
    await firstValueFrom(this.recipeApi.remove(this.requiredHouseholdId(), this.requiredRecipeId()));
  }

  private requiredHouseholdId(): number {
    const householdId = this.householdId();
    if (householdId === null) {
      throw new Error('Kein Haushalt gewählt.');
    }
    return householdId;
  }

  private requiredRecipeId(): number {
    const recipeId = this.recipeId();
    if (recipeId === null) {
      throw new Error('Kein Rezept gewählt.');
    }
    return recipeId;
  }
}

/**
 * Der Wert des Parameters `recipeId` der aktiven Route — null, wenn keine
 * Route ihn trägt.
 */
function recipeIdOf(root: ActivatedRouteSnapshot): string | null {
  const route = routeWithParam(root, 'recipeId');
  return route === null ? null : route.paramMap.get('recipeId');
}

/** Die Route, die den Parameter trägt — null, wenn keine Route ihn trägt. */
function routeWithParam(
  route: ActivatedRouteSnapshot,
  param: string,
): ActivatedRouteSnapshot | null {
  if (route.paramMap.has(param)) {
    return route;
  }
  for (const child of route.children) {
    const found = routeWithParam(child, param);
    if (found !== null) {
      return found;
    }
  }
  return null;
}
