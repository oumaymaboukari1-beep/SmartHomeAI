package com.smarthome.smarthome_backend.service;

import com.smarthome.smarthome_backend.entity.Alert;
import com.smarthome.smarthome_backend.entity.Device;
import com.smarthome.smarthome_backend.entity.Reading;
import com.smarthome.smarthome_backend.repository.AlertRepository;
import com.smarthome.smarthome_backend.repository.DeviceRepository;
import com.smarthome.smarthome_backend.repository.ReadingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class ReadingIngestionService {
    private final DeviceRepository devices;
    private final ReadingRepository readings;
    private final AlertRepository alerts;

    public ReadingIngestionService(DeviceRepository devices, ReadingRepository readings, AlertRepository alerts) {
        this.devices = devices;
        this.readings = readings;
        this.alerts = alerts;
    }

    @Transactional
    public Reading record(Long deviceId, Double consumptionKwh, LocalDateTime recordedAt, String sourceEventId) {
        if (consumptionKwh == null || !Double.isFinite(consumptionKwh) || consumptionKwh < 0) {
            throw new IllegalArgumentException("Consumption must be a finite non-negative value");
        }
        var timestamp = recordedAt == null ? LocalDateTime.now() : recordedAt;
        if (timestamp.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Reading timestamp cannot be in the future");
        }
        if (sourceEventId != null) {
            UUID.fromString(sourceEventId);
            var existing = readings.findBySourceEventId(sourceEventId);
            if (existing.isPresent()) {
                if (!existing.get().getDevice().getId().equals(deviceId)) {
                    throw new IllegalArgumentException("Event identifier is already assigned to another device");
                }
                return existing.get();
            }
        }

        var device = devices.findById(deviceId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown device"));
        if (sourceEventId != null && !device.isActive()) {
            throw new IllegalArgumentException("Device is inactive");
        }
        var baseline = readings
                .findAllByDeviceIdAndDeviceUserEmailIgnoreCaseOrderByRecordedAtDesc(
                        deviceId, device.getUser().getEmail())
                .stream()
                .filter(item -> !item.getRecordedAt().isAfter(timestamp)
                        && item.getRecordedAt().isAfter(timestamp.minusDays(30)))
                .toList();

        var reading = new Reading();
        reading.setDevice(device);
        reading.setConsumptionKwh(consumptionKwh);
        reading.setRecordedAt(timestamp);
        reading.setSourceEventId(sourceEventId);
        var saved = readings.save(reading);

        if (baseline.size() >= 5) {
            double average = baseline.stream().mapToDouble(Reading::getConsumptionKwh).average().orElse(0);
            if (average > 0 && saved.getConsumptionKwh() >= average * 1.5) {
                var alert = new Alert();
                alert.setUser(device.getUser());
                alert.setSeverity("WARNING");
                alert.setMessage("Consommation inhabituelle détectée pour " + device.getName());
                alerts.save(alert);
            }
        }
        return saved;
    }
}
