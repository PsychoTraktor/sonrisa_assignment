package com.sonrisa.alerts.repository;

import com.sonrisa.alerts.domain.DeliveryAttempt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DeliveryAttemptRepository extends JpaRepository<DeliveryAttempt, Long> {

    /**
     * JOIN FETCH is deliberate, not an optimization: open-in-view is off
     * (application.yml), so the Hibernate session is gone by the time
     * Thymeleaf renders - every association the admin-deliveries template
     * touches (notification, its user/event, channelConfig) must be
     * eagerly loaded here or it would throw LazyInitializationException,
     * not just run an extra query.
     */
    @Query("SELECT da FROM DeliveryAttempt da "
            + "JOIN FETCH da.notification n "
            + "JOIN FETCH n.user "
            + "JOIN FETCH n.event "
            + "JOIN FETCH da.channelConfig "
            + "ORDER BY da.attemptedAt DESC")
    List<DeliveryAttempt> findRecentWithDetails(Pageable pageable);
}
