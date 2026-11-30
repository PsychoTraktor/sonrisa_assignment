package com.sonrisa.alerts.web;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.User;
import com.sonrisa.alerts.repository.AlertRuleRepository;
import com.sonrisa.alerts.repository.ChannelConfigRepository;
import com.sonrisa.alerts.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Lets a user manage their own AlertRules and ChannelConfigs - the UI
 * described in 02-plan.md §7, now gated by T-14's auth stand-in.
 * "Current user" comes from the Spring Security Authentication (username
 * = email, per SecurityConfig's UserDetailsService) - a real principal,
 * not T-13's placeholder. Toggle/delete verify the resource belongs to
 * the current user before acting; a mismatched id is treated the same as
 * a nonexistent one (silently no-ops), rather than leaking whether the id
 * exists for someone else.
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
    public String showRules(Model model, Authentication authentication) {
        User user = currentUser(authentication);
        model.addAttribute("user", user);
        model.addAttribute("rules", alertRuleRepository.findByUser(user));
        model.addAttribute("channelConfigs", channelConfigRepository.findByUser(user));
        return "rules";
    }

    @PostMapping("/rules")
    public String createRule(@RequestParam String minMagnitude,
                              Authentication authentication,
                              RedirectAttributes redirectAttributes) {
        double parsedMagnitude;
        try {
            parsedMagnitude = Double.parseDouble(minMagnitude);
        } catch (NumberFormatException e) {
            redirectAttributes.addFlashAttribute("error", "Minimum magnitude must be a number.");
            return "redirect:/rules";
        }

        Map<String, Object> filters = new HashMap<>();
        filters.put("minMagnitude", parsedMagnitude);
        alertRuleRepository.save(new AlertRule(currentUser(authentication), "earthquake", filters));
        return "redirect:/rules";
    }

    @PostMapping("/rules/{id}/toggle")
    public String toggleRule(@PathVariable Long id, Authentication authentication) {
        User user = currentUser(authentication);
        ownedRule(id, user).ifPresent(rule -> {
            rule.setActive(!rule.isActive());
            alertRuleRepository.save(rule);
        });
        return "redirect:/rules";
    }

    @PostMapping("/rules/{id}/delete")
    public String deleteRule(@PathVariable Long id, Authentication authentication) {
        User user = currentUser(authentication);
        ownedRule(id, user).ifPresent(alertRuleRepository::delete);
        return "redirect:/rules";
    }

    @PostMapping("/channel-configs")
    public String createChannelConfig(@RequestParam String channelType,
                                       @RequestParam String value,
                                       Authentication authentication,
                                       RedirectAttributes redirectAttributes) {
        String error = validateChannelConfig(channelType, value);
        if (error != null) {
            redirectAttributes.addFlashAttribute("error", error);
            return "redirect:/rules";
        }

        Map<String, Object> config = new HashMap<>();
        config.put("slack".equals(channelType) ? "webhookUrl" : "address", value);
        channelConfigRepository.save(new ChannelConfig(currentUser(authentication), channelType, config));
        return "redirect:/rules";
    }

    @PostMapping("/channel-configs/{id}/toggle")
    public String toggleChannelConfig(@PathVariable Long id, Authentication authentication) {
        User user = currentUser(authentication);
        ownedChannelConfig(id, user).ifPresent(config -> {
            config.setActive(!config.isActive());
            channelConfigRepository.save(config);
        });
        return "redirect:/rules";
    }

    @PostMapping("/channel-configs/{id}/delete")
    public String deleteChannelConfig(@PathVariable Long id, Authentication authentication) {
        User user = currentUser(authentication);
        ownedChannelConfig(id, user).ifPresent(channelConfigRepository::delete);
        return "redirect:/rules";
    }

    private Optional<AlertRule> ownedRule(Long id, User user) {
        return alertRuleRepository.findById(id)
                .filter(rule -> rule.getUser().getId().equals(user.getId()));
    }

    private Optional<ChannelConfig> ownedChannelConfig(Long id, User user) {
        return channelConfigRepository.findById(id)
                .filter(config -> config.getUser().getId().equals(user.getId()));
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

    private User currentUser(Authentication authentication) {
        String email = authentication.getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Authenticated principal has no matching User: " + email));
    }
}
