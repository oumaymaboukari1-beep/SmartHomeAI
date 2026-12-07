package com.smarthome.smarthome_backend.repository;

import com.smarthome.smarthome_backend.entity.Alert;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    List<Alert> findAllByUserEmailIgnoreCaseOrderByCreatedAtDesc(String email);
    Optional<Alert> findByIdAndUserEmailIgnoreCase(Long id, String email);
}
