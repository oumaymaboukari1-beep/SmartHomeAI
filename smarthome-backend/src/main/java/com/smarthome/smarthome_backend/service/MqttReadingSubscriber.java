package com.smarthome.smarthome_backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.IMqttActionListener;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;

@Component
@ConditionalOnProperty(prefix = "app.mqtt", name = "enabled", havingValue = "true")
public class MqttReadingSubscriber implements SmartLifecycle, MqttCallbackExtended {
    private static final Logger logger = LoggerFactory.getLogger(MqttReadingSubscriber.class);
    private static final String TOPIC_PREFIX = "smarthome/devices/";
    private static final String TOPIC_SUFFIX = "/readings";
    private static final String TOPIC_FILTER = "smarthome/devices/+/readings";

    private final String brokerUri;
    private final String clientId;
    private final String username;
    private final String password;
    private final ObjectMapper objectMapper;
    private final ReadingIngestionService ingestion;
    private volatile MqttAsyncClient client;
    private volatile boolean running;

    public MqttReadingSubscriber(
            @Value("${app.mqtt.broker-uri}") String brokerUri,
            @Value("${app.mqtt.client-id}") String clientId,
            @Value("${app.mqtt.username}") String username,
            @Value("${app.mqtt.password}") String password,
            ObjectMapper objectMapper,
            ReadingIngestionService ingestion) {
        this.brokerUri = brokerUri;
        this.clientId = clientId;
        this.username = username;
        this.password = password;
        this.objectMapper = objectMapper;
        this.ingestion = ingestion;
    }

    @Override
    public synchronized void start() {
        if (running) return;
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("MQTT requires a dedicated broker username and password");
        }
        try {
            client = new MqttAsyncClient(brokerUri, clientId, new MemoryPersistence());
            client.setCallback(this);
            var options = new MqttConnectOptions();
            options.setUserName(username);
            options.setPassword(password.toCharArray());
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(10);
            client.connect(options, null, new IMqttActionListener() {
                @Override
                public void onSuccess(IMqttToken token) {
                    logger.info("Connected to MQTT broker {}", brokerUri);
                }

                @Override
                public void onFailure(IMqttToken token, Throwable exception) {
                    logger.error("Unable to connect to MQTT broker {}", brokerUri, exception);
                }
            });
            running = true;
        } catch (MqttException exception) {
            throw new IllegalStateException("Unable to initialize MQTT subscriber", exception);
        }
    }

    @Override
    public void connectComplete(boolean reconnect, String serverURI) {
        try {
            client.subscribe(TOPIC_FILTER, 1);
            logger.info("Subscribed to MQTT topic filter {}", TOPIC_FILTER);
        } catch (MqttException exception) {
            logger.error("Unable to subscribe to MQTT topic filter {}", TOPIC_FILTER, exception);
        }
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        try {
            var deviceId = parseDeviceId(topic);
            var payload = objectMapper.readValue(
                    new String(message.getPayload(), StandardCharsets.UTF_8), MqttReadingPayload.class);
            if (payload.eventId() == null) {
                throw new IllegalArgumentException("MQTT reading must include an eventId");
            }
            var eventId = UUID.fromString(payload.eventId()).toString();
            var recordedAt = payload.recordedAt() == null ? null : LocalDateTime.parse(payload.recordedAt());
            ingestion.record(deviceId, payload.consumptionKwh(), recordedAt, eventId);
        } catch (JsonProcessingException | IllegalArgumentException exception) {
            logger.warn("Ignoring invalid MQTT reading on topic {}", topic, exception);
        } catch (RuntimeException exception) {
            logger.error("Unable to persist MQTT reading on topic {}", topic, exception);
        }
    }

    private Long parseDeviceId(String topic) {
        if (!topic.startsWith(TOPIC_PREFIX) || !topic.endsWith(TOPIC_SUFFIX)) {
            throw new IllegalArgumentException("Unexpected MQTT topic");
        }
        var id = topic.substring(TOPIC_PREFIX.length(), topic.length() - TOPIC_SUFFIX.length());
        if (id.isBlank() || id.contains("/")) {
            throw new IllegalArgumentException("Invalid device identifier in MQTT topic");
        }
        try {
            return Long.valueOf(id);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid device identifier in MQTT topic", exception);
        }
    }

    @Override
    public void connectionLost(Throwable cause) {
        logger.warn("Connection to MQTT broker was lost", cause);
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public synchronized void stop() {
        running = false;
        if (client == null) return;
        try {
            if (client.isConnected()) client.disconnect();
            client.close();
        } catch (MqttException exception) {
            logger.warn("Unable to close MQTT subscriber cleanly", exception);
        }
        client = null;
    }

    @Override
    public void stop(Runnable callback) {
        stop();
        callback.run();
    }

    @PreDestroy
    public void destroy() {
        stop();
    }

    private record MqttReadingPayload(Double consumptionKwh, String recordedAt, String eventId) {}
}
