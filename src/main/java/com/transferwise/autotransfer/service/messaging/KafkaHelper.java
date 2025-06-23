package com.transferwise.autotransfer.service.messaging;

import com.transferwise.kafka.tkms.api.ITransactionalKafkaMessageSender;
import com.transferwise.kafka.tkms.api.helpers.ITkmsMessageFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaHelper implements IKafkaHelper {

    private final ITkmsMessageFactory tkmsMessageFactory;

    private final ITransactionalKafkaMessageSender transactionalKafkaMessageSender;

    @Override
    public void sendTransactionalJsonMessage(String topic, Object value) {
        sendTransactionalJsonMessage(topic, value, UUID.randomUUID().toString());
    }

    @Override
    public void sendTransactionalJsonMessage(String topic, Object value, String key) {
        transactionalKafkaMessageSender.sendMessage(tkmsMessageFactory.createJsonMessage(value).setTopic(topic).setKey(key));
    }

    @Override
    public void sendTransactionalJsonMessage(String topic, Object value, String key, UUID uuid) {
        transactionalKafkaMessageSender.sendMessage(
            tkmsMessageFactory.createJsonMessage(value)
                .setTopic(topic)
                .setKey(key)
                .addUuidHeader(uuid)
        );
    }
}
