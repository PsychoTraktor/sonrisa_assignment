package com.sonrisa.alerts.repository;

import com.sonrisa.alerts.domain.AlertRule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertRuleRepository extends JpaRepository<AlertRule, Long> {
}
