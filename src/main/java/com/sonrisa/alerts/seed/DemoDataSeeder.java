package com.sonrisa.alerts.seed;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Stands in for the rule-creation UI (T-13) and auth stand-in (T-14): seeds one
 * user, one earthquake alert rule, and one Slack channel config so the walking
 * skeleton (T-05-T-10) has something to match and dispatch against. Also seeds
 * one admin user (T-16) so the admin screens are actually reachable without
 * manual DB surgery - otherwise is_admin=true would need external intervention
 * to ever be true for anyone.
 */
@Component
@Profile({"local", "demo"})
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private static final String DEMO_USER_EMAIL = "demo@sonrisa.local";
    private static final String ADMIN_USER_EMAIL = "admin@sonrisa.local";
    private static final String PLACEHOLDER_WEBHOOK_URL = "https://hooks.slack.com/services/REPLACE/ME/NOW";

    private final UserRepository userRepository;
    private final AlertRuleRepository alertRuleRepository;
    private final ChannelConfigRepository channelConfigRepository;
    private final String slackWebhookUrl;

    public DemoDataSeeder(UserRepository userRepository,
                           AlertRuleRepository alertRuleRepository,
                           ChannelConfigRepository channelConfigRepository,
                           @Value("${demo.slack-webhook-url:}") String slackWebhookUrl) {
        this.userRepository = userRepository;
        this.alertRuleRepository = alertRuleRepository;
        this.channelConfigRepository = channelConfigRepository;
        this.slackWebhookUrl = slackWebhookUrl;
    }

    @Override
    public void run(String... args) {
        seedDemoUser();
        seedAdminUser();
    }

    /**
     * Each piece (user, rule, channel) is checked and created independently,
     * rather than gating everything on just the user's existence - see
     * docs/04-review.md finding H1. The three saves are not wrapped in one
     * transaction; if the process dies between them, this method is
     * idempotent per-piece and self-heals on the next run instead of seeing
     * "user exists" and permanently skipping the rest. (A @Transactional
     * all-or-nothing approach was considered instead, but its rollback
     * behavior can't actually be exercised by a plain unit test in this
     * environment - it needs a real Spring-managed transaction - so this
     * self-healing design was chosen because it's both the fix and
     * independently verifiable with mocks.)
     */
    private void seedDemoUser() {
        Optional<User> existing = userRepository.findByEmail(DEMO_USER_EMAIL);
        User user = existing.orElseGet(() -> userRepository.save(new User("Demo User", DEMO_USER_EMAIL, false)));
        if (existing.isEmpty()) {
            log.info("Seeded demo user {}.", DEMO_USER_EMAIL);
        }

        if (alertRuleRepository.findByUser(user).isEmpty()) {
            Map<String, Object> filters = new HashMap<>();
            // Low on purpose: lets the walking skeleton (T-10) fire on a real USGS
            // event without waiting for a specific magnitude to occur.
            filters.put("minMagnitude", 1.0);
            alertRuleRepository.save(new AlertRule(user, "earthquake", filters));
            log.info("Seeded earthquake alert rule for {}.", DEMO_USER_EMAIL);
        }

        if (channelConfigRepository.findByUser(user).isEmpty()) {
            if (slackWebhookUrl.isBlank()) {
                log.warn("No demo.slack-webhook-url configured; seeding a placeholder. "
                        + "Set the DEMO_SLACK_WEBHOOK_URL env var to a real incoming webhook before T-10's manual verification.");
            }
            Map<String, Object> config = new HashMap<>();
            config.put("webhookUrl", slackWebhookUrl.isBlank() ? PLACEHOLDER_WEBHOOK_URL : slackWebhookUrl);
            channelConfigRepository.save(new ChannelConfig(user, "slack", config));
            log.info("Seeded Slack channel config for {}.", DEMO_USER_EMAIL);
        }
    }

    private void seedAdminUser() {
        if (userRepository.findByEmail(ADMIN_USER_EMAIL).isPresent()) {
            log.info("Admin user already seeded ({}), skipping.", ADMIN_USER_EMAIL);
            return;
        }

        userRepository.save(new User("Demo Admin", ADMIN_USER_EMAIL, true));
        log.info("Seeded admin user {}.", ADMIN_USER_EMAIL);
    }
}
