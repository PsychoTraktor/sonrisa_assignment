package com.sonrisa.alerts.repository;

import com.sonrisa.alerts.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
}
