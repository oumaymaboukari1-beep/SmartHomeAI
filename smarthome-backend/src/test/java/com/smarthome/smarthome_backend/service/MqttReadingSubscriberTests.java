package com.smarthome.smarthome_backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class MqttReadingSubscriberTests {
    @Mock
    private ReadingIngestionService ingestion;

    @Test
    void validMqttPayloadIsRecordedForTheDeviceInItsTopic() throws Exception {
        var subscriber = newSubscriber();
        var eventId = "f9580fb3-c917-4cfe-8859-89f699edcb7b";
        var payload = """
                {"consumptionKwh":3.75,"recordedAt":"2026-10-13T08:15:00","eventId":"%s"}
                """.formatted(eventId);

        subscriber.messageArrived("smarthome/devices/42/readings",
                new MqttMessage(payload.getBytes(StandardCharsets.UTF_8)));

        verify(ingestion).record(42L, 3.75, LocalDateTime.parse("2026-10-13T08:15:00"), eventId);
    }

    @Test
    void invalidTopicDoesNotRecordReading() throws Exception {
        var subscriber = newSubscriber();
        var payload = """
                {"consumptionKwh":3.75,"eventId":"f9580fb3-c917-4cfe-8859-89f699edcb7b"}
                """;

        subscriber.messageArrived("smarthome/other/42/readings",
                new MqttMessage(payload.getBytes(StandardCharsets.UTF_8)));

        verifyNoInteractions(ingestion);
    }

    private MqttReadingSubscriber newSubscriber() {
        return new MqttReadingSubscriber(
                "tcp://localhost:1883", "test-subscriber", "username", "password",
                new ObjectMapper(), ingestion);
    }
}
