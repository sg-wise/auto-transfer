package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.service.messaging.KafkaHelper
import com.transferwise.kafka.tkms.test.ITkmsSentMessagesCollector
import org.apache.kafka.clients.producer.ProducerRecord
import org.springframework.beans.factory.annotation.Autowired

import java.nio.charset.StandardCharsets

import static org.awaitility.Awaitility.await

class KafkaIntSpec extends BaseIntegrationSpec {

    @Autowired
    KafkaHelper kafkaHelper

    def "Sending kafka events work" () {
        when:
            transactionsHelper.withTransaction().asNew().call({
                kafkaHelper.sendTransactionalJsonMessage("TEST_TOPIC", "test-string", "key")
            })
        and:
            await().until({
                def messages = tkmsSentMessagesCollector.getSentJsonMessages("TEST_TOPIC", String.class)
                return messages.size() >= 1 && messages[0] == "test-string"
            })
        then:
            1 == 1
    }

    def "uuid is included as header into the message sent" () {
        when:
            UUID uuid = UUID.randomUUID()
            transactionsHelper.withTransaction().asNew().call({
                kafkaHelper.sendTransactionalJsonMessage("TEST_TOPIC", "test-string", "key", uuid)
            })
        then:
            ProducerRecord<String, byte[]> producerRecord = await().until(
                { tkmsSentMessagesCollector.getSentMessages("TEST_TOPIC") },
                messages -> messages.size() == 1
            ).getFirst().getProducerRecord()

        then:
            producerRecord.key() == "key"
            jsonConverter.toObject(producerRecord.value(), String.class) == "test-string"
            new String(producerRecord.headers().lastHeader("x-wise-uuid").value(), StandardCharsets.UTF_8) == uuid.toString()
    }
}
