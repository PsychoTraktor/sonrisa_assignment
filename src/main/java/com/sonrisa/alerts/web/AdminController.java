package com.sonrisa.alerts.web;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.DeliveryAttempt;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.DeliveryAttemptRepository;
import com.sonrisa.alerts.repository.EventRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only admin views - 02-plan.md §7. Access is gated by
 * SecurityConfig's `/admin/**` -> ROLE_ADMIN rule, not by anything in
 * this controller; a non-admin never reaches these methods.
 */
@Controller
@RequestMapping("/admin")
public class AdminController {

    private final EventRepository eventRepository;
    private final NotificationRepository notificationRepository;
    private final DeliveryAttemptRepository deliveryAttemptRepository;
    private final UserRepository userRepository;
    private final AlertRuleRepository alertRuleRepository;
    private final ChannelConfigRepository channelConfigRepository;

    public AdminController(EventRepository eventRepository,
                            NotificationRepository notificationRepository,
                            DeliveryAttemptRepository deliveryAttemptRepository,
                            UserRepository userRepository,
                            AlertRuleRepository alertRuleRepository,
                            ChannelConfigRepository channelConfigRepository) {
        this.eventRepository = eventRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryAttemptRepository = deliveryAttemptRepository;
        this.userRepository = userRepository;
        this.alertRuleRepository = alertRuleRepository;
        this.channelConfigRepository = channelConfigRepository;
    }

    @GetMapping("/events")
    public String showEvents(Model model) {
        List<Event> events = eventRepository.findTop50ByOrderByIngestedAtDesc();

        Map<Long, Long> notificationCounts = new LinkedHashMap<>();
        for (Event event : events) {
            notificationCounts.put(event.getId(), notificationRepository.countByEvent(event));
        }

        model.addAttribute("events", events);
        model.addAttribute("notificationCounts", notificationCounts);
        return "admin-events";
    }

    @GetMapping("/deliveries")
    public String showDeliveries(Model model) {
        List<DeliveryAttempt> attempts = deliveryAttemptRepository.findRecentWithDetails(PageRequest.of(0, 50));
        model.addAttribute("attempts", attempts);
        return "admin-deliveries";
    }

    @GetMapping("/users")
    public String showUsers(Model model) {
        List<User> users = userRepository.findAll();

        Map<Long, List<AlertRule>> rulesByUser = new LinkedHashMap<>();
        Map<Long, List<ChannelSummary>> channelsByUser = new LinkedHashMap<>();
        for (User user : users) {
            rulesByUser.put(user.getId(), alertRuleRepository.findByUser(user));
            channelsByUser.put(user.getId(), channelConfigRepository.findByUser(user).stream()
                    .map(ChannelSummary::from)
                    .toList());
        }

        model.addAttribute("users", users);
        model.addAttribute("rulesByUser", rulesByUser);
        model.addAttribute("channelsByUser", channelsByUser);
        return "admin-users";
    }

    /**
     * Deliberately carries no `config` field - structurally impossible for
     * this screen to leak a channel's webhook URL/email address, rather than
     * relying on nobody adding `${cc.config}` to the template later. Per
     * 02-plan.md §8: admin never sees the raw channel secret.
     */
    public record ChannelSummary(Long id, String channelType, boolean active) {
        static ChannelSummary from(ChannelConfig config) {
            return new ChannelSummary(config.getId(), config.getChannelType(), config.isActive());
        }
    }
}
