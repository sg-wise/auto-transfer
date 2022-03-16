package com.transferwise.autotransfer.client.feature

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.feature.presentation.api.model.AssignmentDTO
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.web.client.RestTemplate
import spock.lang.Unroll

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestFeatureServiceClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    @Qualifier("featureServiceRestTemplate")
    private RestTemplate featureServiceRestTemplate

    @Autowired
    private WireMockServer wireMockServer

    private FeatureServiceClient featureServiceClient

    private static final JsonConverter jsonConverter = new DefaultJsonConverter()

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/feature-service'

    def setup() {
        featureServiceClient = new RestFeatureServiceClient(
                featureServiceRestTemplate,
        )
    }

    def cleanup() {
        wireMockServer.resetAll()
    }

    @Unroll
    def "isEnabledForProfile calls the correct feature service endpoint"() {
        given:
            def featureName = "test-feature-123"
            def profileId = 1L
            def response = new AssignmentDTO(null, null, featureName, 0, isFeatureEnabled)
        and:
            wireMockServer
                    .stubFor(get(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/v1/features/${featureName}/assignment?profileId=${profileId}"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(response))))
        when:
            def result = featureServiceClient.isEnabledForProfile(featureName, profileId)
        then:
            isFeatureEnabled == result
        where:
            isFeatureEnabled << [true, false]
    }
}
