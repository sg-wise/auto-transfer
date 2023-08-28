package com.transferwise.autotransfer.client.feature

import com.github.tomakehurst.wiremock.WireMockServer
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.common.mapper.DefaultJsonConverter
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.feature.interfaces.dto.AssignmentDTO
import org.springframework.beans.factory.annotation.Autowired
import spock.lang.Unroll

import static com.github.tomakehurst.wiremock.client.WireMock.*
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE

class RestFeatureServiceClientIntSpec extends BaseIntegrationSpec {

    @Autowired
    private WireMockServer wireMockServer

    @Autowired
    private RestFeatureServiceClient featureServiceClient

    private static final JsonConverter jsonConverter = new DefaultJsonConverter()

    private static final WIREMOCK_ENDPOINT_TEST_PREFIX = '/feature-service'

    def cleanup() {
        wireMockServer.resetAll()
    }

    @Unroll
    def "isEnabledForProfile calls the correct feature service endpoint"() {
        given:
            def featureName = "test-feature-123"
            def profileId = 1L
            def response = AssignmentDTO.builder().featureName(featureName).enabled(isFeatureEnabled).build()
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

    @Unroll
    def "assignForProfile calls the correct feature service endpoint"() {
        given:
            def featureName = "test-feature-123"
            def profileId = 1L
            def response = AssignmentDTO.builder().featureName(featureName).enabled(isFeatureEnabled).build()
        and:
            wireMockServer
                    .stubFor(post(urlEqualTo(WIREMOCK_ENDPOINT_TEST_PREFIX + "/api/v2/features/${featureName}/assignments?profileId=${profileId}"))
                            .willReturn(okForContentType(APPLICATION_JSON_VALUE, jsonConverter.fromObject(response))))
        when:
            def result = featureServiceClient.assignForProfile(featureName, profileId)
        then:
            isFeatureEnabled == result
        where:
            isFeatureEnabled << [true, false]
    }
}
