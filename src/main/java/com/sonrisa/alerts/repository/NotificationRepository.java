package com.sonrisa.alerts.repository;

import com.sonrisa.alerts.domain.Event;
import com.sonrisa.alerts.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    long countByEvent(Event event);
}
