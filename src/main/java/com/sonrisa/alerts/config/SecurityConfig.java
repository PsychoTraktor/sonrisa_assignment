package com.sonrisa.alerts.config;

import com.sonrisa.alerts.repository.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Minimal auth stand-in per 02-plan.md §8: a small seeded set of users,
 * one static shared credential (not a real per-user password flow),
 * gating the rule-creation screen to a user's own data. is_admin gates
 * /admin/** for M3's admin screens (T-16+).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Not a real secret - every seeded user shares this one static
     * credential, matching the plan's "static credential" stand-in. Never
     * meant to gate anything sensitive; real auth is explicitly out of
     * scope (01-scope.md).
     */
    public static final String STATIC_PASSWORD = "demo-password";

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/health").permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                // Plain HTML forms with no CSRF token wired in yet - an accepted
                // simplification for this demo-scale stand-in, not a real deployment.
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    @Bean
    public UserDetailsService userDetailsService(UserRepository userRepository) {
        return email -> userRepository.findByEmail(email)
                .map(user -> org.springframework.security.core.userdetails.User.builder()
                        .username(user.getEmail())
                        .password("{noop}" + STATIC_PASSWORD)
                        .roles(user.isAdmin() ? "ADMIN" : "USER")
                        .build())
                .orElseThrow(() -> new UsernameNotFoundException("No user with email " + email));
    }
}
