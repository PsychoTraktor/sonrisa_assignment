package com.sonrisa.alerts.web;

import com.sonrisa.alerts.domain.DeliveryAttempt;
import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.repository.DeliveryAttemptRepository;
import com.sonrisa.alerts.repository.EventRepository;
import com.sonrisa.alerts.repository.NotificationRepository;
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

    public AdminController(EventRepository eventRepository,
                            NotificationRepository notificationRepository,
                            DeliveryAttemptRepository deliveryAttemptRepository) {
        this.eventRepository = eventRepository;
        this.notificationRepository = notificationRepository;
        this.deliveryAttemptRepository = deliveryAttemptRepository;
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
}
