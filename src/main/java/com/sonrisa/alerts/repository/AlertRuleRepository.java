package com.sonrisa.alerts.repository;

import com.sonrisa.alerts.domain.AlertRule;
import com.sonrisa.alerts.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertRuleRepository extends JpaRepository<AlertRule, Long> {

    List<AlertRule> findByCategoryAndActiveTrue(String category);

    List<AlertRule> findByUser(User user);
}
