import { httpResource } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { WorkspaceService } from '../../../core/workspace/workspace-service';
import {
  HouseholdRule,
  HouseholdRuleDraft,
  RULE_TYPES,
  RuleType,
} from '../model/household-rule.model';
import { HouseholdRuleApi } from './household-rule-api';

/**
 * Reaktiver Lesezugriff auf die Hausregeln des gewählten Haushalts.
 *
 * Route-scoped (siehe `routes.ts`): der Zustand lebt nur, solange das
 * Feature aktiv ist. Der Request folgt dem Workspace — wechselt der Haushalt,
 * laden die Regeln neu.
 */
@Injectable()
export class HouseholdRuleData {
  private readonly ruleApi = inject(HouseholdRuleApi);
  private readonly workspace = inject(WorkspaceService);

  readonly householdId = computed(() => this.workspace.currentHouseholdId());

  readonly rules = httpResource<HouseholdRule[]>(() => {
    const householdId = this.householdId();
    if (householdId === null) {
      return undefined;
    }
    return this.ruleApi.listUrl(householdId);
  });

  /** Die Regel je Regelart — fehlende Regelarten ergeben eine leere Regel. */
  readonly rulesByType = computed<Map<RuleType, HouseholdRule>>(() => {
    const map = new Map<RuleType, HouseholdRule>();
    for (const rule of this.rules.value() ?? []) {
      map.set(rule.ruleType, rule);
    }
    return map;
  });

  /**
   * Wirkt mindestens eine Regel? Solange keine Regel einen Wert hat, bleibt
   * die Entwurfserzeugung gesperrt (UX-Tabelle, Bereich „Regeln").
   */
  readonly hasAnyValue = computed(() =>
    (this.rules.value() ?? []).some(
      (rule) =>
        rule.numericValue !== null ||
        (rule.textValue !== null && rule.textValue !== '') ||
        rule.exclusions.length > 0,
    ),
  );

  private readonly visited = signal(false);

  /** Beim erneuten Betreten der Seite wird neu gelesen. */
  onEnter(): void {
    if (this.visited()) {
      this.reload();
    }
    this.visited.set(true);
  }

  reload(): void {
    if (this.householdId() !== null) {
      this.rules.reload();
    }
  }

  /** Ersetzt die Regeln des Haushalts (AC10). */
  async save(drafts: readonly HouseholdRuleDraft[]): Promise<void> {
    await firstValueFrom(this.ruleApi.update(this.requiredHouseholdId(), drafts));
    this.reload();
  }

  /** Die Regelart-Liste — für das Formular. */
  readonly ruleTypes: readonly RuleType[] = RULE_TYPES;

  private requiredHouseholdId(): number {
    const householdId = this.householdId();
    if (householdId === null) {
      throw new Error('Kein Haushalt gewählt.');
    }
    return householdId;
  }
}
