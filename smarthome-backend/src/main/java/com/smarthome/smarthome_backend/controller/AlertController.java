package com.smarthome.smarthome_backend.controller;

import com.smarthome.smarthome_backend.entity.Alert;
import com.smarthome.smarthome_backend.repository.AlertRepository;
import com.smarthome.smarthome_backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {
    private final AlertRepository alerts;
    private final UserRepository users;

    public AlertController(AlertRepository alerts, UserRepository users) {
        this.alerts = alerts;
        this.users = users;
    }

    @GetMapping
    public List<AlertResponse> list(Authentication authentication) {
        return alerts.findAllByUserEmailIgnoreCaseOrderByCreatedAtDesc(authentication.getName()).stream()
                .map(AlertResponse::from).toList();
    }

    @PostMapping("/{id}/acknowledge")
    public AlertResponse acknowledge(@PathVariable Long id, Authentication authentication) {
        var alert = alerts.findByIdAndUserEmailIgnoreCase(id, authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert not found"));
        alert.setAcknowledged(true);
        return AlertResponse.from(alerts.save(alert));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AlertResponse create(@RequestBody AlertRequest request, Authentication authentication) {
        if (request.message() == null || request.message().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Alert message is required");
        }
        String severity = request.severity() == null ? "INFO" : request.severity().toUpperCase();
        if (!List.of("INFO", "WARNING", "CRITICAL").contains(severity)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "severity must be INFO, WARNING, or CRITICAL");
        }
        var user = users.findByEmailIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        var alert = new Alert();
        alert.setUser(user);
        alert.setMessage(request.message().trim());
        alert.setSeverity(severity);
        return AlertResponse.from(alerts.save(alert));
    }

    public record AlertRequest(String message, String severity) {}
    public record AlertResponse(Long id, String message, String severity, boolean acknowledged,
                                java.time.LocalDateTime createdAt) {
        static AlertResponse from(Alert alert) {
            return new AlertResponse(alert.getId(), alert.getMessage(), alert.getSeverity(),
                    alert.isAcknowledged(), alert.getCreatedAt());
        }
    }
}
