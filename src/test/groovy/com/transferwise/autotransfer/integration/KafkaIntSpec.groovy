package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.service.messaging.KafkaHelper
import org.springframework.beans.factory.annotation.Autowired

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
}
