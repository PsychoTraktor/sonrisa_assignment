package com.sonrisa.alerts.web;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.Map;

/**
 * Lets a user manage their own AlertRules and ChannelConfigs - the UI
 * described in 02-plan.md §7. "Current user" is a placeholder (the only
 * seeded user) until T-14 adds real auth - nothing here checks ownership
 * on a toggle/delete by id, since that's explicitly T-14's job, not this
 * task's (see docs/03-tasks.md's T-14 acceptance criteria).
 */
@Controller
public class RuleController {

    private final UserRepository userRepository;
    private final AlertRuleRepository alertRuleRepository;
    private final ChannelConfigRepository channelConfigRepository;

    public RuleController(UserRepository userRepository,
                           AlertRuleRepository alertRuleRepository,
                           ChannelConfigRepository channelConfigRepository) {
        this.userRepository = userRepository;
        this.alertRuleRepository = alertRuleRepository;
        this.channelConfigRepository = channelConfigRepository;
    }

    @GetMapping("/")
    public String index() {
        return "redirect:/rules";
    }

    @GetMapping("/rules")
    public String showRules(Model model) {
        User user = currentUser();
        model.addAttribute("user", user);
        model.addAttribute("rules", alertRuleRepository.findByUser(user));
        model.addAttribute("channelConfigs", channelConfigRepository.findByUser(user));
        return "rules";
    }

    @PostMapping("/rules")
    public String createRule(@RequestParam String minMagnitude, RedirectAttributes redirectAttributes) {
        double parsedMagnitude;
        try {
            parsedMagnitude = Double.parseDouble(minMagnitude);
        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("error", "Minimum magnitude must be a number.");
            return "redirect:/rules";
        }

        Map<String, Object> filters = new HashMap<>();
        filters.put("minMagnitude", parsedMagnitude);
        alertRuleRepository.save(new AlertRule(currentUser(), "earthquake", filters));
        return "redirect:/rules";
    }

    @PostMapping("/rules/{id}/toggle")
    public String toggleRule(@PathVariable Long id) {
        alertRuleRepository.findById(id).ifPresent(rule -> {
            rule.setActive(!rule.isActive());
            alertRuleRepository.save(rule);
        });
        return "redirect:/rules";
    }

    @PostMapping("/rules/{id}/delete")
    public String deleteRule(@PathVariable Long id) {
        alertRuleRepository.deleteById(id);
        return "redirect:/rules";
    }

    @PostMapping("/channel-configs")
    public String createChannelConfig(@RequestParam String channelType,
                                       @RequestParam String value,
                                       RedirectAttributes redirectAttributes) {
        String error = validateChannelConfig(channelType, value);
        if (error != null) {
            redirectAttributes.addFlashAttribute("error", error);
            return "redirect:/rules";
        }

        Map<String, Object> config = new HashMap<>();
        config.put("slack".equals(channelType) ? "webhookUrl" : "address", value);
        channelConfigRepository.save(new ChannelConfig(currentUser(), channelType, config));
        return "redirect:/rules";
    }

    @PostMapping("/channel-configs/{id}/toggle")
    public String toggleChannelConfig(@PathVariable Long id) {
        channelConfigRepository.findById(id).ifPresent(config -> {
            config.setActive(!config.isActive());
            channelConfigRepository.save(config);
        });
        return "redirect:/rules";
    }

    @PostMapping("/channel-configs/{id}/delete")
    public String deleteChannelConfig(@PathVariable Long id) {
        channelConfigRepository.deleteById(id);
        return "redirect:/rules";
    }

    private String validateChannelConfig(String channelType, String value) {
        if (value == null || value.isBlank()) {
            return "A value is required.";
        }
        if ("slack".equals(channelType)) {
            if (!value.startsWith("http://") && !value.startsWith("https://")) {
                return "Slack webhook URL must start with http:// or https://";
            }
        } else if ("email".equals(channelType)) {
            if (!value.contains("@")) {
                return "Email address must contain '@'.";
            }
        } else {
            return "Unknown channel type: " + channelType;
        }
        return null;
    }

    private User currentUser() {
        // Placeholder until T-14 adds real auth: Option A has exactly one
        // user, so "the only user there is" stands in for "logged in."
        return userRepository.findAll().stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("No user found - has the demo seeder run?"));
    }
}
