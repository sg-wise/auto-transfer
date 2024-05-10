package com.transferwise.autotransfer.integration.common

import com.transferwise.autotransfer.util.DefaultJsonConverter
import com.transferwise.common.baseutils.jackson.JsonConverter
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

    private JsonConverter jsonConverter = DefaultJsonConverter.instance()

    public void sendEvent(String topic, Object object) {

        CountDownLatch latch = new CountDownLatch(1)

        def future = testKafkaTemplate.send(topic, jsonConverter.fromObject(object))

        future.whenComplete((res, ex) -> {
            if (ex == null) {
                latch.countDown()
                log.info("Sent test kafka event to topic {} : {}", topic, object)
            } else {
                log.error("Unable to send message for topic {}: {}", topic, object)
            }
        })

        testKafkaTemplate.flush()

        try {
            latch.await()
        } catch (InterruptedException | ExecutionException e) {
            log.error("Cannot send kafka message ", e);
            throw new RuntimeException(e);
        }
    }
}
