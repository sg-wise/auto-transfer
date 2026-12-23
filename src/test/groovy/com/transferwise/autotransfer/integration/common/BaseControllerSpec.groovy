package com.transferwise.autotransfer.integration.common

import com.wise.common.security.testutils.BackofficeAuthMocking
import com.wise.common.security.testutils.PublicApiAuthMocking
import com.wise.common.security.testutils.SpiffeAuthMocking
import com.wise.common.security.testutils.TestPublicAuthToken
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.test.web.servlet.client.RestTestClient

import java.util.function.Consumer

class BaseControllerSpec extends BaseIntegrationSpec {

    @Autowired
    BackofficeAuthMocking backofficeAuthMocking

    @Autowired
    SpiffeAuthMocking spiffeAuthMocking

    @Autowired
    PublicApiAuthMocking publicApiAuthMocking

    @Autowired
    RestTestClient webTestClient

    protected Consumer<HttpHeaders> getBackofficeHeaders(String permission) {
        getBackofficeHeaders([permission])
    }

    protected Consumer<HttpHeaders> getBackofficeHeaders(List<String> permissions) {
        backofficeAuthMocking.headersFor(token -> {
            token.oktaId("foo")
            token.fxId(1234)
            token.primaryEmail("foo@example.com")
            token.boId("foo")
            token.roles(permissions)
        }).rest()
    }

    protected Consumer<HttpHeaders> getPublicApiHeaders(Long userId, Long profileId, String clientId) {
        TestPublicAuthToken token = TestPublicAuthToken.forUser(userId).clientId(clientId)
        return publicApiAuthMocking.headersForJwt(token).rest()
    }
}
