package com.transferwise.autotransfer.service.messaging;

import java.util.UUID;

public interface IKafkaHelper {
    void sendTransactionalJsonMessage(String topic, Object value);

    void sendTransactionalJsonMessage(String topic, Object value, String key);

    void sendTransactionalJsonMessage(String topic, Object value, String key, UUID uuid);
}
