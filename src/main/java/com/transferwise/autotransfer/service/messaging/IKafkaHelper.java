package com.transferwise.autotransfer.service.messaging;

public interface IKafkaHelper {
    void sendTransactionalJsonMessage(String topic, Object value);

    void sendTransactionalJsonMessage(String topic, Object value, String key);
}
