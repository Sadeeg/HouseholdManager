import { ChangeDetectionStrategy, Component, ViewEncapsulation } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { PageHeader } from '../../shared/components/page-header/page-header';

/**
 * Smart Component (Feature-Schicht) des Features „Essensplanung".
 *
 * Trägt den Seitenkopf und die Bereichsnavigation (Muster „Bereichsnavigation"
 * der Design-DNA) und stellt den Platz für den gewählten Bereich bereit.
 *
 * Die Bereichsseiten selbst sind eigene lazy Routen (siehe `routes.ts`) — sie
 * lesen ihre Daten über die Data-Services und geben sie an die dumb
 * Components der UI-Schicht weiter.
 *
 * Die Stile des Features liegen in `styles.scss`. Sie gelten ohne
 * Kapselung für den ganzen Bereich — die Kindkomponenten teilen sich damit
 * dieselben Klassen (`.mp-*`) und duplizieren kein Stylesheet.
 */
@Component({
  selector: 'app-meal-planning-page',
  imports: [PageHeader, RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './meal-planning-page.html',
  styleUrl: './styles.scss',
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MealPlanningPage {
  /** Die Bereiche des Features — Reihenfolge und Beschriftung der Navigation. */
  protected readonly areas = [
    { path: 'rezepte', label: 'Rezepte' },
    { path: 'regeln', label: 'Regeln' },
    { path: 'entwuerfe', label: 'Entwürfe' },
    { path: 'plan', label: 'Plan' },
    { path: 'einkaufsliste', label: 'Einkaufsliste' },
    { path: 'vorrat', label: 'Vorrat' },
    { path: 'auswertung', label: 'Auswertung' },
  ] as const;
}
