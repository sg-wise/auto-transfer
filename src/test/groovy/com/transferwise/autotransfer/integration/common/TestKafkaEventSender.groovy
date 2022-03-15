package com.transferwise.autotransfer.integration.common

import com.transferwise.common.mapper.JsonConverter
import groovy.util.logging.Slf4j
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component

import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException

@Slf4j
@Component
public class TestKafkaEventSender {

    @Autowired
    private KafkaTemplate<String, String> testKafkaTemplate

    @Autowired
    private JsonConverter jsonConverter

    public void sendEvent(String topic, Object object) {

        CountDownLatch latch = new CountDownLatch(1)

        def future = testKafkaTemplate.send(topic, jsonConverter.fromObject(object))

        future.addCallback({
            latch.countDown()
            log.info("Sent test kafka event to topic {} : {}", topic, object)
        },
            { throw new RuntimeException("Unable to send message: " + it.getMessage(), it) }
        )

        testKafkaTemplate.flush()

        try {
            latch.await()
        } catch (InterruptedException | ExecutionException e) {
            log.error("Cannot send kafka message ", e);
            throw new RuntimeException(e);
        }
    }
}
