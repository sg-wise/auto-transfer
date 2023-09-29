package com.transferwise.autotransfer.integration.common

import com.wise.common.security.testutils.BackofficeAuthMocking
import com.wise.common.security.testutils.LegacyCompatibilityMocking
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.test.web.reactive.server.WebTestClient

import java.util.function.Consumer

class BaseControllerSpec extends BaseIntegrationSpec {

    @Autowired
    LegacyCompatibilityMocking legacyCompatibilityMocking

    @Autowired
    BackofficeAuthMocking backofficeAuthMocking

    @Autowired
    WebTestClient webTestClient

    protected Consumer<HttpHeaders> getBackofficeHeaders(String permission) {
        backofficeAuthMocking.headersFor(token -> {
            token.oktaId("foo")
            token.primaryEmail("foo@example.com")
            token.roles([permission])
        }).rest()
    }
}
