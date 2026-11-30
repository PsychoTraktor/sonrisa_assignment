package com.sonrisa.alerts.repository;

import com.sonrisa.alerts.domain.ChannelConfig;
import com.sonrisa.alerts.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChannelConfigRepository extends JpaRepository<ChannelConfig, Long> {

    List<ChannelConfig> findByUserAndActiveTrue(User user);

    List<ChannelConfig> findByUser(User user);
}
