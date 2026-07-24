package com.transferwise.autotransfer.integration

import com.transferwise.autotransfer.integration.common.IntegrationTest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.client.RestTestClient
import spock.lang.Specification

@IntegrationTest
class HealthEndpointsIntSpec extends Specification {

    @Autowired
    private RestTestClient webTestClient

    def "is it healthy? (Empty base path redirected correctly)"() {
        expect:
            webTestClient.get()
                .uri("/health")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value { body -> assert body.contains("\"status\":\"UP\"") }
    }

    def "is it healthy?"() {
        expect:
            webTestClient.get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value { body -> assert body.contains("\"status\":\"UP\"") }
    }

    def "is it alive? (Empty base path redirected correctly)"() {
        expect:
            webTestClient.get()
                .uri("/liveness")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value { body -> assert body == "true" }
    }

    def "is it alive?"() {
        expect:
            webTestClient.get()
                .uri("/actuator/liveness")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value { body -> assert body == "true" }
    }

    def "should expose metrics on the prometheus endpoint"() {
        expect:
            webTestClient.get()
                .uri("/actuator/prometheus")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value { body -> assert body.contains("jvm_buffer_memory_used_bytes") }
    }
}
