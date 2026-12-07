package com.smarthome.smarthome_backend.controller;

import com.smarthome.smarthome_backend.repository.ReadingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final ReadingRepository readings;
    private final RestClient client;

    public AiController(ReadingRepository readings,
                        @Value("${app.ai-service.url}") String aiServiceUrl) {
        this.readings = readings;
        this.client = RestClient.builder().baseUrl(aiServiceUrl).build();
    }

    @PostMapping("/forecast")
    public Map<?, ?> forecast(Authentication authentication) {
        var history = readings.findAllByDeviceUserEmailIgnoreCaseAndRecordedAtAfterOrderByRecordedAtAsc(
                        authentication.getName(), LocalDate.now().minusDays(90).atStartOfDay())
                .stream()
                .collect(Collectors.groupingBy(
                        reading -> reading.getRecordedAt().toLocalDate().toString(),
                        Collectors.summingDouble(reading -> reading.getConsumptionKwh())))
                .entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> Map.of("date", entry.getKey(), "kwh", entry.getValue())).toList();
        if (history.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add consumption readings before requesting a forecast");
        }
        try {
            var result = client.post().uri("/forecast").body(Map.of("history", history))
                    .retrieve().body(Map.class);
            if (result == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI service returned an empty response");
            }
            return result;
        } catch (org.springframework.web.client.RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI service is unavailable", exception);
        }
    }
}
