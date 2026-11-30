package com.sonrisa.alerts.matching;

import java.util.Map;

/**
 * Knows how to compare one category's alert_rules.filters against an
 * event's payload. Adding a new category's filter semantics means adding a
 * new implementation of this interface, registered as a bean - not editing
 * {@link Matcher} - mirroring the NotificationSender/EventSource registry
 * pattern (02-plan.md §4-5).
 */
public interface CategoryFilterEvaluator {

    /** The alert_rules.category this evaluator knows how to filter, e.g. "earthquake". */
    String category();

    /** Whether this event's payload satisfies the given rule's filters. */
    boolean matches(Map<String, Object> filters, Map<String, Object> payload);
}
