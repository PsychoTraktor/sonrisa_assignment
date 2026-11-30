package com.sonrisa.alerts.matching;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Runs active AlertRules against a new Event and creates a pending
 * Notification for each match - see 02-plan.md §2/§6.
 */
@Component
public class Matcher {

    private final AlertRuleRepository alertRuleRepository;
    private final NotificationRepository notificationRepository;
    private final Map<String, CategoryFilterEvaluator> evaluatorsByCategory;

    public Matcher(AlertRuleRepository alertRuleRepository,
                    NotificationRepository notificationRepository,
                    List<CategoryFilterEvaluator> evaluators) {
        this.alertRuleRepository = alertRuleRepository;
        this.notificationRepository = notificationRepository;
        this.evaluatorsByCategory = evaluators.stream()
                .collect(Collectors.toMap(CategoryFilterEvaluator::category, e -> e));
    }

    public List<Notification> match(Event event) {
        CategoryFilterEvaluator evaluator = evaluatorsByCategory.get(event.getCategory());
        if (evaluator == null) {
            return List.of(); // no filter semantics registered for this category yet
        }

        List<Notification> created = new ArrayList<>();
        for (AlertRule rule : alertRuleRepository.findByCategoryAndActiveTrue(event.getCategory())) {
            if (!rule.isActive()) {
                continue; // defensive - the query above should already guarantee this
            }
            if (evaluator.matches(rule.getFilters(), event.getPayload())) {
                created.add(notificationRepository.save(new Notification(rule, event, rule.getUser())));
            }
        }
        return created;
    }
}
