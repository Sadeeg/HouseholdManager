import { Routes } from '@angular/router';

import { HouseholdRuleData } from './data/household-rule-data';
import { MealPlanData } from './data/meal-plan-data';
import { MealPlanDraftData } from './data/meal-plan-draft-data';
import { PantryData } from './data/pantry-data';
import { PlanningStatisticsData } from './data/planning-statistics-data';
import { RecipeData } from './data/recipe-data';
import { RecipeDetailData } from './data/recipe-detail-data';
import { ShoppingListData } from './data/shopping-list-data';

/**
 * Routen des Features „Essensplanung".
 *
 * Der Bereich liegt unter `/essenplanung` und führt sieben Bereiche als
 * Unterseiten. Die Bereichsnavigation steht im Rahmen (`MealPlanningPage`) —
 * die Seiten darunter sind eigene lazy Routen.
 *
 * Die Data-Services sind **route-scoped**: jeder Bereich bringt seine eigenen
 * Services mit. Beim Verlassen des Bereichs wird der Zustand verworfen; beim
 * erneuten Betreten liest `onEnter()` neu.
 */
export const MEAL_PLANNING_ROUTES: Routes = [
  {
    path: '',
    loadComponent: () => import('./meal-planning-page').then((m) => m.MealPlanningPage),
    children: [
      {
        path: 'rezepte',
        providers: [RecipeData],
        loadComponent: () => import('./pages/recipes-page').then((m) => m.RecipesPage),
      },
      {
        path: 'rezepte/:recipeId',
        providers: [RecipeDetailData],
        loadComponent: () =>
          import('./pages/recipe-detail-page').then((m) => m.RecipeDetailPage),
      },
      {
        path: 'regeln',
        providers: [HouseholdRuleData],
        loadComponent: () => import('./pages/rules-page').then((m) => m.RulesPage),
      },
      {
        path: 'entwuerfe',
        providers: [MealPlanDraftData, HouseholdRuleData],
        loadComponent: () => import('./pages/drafts-page').then((m) => m.DraftsPage),
      },
      {
        path: 'plan',
        providers: [MealPlanData, MealPlanDraftData, RecipeData],
        loadComponent: () => import('./pages/plan-page').then((m) => m.PlanPage),
      },
      {
        path: 'einkaufsliste',
        providers: [ShoppingListData],
        loadComponent: () =>
          import('./pages/shopping-list-page').then((m) => m.ShoppingListPage),
      },
      {
        path: 'vorrat',
        providers: [PantryData],
        loadComponent: () => import('./pages/pantry-page').then((m) => m.PantryPage),
      },
      {
        path: 'auswertung',
        providers: [PlanningStatisticsData],
        loadComponent: () => import('./pages/statistics-page').then((m) => m.StatisticsPage),
      },
      { path: '', pathMatch: 'full', redirectTo: 'rezepte' },
    ],
  },
];
