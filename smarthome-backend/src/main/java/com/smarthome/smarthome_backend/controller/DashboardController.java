package com.smarthome.smarthome_backend.controller;

import com.smarthome.smarthome_backend.repository.AlertRepository;
import com.smarthome.smarthome_backend.repository.DeviceRepository;
import com.smarthome.smarthome_backend.repository.ReadingRepository;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final DeviceRepository devices;
    private final ReadingRepository readings;
    private final AlertRepository alerts;

    public DashboardController(DeviceRepository devices, ReadingRepository readings, AlertRepository alerts) {
        this.devices = devices;
        this.readings = readings;
        this.alerts = alerts;
    }

    @GetMapping
    public DashboardSummary summary(Authentication authentication) {
        String email = authentication.getName();
        var deviceList = devices.findAllByUserEmailIgnoreCaseOrderByIdDesc(email);
        var recentReadings = readings.findAllByDeviceUserEmailIgnoreCaseAndRecordedAtAfterOrderByRecordedAtAsc(
                email, LocalDate.now().withDayOfMonth(1).atStartOfDay());
        double today = recentReadings.stream()
                .filter(reading -> reading.getRecordedAt().toLocalDate().equals(LocalDate.now()))
                .mapToDouble(reading -> reading.getConsumptionKwh()).sum();
        double month = recentReadings.stream().mapToDouble(reading -> reading.getConsumptionKwh()).sum();
        long unreadAlerts = alerts.findAllByUserEmailIgnoreCaseOrderByCreatedAtDesc(email).stream()
                .filter(alert -> !alert.isAcknowledged()).count();
        return new DashboardSummary(deviceList.size(), deviceList.stream().filter(d -> d.isActive()).count(),
                today, month, unreadAlerts);
    }

    public record DashboardSummary(int deviceCount, long activeDeviceCount, double todayKwh,
                                   double monthKwh, long unreadAlerts) {}
}
