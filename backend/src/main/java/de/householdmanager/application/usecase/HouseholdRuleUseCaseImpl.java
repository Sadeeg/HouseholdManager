package de.householdmanager.application.usecase;

import de.householdmanager.application.port.in.HouseholdRuleUseCase;
import de.householdmanager.application.port.in.MembershipUseCase;
import de.householdmanager.application.port.out.HouseholdRuleRepository;
import de.householdmanager.domain.model.HouseholdRule;
import de.householdmanager.domain.model.RuleType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Use Case „Hausregeln verwalten" — Transaktionsgrenze der Regeln.
 *
 * <p>Orchestriert: Mitgliedschaft prüfen, die gewünschten Werte je Regelart
 * in das Fachmodell überführen und die Regeln des Haushalts ersetzen.
 *
 * <p>Eine Regelart ohne Wert wirkt nicht (AC12): sie wird nicht gespeichert.
 * Die gespeicherten Regeln gelten erst für neu erzeugte Entwürfe (AC13) —
 * das ist eine Eigenschaft des Planens, nicht der Regeln.
 */
@Service
@RequiredArgsConstructor
public class HouseholdRuleUseCaseImpl implements HouseholdRuleUseCase {

    private final HouseholdRuleRepository householdRuleRepository;
    private final MembershipUseCase membershipUseCase;

    @Override
    @Transactional(readOnly = true)
    public List<RuleView> listRules(String userId, long householdId) {
        membershipUseCase.requireMembership(householdId, userId);
        return toViews(householdRuleRepository.findByHousehold(householdId));
    }

    @Override
    @Transactional
    public List<RuleView> updateRules(String userId, long householdId, List<RuleCommand> commands) {
        membershipUseCase.requireMembership(householdId, userId);
        Map<RuleType, HouseholdRule> rules = new LinkedHashMap<>();
        if (commands != null) {
            for (RuleCommand command : commands) {
                if (command == null) {
                    continue;
                }
                RuleType ruleType = ruleTypeOf(command.ruleType());
                HouseholdRule rule = new HouseholdRule(null, householdId, ruleType,
                        command.numericValue(), blankToNull(command.textValue()),
                        exclusions(command.exclusions()));
                // Ohne Wert wirkt die Regel nicht (AC12) — sie wird nicht gespeichert.
                if (rule.hasValue()) {
                    rules.put(ruleType, rule);
                }
            }
        }
        householdRuleRepository.replace(householdId, List.copyOf(rules.values()));
        return toViews(List.copyOf(rules.values()));
    }

    // --- Fachregeln der Orchestrierung -------------------------------------------------

    private RuleType ruleTypeOf(String ruleType) {
        if (ruleType == null || ruleType.isBlank()) {
            throw new IllegalArgumentException("Eine Regelart ist erforderlich.");
        }
        try {
            return RuleType.valueOf(ruleType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unbekannte Regelart: " + ruleType);
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private List<String> exclusions(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        List<String> exclusions = new ArrayList<>();
        for (String name : raw) {
            if (name != null && !name.isBlank() && !exclusions.contains(name.trim())) {
                exclusions.add(name.trim());
            }
        }
        return exclusions;
    }

    // --- Übersetzung -------------------------------------------------------------------

    /**
     * Je Regelart ein Eintrag — auch ohne Wert. Die Oberfläche braucht für
     * jede der sieben Regelarten ein Feld (AC11).
     */
    private List<RuleView> toViews(List<HouseholdRule> rules) {
        Map<RuleType, HouseholdRule> byType = new LinkedHashMap<>();
        for (HouseholdRule rule : rules) {
            byType.put(rule.ruleType(), rule);
        }
        List<RuleView> views = new ArrayList<>();
        for (RuleType ruleType : RuleType.values()) {
            HouseholdRule rule = byType.get(ruleType);
            if (rule == null) {
                views.add(new RuleView(ruleType.name(), null, null, List.of()));
            } else {
                views.add(new RuleView(ruleType.name(), rule.numericValue(), rule.textValue(),
                        rule.exclusions()));
            }
        }
        return views;
    }
}
